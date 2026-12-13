package st.ppvs.android.player

import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension
import st.ppvs.android.adblock.WorkManagerTestApp

/**
 * Phase 8 background-audio session service: it owns an ExoPlayer behind a
 * MediaSession (so notification/media-button controls act on the same
 * player the screen renders), ACTION_STOP ends playback, and onDestroy
 * releases session + player.
 */
@ExtendWith(RobolectricExtension::class)
@OptIn(UnstableApi::class)
@Config(sdk = [36], application = WorkManagerTestApp::class)
class PpvsPlaybackServiceTest {

    /** Service controllers created by this test; destroyed after each test. */
    private val created = mutableListOf<ServiceController<PpvsPlaybackService>>()

    private fun newService(): PpvsPlaybackService =
        Robolectric.buildService(PpvsPlaybackService::class.java, Intent())
            .also { created += it }
            .create().get()

    @AfterEach
    fun tearDown() {
        // MediaSession keeps a static id registry; destroying each service
        // (releasing its session) keeps later tests from colliding on
        // SERVICE_ID. Destroy via the controller — LifecycleService drives
        // its registry through the controller's dispatch.
        created.forEach { runCatching { it.destroy() } }
        created.clear()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun PpvsPlaybackService.testSession(): MediaSession =
        onGetSession(
            MediaSession.ControllerInfo.createTestOnlyControllerInfo(
                "st.ppvs.android.test",
                /* pid= */ 0,
                /* uid= */ 0,
                /* libraryVersion= */ 0,
                /* interfaceVersion= */ 0,
                /* trusted= */ true,
                Bundle.EMPTY,
                /* isPackageNameVerified= */ true,
            ),
        )

    @Test
    fun `service exposes an ExoPlayer-backed session`() {
        val service = newService()
        val session = service.testSession()
        assertNotNull(session)
        assertTrue(session.player is ExoPlayer)
    }

    @Test
    fun `ACTION_STOP pauses playback and stops the service`() {
        val service = newService()
        val player = service.testSession().player!!
        player.setMediaItem(MediaItem.fromUri("https://cdn.example/nfl/index.m3u8"))
        player.prepare()
        player.play()
        assertTrue(player.playWhenReady)

        val stopIntent = Intent(service, PpvsPlaybackService::class.java)
        stopIntent.action = PpvsPlaybackService.ACTION_STOP
        service.onStartCommand(stopIntent, 0, 0)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(player.playWhenReady)
    }

    @Test
    fun `media button headsehook toggles playback`() {
        val service = newService()
        val player = service.testSession().player!!
        player.setMediaItem(MediaItem.fromUri("https://cdn.example/nfl/index.m3u8"))
        player.prepare()

        fun headseHook(): Intent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
            putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(0, KeyEvent.KEYCODE_HEADSETHOOK))
        }

        service.onStartCommand(headseHook(), 0, 0)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(player.playWhenReady)

        service.onStartCommand(headseHook(), 0, 0)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(player.playWhenReady)
    }

    @Test
    fun `onDestroy releases the session and player`() {
        val service = newService()
        val session = service.testSession()
        val player = session.player
        assertNotNull(player)

        created.last().destroy()
        shadowOf(Looper.getMainLooper()).idle()

        // Session released (id deregistered — a second service can now take
        // SERVICE_ID) and the player freed.
        assertEquals(ExoPlayer.STATE_IDLE, player.playbackState)
        val second = newService()
        assertNotNull(second.testSession().player)
    }
}