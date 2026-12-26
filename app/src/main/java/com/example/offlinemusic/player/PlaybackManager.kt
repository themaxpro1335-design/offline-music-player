package com.example.offlinemusic.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.offlinemusic.data.local.entity.SongEntity
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.util.concurrent.Executor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Client bridge to the background MediaSessionService. */
class PlaybackManager(context: Context) {
    private val appContext = context.applicationContext
    private val controllerFuture: ListenableFuture<MediaController> =
        MediaController.Builder(
            appContext,
            SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        ).buildAsync()
    private val directExecutor = Executor { command -> command.run() }

    private suspend fun controller(): MediaController =
        suspendCancellableCoroutine { continuation ->
            controllerFuture.addListener({
                try {
                    val controller = controllerFuture.get()
                    if (continuation.isActive) continuation.resume(controller)
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
            }, directExecutor)
        }

    suspend fun playQueue(queue: List<SongEntity>, startIndex: Int = 0, shuffle: Boolean = false) {
        require(queue.isNotEmpty()) { "В библиотеке пока нет песен" }
        val controller = controller()
        val mediaItems = queue.map { song ->
            MediaItem.Builder()
                .setMediaId(song.songId.toString())
                .setUri(Uri.fromFile(File(song.audioPath)))
                .setMediaMetadata(
                    MediaMetadata.Builder().setTitle(song.title).setArtist(song.artistName).build()
                )
                .build()
        }
        controller.setMediaItems(mediaItems)
        controller.seekTo(startIndex.coerceIn(mediaItems.indices), 0L)
        controller.shuffleModeEnabled = shuffle
        controller.repeatMode = if (shuffle) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        controller.prepare()
        controller.play()
    }

    suspend fun togglePlayPause() {
        val controller = controller()
        if (controller.isPlaying) controller.pause() else controller.play()
    }

    suspend fun skipNext() = controller().seekToNextMediaItem()
    suspend fun skipPrevious() = controller().seekToPreviousMediaItem()
    suspend fun setShuffle(enabled: Boolean) { controller().shuffleModeEnabled = enabled }

    suspend fun setRepeat(enabled: Boolean) {
        controller().repeatMode = if (enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun release() = MediaController.releaseFuture(controllerFuture)
}
