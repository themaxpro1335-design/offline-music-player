package com.example.offlinemusic.data.storage

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException
import java.util.UUID

/** Copies picker URIs into app-private storage; Room receives stable file paths. */
class LocalMediaStorage(context: Context) {
    private val app = context.applicationContext
    private val tracks = File(app.filesDir, "tracks")
    private val covers = File(app.filesDir, "covers")

    fun copyAudio(uri: Uri): String = copy(uri, tracks, "audio")
    fun copyCover(uri: Uri): String = copy(uri, covers, "cover")

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        val root = app.filesDir.canonicalFile
        val file = File(path).canonicalFile
        if (file.path.startsWith(root.path + File.separator)) file.delete()
    }

    private fun copy(uri: Uri, folder: File, prefix: String): String {
        if (!folder.exists() && !folder.mkdirs()) throw IOException("Не удалось создать папку для файла")
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(app.contentResolver.getType(uri))
            ?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) }
            ?: if (prefix == "audio") "audio" else "img"
        val target = File(folder, "${prefix}_${UUID.randomUUID()}.$ext")
        try {
            val input = app.contentResolver.openInputStream(uri) ?: throw IOException("Не удалось открыть выбранный файл")
            input.use { source -> target.outputStream().use { source.copyTo(it) } }
            if (target.length() == 0L) throw IOException("Выбранный файл пуст")
            return target.absolutePath
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }
}
