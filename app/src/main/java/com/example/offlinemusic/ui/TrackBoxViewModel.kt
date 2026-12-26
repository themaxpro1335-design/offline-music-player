package com.example.offlinemusic.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.offlinemusic.data.local.entity.SongEntity
import com.example.offlinemusic.data.cloud.CloudSong
import com.example.offlinemusic.data.cloud.CloudAlbum
import com.example.offlinemusic.data.cloud.TrackBoxCloudApi
import com.example.offlinemusic.data.local.entity.ArtistAccountEntity
import java.io.File
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.offlinemusic.data.session.SessionData
import com.example.offlinemusic.data.repository.AlbumDraft
import com.example.offlinemusic.data.repository.SongDraft
import com.example.offlinemusic.data.repository.TrackBoxRepository
import com.example.offlinemusic.player.PlaybackManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TrackBoxViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = TrackBoxRepository(application)
    private val cloud = TrackBoxCloudApi()
    private val database = com.example.offlinemusic.data.local.TrackBoxDatabase.getInstance(application)
    private val playback = PlaybackManager(application)
    val playbackState = playback.state

    val session = repository.session.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionData())
    val songs = repository.allSongs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favorites = repository.favorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val wave = repository.wave.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val albums = repository.allAlbums.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playlists = repository.allPlaylists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _cloudSongs = MutableStateFlow<List<CloudSong>>(emptyList())
    val cloudSongs: StateFlow<List<CloudSong>> = _cloudSongs.asStateFlow()
    private val _cloudAlbums = MutableStateFlow<List<CloudAlbum>>(emptyList())
    val cloudAlbums: StateFlow<List<CloudAlbum>> = _cloudAlbums.asStateFlow()

    private val _performerName = MutableStateFlow<String?>(null)
    val performerName: StateFlow<String?> = _performerName.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun register(name: String, nickname: String, password: String) = runRepositoryAction { repository.register(name, nickname, password) }
    fun login(nickname: String, password: String) = runRepositoryAction { repository.login(nickname, password) }
    fun addSong(artistId: Long, draft: SongDraft) = runRepositoryAction { repository.addSong(artistId, draft) }
    fun addAlbum(artistId: Long, draft: AlbumDraft) = runRepositoryAction { repository.addAlbum(artistId, draft) }
    fun createPlaylist(title: String) = runRepositoryAction { repository.createPlaylist(title) }

    fun refreshCloudCatalog() {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { cloud.catalog() } }
                .onSuccess { (remoteSongs, remoteAlbums) ->
                    _cloudSongs.value = remoteSongs
                    _cloudAlbums.value = remoteAlbums
                }
                .onFailure { _message.value = it.message ?: "Не удалось загрузить общий каталог" }
        }
    }

    fun downloadCloudSong(song: CloudSong) {
        viewModelScope.launch {
            runCatching {
                val library = database.artistAccountDao().findByNickname("trackbox_cloud_catalog") ?: run {
                    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                    val id = database.artistAccountDao().insert(ArtistAccountEntity(
                        performerName = "Общий каталог TrackBox", nickname = "trackbox_cloud_catalog",
                        passwordHash = "offline-" + System.currentTimeMillis(), passwordSalt = salt.joinToString("") { "%02x".format(it) }
                    ))
                    database.artistAccountDao().findById(id) ?: error("Не удалось создать локальную библиотеку")
                }
                if (database.songDao().findByTitleAndArtist(library.artistId, song.title, song.artistName) != null) {
                    _message.value = "Эта песня уже сохранена офлайн"
                    return@runCatching
                }
                val audioFile = File(getApplication<Application>().filesDir, "tracks/cloud_" + song.id + ".audio")
                audioFile.parentFile?.mkdirs()
                withContext(Dispatchers.IO) { cloud.download(cloud.publicUrl("tracks", song.audioPath), audioFile) }
                val coverFile = song.coverPath?.let { path ->
                    val file = File(getApplication<Application>().filesDir, "covers/cloud_" + song.id + ".img")
                    file.parentFile?.mkdirs()
                    withContext(Dispatchers.IO) { cloud.download(cloud.publicUrl("covers", path), file) }
                    file
                }
                database.songDao().insert(SongEntity(
                    ownerArtistId = library.artistId, title = song.title, artistName = song.artistName,
                    audioPath = audioFile.absolutePath, lyrics = song.lyrics,
                    isCoverOrReupload = song.isReupload, originalAuthorName = song.originalAuthor,
                    coverPath = coverFile?.absolutePath
                ))
                _message.value = "Песня скачана и сохранена в офлайн"
            }.onFailure { _message.value = it.message ?: "Не удалось скачать песню" }
        }
    }

    fun loadPerformerName(artistId: Long?) {
        viewModelScope.launch { _performerName.value = artistId?.let { repository.performerName(it) } }
    }

    fun scanDeviceAudio() {
        viewModelScope.launch {
            repository.scanDeviceAudio()
                .onSuccess { count ->
                    _message.value = if (count == 0) "Новых песен не найдено" else "Добавлено песен: " + count
                }
                .onFailure { _message.value = it.message ?: "Не удалось просканировать музыку" }
        }
    }

    fun logout() {
        viewModelScope.launch { repository.logout(); _message.value = "Вы вышли из аккаунта" }
    }

    fun toggleFavorite(song: SongEntity) {
        viewModelScope.launch { repository.setFavorite(song.songId, !song.isFavorite) }
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            runCatching { repository.addToPlaylist(playlistId, songId) }
                .onFailure { _message.value = it.message ?: "Не удалось добавить песню" }
        }
    }

    fun playSong(song: SongEntity) {
        viewModelScope.launch {
            runCatching {
                val queue = songs.value
                playback.playQueue(queue, queue.indexOfFirst { it.songId == song.songId }.coerceAtLeast(0))
            }.onFailure { _message.value = it.message ?: "Не удалось запустить воспроизведение" }
        }
    }

    fun playMyWave() {
        viewModelScope.launch {
            runCatching { playback.playQueue(songs.value.shuffled(), shuffle = true) }
                .onFailure { _message.value = it.message ?: "Не удалось запустить Мою волну" }
        }
    }

    fun playFavorites() {
        viewModelScope.launch {
            runCatching { playback.playQueue(favorites.value) }
                .onFailure { _message.value = it.message ?: "В Избранном пока нет песен" }
        }
    }

    fun togglePlayback() {
        viewModelScope.launch {
            runCatching { playback.togglePlayPause() }
                .onFailure { _message.value = it.message ?: "Плеер пока недоступен" }
        }
    }

    fun setShuffle(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { playback.setShuffle(enabled) }
                .onFailure { _message.value = it.message ?: "Не удалось изменить перемешивание" }
        }
    }

    fun setRepeat(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { playback.setRepeat(enabled) }
                .onFailure { _message.value = it.message ?: "Не удалось изменить повтор" }
        }
    }

    fun seekTo(positionMs: Long) { viewModelScope.launch { runCatching { playback.seekTo(positionMs) } } }
    fun nextTrack() { viewModelScope.launch { runCatching { playback.skipNext() } } }
    fun previousTrack() { viewModelScope.launch { runCatching { playback.skipPrevious() } } }
    fun dismissMessage() { _message.value = null }

    private fun runRepositoryAction(action: suspend () -> Result<Long>) {
        viewModelScope.launch {
            action().onSuccess { _message.value = "Готово" }
                .onFailure { _message.value = it.message ?: "Произошла ошибка" }
        }
    }

    override fun onCleared() {
        playback.release()
        super.onCleared()
    }
}
