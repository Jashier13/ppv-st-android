package st.ppvs.android.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChatTextParserTest {

    private val emotes = mapOf(
        ":Sadge:" to "aaa",
        ":Pog:" to "bbb",
        ":Pepega:" to "ccc",
        ":Pepe:" to "ddd",
    )

    @Test
    fun `plain text passes through`() {
        assertEquals(
            listOf(ChatTextParser.Segment.Text("hello world")),
            ChatTextParser.parse("hello world", emotes),
        )
    }

    @Test
    fun `emote resolves to its id`() {
        assertEquals(
            listOf(
                ChatTextParser.Segment.Text("GG "),
                ChatTextParser.Segment.Emote(":Pog:", "bbb"),
                ChatTextParser.Segment.Text("!"),
            ),
            ChatTextParser.parse("GG :Pog:!", emotes),
        )
    }

    @Test
    fun `longest emote name wins over a prefix`() {
        // :Pepega: must not match :Pepe: first.
        val segments = ChatTextParser.parse(":Pepega:", emotes)
        assertEquals(listOf(ChatTextParser.Segment.Emote(":Pepega:", "ccc")), segments)
    }

    @Test
    fun `unknown colon tokens stay text`() {
        assertEquals(
            listOf(ChatTextParser.Segment.Text(":Nope:")),
            ChatTextParser.parse(":Nope:", emotes),
        )
    }

    @Test
    fun `mentions are split out of text`() {
        assertEquals(
            listOf(
                ChatTextParser.Segment.Text("hi "),
                ChatTextParser.Segment.Mention("Jashier"),
                ChatTextParser.Segment.Text(" and "),
                ChatTextParser.Segment.Mention("x9_2"),
                ChatTextParser.Segment.Text("!"),
            ),
            ChatTextParser.parse("hi @Jashier and @x9_2!", emotes),
        )
    }

    @Test
    fun `emotes and mentions interleave`() {
        assertEquals(
            listOf(
                ChatTextParser.Segment.Mention("bob"),
                ChatTextParser.Segment.Text(" "),
                ChatTextParser.Segment.Emote(":Sadge:", "aaa"),
            ),
            ChatTextParser.parse("@bob :Sadge:", emotes),
        )
    }

    @Test
    fun `empty emote table leaves text untouched`() {
        assertEquals(
            listOf(ChatTextParser.Segment.Text(":Pog:")),
            ChatTextParser.parse(":Pog:", emptyMap()),
        )
    }

    @Test
    fun `blank text yields no segments`() {
        assertEquals(emptyList<ChatTextParser.Segment>(), ChatTextParser.parse(" ", emotes))
    }
}
