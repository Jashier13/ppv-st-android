package st.ppvs.android.e2e

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import st.ppvs.android.MainActivity

/**
 * E2E smoke test (Phase 6): launch → open a stream from the schedule →
 * open chat → join as guest → send a message (the site echoes it back).
 *
 * Drives the real app (real DI, network, WebSocket chat) — it needs a
 * device/emulator with connectivity and a live schedule. Run with:
 *   ./gradlew connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class E2ESmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val message = "hello from e2e"

    @Test
    fun launch_openStream_sendChat() {
        // 1. Launch → the home schedule loads (network) and stream cards render.
        composeRule.waitUntil(timeoutMillis = 30_000) { streamCardsComposed() }

        // 2. Open the first stream. Cards below the fold are not composed yet —
        //    swipe until the first card is on screen, then click it.
        repeat(5) {
            if (firstStreamCardVisible()) return@repeat
            composeRule.onNode(isRoot()).performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        composeRule.onAllNodes(hasTestTag("stream-card"))[0].performClick()

        // 3. The player screen shows its overlay controls; open the chat panel.
        composeRule.onNodeWithContentDescription("Show chat").performClick()

        // 4. Guest Enter-to-join gate unlocks the input.
        composeRule.onNodeWithText("Enter chat").performClick()

        // 5. The input enables once the WebSocket is open (canSend), then
        //    type and send.
        composeRule.waitUntil(timeoutMillis = 30_000) { chatInputEnabled() }
        composeRule.onNode(hasTestTag("chat-input")).performTextInput(message)
        composeRule.onNode(hasTestTag("chat-send")).performClick()

        // 6. The site echoes the message back through the chat socket.
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText(message)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun streamCardsComposed(): Boolean =
        composeRule.onAllNodes(hasTestTag("stream-card"))
            .fetchSemanticsNodes().isNotEmpty()

    private fun firstStreamCardVisible(): Boolean = runCatching {
        composeRule.onAllNodes(hasTestTag("stream-card"))[0]
            .fetchSemanticsNode()
        true
    }.getOrDefault(false)

    /** The chat input exists and is not disabled (socket open ⇒ canSend). */
    private fun chatInputEnabled(): Boolean = runCatching {
        val node = composeRule.onNode(hasTestTag("chat-input")).fetchSemanticsNode()
        node.config.getOrNull(SemanticsProperties.Disabled) == null
    }.getOrDefault(false)
}