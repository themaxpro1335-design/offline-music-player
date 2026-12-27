package com.example.offlinemusic.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.offlinemusic.data.local.entity.SongEntity
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class PlaybackSnapshot(
    val mediaId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: Boolean = false,
    val metadataTitle: String? = null,
    val metadataArtist: String? = null,
    val liveRadio: Boolean = false
)

/** Client bridge to the background MediaSessionService. */
class PlaybackManager(context: Context) {
    private val appContext = context.applicationContext
    private val controllerFuture: ListenableFuture<MediaController> =
        MediaController.Builder(
            appContext,
            SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        ).buildAsync()
    private val directExecutor = Executor { command -> command.run() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    private val _state = MutableStateFlow(PlaybackSnapshot())
    val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            val player = runCatching { controllerFuture.get() }.getOrNull() ?: return
            publish(player)
        }
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
        }
    }

    init {
        controllerFuture.addListener({
            runCatching {
                val player = controllerFuture.get()
                player.addListener(listener)
                publish(player)
            }
        }, directExecutor)
    }

    private fun publish(player: Player) {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        _state.value = PlaybackSnapshot(
            mediaId = player.currentMediaItem?.mediaId,
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            shuffle = player.shuffleModeEnabled,
            repeat = player.repeatMode != Player.REPEAT_MODE_OFF,
            metadataTitle = player.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() },
            metadataArtist = player.mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() },
            liveRadio = player.currentMediaItem?.mediaId?.startsWith("radio:") == true
        )
        if (player.isPlaying) startTicker() else ticker?.cancel()
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                val player = runCatching { controllerFuture.get() }.getOrNull() ?: break
                val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                _state.value = _state.value.copy(
                    mediaId = player.currentMediaItem?.mediaId,
                    isPlaying = player.isPlaying,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = duration,
                    shuffle = player.shuffleModeEnabled,
                    repeat = player.repeatMode != Player.REPEAT_MODE_OFF,
                    metadataTitle = player.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() },
                    metadataArtist = player.mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() },
                    liveRadio = player.currentMediaItem?.mediaId?.startsWith("radio:") == true
                )
                if (!player.isPlaying) break
                delay(500L)
            }
        }
    }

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
                .setMediaId((when (song.ownerArtistId) {
                    -3L -> "radio:"
                    -2L -> "external:"
                    -1L -> "cloud:"
                    else -> ""
                }) + song.songId.toString())
                .setUri(
                    if (song.audioPath.startsWith("https://") || song.audioPath.startsWith("http://"))
                        Uri.parse(song.audioPath)
                    else Uri.fromFile(File(song.audioPath))
                )
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.title)
                        .setArtist(song.artistName)
                        .setArtworkUri(song.coverPath?.let { cover ->
                            if (cover.startsWith("https://") || cover.startsWith("http://")) Uri.parse(cover)
                            else Uri.fromFile(File(cover))
                        })
                        .build()
                )
                .build()
        }
        controller.setMediaItems(mediaItems)
        controller.seekTo(startIndex.coerceIn(mediaItems.indices), 0L)
        controller.shuffleModeEnabled = shuffle
        controller.repeatMode = if (shuffle) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        controller.prepare()
        controller.play()
        publish(controller)
    }

    suspend fun togglePlayPause() {
        val player = controller()
        if (player.isPlaying) player.pause() else player.play()
        publish(player)
    }

    suspend fun pause() {
        val player = controller()
        player.pause()
        publish(player)
    }

    suspend fun seekTo(positionMs: Long) {
        val player = controller()
        player.seekTo(positionMs.coerceIn(0L, player.duration.coerceAtLeast(0L)))
        publish(player)
    }

    suspend fun skipNext() {
        val player = controller()
        player.seekToNextMediaItem()
        publish(player)
    }

    suspend fun skipPrevious() {
        val player = controller()
        player.seekToPreviousMediaItem()
        publish(player)
    }

    suspend fun setShuffle(enabled: Boolean) {
        val player = controller()
        player.shuffleModeEnabled = enabled
        publish(player)
    }

    suspend fun setRepeat(enabled: Boolean) {
        val player = controller()
        player.repeatMode = if (enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        publish(player)
    }

    fun release() {
        ticker?.cancel()
        scope.cancel()
        MediaController.releaseFuture(controllerFuture)
    }
}
