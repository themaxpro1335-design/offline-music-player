package com.example.offlinemusic.player

import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player

/**
 * Background playback service.
 * Player controls and queue management will be connected in the player implementation stage.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var bufferingTimeout: Runnable? = null

    override fun onCreate() {
        super.onCreate()

        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(5_000)
            .setReadTimeoutMs(5_000)
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("TrackBox/2.1 Android")
        val mediaSourceFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(this, httpFactory)
        )
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                bufferingTimeout?.let(handler::removeCallbacks)
                bufferingTimeout = null
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                bufferingTimeout?.let(handler::removeCallbacks)
                bufferingTimeout = null
                val mediaId = player.currentMediaItem?.mediaId.orEmpty()
                if (playbackState == Player.STATE_BUFFERING &&
                    (mediaId.startsWith("radio:") || mediaId.startsWith("external:") || mediaId.startsWith("cloud:"))
                ) {
                    val timeout = Runnable {
                        if (player.playbackState == Player.STATE_BUFFERING &&
                            player.currentMediaItem?.mediaId == mediaId
                        ) {
                            if (player.hasNextMediaItem()) {
                                player.seekToNextMediaItem()
                                player.prepare()
                                player.play()
                            } else player.pause()
                        }
                    }
                    bufferingTimeout = timeout
                    handler.postDelayed(timeout, 5_000L)
                }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                bufferingTimeout?.let(handler::removeCallbacks)
                bufferingTimeout = null
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                } else player.pause()
            }
        })
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        bufferingTimeout?.let(handler::removeCallbacks)
        bufferingTimeout = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
