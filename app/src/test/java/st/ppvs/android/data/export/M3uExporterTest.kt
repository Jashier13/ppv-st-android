package st.ppvs.android.data.export

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import st.ppvs.android.data.repo.Schedule
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamCategory

/**
 * Phase 6 — IPTV playlist export. M3U shape contract: `#EXTM3U` header, one
 * `#EXTINF` per playable stream (an `iframe` URL), grouped by category, with
 * schedule duplicates dropped and attribute values kept quote/line-safe.
 */
class M3uExporterTest {

    private fun stream(
        id: Long,
        name: String = "Stream $id",
        iframe: String? = "https://embed.example/$id",
        poster: String? = null,
        categoryName: String? = null,
        uriName: String? = null,
    ) = Stream(
        id = id,
        name = name,
        iframe = iframe,
        poster = poster,
        categoryName = categoryName,
        uriName = uriName,
    )

    private fun schedule(vararg categories: StreamCategory) =
        Schedule(categories = categories.toList(), fetchedAt = 0, fromCache = true)

    @Test
    fun `renders header and one extinf per playable stream`() {
        val m3u = M3uExporter.render(
            schedule(
                StreamCategory(
                    category = "Football",
                    id = 1,
                    streams = listOf(
                        stream(10, "Match A", poster = "https://p.example/a.jpg"),
                        stream(11, "Match B"),
                    ),
                ),
            ),
        )
        val lines = m3u.lines()
        assertEquals("#EXTM3U", lines[0])
        assertEquals(2, lines.count { it.startsWith("#EXTINF") })
        assertTrue(m3u.contains("https://embed.example/10"))
        assertTrue(m3u.contains("tvg-logo=\"https://p.example/a.jpg\""))
        assertTrue(m3u.contains("group-title=\"Football\""))
        assertTrue(m3u.endsWith("\n"))
    }

    @Test
    fun `skips streams without an iframe url`() {
        val m3u = M3uExporter.render(
            schedule(
                StreamCategory(
                    category = "C",
                    streams = listOf(
                        stream(1, iframe = null),
                        stream(2, iframe = "   "),
                        stream(3),
                    ),
                ),
            ),
        )
        assertEquals(1, m3u.lineSequence().count { it.startsWith("#EXTINF") })
        assertTrue(m3u.contains("embed.example/3"))
    }

    @Test
    fun `deduplicates streams by id, first wins`() {
        val m3u = M3uExporter.render(
            schedule(
                StreamCategory(
                    category = "A",
                    streams = listOf(
                        stream(7, "First"),
                        stream(7, "Second", iframe = "https://embed.example/dup"),
                    ),
                ),
                StreamCategory(
                    category = "B",
                    streams = listOf(stream(7, "Third", iframe = "https://embed.example/dup2")),
                ),
            ),
        )
        assertEquals(1, m3u.lineSequence().count { it.startsWith("#EXTINF") })
        assertTrue(m3u.contains("embed.example/7"))
        assertFalse(m3u.contains("embed.example/dup"))
    }

    @Test
    fun `sanitizes quotes commas and newlines in attribute values`() {
        val m3u = M3uExporter.render(
            schedule(
                StreamCategory(
                    category = "A, \"B\"\nC",
                    streams = listOf(stream(1, name = "River \"X\", y\nz")),
                ),
            ),
        )
        // No stray quote can break out of the tvg-name attribute; the display
        // name (after the last comma) may keep its commas per M3U convention.
        val extInf = m3u.lines().first { it.startsWith("#EXTINF") }
        val attrs = extInf.substringBeforeLast(',')
        assertEquals(attrs.count { it == '"' } % 2, 0)
        assertTrue(attrs.contains("group-title=\"A 'B' C\"")) // comma also → space
        assertTrue(attrs.contains("tvg-name=\"River 'X' y z\""))
    }

    @Test
    fun `falls back to category and uri name for blank values`() {
        val m3u = M3uExporter.render(
            schedule(
                StreamCategory(
                    category = "Fallback Cat",
                    streams = listOf(
                        stream(1, name = "", iframe = "https://e/1", uriName = "uri-1"),
                        stream(2, name = "  ", categoryName = "", iframe = "https://e/2"),
                    ),
                ),
            ),
        )
        assertTrue(m3u.contains("tvg-name=\"uri-1\""))
        assertTrue(m3u.contains("ppv.st 2")) // display-name fallback
        // Stream 2 has a blank categoryName → falls back to the category title.
        assertEquals(2, m3u.lines().count { it.contains("group-title=\"Fallback Cat\"") })
    }

    @Test
    fun `empty schedule still renders the header`() {
        assertEquals("#EXTM3U\n", M3uExporter.render(schedule()))
    }
}