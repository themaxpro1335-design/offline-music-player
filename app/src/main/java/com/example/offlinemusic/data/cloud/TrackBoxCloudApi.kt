package com.example.offlinemusic.data.cloud

import com.example.offlinemusic.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class CloudArtist(val id: String, val performerName: String, val nickname: String, val session: String)
data class CloudSong(
    val id: String,
    val title: String,
    val artistName: String,
    val audioPath: String,
    val coverPath: String?,
    val lyrics: String?,
    val isReupload: Boolean,
    val originalAuthor: String?
)
data class CloudAlbum(val id: String, val title: String, val artistName: String, val coverPath: String?)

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
            val json = if (text.isBlank()) JSONObject() else JSONObject(text)
            if (code !in 200..299) error(json.optString("error").ifBlank { "Ошибка облачного сервиса ($code)" })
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

    fun logout(session: String) { request("logout", session = session) }\n\n    private fun artist(result: JSONObject) = CloudArtist(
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
                val artist = row.optJSONObject("artists")?.optString("performer_name").orEmpty().ifBlank { "Неизвестный исполнитель" }
                add(CloudSong(row.getString("id"), row.getString("title"), artist, row.getString("audio_path"),
                    row.optString("cover_path").takeIf { it.isNotBlank() && it != "null" },
                    row.optString("lyrics").takeIf { it.isNotBlank() && it != "null" },
                    row.optBoolean("is_reupload"), row.optString("original_author").takeIf { it.isNotBlank() && it != "null" }))
            }
        }
        val albums = buildList {
            val rows = result.optJSONArray("albums") ?: JSONArray()
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val artist = row.optJSONObject("artists")?.optString("performer_name").orEmpty().ifBlank { "Неизвестный исполнитель" }
                add(CloudAlbum(row.getString("id"), row.getString("title"), artist,
                    row.optString("cover_path").takeIf { it.isNotBlank() && it != "null" }))
            }
        }
        return songs to albums
    }

    fun upload(bucket: String, file: File, contentType: String, session: String): String {
        val signed = request("create_upload", JSONObject().put("bucket", bucket).put("filename", file.name).put("contentType", contentType), session)
        val path = signed.getString("path")
        val token = signed.getString("token")
        val encodedPath = path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        val endpoint = "$base/storage/v1/object/upload/sign/$bucket/$encodedPath?token=$token"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 30000
            readTimeout = 120000
            doOutput = true
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("apikey", key)
            setFixedLengthStreamingMode(file.length())
        }
        try {
            file.inputStream().use { input -> connection.outputStream.use { output -> input.copyTo(output) } }
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("Не удалось загрузить файл ($code): $detail")
            }
        } finally {
            connection.disconnect()
        }
        return path
    }

    fun publishSong(title: String, lyrics: String?, isReupload: Boolean, originalAuthor: String?, audioPath: String, coverPath: String?, session: String) {
        request("publish_song", JSONObject().put("title", title).put("lyrics", lyrics)
            .put("isReupload", isReupload).put("originalAuthor", originalAuthor)
            .put("audioPath", audioPath).put("coverPath", coverPath), session)
    }

    fun publishAlbum(title: String, coverPath: String?, tracks: JSONArray, session: String) {
        request("publish_album", JSONObject().put("title", title).put("coverPath", coverPath).put("tracks", tracks), session)
    }

    fun publicUrl(bucket: String, path: String): String =
        "$base/storage/v1/object/public/$bucket/" + path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    fun download(url: String, destination: File) {
        val connection = URL(url).openConnection().apply { connectTimeout = 20000; readTimeout = 120000 }
        connection.getInputStream().use { input -> destination.outputStream().use { output -> input.copyTo(output) } }
        check(destination.length() > 0) { "Файл оказался пустым" }
    }
}