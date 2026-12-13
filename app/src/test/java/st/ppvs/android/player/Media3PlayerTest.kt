package st.ppvs.android.player

import android.os.Looper
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension
import st.ppvs.android.adblock.NoOpAdFilter
import st.ppvs.android.adblock.WorkManagerTestApp

/**
 * Phase 8 native player: [Media3Player] drives the service-owned [Player]
 * through the [PlayerView] contract — HLS loads set/prepare/play, iframe
 * loads are a no-op (the screen routes them to the WebView player), errors
 * surface through [Media3Player.onPlayerError], and release detaches UI only
 * (the service owns the player lifecycle).
 */
@ExtendWith(RobolectricExtension::class)
@OptIn(UnstableApi::class)
@Config(sdk = [36], application = WorkManagerTestApp::class)
class Media3PlayerTest {

    private val context get() = RuntimeEnvironment.getApplication()

    /**
     * PlayerView.setPlayer requires `player.applicationLooper == mainLooper`
     * — a relaxed mock returns null there, so stub it.
     */
    private fun mockPlayer(): Player = mockk<Player>(relaxed = true).also {
        every { it.applicationLooper } returns Looper.getMainLooper()
    }

    @Test
    fun `load Hls sets the media item, prepares and plays`() {
        val player = mockPlayer()
        val media3 = Media3Player(context, player)

        media3.load(PlayerSource.Hls("https://cdn.example/nfl/index.m3u8", "HD"))

        verify {
            player.setMediaItem(
                match { it.localConfiguration?.uri?.toString() == "https://cdn.example/nfl/index.m3u8" },
            )
        }
        verify { player.prepare() }
        verify { player.play() }
        media3.release()
    }

    @Test
    fun `load carries the label into media metadata title (notification title)`() {
        val player = mockPlayer()
        val media3 = Media3Player(context, player)

        media3.load(PlayerSource.Hls("https://cdn.example/p.m3u8", "HD | ESPN"))

        verify {
            player.setMediaItem(match { it.mediaMetadata.title?.toString() == "HD | ESPN" })
        }
        media3.release()
    }

    @Test
    fun `load without a label sets no media metadata`() {
        val player = mockPlayer()
        val media3 = Media3Player(context, player)

        media3.load(PlayerSource.Hls("https://cdn.example/p.m3u8"))

        verify { player.setMediaItem(match { it.mediaMetadata.title == null }) }
        media3.release()
    }

    @Test
    fun `load Iframe is a no-op (screen routes iframes to WebViewPlayer)`() {
        val player = mockPlayer()
        val media3 = Media3Player(context, player)

        media3.load(PlayerSource.Iframe("https://embed.example/embed/x"))

        verify(exactly = 0) { player.setMediaItem(any()) }
        verify(exactly = 0) { player.prepare() }
        verify(exactly = 0) { player.play() }
        media3.release()
    }

    @Test
    fun `playback errors surface through onPlayerError`() {
        val player = mockPlayer()
        val media3 = Media3Player(context, player)
        // Two listeners attach: ours + PlayerView's component listener.
        val listeners = mutableListOf<Player.Listener>()
        verify { player.addListener(capture(listeners)) }

        var error: String? = null
        media3.onPlayerError = { error = it }
        listeners.forEach { it ->
            it.onPlayerError(
                PlaybackException(
                    "boom",
                    null,
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                ),
            )
        }

        assertEquals("ERROR_CODE_IO_BAD_HTTP_STATUS", error)
        media3.release()
    }

    @Test
    fun `release detaches listener and view but keeps the player alive`() {
        val player = mockPlayer()
        val media3 = Media3Player(context, player)
        assertTrue(media3.playerView.player != null)

        media3.release()

        verify { player.removeListener(any()) }
        assertNull(media3.playerView.player)
        // The service owns the player: release must not stop/free it.
        verify(exactly = 0) { player.stop() }
        verify(exactly = 0) { player.release() }
    }

    @Test
    fun `setAdFilter is a safe no-op for native playback`() {
        val player = mockPlayer()
        val media3 = Media3Player(context, player)

        media3.setAdFilter(null)
        media3.setAdFilter(NoOpAdFilter)

        // No WebView bridges to register; the player is untouched.
        verify(exactly = 0) { player.setMediaItem(any()) }
        media3.release()
    }
}