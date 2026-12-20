package st.ppvs.android.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DeepLinkParserTest {

    @Test
    fun `plain slug`() {
        assertEquals("nfl-network", DeepLinkParser.parse("https://ppv.st/live/nfl-network"))
    }

    @Test
    fun `nested date slug keeps its slashes`() {
        assertEquals(
            "nfl/2026-12-19/chi-buf",
            DeepLinkParser.parse("https://ppv.st/live/nfl/2026-12-19/chi-buf"),
        )
    }

    @Test
    fun `trailing slash and query are ignored`() {
        assertEquals("kc-cin", DeepLinkParser.parse("https://ppv.st/live/kc-cin/?ref=x"))
    }

    @Test
    fun `host is case-insensitive`() {
        assertEquals("247-fox-footy", DeepLinkParser.parse("https://PPV.ST/live/247-fox-footy"))
    }

    @Test
    fun `percent-encoded slug is decoded`() {
        assertEquals("a b", DeepLinkParser.parse("https://ppv.st/live/a%20b"))
    }

    @Test
    fun `auth callback and home are not streams`() {
        assertNull(DeepLinkParser.parse("https://oauth.ppvservices.st/auth/callback"))
        assertNull(DeepLinkParser.parse("https://ppv.st/"))
        assertNull(DeepLinkParser.parse("https://ppv.st/live"))
    }

    @Test
    fun `wrong scheme and host are rejected`() {
        assertNull(DeepLinkParser.parse("http://ppv.st/live/nfl-network"))
        assertNull(DeepLinkParser.parse("https://ppv.cx/live/nfl-network"))
        assertNull(DeepLinkParser.parse("ppvs://auth/callback"))
        assertNull(DeepLinkParser.parse("not a url"))
    }

    @Test
    fun `streamUrl inverts parse`() {
        assertEquals("https://ppv.st/live/nfl-network", DeepLinkParser.streamUrl("nfl-network"))
        assertEquals(
            "nfl/2026-12-19/chi-buf",
            DeepLinkParser.parse(DeepLinkParser.streamUrl("nfl/2026-12-19/chi-buf")),
        )
    }
}
