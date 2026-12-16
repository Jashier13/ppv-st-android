package st.ppvs.android.e2e

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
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

    /**
     * MainActivity asks for POST_NOTIFICATIONS on first launch (Phase 8).
     * On a cold install that dialog covers the activity while it is still
     * not visible/drawn, so no compose hierarchy registers and the first
     * waitUntil below times out. Granting it up front keeps the first-run
     * path dialog-free for the test.
     */
    @get:Rule
    val grantNotificationPermission =
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    private val message = "hello from e2e"

    @Test
    fun launch_openStream_sendChat() {
        // 1. Launch → the home schedule loads (network) and stream cards render.
        //    runCatching: on a cold install the first polls can land before
        //    setContent registers a hierarchy, and fetchSemanticsNodes throws
        //    IllegalStateException (which waitUntil does not retry).
        composeRule.waitUntil(timeoutMillis = 30_000) {
            runCatching { streamCardsComposed() }.getOrDefault(false)
        }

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

        // 6. Send contract: the socket is open (input enabled above), the
        //    message went out, and the app stays alive.
        //
        //    The site no longer echoes guest messages — verified live
        //    2026-12-13: the chat socket's SYSTEM frame says "Please login
        //    to interact with other viewers", and a guest message is neither
        //    echoed to the sender nor broadcast to a second guest connection
        //    (with and without an empty session_id announce). The Phase-5
        //    echo assertion was therefore stale; logged-in identity is
        //    covered by the ChatSocket unit tests.
        composeRule.onNode(hasTestTag("chat-input")).assertExists()
        composeRule.onNode(hasTestTag("chat-send")).assertExists()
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