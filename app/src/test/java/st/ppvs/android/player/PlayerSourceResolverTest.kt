package st.ppvs.android.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamDetail
import st.ppvs.android.domain.StreamSource
import st.ppvs.android.domain.Substream

/**
 * Source-preference order for the player: default iframe source, other iframe
 * sources, the m3u8 field (Phase 8 trigger), then substreams.
 */
class PlayerSourceResolverTest {

    private fun source(
        data: String,
        type: String = "iframe",
        isDefault: Boolean = false,
        name: String = "src",
    ) = StreamSource(name = name, isDefault = isDefault, type = type, data = data)

    @Test
    fun `detail prefers the default iframe source`() {
        val detail = StreamDetail(
            id = 1,
            sources = listOf(
                source("https://a.example/embed/alt", isDefault = false),
                source("https://b.example/embed/main", isDefault = true, name = "External Player Frame"),
            ),
        )
        val resolved = PlayerSourceResolver.resolve(detail)
        assertTrue(resolved is PlayerSource.Iframe)
        assertEquals("https://b.example/embed/main", resolved!!.url)
        assertEquals("External Player Frame", resolved.label)
    }

    @Test
    fun `detail falls back to a non-default iframe source`() {
        val detail = StreamDetail(
            id = 1,
            sources = listOf(source("https://a.example/embed/alt")),
        )
        assertEquals("https://a.example/embed/alt", PlayerSourceResolver.resolve(detail)?.url)
    }

    @Test
    fun `detail uses the m3u8 field when no iframe source exists`() {
        val detail = StreamDetail(id = 1, m3u8 = "https://c.example/playlist.m3u8", sourceType = "playlist")
        val resolved = PlayerSourceResolver.resolve(detail)
        assertTrue(resolved is PlayerSource.Hls)
        assertEquals("https://c.example/playlist.m3u8", resolved!!.url)
    }

    @Test
    fun `detail skips blank source data`() {
        val detail = StreamDetail(
            id = 1,
            sources = listOf(source("", isDefault = true), source("https://a.example/embed/ok")),
        )
        assertEquals("https://a.example/embed/ok", PlayerSourceResolver.resolve(detail)?.url)
    }

    @Test
    fun `detail falls through to substreams when it has no own source`() {
        val detail = StreamDetail(
            id = 1,
            substreams = listOf(
                Substream(id = 9, iframe = "https://sub.example/embed/sd"),
            ),
        )
        assertEquals("https://sub.example/embed/sd", PlayerSourceResolver.resolve(detail)?.url)
    }

    @Test
    fun `detail with nothing playable resolves to null`() {
        assertNull(PlayerSourceResolver.resolve(StreamDetail(id = 1)))
    }

    @Test
    fun `stream fallback uses the iframe field`() {
        val stream = Stream(id = 5, iframe = "https://e.example/embed/x", sourceTag = "HD")
        val resolved = PlayerSourceResolver.resolve(stream)
        assertEquals("https://e.example/embed/x", resolved?.url)
        assertEquals("HD", resolved?.label)
    }

    @Test
    fun `detail prefers a typed m3u8 source over iframe sources (Phase 8 trigger)`() {
        val detail = StreamDetail(
            id = 1,
            sources = listOf(
                source("https://a.example/embed/main", isDefault = true),
                source("https://c.example/playlist.m3u8", type = "m3u8"),
            ),
        )
        val resolved = PlayerSourceResolver.resolve(detail)
        assertTrue(resolved is PlayerSource.Hls)
        assertEquals("https://c.example/playlist.m3u8", resolved!!.url)
    }

    @Test
    fun `detail prefers the m3u8 field over iframe sources`() {
        val detail = StreamDetail(
            id = 1,
            m3u8 = "https://c.example/playlist.m3u8",
            sourceType = "playlist",
            sources = listOf(source("https://a.example/embed/main", isDefault = true)),
        )
        val resolved = PlayerSourceResolver.resolve(detail)
        assertTrue(resolved is PlayerSource.Hls)
        assertEquals("https://c.example/playlist.m3u8", resolved!!.url)
        assertEquals("playlist", resolved.label)
    }

    @Test
    fun `detail picks the default among multiple m3u8 sources`() {
        val detail = StreamDetail(
            id = 1,
            sources = listOf(
                source("https://sd.example/playlist.m3u8", type = "m3u8", name = "SD"),
                source("https://hd.example/playlist.m3u8", type = "m3u8", isDefault = true, name = "HD"),
            ),
        )
        val resolved = PlayerSourceResolver.resolve(detail)
        assertEquals("https://hd.example/playlist.m3u8", resolved?.url)
    }

    @Test
    fun `blank m3u8 falls through to iframe sources`() {
        val detail = StreamDetail(
            id = 1,
            m3u8 = "   ",
            sources = listOf(source("https://a.example/embed/main", isDefault = true)),
        )
        val resolved = PlayerSourceResolver.resolve(detail)
        assertTrue(resolved is PlayerSource.Iframe)
        assertEquals("https://a.example/embed/main", resolved!!.url)
    }

    @Test
    fun `substream resolution prefers sources, then the iframe field`() {
        val withSources = Substream(
            id = 2,
            sourceTag = "SD",
            sources = listOf(source("https://s.example/embed/sd", name = "SD player")),
            iframe = "https://ignored.example/embed",
        )
        assertEquals("https://s.example/embed/sd", PlayerSourceResolver.resolve(withSources)?.url)

        val iframeOnly = Substream(id = 3, sourceTag = "SD", iframe = "https://i.example/embed/sd")
        assertEquals("https://i.example/embed/sd", PlayerSourceResolver.resolve(iframeOnly)?.url)

        val hls = Substream(
            id = 4,
            sources = listOf(source("https://h.example/playlist.m3u8", type = "m3u8")),
        )
        assertTrue(PlayerSourceResolver.resolve(hls) is PlayerSource.Hls)

        assertNull(PlayerSourceResolver.resolve(Substream(id = 5)))
    }

    @Test
    fun `substream prefers a native m3u8 source over an iframe source`() {
        val substream = Substream(
            id = 6,
            sourceTag = "HD",
            sources = listOf(
                source("https://s.example/embed/hd", name = "embed"),
                source("https://h.example/playlist.m3u8", type = "m3u8"),
            ),
        )
        val resolved = PlayerSourceResolver.resolve(substream)
        assertTrue(resolved is PlayerSource.Hls)
        assertEquals("https://h.example/playlist.m3u8", resolved!!.url)
        assertEquals("HD", resolved.label)
    }
}