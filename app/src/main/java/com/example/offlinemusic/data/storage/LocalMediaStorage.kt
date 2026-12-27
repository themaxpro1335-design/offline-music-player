package com.example.offlinemusic.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.IOException
import java.util.UUID

/** Copies picker URIs into app-private storage; Room receives stable file paths. */
class LocalMediaStorage(context: Context) {
    private val app = context.applicationContext
    private val tracks = File(app.filesDir, "tracks")
    private val covers = File(app.filesDir, "covers")

    fun copyAudio(uri: Uri): String = copy(uri, tracks, "audio")
    fun copyCover(uri: Uri): String = copyImage(uri, 1024, "cover")
    fun copyAvatar(uri: Uri): String = copyImage(uri, 512, "avatar")
    fun extractEmbeddedCover(audioPath: String): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(audioPath)
            val picture = retriever.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(picture, 0, picture.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1024 && bounds.outHeight / (sample * 2) >= 1024) sample *= 2
            val bitmap = BitmapFactory.decodeByteArray(
                picture, 0, picture.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return null
            val ratio = minOf(1f, 1024f / maxOf(bitmap.width, bitmap.height))
            val scaled = if (ratio < 1f) Bitmap.createScaledBitmap(
                bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1), true
            ) else bitmap
            if (!covers.exists() && !covers.mkdirs()) throw IOException("Не удалось создать папку обложек")
            val target = File(covers, "embedded_" + UUID.randomUUID() + ".jpg")
            try {
                target.outputStream().use { output ->
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, 85, output)) {
                        throw IOException("Не удалось сохранить встроенную обложку")
                    }
                }
                target.absolutePath
            } catch (error: Exception) {
                target.delete()
                throw error
            } finally {
                if (scaled !== bitmap) scaled.recycle()
                bitmap.recycle()
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }


    private fun copyImage(uri: Uri, maxDimension: Int, prefix: String): String {
        if (!covers.exists() && !covers.mkdirs()) throw IOException("Не удалось создать папку для изображений")
        val bytes = (app.contentResolver.openInputStream(uri) ?: throw IOException("Не удалось открыть изображение"))
            .use { it.readBytes() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Выбранный файл не является изображением")
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxDimension && bounds.outHeight / (sample * 2) >= maxDimension) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("Не удалось обработать изображение")
        val ratio = minOf(1f, maxDimension.toFloat() / maxOf(bitmap.width, bitmap.height))
        val scaled = if (ratio < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1), (bitmap.height * ratio).toInt().coerceAtLeast(1), true) else bitmap
        val target = File(covers, prefix + "_" + UUID.randomUUID() + ".jpg")
        try {
            target.outputStream().use { out ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)) throw IOException("Не удалось сжать изображение")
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
        val mime = app.contentResolver.getType(uri)?.lowercase().orEmpty()
        val displayName = runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val sourceExtension = displayName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val ext = if (prefix == "audio") {
            sourceExtension.takeIf { it in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "mp4") }
                ?: when (mime) {
                    "audio/mpeg", "audio/mp3" -> "mp3"
                    "audio/mp4", "audio/x-m4a" -> "m4a"
                    "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
                    "audio/ogg", "application/ogg" -> "ogg"
                    "audio/flac", "audio/x-flac" -> "flac"
                    "audio/aac", "audio/aacp" -> "aac"
                    else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                        ?.takeIf { it in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "mp4") }
                        ?: "audio"
                }
        } else {
            sourceExtension.takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif") }
                ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                    ?.takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif") }
                ?: "img"
        }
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
