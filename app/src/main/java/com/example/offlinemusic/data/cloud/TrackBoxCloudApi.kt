package com.example.offlinemusic.data.cloud

import com.example.offlinemusic.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class CloudArtist(val id: String, val performerName: String, val nickname: String, val session: String)
data class ExternalTrack(val id: String, val provider: String, val title: String, val artist: String, val streamUrl: String, val coverUrl: String?, val durationMs: Long, val downloadAllowed: Boolean, val license: String?, val live: Boolean)
data class CloudArtistProfile(val performerName: String, val nickname: String, val avatarPath: String?)
data class CloudPublication(val id: String, val title: String, val isAlbum: Boolean, val coverPath: String? = null, val genre: String = "Другое")
data class CloudAlbumTrackCover(val id: String, val title: String, val coverPath: String?)
data class CloudAlbumCoverEditor(
    val id: String,
    val title: String,
    val coverPath: String?,
    val tracks: List<CloudAlbumTrackCover>
)
data class CloudSong(
    val id: String,
    val title: String,
    val artistName: String,
    val audioPath: String,
    val coverPath: String?,
    val lyrics: String?,
    val isReupload: Boolean,
    val originalAuthor: String?,
    val artistNickname: String = "",
    val avatarPath: String? = null,
    val albumId: String? = null,
    val createdAtMillis: Long = 0L,
    val genre: String = "Другое"
)
data class CloudAlbum(
    val id: String,
    val title: String,
    val artistName: String,
    val coverPath: String?,
    val artistNickname: String = "",
    val avatarPath: String? = null,
    val createdAtMillis: Long = 0L,
    val genre: String = "Другое"
)

class TrackBoxCloudApi {
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val key = BuildConfig.SUPABASE_PUBLISHABLE_KEY

    private fun request(action: String, values: JSONObject = JSONObject(), session: String? = null): JSONObject {
        check(base.isNotBlank() && key.isNotBlank()) { "Облачный каталог пока не настроен в сборке" }
        val body = JSONObject(values.toString()).put("action", action)
        val connection = (URL("$base/functions/v1/trackbox-api").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("apikey", key)
            if (!session.isNullOrBlank()) setRequestProperty("x-trackbox-session", session)
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { if (text.isBlank()) JSONObject() else JSONObject(text) }.getOrElse {
                if (code !in 200..299) error("Облачный сервис вернул HTTP $code: ${text.take(1200).ifBlank { it.message ?: "пустой ответ" }}")
                error("Не удалось разобрать ответ облачного сервиса: ${it.message ?: text.take(1200)}")
            }
            if (code !in 200..299) {
                val detail = json.optString("error").ifBlank { text.take(1200) }
                error("Ошибка облачного сервиса HTTP $code: $detail")
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    fun register(performer: String, nickname: String, password: String): CloudArtist {
        val result = request("register", JSONObject().put("performerName", performer).put("nickname", nickname).put("password", password))
        return artist(result)
    }

    fun login(nickname: String, password: String): CloudArtist {
        val result = request("login", JSONObject().put("nickname", nickname).put("password", password))
        return artist(result)
    }

    fun logout(session: String) { request("logout", session = session) }

    private fun artist(result: JSONObject) = CloudArtist(
        result.getJSONObject("artist").getString("id"),
        result.getJSONObject("artist").getString("performer_name"),
        result.getJSONObject("artist").getString("nickname"),
        result.getString("session")
    )

    fun catalog(): Pair<List<CloudSong>, List<CloudAlbum>> {
        val result = request("catalog")
        val songs = buildList {
            val rows = result.optJSONArray("songs") ?: JSONArray()
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val artistRow = row.optJSONObject("artists")
                val artist = artistRow?.optString("performer_name").orEmpty().ifBlank { "Неизвестный исполнитель" }
                val nickname = artistRow?.optString("nickname").orEmpty()
                add(CloudSong(
                    id = row.getString("id"),
                    title = row.getString("title"),
                    artistName = artist,
                    audioPath = row.getString("audio_path"),
                    coverPath = row.optString("cover_path").takeIf { it.isNotBlank() && it != "null" },
                    lyrics = row.optString("lyrics").takeIf { it.isNotBlank() && it != "null" },
                    isReupload = row.optBoolean("is_reupload"),
                    originalAuthor = row.optString("original_author").takeIf { it.isNotBlank() && it != "null" },
                    artistNickname = nickname,
                    avatarPath = artistRow?.optString("avatar_path")?.takeIf { it.isNotBlank() && it != "null" },
                    albumId = row.optString("album_id").takeIf { it.isNotBlank() && it != "null" },
                    createdAtMillis = parseCreatedAt(row.optString("created_at")),
                    genre = row.optString("genre", "Другое").ifBlank { "Другое" }
                ))
            }
        }
        val albums = buildList {
            val rows = result.optJSONArray("albums") ?: JSONArray()
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val artistRow = row.optJSONObject("artists")
                val artist = artistRow?.optString("performer_name").orEmpty().ifBlank { "Неизвестный исполнитель" }
                add(CloudAlbum(
                    id = row.getString("id"),
                    title = row.getString("title"),
                    artistName = artist,
                    coverPath = row.optString("cover_path").takeIf { it.isNotBlank() && it != "null" },
                    artistNickname = artistRow?.optString("nickname").orEmpty(),
                    avatarPath = artistRow?.optString("avatar_path")?.takeIf { it.isNotBlank() && it != "null" },
                    createdAtMillis = parseCreatedAt(row.optString("created_at")),
                    genre = row.optString("genre", "Другое").ifBlank { "Другое" }
                ))
            }
        }
        return songs to albums
    }


    fun externalSearch(query: String, genre: String?): Pair<List<ExternalTrack>, List<ExternalTrack>> {
        val values = JSONObject().put("query", query).put("genre", genre)
        val result = request("external_search", values)
        fun parse(array: JSONArray?): List<ExternalTrack> = buildList {
            val rows = array ?: JSONArray()
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val stream = row.optString("streamUrl")
                if (!stream.startsWith("https://")) continue
                add(ExternalTrack(
                    id = row.optString("id"),
                    provider = row.optString("provider"),
                    title = row.optString("title", "Без названия"),
                    artist = row.optString("artist", "Неизвестный исполнитель"),
                    streamUrl = stream,
                    coverUrl = row.optString("coverUrl").takeIf { it.startsWith("https://") },
                    durationMs = row.optLong("durationMs", 0L),
                    downloadAllowed = row.optBoolean("downloadAllowed", false),
                    license = row.optString("license").takeIf { it.isNotBlank() },
                    live = row.optBoolean("live", false)
                ))
            }
        }
        return parse(result.optJSONArray("tracks")) to parse(result.optJSONArray("stations"))
    }

    private fun parseCreatedAt(value: String): Long {
        if (value.isBlank() || value == "null") return 0L
        val normalized = value.replace(Regex("\\.(\\d{3})\\d+"), ".$1")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        return patterns.firstNotNullOfOrNull { pattern ->
            runCatching {
                java.text.SimpleDateFormat(pattern, java.util.Locale.US).parse(normalized)?.time
            }.getOrNull()
        } ?: 0L
    }

    fun upload(bucket: String, file: File, contentType: String, session: String): String {
        require(bucket == "tracks" || bucket == "covers") { "Неизвестный бакет Storage: $bucket" }
        require(file.isFile && file.length() > 0L) { "Файл для загрузки не найден или пуст" }

        val signed = request(
            "create_upload",
            JSONObject().put("bucket", bucket).put("filename", file.name)
                .put("contentType", contentType),
            session
        )
        val path = signed.optString("path").takeIf { it.isNotBlank() }
            ?: error("Storage не вернул путь загружаемого файла")
        check(!path.startsWith("/")) { "Storage вернул путь с начальным слешем для бакета '$bucket': $path" }
        check(!path.startsWith("$bucket/")) {
            "Storage вернул путь с повторным именем бакета '$bucket': $path"
        }
        check(path.split('/').size >= 2 && path.split('/').none { it.isBlank() || it == "." || it == ".." }) {
            "Storage вернул некорректный путь для бакета '$bucket': $path"
        }
        val token = signed.optString("token").takeIf { it.isNotBlank() }
            ?: error("Storage не вернул токен подписанной загрузки для бакета '$bucket'")

        // Match Supabase uploadToSignedUrl exactly: /storage/v1/object/upload/sign/{bucket}/{path}?token=...
        // Build the endpoint from trusted project URL + bucket + path + signed token, not from a server URL string.
        val encodedPath = path.split('/').joinToString("/") {
            URLEncoder.encode(it, "UTF-8").replace("+", "%20")
        }
        val encodedToken = URLEncoder.encode(token, "UTF-8")
        val uploadUrl = "$base/storage/v1/object/upload/sign/$bucket/$encodedPath?token=$encodedToken"

        val connection = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 60000
            readTimeout = 600000
            doOutput = true
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("apikey", key)
            setRequestProperty("x-upsert", "false")
            setFixedLengthStreamingMode(file.length())
        }
        try {
            file.inputStream().buffered(64 * 1024).use { input ->
                connection.outputStream.buffered(64 * 1024).use { output ->
                    input.copyTo(output, 64 * 1024)
                }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = (connection.errorStream ?: connection.inputStream)
                    .bufferedReader().use { it.readText() }.take(1600)
                error("Storage: загрузка в бакет '$bucket' завершилась HTTP $code: ${detail.ifBlank { "сервер не вернул описание ошибки" }}")
            }
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            throw IllegalStateException(
                "Storage: не удалось загрузить файл в бакет '$bucket' " +
                    "(файл ${file.name}, ${file.length()} байт, endpoint /storage/v1/object/upload/sign/$bucket): $detail",
                e
            )
        } finally {
            connection.disconnect()
        }
        return path
    }

    fun artistProfile(session: String): CloudArtistProfile {
        val artist = request("artist_profile", session = session).getJSONObject("artist")
        return CloudArtistProfile(
            performerName = artist.optString("performer_name"),
            nickname = artist.optString("nickname"),
            avatarPath = artist.optString("avatar_path").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    fun uploadAvatar(file: File, session: String): String {
        require(file.isFile && file.length() > 0L) { "Файл аватарки не найден или пуст" }
        val signed = request("create_avatar_upload", session = session)
        val path = signed.optString("path").takeIf { it.isNotBlank() }
            ?: error("Сервер не вернул путь аватарки")
        val token = signed.optString("token").takeIf { it.isNotBlank() }
            ?: error("Сервер не вернул токен загрузки аватарки")
        val encodedPath = path.split('/').joinToString("/") {
            URLEncoder.encode(it, "UTF-8").replace("+", "%20")
        }
        val encodedToken = URLEncoder.encode(token, "UTF-8")
        val uploadUrl = "$base/storage/v1/object/upload/sign/covers/$encodedPath?token=$encodedToken"
        val connection = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 60000
            readTimeout = 180000
            doOutput = true
            setRequestProperty("Content-Type", "image/jpeg")
            setRequestProperty("apikey", key)
            setRequestProperty("x-upsert", "false")
            setFixedLengthStreamingMode(file.length())
        }
        try {
            file.inputStream().buffered(16 * 1024).use { input ->
                connection.outputStream.buffered(16 * 1024).use { output -> input.copyTo(output, 16 * 1024) }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = (connection.errorStream ?: connection.inputStream).bufferedReader().use { it.readText() }
                error("Storage: загрузка аватарки завершилась HTTP $code: ${detail.take(1200)}")
            }
        } finally {
            connection.disconnect()
        }
        return path
    }

    fun setAvatar(path: String, session: String) {
        request("set_avatar", JSONObject().put("avatarPath", path), session)
    }

    fun publishSong(title: String, lyrics: String?, isReupload: Boolean, originalAuthor: String?, audioPath: String, coverPath: String?, genre: String, session: String) {
        request("publish_song", JSONObject().put("title", title).put("lyrics", lyrics)
            .put("isReupload", isReupload).put("originalAuthor", originalAuthor)
            .put("audioPath", audioPath).put("coverPath", coverPath).put("genre", genre), session)
    }

    fun publishAlbum(title: String, coverPath: String?, tracks: JSONArray, genre: String, session: String) {
        request("publish_album", JSONObject().put("title", title).put("coverPath", coverPath).put("tracks", tracks).put("genre", genre), session)
    }

    fun myPublications(session: String): List<CloudPublication> {
        val result = request("my_publications", session = session)
        val items = mutableListOf<CloudPublication>()
        val songs = result.optJSONArray("songs") ?: JSONArray()
        for (i in 0 until songs.length()) {
            val row = songs.getJSONObject(i)
            items += CloudPublication(row.getString("id"), row.getString("title"), false,
                row.optString("cover_path").takeIf { it.isNotBlank() && it != "null" },
                row.optString("genre", "Другое").ifBlank { "Другое" })
        }
        val albums = result.optJSONArray("albums") ?: JSONArray()
        for (i in 0 until albums.length()) {
            val row = albums.getJSONObject(i)
            items += CloudPublication(row.getString("id"), row.getString("title"), true,
                row.optString("cover_path").takeIf { it.isNotBlank() && it != "null" },
                row.optString("genre", "Другое").ifBlank { "Другое" })
        }
        return items
    }

    fun albumCoverEditor(albumId: String, session: String): CloudAlbumCoverEditor {
        val result = request("album_cover_editor", JSONObject().put("albumId", albumId), session)
        val album = result.getJSONObject("album")
        val rows = result.optJSONArray("tracks") ?: JSONArray()
        val tracks = buildList {
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                add(CloudAlbumTrackCover(
                    id = row.getString("id"),
                    title = row.getString("title"),
                    coverPath = row.optString("cover_path").takeIf { it.isNotBlank() && it != "null" }
                ))
            }
        }
        return CloudAlbumCoverEditor(
            id = album.getString("id"),
            title = album.getString("title"),
            coverPath = album.optString("cover_path").takeIf { it.isNotBlank() && it != "null" },
            tracks = tracks
        )
    }

    fun updateAlbumCovers(albumId: String, covers: Map<String, String>, session: String) {
        val items = JSONArray()
        covers.forEach { (songId, coverPath) ->
            items.put(JSONObject().put("songId", songId).put("coverPath", coverPath))
        }
        request("update_album_covers", JSONObject().put("albumId", albumId).put("trackCovers", items), session)
    }

    fun updatePublicationGenre(id: String, isAlbum: Boolean, genre: String, session: String) {
        request("update_publication_genre", JSONObject().put("id", id).put("isAlbum", isAlbum).put("genre", genre), session)
    }

    fun deleteSong(id: String, session: String): JSONObject =
        request("delete_song", JSONObject().put("id", id), session)

    fun deleteAlbum(id: String, session: String): JSONObject =
        request("delete_album", JSONObject().put("id", id), session)

    fun publicUrl(bucket: String, path: String): String =
        "$base/storage/v1/object/public/$bucket/" + path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    fun download(url: String, destination: File) {
        val connection = URL(url).openConnection().apply { connectTimeout = 20000; readTimeout = 120000 }
        connection.getInputStream().use { input -> destination.outputStream().use { output -> input.copyTo(output) } }
        check(destination.length() > 0) { "Файл оказался пустым" }
    }
}