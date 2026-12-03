package com.navifield.playback

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.koin.core.context.GlobalContext

/**
 * Background [MediaSessionService] hosting [ExoPlayer] with music audio focus, noisy audio handling,
 * just-in-time stream resolution, and offline-capable Coil 3 system artwork loading.
 */
class NavifieldPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val koin = GlobalContext.get()
        val resolvingFactory = koin.get<ResolvingPlaybackDataSource.Factory>()
        val bitmapLoader = koin.get<CoilMedia3BitmapLoader>()

        val audioAttributes =
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()

        val player =
            ExoPlayer.Builder(this)
                .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .build()

        mediaSession =
            MediaSession.Builder(this, player)
                .setBitmapLoader(bitmapLoader)
                .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        val isActivelyPlaying =
            player != null &&
                player.playWhenReady &&
                player.mediaItemCount > 0 &&
                player.playbackState != androidx.media3.common.Player.STATE_ENDED &&
                player.playbackState != androidx.media3.common.Player.STATE_IDLE
        if (!isActivelyPlaying) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
