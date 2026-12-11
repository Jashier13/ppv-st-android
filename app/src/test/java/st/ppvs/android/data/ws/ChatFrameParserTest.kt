package st.ppvs.android.data.ws

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import st.ppvs.android.domain.ChatBadge
import st.ppvs.android.domain.ChatEvent

/**
 * Phase 5: tolerant chat-frame parsing. The wire shape drifts (unversioned
 * API, observed only through the web client), so every accessor goes through
 * alias lists — these tests pin that behaviour down.
 */
class ChatFrameParserTest {

    private val parser = ChatFrameParser(Json { ignoreUnknownKeys = true })

    @Test
    fun `parses a full-featured message with colors badges flag and discord link`() {
        val frame = """
            {
              "type": "message",
              "uuid": "m-1",
              "username": "admin_girl",
              "message": "hello ppv.st",
              "username_color": "#ff8800",
              "username_effect": "glow",
              "username_shadow_color": "#000",
              "is_admin": true,
              "is_vip": true,
              "country": "de",
              "discord_username": "someone#0",
              "discord_id": "123456789"
            }
        """.trimIndent()

        val events = parser.parse(frame)
        assertEquals(1, events.size)
        val message = (events.single() as ChatEvent.Message).message
        assertEquals("m-1", message.uuid)
        assertEquals("admin_girl", message.username)
        assertEquals("hello ppv.st", message.text)
        assertEquals("#ff8800", message.color)
        assertEquals("glow", message.effect)
        assertEquals("#000", message.shadowColor)
        assertEquals(setOf(ChatBadge.ADMIN, ChatBadge.VIP), message.badges)
        assertEquals("de", message.country)
        assertEquals("someone#0", message.discordUsername)
        assertEquals("123456789", message.discordId)
    }

    @Test
    fun `message aliases — nested data, chat type, alternate keys`() {
        val nested = parser.parse(
            """{"event":"chat_message","data":{"messageId":"m2","name":"bob","text":"yo","color":"red"}}""",
        )
        val message = (nested.single() as ChatEvent.Message).message
        assertEquals("m2", message.uuid)
        assertEquals("bob", message.username)
        assertEquals("yo", message.text)

        // Frames without uuid get a stable local placeholder (never blank).
        val bare = parser.parse("""{"type":"new_message","username":"x","content":"hi"}""")
        assertTrue((bare.single() as ChatEvent.Message).message.uuid.isNotBlank())
    }

    @Test
    fun `badges from role arrays`() {
        val frame = """
            {"type":"message","username":"mod","message":"hey",
             "roles":["admin","MODERATOR"]}
        """.trimIndent()
        val message = (parser.parse(frame).single() as ChatEvent.Message).message
        // "admin" → ADMIN, "moderator" → VIP (case-insensitive alias lists).
        assertEquals(setOf(ChatBadge.ADMIN, ChatBadge.VIP), message.badges)
    }

    @Test
    fun `viewer count updates across alias keys`() {
        assertEquals(
            ChatEvent.ViewerCount(4242),
            parser.parse("""{"type":"viewer_count","viewer_count":4242}""").single(),
        )
        assertEquals(
            ChatEvent.ViewerCount(7),
            parser.parse("""{"type":"viewersUpdate","data":{"count":"7"}}""").single(),
        )
    }

    @Test
    fun `pinned message — inline body and id-only reference`() {
        val inline = parser.parse(
            """{"type":"pinned_message","message_id":"m9",
               "message":{"uuid":"m9","username":"ann","message":"be nice"}}""",
        )
        val pinned = inline.single() as ChatEvent.Pinned
        assertEquals("m9", pinned.messageId)
        assertEquals("be nice", pinned.message?.text)

        val byId = parser.parse("""{"type":"pin","messageId":"m9"}""").single() as ChatEvent.Pinned
        assertEquals("m9", byId.messageId)
        assertNull(byId.message)
    }

    @Test
    fun `poll frames — array options, object options and vote updates`() {
        val poll = parser.parse(
            """{"type":"new_poll","poll":{"id":3,"question":"Best stream?",
               "options":[{"id":10,"label":"A","votes":2},{"id":11,"label":"B"}]}}""",
        )
        val parsed = (poll.single() as ChatEvent.PollUpdate).poll
        assertEquals(3, parsed.id)
        assertEquals("Best stream?", parsed.question)
        assertEquals(listOf(10L to 2L, 11L to 0L), parsed.options.map { it.id to it.votes })

        val votes = parser.parse(
            """{"type":"vote_update","poll_id":3,"votes":{"10":5,"11":9}}""",
        )
        assertEquals(
            ChatEvent.VoteUpdate(3, mapOf(10L to 5L, 11L to 9L)),
            votes.single(),
        )
    }

    @Test
    fun `batched frames and top-level arrays parse to multiple events`() {
        val batch = parser.parse(
            """{"events":[
               {"type":"message","uuid":"a","username":"x","message":"1"},
               {"type":"message","uuid":"b","username":"y","message":"2"}]}""",
        )
        assertEquals(2, batch.size)

        val array = parser.parse("""[{"type":"viewers","viewers":3}]""")
        assertEquals(listOf(ChatEvent.ViewerCount(3)), array)
    }

    @Test
    fun `junk never throws — unknown types, broken json, empty objects drop out`() {
        assertTrue(parser.parse("}{not json").isEmpty())
        assertTrue(parser.parse("").isEmpty())
        assertTrue(parser.parse("""{"type":"welcome","text":"hi"}""").isEmpty())
        assertTrue(parser.parse("""{"type":"message"}""").isEmpty(), "bodyless message drops")
        assertTrue(parser.parse("[42, null, \"str\"]").isEmpty())
    }
}