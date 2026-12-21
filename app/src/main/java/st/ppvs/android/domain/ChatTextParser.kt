package st.ppvs.android.domain

import java.util.regex.Pattern

/**
 * Chat message text → renderable segments: plain text, 7TV emotes (`:Pog:` →
 * `https://cdn.7tv.app/emote/<id>/1x.webp`, resolved from the site's
 * `/assets/7tv.json` table) and `@mentions` (highlighted in the UI).
 *
 * Mirrors the site's parser: emote names match literally (longest first, so a
 * name that prefixes another wins), case-sensitively. Pure logic — the
 * [emotes] table is fetched once per process by `EmotesRepository`; an empty
 * table leaves every token as plain text.
 */
object ChatTextParser {

    sealed interface Segment {
        data class Text(val value: String) : Segment
        data class Emote(val name: String, val id: String) : Segment
        data class Mention(val name: String) : Segment
    }

    private val MENTION = Regex("""@([A-Za-z0-9_]+)""")

    fun parse(text: String, emotes: Map<String, String>): List<Segment> {
        if (text.isBlank()) return emptyList()
        val emotePattern = emotePattern(emotes) ?: return splitMentions(text)
        val segments = mutableListOf<Segment>()
        var cursor = 0
        for (match in emotePattern.findAll(text)) {
            if (match.range.first > cursor) segments += splitMentions(text.substring(cursor, match.range.first))
            segments += Segment.Emote(match.value, emotes.getValue(match.value))
            cursor = match.range.last + 1
        }
        if (cursor < text.length) segments += splitMentions(text.substring(cursor))
        return segments.filter { (it as? Segment.Text)?.value?.isNotEmpty() ?: true }
    }

    private fun splitMentions(chunk: String): List<Segment> {
        val segments = mutableListOf<Segment>()
        var cursor = 0
        for (match in MENTION.findAll(chunk)) {
            if (match.range.first > cursor) segments += Segment.Text(chunk.substring(cursor, match.range.first))
            segments += Segment.Mention(match.groupValues[1])
            cursor = match.range.last + 1
        }
        if (cursor < chunk.length) segments += Segment.Text(chunk.substring(cursor))
        return segments
    }

    private fun emotePattern(emotes: Map<String, String>): Regex? {
        if (emotes.isEmpty()) return null
        val alternation = emotes.keys
            .sortedByDescending { it.length }
            .joinToString("|") { Pattern.quote(it) }
        return Regex(alternation)
    }
}
