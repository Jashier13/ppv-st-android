package st.ppvs.android.data.export

import st.ppvs.android.data.repo.Schedule
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamCategory

/**
 * IPTV playlist (M3U) export (Phase 6) — the app-side counterpart of the
 * site's `/settings/iptv-playlist`. Generates from the cached schedule: every
 * playable stream (has an `iframe` URL) becomes one `#EXTINF` entry, grouped
 * by category, with the poster as `tvg-logo`.
 *
 * Known limitation (documented in the tasklist): the URL is the embed player
 * page — the only playable URL the schedule API exposes today. When the API
 * starts returning `m3u8` sources (Phase 8 native playback), swap the direct
 * playlist URL in here; the M3U shape stays the same.
 */
object M3uExporter {

    const val HEADER = "#EXTM3U"

    /** Render the whole cached schedule (category order preserved, dupes dropped). */
    fun render(schedule: Schedule): String = renderCategories(schedule.categories)

    /**
     * Pure renderer — no Android types, unit-testable. Entries: streams with
     * a non-blank `iframe` URL, deduplicated by stream id (first wins).
     */
    fun renderCategories(categories: List<StreamCategory>): String {
        val seen = mutableSetOf<Long>()
        val lines = mutableListOf(HEADER)
        categories.forEach { category ->
            category.streams.forEach { stream ->
                val url = stream.iframe?.trim().orEmpty()
                if (url.isBlank() || !seen.add(stream.id)) return@forEach
                val group = (stream.categoryName?.takeIf { it.isNotBlank() } ?: category.category)
                    .ifBlank { "ppv.st" }
                lines += extInfLine(stream, group)
                lines += url
            }
        }
        return lines.joinToString("\n") + "\n"
    }

    private fun extInfLine(stream: Stream, group: String): String = buildString {
        append("#EXTINF:-1")
        append(" tvg-id=\"ppv-${stream.id}\"")
        // tvg-name falls back like the display name (uriName / id) so IPTV
        // apps never show an empty channel name.
        append(" tvg-name=\"${sanitize(displayName(stream))}\"")
        stream.poster?.takeIf { it.isNotBlank() }
            ?.let { append(" tvg-logo=\"${sanitize(it)}\"") }
        append(" group-title=\"${sanitize(group)}\"")
        // Everything after the last comma is the display name (M3U convention).
        append(',')
        append(displayName(stream))
    }

    private fun displayName(stream: Stream): String =
        stream.name.ifBlank { stream.uriName ?: "ppv.st ${stream.id}" }

    /** Keep attribute values on one line and quote-safe (display name may keep commas). */
    private fun sanitize(value: String): String = value
        .replace('"', '\'')
        .replace(',', ' ')
        .replace('\n', ' ')
        .replace('\r', ' ')
        .replace(Regex(" +"), " ")
        .trim()
}