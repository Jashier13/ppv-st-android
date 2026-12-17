package st.ppvs.android.adblock

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * QA-01: the media exemption that keeps HLS playback alive under the ad
 * filter. Pure-JVM coverage for [MediaRequestPolicy] — the native ad-filter
 * core this complements can't load on the desktop host (see
 * `AdFilterEngineIntegrationTest`'s assumeTrue skips).
 */
class MediaRequestPolicyTest {

    @Test
    fun `m3u8 manifest with query string is media`() {
        assertTrue(
            MediaRequestPolicy.isMediaRequest(
                "https://cdn.example/live/nfl/manifest.m3u8?token=abc",
                emptyMap(),
            ),
        )
    }

    @Test
    fun `ts segment is media`() {
        assertTrue(
            MediaRequestPolicy.isMediaRequest(
                "https://cdn.example/live/nfl/seg-00042.ts",
                emptyMap(),
            ),
        )
    }

    @Test
    fun `other playback extensions are media`() {
        for (
            url in listOf(
                "https://cdn.example/a.mp4",
                "https://cdn.example/a.m4s",
                "https://cdn.example/a.mpd",
                "https://cdn.example/a.webm",
                "https://cdn.example/a.mkv",
                "https://cdn.example/a.m3u",
            )
        ) {
            assertTrue(MediaRequestPolicy.isMediaRequest(url, emptyMap()), url)
        }
    }

    @Test
    fun `extension match is case-insensitive`() {
        assertTrue(MediaRequestPolicy.isMediaRequest("https://cdn.example/A.M3U8", emptyMap()))
    }

    @Test
    fun `Sec-Fetch-Dest media-element requests are media regardless of extension`() {
        for (dest in listOf("media", "video", "audio")) {
            assertTrue(
                MediaRequestPolicy.isMediaRequest(
                    "https://cdn.example/stream",
                    mapOf("Sec-Fetch-Dest" to dest),
                ),
                dest,
            )
        }
    }

    @Test
    fun `Sec-Fetch-Dest lookup is case-insensitive`() {
        assertTrue(
            MediaRequestPolicy.isMediaRequest(
                "https://cdn.example/stream",
                mapOf("sec-fetch-dest" to "video"),
            ),
        )
    }

    @Test
    fun `non-media Sec-Fetch-Dest does not exempt`() {
        assertFalse(
            MediaRequestPolicy.isMediaRequest(
                "https://ads.example/banner.png",
                mapOf("Sec-Fetch-Dest" to "image"),
            ),
        )
    }

    @Test
    fun `page resources and extensionless URLs are not media`() {
        assertFalse(MediaRequestPolicy.isMediaRequest("https://embed.example/player.js", emptyMap()))
        assertFalse(MediaRequestPolicy.isMediaRequest("https://ads.example/banner.png", emptyMap()))
        assertFalse(MediaRequestPolicy.isMediaRequest("https://embed.example/embed/abc", emptyMap()))
        assertFalse(MediaRequestPolicy.isMediaRequest("https://ads.example/track", emptyMap()))
    }

    @Test
    fun `trailing dot or empty extension is not media`() {
        assertFalse(MediaRequestPolicy.isMediaRequest("https://cdn.example/a/", emptyMap()))
        assertFalse(MediaRequestPolicy.isMediaRequest("https://cdn.example/a.", emptyMap()))
    }

    @Test
    fun `malformed URL is not exempt (filter still applies)`() {
        assertFalse(MediaRequestPolicy.isMediaRequest("not a url ::", emptyMap()))
    }
}