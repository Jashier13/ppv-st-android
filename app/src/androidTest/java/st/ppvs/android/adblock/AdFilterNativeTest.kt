package st.ppvs.android.adblock

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.edsuns.adblockclient.AdBlockClient
import io.github.edsuns.adfilter.AdFilter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device mirror of `AdFilterEngineIntegrationTest` (JVM/Robolectric).
 *
 * The adblock-client native core ships Android bionic `.so`s only, so the
 * real-engine assertions there skip on the desktop JVM; this class runs the
 * same checks against a real device/emulator ABI, including the scriptlet
 * query that proves player-side ad logic (e.g. an ad plugin property) can be
 * neutralized inside the embed before it runs.
 *
 * Run with: `./gradlew connectedDebugAndroidTest` (device required).
 */
@RunWith(AndroidJUnit4::class)
class AdFilterNativeTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun engine() = EdsunsAdFilterEngine(AdFilter.create(context))

    @Test
    fun customRulesBlockThirdPartyAdRequestsButNotSameOriginOnes() {
        val engine = engine()
        engine.addCustomRules(listOf("||ads.example^\$third-party"))

        assertTrue(
            "third-party ad request should be blocked",
            engine.shouldIntercept("https://ads.example/banner.png", "https://embed.example/page"),
        )
        assertFalse(
            "same-origin request must keep loading",
            engine.shouldIntercept("https://embed.example/ads/banner.png", "https://embed.example/page"),
        )
        assertFalse(
            engine.shouldIntercept("https://video.example/stream.m3u8", "https://embed.example/page"),
        )
    }

    @Test
    fun bundledPpvStListBlocksObservedAdHostsThirdParty() {
        val rules = context.assets.open(AdFilterSeeder.BUNDLED_LIST_ASSET)
            .bufferedReader().use { it.readLines() }
        assertTrue("bundled list must not be empty", rules.isNotEmpty())

        val engine = engine()
        engine.addCustomRules(rules)

        // Observed embed host: its requests from other documents are blocked…
        assertTrue(
            engine.shouldIntercept(
                "https://taifood-blog.asia/ads/popunder.js",
                "https://some-embed.example/page",
            ),
        )
        // …but the embed document itself (same origin) keeps loading.
        assertFalse(
            engine.shouldIntercept(
                "https://taifood-blog.asia/embed/abc123",
                "https://taifood-blog.asia/embed/abc123",
            ),
        )
        assertTrue(
            engine.shouldIntercept("https://popads.net/pops.js", "https://embed.example/page"),
        )
    }

    @Test
    fun scriptletRulesAreParsedAndOfferedToTheInjectedJs() {
        // The injected scriptlets JS asks the native core for per-document
        // scriptlets via the bridge; this is how player-side ad logic gets
        // neutralized before it runs inside the embed.
        val client = AdBlockClient("scriptlet-test")
        client.loadBasicData(
            "embed.example#%#//scriptlet('abort-on-property-read', 'AdPlayerLib')\n".toByteArray(),
            true,
        )
        val scriptlets = client.getScriptlets("https://embed.example/page")
        assertNotNull("native core must answer scriptlet queries", scriptlets)
        assertTrue(
            "scriptlet rule must be offered for the embed document",
            scriptlets!!.any { it.contains("abort-on-property-read") && it.contains("AdPlayerLib") },
        )
    }
}