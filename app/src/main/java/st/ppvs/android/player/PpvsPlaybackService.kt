package st.ppvs.android.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import st.ppvs.android.MainActivity
import st.ppvs.android.R

/**
 * Phase 8 background-audio session service: owns the ExoPlayer that
 * [Media3Player] renders, so playback keeps running when the app is
 * backgrounded (home button), in PiP, or when the screen is off — with a
 * media notification (play/pause/stop + media-button support) for free via
 * [DefaultMediaNotificationProvider].
 *
 * Lifecycle contract with the player screen:
 * - the screen connects a `MediaController` (SessionToken → this service)
 *   while the native player is on screen; the controller binding keeps the
 *   service alive;
 * - home/backgrounding leaves playback running (the service is promoted to
 *   foreground by the notification manager once playback starts);
 * - in-app back navigation sends [ACTION_STOP] (the screen only does that
 *   while the activity is resumed), which pauses and stops the service;
 * - swipe-away from recents: the base [MediaSessionService.onTaskRemoved]
 *   keeps the service only while playback is ongoing, else stops it.
 */
@OptIn(UnstableApi::class)
class PpvsPlaybackService : MediaSessionService() {

    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession

    /**
     * Adaptive-bitrate track selection (quality selector). Player-level:
     * constraints survive media-item switches, so a chosen cap applies to
     * the next substream too.
     */
    private lateinit var trackSelector: DefaultTrackSelector

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            // DefaultMediaSourceFactory picks the HLS source factory for
            // .m3u8 URIs (media3-exoplayer-hls is on the classpath).
            .setMediaSourceFactory(DefaultMediaSourceFactory(this))
            .setTrackSelector(DefaultTrackSelector(this).also { trackSelector = it })
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .build()
        session = MediaSession.Builder(this, player)
            .setId(SERVICE_ID)
            .setSessionActivity(sessionActivity())
            .build()
        // Manage the session from creation: notifications and
        // pauseAllPlayersAndStopSelf act on added sessions.
        addSession(session)
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setNotificationId(NOTIFICATION_ID)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .build()
        // setSmallIcon lives on the provider instance, not the builder.
        notificationProvider.setSmallIcon(R.drawable.ic_launcher_foreground)
        setMediaNotificationProvider(notificationProvider)
        active = this
    }

    /**
     * Quality selector entry point (called from the player screen while the
     * MediaController is connected): [maxHeight] caps adaptive video at that
     * height; null restores Auto. No-op before the service is created.
     */
    fun setMaxVideoHeight(maxHeight: Int?) {
        if (!::trackSelector.isInitialized) return
        val builder = trackSelector.parameters.buildUpon()
        // media3 1.11 has no standalone setMaxVideoHeight; the pair setter
        // takes (maxWidth, maxHeight). Auto = unbounded (Builder's default).
        if (maxHeight == null) {
            builder.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
        } else {
            builder.setMaxVideoSize(Int.MAX_VALUE, maxHeight)
        }
        trackSelector.parameters = builder.build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // Screen disposed while resumed (in-app back): end playback.
            pauseAllPlayersAndStopSelf()
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        if (active === this) active = null
        if (::session.isInitialized) session.release()
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }

    /** Notification tap → the app (singleTop; the player screen is still composed). */
    private fun sessionActivity(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val SERVICE_ID = "st.ppvs.android.playback"
        const val ACTION_STOP = "st.ppvs.android.player.action.STOP"
        const val CHANNEL_ID = "ppvs_playback"
        const val NOTIFICATION_ID = 42

        /**
         * The live playback service, while it exists. Single service per app
         * (fixed [SERVICE_ID]), so the player screen can reach its quality
         * control without a second binding; null before onCreate / after
         * onDestroy.
         */
        @Volatile
        var active: PpvsPlaybackService? = null
            private set
    }
}