package com.example.offlinemusic.data.repository

import android.content.Context
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.room.withTransaction
import com.example.offlinemusic.data.local.TrackBoxDatabase
import com.example.offlinemusic.data.cloud.TrackBoxCloudApi
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import java.io.File
import com.example.offlinemusic.data.local.entity.AlbumEntity
import com.example.offlinemusic.data.local.entity.ArtistAccountEntity
import com.example.offlinemusic.data.local.entity.PlaylistEntity
import com.example.offlinemusic.data.local.entity.PlaylistSongCrossRef
import com.example.offlinemusic.data.local.entity.SongEntity
import com.example.offlinemusic.data.session.SessionStore
import com.example.offlinemusic.data.storage.LocalMediaStorage
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.flow.Flow

data class SongDraft(
    val title: String,
    val audioUri: Uri,
    val lyrics: String? = null,
    val isCoverOrReupload: Boolean = false,
    val originalAuthorName: String? = null,
    val coverUri: Uri? = null,
    val genre: String = "Другое"
)

data class AlbumTrackDraft(
    val title: String,
    val audioUri: Uri,
    val lyrics: String? = null,
    val isCoverOrReupload: Boolean = false,
    val originalAuthorName: String? = null,
    val coverUri: Uri? = null
)

data class AlbumTrackCoverDraft(
    val songId: String,
    val coverUri: Uri
)

data class AlbumDraft(
    val title: String,
    val artistName: String,
    val coverUri: Uri?,
    val tracks: List<AlbumTrackDraft>,
    val genre: String = "Другое"
)

class TrackBoxRepository(context: Context) {
    private val appContext = context.applicationContext
    private val database = TrackBoxDatabase.getInstance(context)
    private val accounts = database.artistAccountDao()
    private val songs = database.songDao()
    private val albums = database.albumDao()
    private val playlists = database.playlistDao()
    private val playlistSongs = database.playlistSongDao()
    private val sessionStore = SessionStore(context.applicationContext)
    private val storage = LocalMediaStorage(context)
    private val cloud = TrackBoxCloudApi()

    val session = sessionStore.session
    val allSongs: Flow<List<SongEntity>> = songs.observeAll()
    val favorites: Flow<List<SongEntity>> = songs.observeFavorites()
    val wave: Flow<List<SongEntity>> = songs.observeWave()
    val allAlbums: Flow<List<AlbumEntity>> = albums.observeAll()
    val allPlaylists: Flow<List<PlaylistEntity>> = playlists.observeAll()

    suspend fun register(performerName: String, nickname: String, password: String): Result<Long> =
        runCatching {
            val name = performerName.trim()
            val login = nickname.trim()
            require(name.isNotEmpty()) { "Укажи имя исполнителя или название группы" }
            require(login.length >= 3) { "Псевдоним должен содержать минимум 3 символа" }
            require(password.length >= 8) { "Пароль должен содержать минимум 8 символов" }
            val remote = withContext(Dispatchers.IO) { cloud.register(name, login, password) }
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val localId = accounts.findByNickname(remote.nickname)?.artistId ?: accounts.insert(ArtistAccountEntity(
                performerName = remote.performerName, nickname = remote.nickname,
                passwordHash = passwordHash(SecureRandom().nextLong().toString(), salt), passwordSalt = salt.toHex()
            ))
            sessionStore.saveSession(localId, remote.nickname, remote.id, remote.session)
            localId
        }

    suspend fun login(nickname: String, password: String): Result<Long> = runCatching {
        val remote = withContext(Dispatchers.IO) { cloud.login(nickname.trim(), password) }
        val account = accounts.findByNickname(remote.nickname) ?: run {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val id = accounts.insert(ArtistAccountEntity(
                performerName = remote.performerName, nickname = remote.nickname,
                passwordHash = passwordHash(SecureRandom().nextLong().toString(), salt), passwordSalt = salt.toHex()
            ))
            accounts.findById(id) ?: error("Не удалось создать локальный профиль")
        }
        sessionStore.saveSession(account.artistId, remote.nickname, remote.id, remote.session)
        account.artistId
    }

    suspend fun logout() {
        val current = sessionStore.session.first()
        if (!current.cloudToken.isNullOrBlank()) runCatching { withContext(Dispatchers.IO) { cloud.logout(current.cloudToken) } }
        sessionStore.clearSession()
    }

    suspend fun performerName(artistId: Long): String? = accounts.findById(artistId)?.performerName

    suspend fun scanDeviceAudio(): Result<Int> = runCatching {
        val libraryNickname = "trackbox_device_library"
        val localAccount = accounts.findByNickname(libraryNickname) ?: run {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val randomPassword = SecureRandom().nextLong().toString()
            val id = accounts.insert(
                ArtistAccountEntity(
                    performerName = "Музыка с устройства",
                    nickname = libraryNickname,
                    passwordHash = passwordHash(randomPassword, salt),
                    passwordSalt = salt.toHex()
                )
            )
            accounts.findById(id) ?: error("Не удалось создать локальную библиотеку")
        }
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )
        var added = 0
        val cursor = appContext.contentResolver.query(
            collection,
            projection,
            MediaStore.Audio.Media.IS_MUSIC + " != 0",
            null,
            MediaStore.Audio.Media.DATE_ADDED + " DESC"
        )
        cursor?.use { rows ->
            val idColumn = rows.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = rows.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = rows.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while (rows.moveToNext()) {
                val mediaId = rows.getLong(idColumn)
                val title = rows.getString(titleColumn)?.takeIf { it.isNotBlank() } ?: "Без названия"
                val artist = rows.getString(artistColumn)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: "Неизвестный исполнитель"
                val existing = songs.findByTitleAndArtist(localAccount.artistId, title, artist)
                if (existing != null) {
                    // A rescan also backfills missing artwork for tracks already stored in Room.
                    if (existing.coverPath.isNullOrBlank()) {
                        storage.extractEmbeddedCover(existing.audioPath)?.let { cover ->
                            songs.update(existing.copy(coverPath = cover))
                        }
                    }
                } else {
                    val uri = ContentUris.withAppendedId(collection, mediaId)
                    val path = storage.copyAudio(uri)
                    try {
                        val embeddedCover = storage.extractEmbeddedCover(path)
                        songs.insert(
                            SongEntity(
                                ownerArtistId = localAccount.artistId,
                                title = title,
                                artistName = artist,
                                audioPath = path,
                                coverPath = embeddedCover
                            )
                        )
                        added++
                    } catch (error: Exception) {
                        storage.delete(path)
                        throw error
                    }
                }
            }
        }
        added
    }


    suspend fun addSong(ownerArtistId: Long, draft: SongDraft, onProgress: (String) -> Unit = {}): Result<Long> {
        var audioPath: String? = null
        var coverPath: String? = null
        return runCatching {
            require(draft.title.isNotBlank()) { "Укажи название песни" }
            require(!draft.isCoverOrReupload || !draft.originalAuthorName.isNullOrBlank()) {
                "Для перезалива укажи имя оригинального автора"
            }
            val account = accounts.findById(ownerArtistId) ?: error("Аккаунт не найден")
            onProgress("Подготовка файлов...")
            audioPath = storage.copyAudio(draft.audioUri)
            coverPath = draft.coverUri?.let(storage::copyCover)
            val cloudSession = sessionStore.session.first()
            val token = cloudSession.cloudToken ?: error("Войди в облачный аккаунт заново")
            val remoteCover = if (coverPath != null) {
                onProgress("Загрузка обложки...")
                withContext(Dispatchers.IO) { cloud.upload("covers", File(coverPath!!), imageMime(File(coverPath!!)), token) }
            } else null
            onProgress("Загрузка аудио (1 из 1)...")
            val remoteAudio = withContext(Dispatchers.IO) { cloud.upload("tracks", File(audioPath!!), audioMime(File(audioPath!!)), token) }
            onProgress("Публикация в каталог...")
            withContext(Dispatchers.IO) {
                cloud.publishSong(draft.title.trim(), draft.lyrics, draft.isCoverOrReupload, draft.originalAuthorName,
                    remoteAudio, remoteCover, draft.genre, token)
            }
            songs.insert(
                SongEntity(
                    ownerArtistId = ownerArtistId,
                    title = draft.title.trim(),
                    artistName = account.performerName,
                    audioPath = audioPath!!,
                    isCoverOrReupload = draft.isCoverOrReupload,
                    originalAuthorName = draft.originalAuthorName?.trim()?.takeIf(String::isNotEmpty),
                    lyrics = draft.lyrics?.trim()?.takeIf(String::isNotEmpty),
                    coverPath = coverPath,
                    genre = draft.genre
                )
            )
        }.onFailure {
            storage.delete(audioPath)
            storage.delete(coverPath)
        }
    }

    suspend fun addAlbum(ownerArtistId: Long, draft: AlbumDraft, onProgress: (String) -> Unit = {}): Result<Long> {
        val copiedFiles = mutableListOf<String>()
        val localTrackFiles = mutableListOf<String>()
        return runCatching {
            require(draft.title.isNotBlank()) { "Укажи название альбома" }
            require(draft.tracks.isNotEmpty()) { "Добавь хотя бы один трек" }
            require(draft.tracks.all { it.title.isNotBlank() }) { "У каждого трека должно быть название" }
            require(draft.tracks.all { !it.isCoverOrReupload || !it.originalAuthorName.isNullOrBlank() }) {
                "У каждого перезалива должен быть указан оригинальный автор"
            }
            onProgress("Подготовка альбома...")
            val account = accounts.findById(ownerArtistId) ?: error("Аккаунт не найден")
            val artist = draft.artistName.trim().ifEmpty { account.performerName }
            val coverPath = draft.coverUri?.let { storage.copyCover(it).also(copiedFiles::add) }
            val cloudSession = sessionStore.session.first()
            val token = cloudSession.cloudToken ?: error("Войди в облачный аккаунт заново")
            val remoteCover = if (coverPath != null) {
                onProgress("Загрузка обложки...")
                withContext(Dispatchers.IO) { cloud.upload("covers", File(coverPath), imageMime(File(coverPath)), token) }
            } else null
            val remoteTracks = JSONArray()
            val localTrackCoverPaths = mutableListOf<String?>()
            for ((trackIndex, track) in draft.tracks.withIndex()) {
                val localTrackCover = track.coverUri?.let { storage.copyCover(it).also(copiedFiles::add) }
                localTrackCoverPaths += localTrackCover
                val remoteTrackCover = if (localTrackCover != null) {
                    onProgress("Загрузка обложки трека ${trackIndex + 1} из ${draft.tracks.size}...")
                    withContext(Dispatchers.IO) {
                        cloud.upload("covers", File(localTrackCover), imageMime(File(localTrackCover)), token)
                    }
                } else remoteCover
                onProgress("Загрузка аудио (${trackIndex + 1} из ${draft.tracks.size})...")
                val localFile = storage.copyAudio(track.audioUri).also {
                    copiedFiles.add(it)
                    localTrackFiles.add(it)
                }
                val remoteAudio = withContext(Dispatchers.IO) {
                    cloud.upload("tracks", File(localFile), audioMime(File(localFile)), token)
                }
                remoteTracks.put(
                    JSONObject()
                        .put("title", track.title)
                        .put("lyrics", track.lyrics)
                        .put("audioPath", remoteAudio)
                        .put("coverPath", remoteTrackCover)
                        .put("isReupload", track.isCoverOrReupload)
                        .put("originalAuthor", track.originalAuthorName)
                )
            }
            onProgress("Публикация в каталог...")
            withContext(Dispatchers.IO) { cloud.publishAlbum(draft.title.trim(), remoteCover, remoteTracks, draft.genre, token) }

            database.withTransaction {
                val albumId = albums.insert(
                    AlbumEntity(
                        ownerArtistId = ownerArtistId,
                        title = draft.title.trim(),
                        artistName = artist,
                        coverPath = coverPath
                    )
                )
                draft.tracks.forEachIndexed { index, track ->
                    // Reuse the already copied/uploaded local file; do not duplicate large audio files.
                    val audioPath = localTrackFiles[index]
                    songs.insert(
                        SongEntity(
                            ownerArtistId = ownerArtistId,
                            title = track.title.trim(),
                            artistName = artist,
                            audioPath = audioPath,
                            isCoverOrReupload = track.isCoverOrReupload,
                            originalAuthorName = track.originalAuthorName?.trim()?.takeIf(String::isNotEmpty),
                            lyrics = track.lyrics?.trim()?.takeIf(String::isNotEmpty),
                            coverPath = localTrackCoverPaths[index] ?: coverPath,
                            albumId = albumId,
                            genre = draft.genre
                        )
                    )
                }
                albumId
            }
        }.onFailure {
            copiedFiles.forEach(storage::delete)
        }
    }

    suspend fun addTrackToAlbum(albumId: String, draft: AlbumTrackDraft, onProgress: (String) -> Unit = {}): Result<Unit> {
        val temporaryFiles = mutableListOf<String>()
        return runCatching {
            require(albumId.matches(Regex("^[0-9a-f-]{36}$", RegexOption.IGNORE_CASE))) { "Некорректный ID альбома" }
            require(draft.title.isNotBlank()) { "Укажи название песни" }
            require(!draft.isCoverOrReupload || !draft.originalAuthorName.isNullOrBlank()) { "Для перезалива укажи имя оригинального автора" }
            val token = sessionStore.session.first().cloudToken ?: error("Войди в облачный аккаунт заново")
            onProgress("Подготовка новой песни...")
            val audioFile = storage.copyAudio(draft.audioUri).also(temporaryFiles::add)
            val coverFile = draft.coverUri?.let { storage.copyCover(it).also(temporaryFiles::add) }
            onProgress("Загрузка аудио...")
            val remoteAudio = withContext(Dispatchers.IO) { cloud.upload("tracks", File(audioFile), audioMime(File(audioFile)), token) }
            val remoteCover = coverFile?.let {
                onProgress("Загрузка обложки...")
                withContext(Dispatchers.IO) { cloud.upload("covers", File(it), imageMime(File(it)), token) }
            }
            onProgress("Добавление песни в альбом...")
            withContext(Dispatchers.IO) {
                cloud.addAlbumTrack(albumId, draft.title.trim(), draft.lyrics, draft.isCoverOrReupload,
                    draft.originalAuthorName?.trim()?.takeIf(String::isNotEmpty), remoteAudio, remoteCover, token)
            }
        }.also { temporaryFiles.forEach(storage::delete) }
    }

    suspend fun updateAlbumCovers(albumId: String, updates: List<AlbumTrackCoverDraft>): Result<Unit> {
        val temporaryFiles = mutableListOf<String>()
        return runCatching {
            require(albumId.matches(Regex("^[0-9a-f-]{36}$", RegexOption.IGNORE_CASE))) { "Некорректный ID альбома" }
            require(updates.isNotEmpty()) { "Выбери хотя бы одну обложку для изменения" }
            val token = sessionStore.session.first().cloudToken ?: error("Войди в облачный аккаунт заново")
            val uploaded = linkedMapOf<String, String>()
            for ((index, update) in updates.withIndex()) {
                val localCover = storage.copyCover(update.coverUri).also(temporaryFiles::add)
                val remotePath = withContext(Dispatchers.IO) {
                    cloud.upload("covers", File(localCover), imageMime(File(localCover)), token)
                }
                uploaded[update.songId] = remotePath
            }
            withContext(Dispatchers.IO) { cloud.updateAlbumCovers(albumId, uploaded, token) }
        }.also {
            temporaryFiles.forEach(storage::delete)
        }
    }

    suspend fun updateAvatar(uri: Uri): Result<String> = runCatching {
        val localAvatar = storage.copyAvatar(uri)
        try {
            val token = sessionStore.session.first().cloudToken ?: error("Войди в облачный аккаунт заново")
            val remotePath = withContext(Dispatchers.IO) { cloud.uploadAvatar(File(localAvatar), token) }
            withContext(Dispatchers.IO) { cloud.setAvatar(remotePath, token) }
            remotePath
        } finally {
            storage.delete(localAvatar)
        }
    }

    suspend fun deleteLocalSong(songId: Long): Result<Unit> = runCatching {
        val song = songs.findById(songId) ?: return@runCatching
        database.withTransaction { songs.deleteById(songId) }
        if (songs.countOtherAudioReferences(song.audioPath, songId) == 0) storage.delete(song.audioPath)
        val cover = song.coverPath
        if (!cover.isNullOrBlank() &&
            songs.countOtherCoverReferences(cover, songId) == 0 &&
            albums.countOtherCoverReferences(cover, Long.MIN_VALUE) == 0
        ) storage.delete(cover)
    }

    suspend fun setFavorite(songId: Long, favorite: Boolean) = songs.setFavorite(songId, favorite)

    suspend fun createPlaylist(title: String): Result<Long> = runCatching {
        require(title.isNotBlank()) { "Укажи название плейлиста" }
        playlists.insert(PlaylistEntity(title = title.trim()))
    }

    suspend fun addToPlaylist(playlistId: Long, songId: Long) {
        playlistSongs.addSong(
            PlaylistSongCrossRef(
                playlistId = playlistId,
                songId = songId,
                position = playlistSongs.nextPosition(playlistId)
            )
        )
    }

    suspend fun removeFromPlaylist(playlistId: Long, songId: Long) =
        playlistSongs.removeSong(playlistId, songId)

    fun observePlaylistSongIds(playlistId: Long) = playlistSongs.observeSongIds(playlistId)

    suspend fun songsForIds(ids: List<Long>): List<SongEntity> =
        if (ids.isEmpty()) emptyList() else songs.findByIds(ids)

    private fun audioMime(file: File): String = when (file.extension.lowercase()) {
        "mp3" -> "audio/mpeg"; "m4a", "mp4" -> "audio/mp4"; "wav" -> "audio/wav"; "ogg" -> "audio/ogg"; "flac" -> "audio/flac"; "aac" -> "audio/aac"; else -> "application/octet-stream"
    }

    private fun imageMime(file: File): String = when (file.extension.lowercase()) {
        "png" -> "image/png"; "webp" -> "image/webp"; "gif" -> "image/gif"; else -> "image/jpeg"
    }

    private fun passwordHash(password: String, salt: ByteArray): String {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded.toHex()
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    private fun String.hexToBytes(): ByteArray =
        chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
