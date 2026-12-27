package com.example.offlinemusic.ui

import android.app.Application
import android.net.Uri
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.offlinemusic.data.local.entity.SongEntity
import com.example.offlinemusic.data.cloud.ExternalTrack
import com.example.offlinemusic.data.cloud.CloudSong
import com.example.offlinemusic.data.cloud.CloudAlbum
import com.example.offlinemusic.data.cloud.CloudPublication
import com.example.offlinemusic.data.cloud.CloudAlbumCoverEditor
import com.example.offlinemusic.data.repository.AlbumTrackCoverDraft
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
import kotlin.math.absoluteValue

val TrackBoxGenres = listOf("Шансон", "Поп", "Рэп / Хип-хоп", "Рок", "Электроника", "Фонк", "Лирика", "Дворовая", "Инструментал", "Другое")

data class CloudRelease(
    val id: String,
    val title: String,
    val isAlbum: Boolean,
    val song: CloudSong? = null,
    val album: CloudAlbum? = null
)

class TrackBoxViewModel(application: Application) : AndroidViewModel(application) {
    private val releasePreferences = application.getSharedPreferences("trackbox_release_state", Application.MODE_PRIVATE)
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

    private val cloudPlayerIds = mutableMapOf<Long, String>()
    private val externalPlayerTracks = mutableMapOf<Long, ExternalTrack>()
    private val radioPlayerTracks = mutableMapOf<Long, ExternalTrack>()
    private val wavePreferences = application.getSharedPreferences("trackbox_wave", Application.MODE_PRIVATE)
    private var waveActive = false
    private val connectivity = application.getSystemService(ConnectivityManager::class.java)
    private val _waveOfflineStatus = MutableStateFlow(false)
    val waveOfflineStatus: StateFlow<Boolean> = _waveOfflineStatus.asStateFlow()
    private val _waveMode = MutableStateFlow(wavePreferences.getString("mode", "Музыка") ?: "Музыка")
    val waveMode: StateFlow<String> = _waveMode.asStateFlow()
    private val _networkUnavailable = MutableStateFlow(false)
    val networkUnavailable: StateFlow<Boolean> = _networkUnavailable.asStateFlow()
    private val _externalSearchResults = MutableStateFlow<List<ExternalTrack>>(emptyList())
    val externalSearchResults: StateFlow<List<ExternalTrack>> = _externalSearchResults.asStateFlow()
    private val _cloudSongs = MutableStateFlow<List<CloudSong>>(emptyList())
    val cloudSongs: StateFlow<List<CloudSong>> = _cloudSongs.asStateFlow()
    private val _cloudAlbums = MutableStateFlow<List<CloudAlbum>>(emptyList())
    val cloudAlbums: StateFlow<List<CloudAlbum>> = _cloudAlbums.asStateFlow()
    private val _myPublications = MutableStateFlow<List<CloudPublication>>(emptyList())
    val myPublications: StateFlow<List<CloudPublication>> = _myPublications.asStateFlow()
    private val _albumCoverEditor = MutableStateFlow<CloudAlbumCoverEditor?>(null)
    private val _waveGenre = MutableStateFlow<String?>(null)
    val waveGenre: StateFlow<String?> = _waveGenre.asStateFlow()
    private val _waveOfflineOnly = MutableStateFlow(false)
    val waveOfflineOnly: StateFlow<Boolean> = _waveOfflineOnly.asStateFlow()
    val albumCoverEditor: StateFlow<CloudAlbumCoverEditor?> = _albumCoverEditor.asStateFlow()


    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            val currentId = playback.state.value.mediaId.orEmpty()
            val onlinePlayback = currentId.startsWith("cloud:") ||
                currentId.startsWith("external:") || currentId.startsWith("radio:")
            if (onlinePlayback) {
                _networkUnavailable.value = true
                viewModelScope.launch { runCatching { playback.pause() } }
            }
        }
        override fun onAvailable(network: Network) {
            _networkUnavailable.value = false
        }
    }
    init { runCatching { connectivity.registerDefaultNetworkCallback(networkCallback) } }

    private val _russianBoyRelease = MutableStateFlow<CloudRelease?>(null)
    val russianBoyRelease: StateFlow<CloudRelease?> = _russianBoyRelease.asStateFlow()
    private val _hasUnplayedRussianBoyRelease = MutableStateFlow(false)
    val hasUnplayedRussianBoyRelease: StateFlow<Boolean> = _hasUnplayedRussianBoyRelease.asStateFlow()

    private val _performerName = MutableStateFlow<String?>(null)
    val performerName: StateFlow<String?> = _performerName.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _avatarPath = MutableStateFlow<String?>(null)
    val avatarPath: StateFlow<String?> = _avatarPath.asStateFlow()
    private val _uploadProgress = MutableStateFlow<String?>(null)
    val uploadProgress: StateFlow<String?> = _uploadProgress.asStateFlow()

    fun register(name: String, nickname: String, password: String) = runRepositoryAction { repository.register(name, nickname, password) }
    fun login(nickname: String, password: String) = runRepositoryAction { repository.login(nickname, password) }
    fun addSong(artistId: Long, draft: SongDraft) = runPublishAction { onProgress ->
        repository.addSong(artistId, draft, onProgress)
    }
    fun addAlbum(artistId: Long, draft: AlbumDraft) = runPublishAction { onProgress ->
        repository.addAlbum(artistId, draft, onProgress)
    }

    private fun runPublishAction(action: suspend ((String) -> Unit) -> Result<Long>) {
        viewModelScope.launch {
            if (_uploadProgress.value != null) return@launch
            try {
                action { stage -> _uploadProgress.value = stage }
                    .onSuccess {
                        refreshCloudCatalog()
                        loadMyPublications()
                        _message.value = "Релиз опубликован!"
                    }
                    .onFailure { error ->
                        _message.value = error.message?.takeIf { it.isNotBlank() }
                            ?: "Не удалось опубликовать релиз"
                    }
            } finally {
                _uploadProgress.value = null
            }
        }
    }

    fun loadArtistProfile() {
        viewModelScope.launch {
            val token = session.value.cloudToken ?: return@launch
            runCatching { withContext(Dispatchers.IO) { cloud.artistProfile(token) } }
                .onSuccess {
                    _performerName.value = it.performerName
                    _avatarPath.value = it.avatarPath
                }
                .onFailure { _message.value = it.message ?: "Не удалось загрузить профиль исполнителя" }
        }
    }

    fun updateAvatar(uri: Uri) {
        viewModelScope.launch {
            if (_uploadProgress.value != null) return@launch
            _uploadProgress.value = "Обработка аватарки..."
            repository.updateAvatar(uri)
                .onSuccess {
                    _avatarPath.value = it
                    _message.value = "Аватарка исполнителя обновлена"
                }
                .onFailure { _message.value = it.message ?: "Не удалось обновить аватарку" }
            _uploadProgress.value = null
        }
    }
    fun createPlaylist(title: String) = runRepositoryAction { repository.createPlaylist(title) }

    fun refreshCloudCatalog() {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { cloud.catalog() } }
                .onSuccess { (remoteSongs, remoteAlbums) ->
                    _cloudSongs.value = remoteSongs
                    _cloudAlbums.value = remoteAlbums

                    val newestSong = remoteSongs
                        .filter { it.albumId == null && it.isRussianBoy() }
                        .maxByOrNull { it.createdAtMillis }
                        ?.let { CloudRelease("song:${it.id}", it.title, false, song = it) }
                    val newestAlbum = remoteAlbums
                        .filter { it.isRussianBoy() }
                        .maxByOrNull { it.createdAtMillis }
                        ?.let { CloudRelease("album:${it.id}", it.title, true, album = it) }
                    val newest = listOfNotNull(newestSong, newestAlbum)
                        .maxByOrNull { release ->
                            release.song?.createdAtMillis ?: release.album?.createdAtMillis ?: 0L
                        }
                    val playedId = releasePreferences.getString("played_release_id", null)
                    val dismissedId = releasePreferences.getString("dismissed_release_id", null)
                    _hasUnplayedRussianBoyRelease.value = newest != null && newest.id != playedId
                    _russianBoyRelease.value = newest?.takeIf {
                        it.id != playedId && it.id != dismissedId
                    }
                }
                .onFailure { _message.value = it.message ?: "Не удалось загрузить общий каталог" }
        }
    }

    private fun CloudSong.isRussianBoy(): Boolean =
        artistName.equals("Russian Boy", ignoreCase = true) ||
            artistNickname.equals("Russian Boy", ignoreCase = true)

    private fun CloudAlbum.isRussianBoy(): Boolean =
        artistName.equals("Russian Boy", ignoreCase = true) ||
            artistNickname.equals("Russian Boy", ignoreCase = true)

    fun dismissRussianBoyRelease() {
        _russianBoyRelease.value?.let { release ->
            releasePreferences.edit().putString("dismissed_release_id", release.id).apply()
        }
        _russianBoyRelease.value = null
    }

    fun playRussianBoyRelease(release: CloudRelease) {
        viewModelScope.launch {
            runCatching {
                val queue = if (release.isAlbum) {
                    val tracks = _cloudSongs.value
                        .filter { it.albumId == release.album?.id }
                        .sortedBy { it.createdAtMillis }
                    check(tracks.isNotEmpty()) { "В этом альбоме пока нет доступных треков" }
                    tracks.map(::asCloudPlayerSong)
                } else {
                    listOf(asCloudPlayerSong(release.song ?: error("Песня не найдена")))
                }
                playback.playQueue(queue)
                releasePreferences.edit().putString("played_release_id", release.id).apply()
                _hasUnplayedRussianBoyRelease.value = false
                _russianBoyRelease.value = null
            }.onFailure { _message.value = it.message ?: "Не удалось запустить новинку Russian Boy" }
        }
    }

    private suspend fun cloudCatalogAccount(): ArtistAccountEntity {
        return database.artistAccountDao().findByNickname("trackbox_cloud_catalog") ?: run {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val id = database.artistAccountDao().insert(ArtistAccountEntity(
                performerName = "Общий каталог TrackBox",
                nickname = "trackbox_cloud_catalog",
                passwordHash = "offline-" + System.currentTimeMillis(),
                passwordSalt = salt.joinToString("") { "%02x".format(it) }
            ))
            database.artistAccountDao().findById(id) ?: error("Не удалось создать локальную библиотеку")
        }
    }

    fun asCloudPlayerSong(song: CloudSong): SongEntity {
        val playerId = -song.id.hashCode().toLong().absoluteValue.coerceAtLeast(1L)
        cloudPlayerIds[playerId] = song.id
        return SongEntity(
            songId = playerId,
            ownerArtistId = -1L,
            title = song.title,
            artistName = song.artistName,
            audioPath = cloud.publicUrl("tracks", song.audioPath),
            lyrics = song.lyrics,
            isCoverOrReupload = song.isReupload,
            originalAuthorName = song.originalAuthor,
            coverPath = song.coverPath?.let { cloud.publicUrl("covers", it) },
            genre = song.genre
        )
    }

    fun cloudSongForPlayerId(playerId: Long): SongEntity? {
        val cloudId = cloudPlayerIds[playerId] ?: return null
        return _cloudSongs.value.firstOrNull { it.id == cloudId }?.let(::asCloudPlayerSong)
    }

    fun playCloudSong(song: CloudSong) {
        viewModelScope.launch {
            runCatching { playback.playQueue(listOf(asCloudPlayerSong(song))) }
                .onFailure { _message.value = it.message ?: "Не удалось запустить онлайн-прослушивание" }
        }
    }

    fun playCloudAlbum(album: CloudAlbum) {
        viewModelScope.launch {
            runCatching {
                val tracks = _cloudSongs.value.filter { it.albumId == album.id }.sortedBy { it.createdAtMillis }
                check(tracks.isNotEmpty()) { "В этом альбоме пока нет доступных треков" }
                playback.playQueue(tracks.map(::asCloudPlayerSong))
            }.onFailure { _message.value = it.message ?: "Не удалось запустить альбом" }
        }
    }

    fun canDownloadSong(song: SongEntity): Boolean {
        val external = externalPlayerTracks[song.songId]
        if (external != null) return external.downloadAllowed && !external.live
        return cloudPlayerIds.containsKey(song.songId)
    }

    fun downloadCurrentCloudSong(song: SongEntity) {
        val cloudId = cloudPlayerIds[song.songId]
        if (cloudId != null) {
            _cloudSongs.value.firstOrNull { it.id == cloudId }?.let(::downloadCloudSong)
            return
        }
        val external = externalPlayerTracks[song.songId] ?: return
        if (!external.downloadAllowed || external.live) {
            _message.value = "Этот источник не разрешает скачивание"
            return
        }
        viewModelScope.launch {
            runCatching {
                val library = cloudCatalogAccount()
                database.songDao().findByTitleAndArtist(library.artistId, external.title, external.artist)?.let { return@runCatching it }
                val safeId = external.id.hashCode().toUInt().toString()
                val audioFile = File(getApplication<Application>().filesDir, "tracks/external_$safeId.audio")
                audioFile.parentFile?.mkdirs()
                withContext(Dispatchers.IO) { cloud.download(external.streamUrl, audioFile) }
                val coverFile = external.coverUrl?.let { url ->
                    File(getApplication<Application>().filesDir, "covers/external_$safeId.jpg").also { file ->
                        file.parentFile?.mkdirs()
                        withContext(Dispatchers.IO) { cloud.download(url, file) }
                    }
                }
                val id = database.songDao().insert(SongEntity(
                    ownerArtistId = library.artistId, title = external.title, artistName = external.artist,
                    audioPath = audioFile.absolutePath, coverPath = coverFile?.absolutePath,
                    genre = _waveGenre.value ?: "Другое"
                ))
                database.songDao().findById(id) ?: error("Не удалось сохранить внешний трек")
            }.onSuccess { _message.value = "Трек сохранён в офлайн" }
                .onFailure { _message.value = it.message ?: "Не удалось скачать внешний трек" }
        }
    }

    private suspend fun ensureCloudSongDownloaded(song: CloudSong): SongEntity {
        val library = cloudCatalogAccount()
        database.songDao().findByTitleAndArtist(library.artistId, song.title, song.artistName)?.let { return it }

        val audioFile = File(getApplication<Application>().filesDir, "tracks/cloud_" + song.id + ".audio")
        audioFile.parentFile?.mkdirs()
        withContext(Dispatchers.IO) { cloud.download(cloud.publicUrl("tracks", song.audioPath), audioFile) }
        val coverFile = song.coverPath?.let { path ->
            val file = File(getApplication<Application>().filesDir, "covers/cloud_" + song.id + ".img")
            file.parentFile?.mkdirs()
            withContext(Dispatchers.IO) { cloud.download(cloud.publicUrl("covers", path), file) }
            file
        }
        val id = database.songDao().insert(SongEntity(
            ownerArtistId = library.artistId,
            title = song.title,
            artistName = song.artistName,
            audioPath = audioFile.absolutePath,
            lyrics = song.lyrics,
            isCoverOrReupload = song.isReupload,
            originalAuthorName = song.originalAuthor,
            coverPath = coverFile?.absolutePath,
            genre = song.genre
        ))
        return database.songDao().findById(id) ?: error("Не удалось сохранить песню")
    }

    fun downloadCloudSong(song: CloudSong) {
        viewModelScope.launch {
            runCatching { ensureCloudSongDownloaded(song) }
                .onSuccess { _message.value = "Песня скачана и сохранена в офлайн" }
                .onFailure { _message.value = it.message ?: "Не удалось скачать песню" }
        }
    }

    fun downloadCloudAlbum(album: CloudAlbum) {
        viewModelScope.launch {
            val tracks = _cloudSongs.value
                .filter { it.albumId == album.id }
                .sortedBy { it.createdAtMillis }
            if (tracks.isEmpty()) {
                _message.value = "В альбоме пока нет доступных треков"
                return@launch
            }
            runCatching {
                tracks.forEach { ensureCloudSongDownloaded(it) }
            }.onSuccess {
                _message.value = "Альбом «${album.title}» скачан: ${tracks.size} треков"
            }.onFailure { error ->
                _message.value = error.message ?: "Не удалось скачать весь альбом"
            }
        }
    }

    fun loadMyPublications() {
        viewModelScope.launch {
            val token = session.value.cloudToken
            if (token.isNullOrBlank()) { _myPublications.value = emptyList(); return@launch }
            runCatching { withContext(Dispatchers.IO) { cloud.myPublications(token) } }
                .onSuccess { _myPublications.value = it }
                .onFailure { _message.value = it.message ?: "Не удалось загрузить мои публикации" }
        }
    }

    fun loadAlbumCoverEditor(albumId: String) {
        viewModelScope.launch {
            val token = session.value.cloudToken ?: run {
                _message.value = "Войди в аккаунт исполнителя заново"
                return@launch
            }
            runCatching { withContext(Dispatchers.IO) { cloud.albumCoverEditor(albumId, token) } }
                .onSuccess { _albumCoverEditor.value = it }
                .onFailure { _message.value = it.message ?: "Не удалось открыть обложки альбома" }
        }
    }

    fun closeAlbumCoverEditor() { _albumCoverEditor.value = null }

    fun saveAlbumTrackCovers(albumId: String, selectedCovers: Map<String, Uri>) {
        viewModelScope.launch {
            if (_uploadProgress.value != null) return@launch
            val updates = selectedCovers.map { (songId, uri) -> AlbumTrackCoverDraft(songId, uri) }
            if (updates.isEmpty()) {
                _message.value = "Сначала выбери обложку хотя бы для одного трека"
                return@launch
            }
            _uploadProgress.value = "Обновление обложек альбома..."
            try {
                repository.updateAlbumCovers(albumId, updates)
                    .onSuccess {
                        _albumCoverEditor.value = null
                        refreshCloudCatalog()
                        loadMyPublications()
                        _message.value = "Обложки треков обновлены"
                    }
                    .onFailure { _message.value = it.message ?: "Не удалось обновить обложки" }
            } finally {
                _uploadProgress.value = null
            }
        }
    }

    fun deleteCloudPublication(publication: CloudPublication) {
        viewModelScope.launch {
            val token = session.value.cloudToken ?: run { _message.value = "Войди в аккаунт исполнителя заново"; return@launch }
            runCatching {
                withContext(Dispatchers.IO) {
                    val result = if (publication.isAlbum) cloud.deleteAlbum(publication.id, token)
                    else cloud.deleteSong(publication.id, token)
                    result.optString("cleanupWarning").takeIf { it.isNotBlank() && it != "null" }
                }
            }.onSuccess { warning ->
                _message.value = if (warning == null) {
                    if (publication.isAlbum) "Альбом удалён из общего каталога" else "Песня удалена из общего каталога"
                } else "Публикация удалена, но файлы Storage очищены не полностью: $warning"
                loadMyPublications()
                refreshCloudCatalog()
            }.onFailure { _message.value = it.message ?: "Не удалось удалить публикацию" }
        }
    }

    fun deleteLocalSong(song: SongEntity) {
        viewModelScope.launch {
            repository.deleteLocalSong(song.songId)
                .onSuccess { _message.value = "Песня и её локальные файлы удалены с устройства" }
                .onFailure { _message.value = it.message ?: "Не удалось удалить песню с устройства" }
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
        viewModelScope.launch {
            if (song.songId < 0L) {
                val remoteId = cloudPlayerIds[song.songId]
                val remote = _cloudSongs.value.firstOrNull { it.id == remoteId }
                if (remote != null) {
                    val saved = songs.value.firstOrNull {
                        it.title.equals(remote.title, true) && it.artistName.equals(remote.artistName, true)
                    }
                    if (saved != null) repository.setFavorite(saved.songId, !saved.isFavorite)
                    else ensureCloudSongDownloaded(remote).let { repository.setFavorite(it.songId, true) }
                }
            } else repository.setFavorite(song.songId, !song.isFavorite)
        }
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

    fun playMyWave() = playWave(_waveGenre.value, _waveOfflineOnly.value, true, _waveMode.value)

    fun setWaveMode(mode: String) {
        if (mode !in listOf("Музыка", "Радио", "Всё вместе")) return
        _waveMode.value = mode
        wavePreferences.edit().putString("mode", mode).apply()
    }

    fun playWave(genre: String?, offlineOnly: Boolean, reshuffle: Boolean = true, mode: String = _waveMode.value) {
        _waveGenre.value = genre
        _waveOfflineOnly.value = offlineOnly
        setWaveMode(mode)
        waveActive = true
        _networkUnavailable.value = false
        viewModelScope.launch { playWaveInternal(genre, offlineOnly, mode) }
    }

    fun activateOfflineWave() {
        _networkUnavailable.value = false
        _waveOfflineOnly.value = true
        setWaveMode("Музыка")
        viewModelScope.launch { playWaveInternal(_waveGenre.value, true, "Музыка") }
    }

    private fun hasInternet(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        val caps = connectivity.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private suspend fun playWaveInternal(genre: String?, offlineOnly: Boolean, mode: String = _waveMode.value) {
        runCatching {
            val online = !offlineOnly && hasInternet()
            _waveOfflineStatus.value = !online
            val local = songs.value.filter { genre == null || it.genre.equals(genre, true) }
            if (!online) {
                check(local.isNotEmpty()) { "В офлайн-библиотеке нет скачанных песен выбранного жанра" }
                playback.playQueue(local.shuffled(), shuffle = true)
                return
            }

            if (_cloudSongs.value.isEmpty()) {
                runCatching { withContext(Dispatchers.IO) { cloud.catalog() } }
                    .onSuccess { catalog -> _cloudSongs.value = catalog.first; _cloudAlbums.value = catalog.second }
            }
            val remote = _cloudSongs.value
                .filter { genre == null || it.genre.equals(genre, true) }
                .filterNot { cloudSong ->
                    local.any { it.title.equals(cloudSong.title, true) && it.artistName.equals(cloudSong.artistName, true) }
                }
                .map(::asCloudPlayerSong)
            val external = runCatching {
                withContext(Dispatchers.IO) { cloud.externalSearch("", genre) }
            }.getOrElse { emptyList<ExternalTrack>() to emptyList() }
            val musicQueue = (local + remote + external.first.filterNot { it.live }.map(::asExternalPlayerSong))
                .distinctBy { it.songId }.shuffled()

            if (mode == "Радио" || mode == "Всё вместе") {
                val genreLabel = genre ?: "Все жанры"
                val stations = external.second.filter { it.live && it.streamUrl.startsWith("https://") }
                    .map { asRadioPlayerSong(it, genreLabel) }
                if (mode == "Радио") {
                    check(stations.isNotEmpty()) { "Для этого жанра пока нет доступных радиостанций" }
                    playback.playQueue(stations, shuffle = false)
                    return
                }
                check(musicQueue.isNotEmpty() || stations.isNotEmpty()) {
                    "Для выбранного жанра пока нет доступных песен и радиостанций"
                }
                val mixedQueue = mutableListOf<SongEntity>()
                var songIndex = 0
                var stationIndex = 0
                while (songIndex < musicQueue.size) {
                    val remaining = musicQueue.size - songIndex
                    val batchSize = if (remaining > 3) kotlin.random.Random.nextInt(3, 5) else remaining
                    repeat(batchSize) {
                        if (songIndex < musicQueue.size) mixedQueue += musicQueue[songIndex++]
                    }
                    if (stations.isNotEmpty()) mixedQueue += stations[stationIndex++ % stations.size]
                }
                if (mixedQueue.isEmpty()) mixedQueue += stations
                playback.playQueue(mixedQueue, shuffle = false)
                return
            }

            check(musicQueue.isNotEmpty()) {
                if (genre == null) "Пока нет доступных песен" else "В жанре «$genre» пока нет песен"
            }
            playback.playQueue(musicQueue, shuffle = false)
        }.onFailure { _message.value = it.message ?: "Не удалось запустить Мою волну" }
    }

    private fun asRadioPlayerSong(station: ExternalTrack, genre: String): SongEntity {
        val id = -station.id.hashCode().toLong().absoluteValue.coerceAtLeast(1L)
        radioPlayerTracks[id] = station
        return SongEntity(
            songId = id,
            ownerArtistId = -3L,
            title = station.title,
            artistName = "Прямой эфир • $genre",
            audioPath = station.streamUrl,
            coverPath = station.coverUrl,
            genre = genre
        )
    }

    fun playerSongForMediaId(mediaId: String?): SongEntity? {
        val id = mediaId?.removePrefix("radio:")?.removePrefix("external:")?.removePrefix("cloud:")?.toLongOrNull()
            ?: return null
        songs.value.firstOrNull { it.songId == id }?.let { return it }
        cloudPlayerIds[id]?.let { cloudId ->
            _cloudSongs.value.firstOrNull { it.id == cloudId }?.let { return asCloudPlayerSong(it) }
        }
        externalPlayerTracks[id]?.let { return asExternalPlayerSong(it) }
        radioPlayerTracks[id]?.let { return asRadioPlayerSong(it, _waveGenre.value ?: "Все жанры") }
        return null
    }

    fun searchExternal(query: String) {
        if (query.trim().length < 2) { _externalSearchResults.value = emptyList(); return }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { cloud.externalSearch(query.trim(), null).first } }
                .onSuccess { _externalSearchResults.value = it }
        }
    }

    fun playExternalTrack(track: ExternalTrack) {
        viewModelScope.launch {
            runCatching { playback.playQueue(listOf(asExternalPlayerSong(track))) }
                .onFailure { _message.value = it.message ?: "Не удалось воспроизвести внешний трек" }
        }
    }

    private fun asExternalPlayerSong(track: ExternalTrack): SongEntity {
        val id = -track.id.hashCode().toLong().absoluteValue.coerceAtLeast(1L)
        externalPlayerTracks[id] = track
        return SongEntity(
            songId = id, ownerArtistId = -2L, title = track.title, artistName = track.artist,
            audioPath = track.streamUrl, coverPath = track.coverUrl, genre = _waveGenre.value ?: "Другое"
        )
    }

    fun resetWave() {
        _waveGenre.value = null
        playWave(null, _waveOfflineOnly.value, true)
    }

    fun updatePublicationGenre(publication: CloudPublication, genre: String) {
        viewModelScope.launch {
            val token = session.value.cloudToken ?: run { _message.value = "Войди в аккаунт исполнителя заново"; return@launch }
            runCatching { withContext(Dispatchers.IO) { cloud.updatePublicationGenre(publication.id, publication.isAlbum, genre, token) } }
                .onSuccess {
                    _message.value = "Жанр публикации изменён"
                    loadMyPublications()
                    refreshCloudCatalog()
                }
                .onFailure { _message.value = it.message ?: "Не удалось изменить жанр" }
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

    private fun runRepositoryAction(
        successMessage: String = "Готово",
        refreshCatalog: Boolean = false,
        action: suspend () -> Result<Long>
    ) {
        viewModelScope.launch {
            action().onSuccess {
                _message.value = successMessage
                if (refreshCatalog) { refreshCloudCatalog(); loadMyPublications() }
            }.onFailure { error ->
                _message.value = error.message?.takeIf { it.isNotBlank() }
                    ?: "Не удалось выполнить действие. Проверь интернет и попробуй ещё раз."
            }
        }
    }

    override fun onCleared() {
        runCatching { connectivity.unregisterNetworkCallback(networkCallback) }
        playback.release()
        super.onCleared()
    }
}
