package com.example.offlinemusic.data.storage

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.IOException
import java.util.UUID

/** Copies picker URIs into app-private storage; Room receives stable file paths. */
class LocalMediaStorage(context: Context) {
    private val app = context.applicationContext
    private val tracks = File(app.filesDir, "tracks")
    private val covers = File(app.filesDir, "covers")

    fun copyAudio(uri: Uri): String = copy(uri, tracks, "audio")
    fun copyCover(uri: Uri): String {
        if (!covers.exists() && !covers.mkdirs()) throw IOException("Не удалось создать папку для обложек")
        val bytes = (app.contentResolver.openInputStream(uri) ?: throw IOException("Не удалось открыть обложку"))
            .use { it.readBytes() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Выбранный файл не является изображением")
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1024 && bounds.outHeight / (sample * 2) >= 1024) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("Не удалось обработать обложку")
        val ratio = minOf(1f, 1024f / maxOf(bitmap.width, bitmap.height))
        val scaled = if (ratio < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1), (bitmap.height * ratio).toInt().coerceAtLeast(1), true) else bitmap
        val target = File(covers, "cover_${UUID.randomUUID()}.jpg")
        try {
            target.outputStream().use { out ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)) throw IOException("Не удалось сжать обложку")
            }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            return target.absolutePath
        } catch (e: Exception) {
            target.delete()
            if (!bitmap.isRecycled) bitmap.recycle()
            if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
            throw e
        }
    }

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
