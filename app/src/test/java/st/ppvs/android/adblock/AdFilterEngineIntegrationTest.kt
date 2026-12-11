package st.ppvs.android.adblock

import io.github.edsuns.adblockclient.AdBlockClient
import io.github.edsuns.adfilter.AdFilter
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension

/**
 * Phase-4 end-to-end check against the REAL Edsuns engine (native
 * adblock-client core): custom rules loaded through [EdsunsAdFilterEngine]
 * must block matching third-party requests, `$third-party` semantics must
 * keep same-origin requests loading, and scriptlet rules must be parsed and
 * offered to the injected JS (the mechanism that neutralizes player-side ad
 * logic inside the embed).
 *
 * Also validates the bundled ppv.st list (assets/filters/ppv-st.txt) through
 * the same pipeline.
 *
 * Native-core availability: adblock-client ships Android bionic `.so`s only
 * (versioned `@LIBC` symbols, liblog dependency), so they cannot load on the
 * desktop JVM that runs Robolectric. The assertions below therefore skip on
 * the JVM and run for real on device via the instrumented mirror
 * `app/src/androidTest/java/st/ppvs/android/adblock/AdFilterNativeTest.kt`.
 * The JVM-side wiring coverage lives in [EdsunsAdFilterEngineTest] (mocked
 * library) and `WebViewPlayerAdFilterTest` (real WebViewClient + fake engine).
 */
@ExtendWith(RobolectricExtension::class)
// WorkManagerTestApp bypasses the Hilt application (see its KDoc): it only
// initialises WorkManager in attachBaseContext so the Edsuns engine — whose
// FilterViewModel calls WorkManager.getInstance at construction — can be
// built by hand here.
@Config(sdk = [36], application = WorkManagerTestApp::class)
class AdFilterEngineIntegrationTest {

    @BeforeEach
    fun requireNativeCore() {
        // Skip (not fail) on JVM hosts without a loadable native core; the
        // instrumented mirror runs these same assertions on device.
        assumeTrue(
            runCatching { AdBlockClient("jvm-native-probe") }.isSuccess,
            "adblock-client native core unavailable on this JVM host " +
                "(Android bionic .so); covered on device by AdFilterNativeTest",
        )
    }

    private fun engine(): EdsunsAdFilterEngine {
        val app = RuntimeEnvironment.getApplication()
        return EdsunsAdFilterEngine(AdFilter.create(app))
    }

    @Test
    fun `custom rules block third-party ad requests but not same-origin ones`() {
        val engine = engine()
        engine.addCustomRules(listOf("||ads.example^\$third-party"))

        // Third-party request from the embed page → blocked.
        assertTrue(
            engine.shouldIntercept("https://ads.example/banner.png", "https://embed.example/page"),
            "third-party ad request should be blocked",
        )
        // Same-origin request → $third-party must not block it.
        assertFalse(
            engine.shouldIntercept("https://embed.example/ads/banner.png", "https://embed.example/page"),
            "same-origin request must keep loading",
        )
        // Unrelated host → not blocked.
        assertFalse(
            engine.shouldIntercept("https://video.example/stream.m3u8", "https://embed.example/page"),
        )
    }

    @Test
    fun `bundled ppv-st list blocks observed ad hosts third-party`() {
        val context = RuntimeEnvironment.getApplication()
        val rules = context.assets.open(AdFilterSeeder.BUNDLED_LIST_ASSET)
            .bufferedReader().use { it.readLines() }
        assertTrue(rules.isNotEmpty(), "bundled list must not be empty")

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
        // Known popunder networks, third-party.
        assertTrue(
            engine.shouldIntercept("https://popads.net/pops.js", "https://embed.example/page"),
        )
    }

    @Test
    fun `scriptlet rules are parsed and offered to the injected js`() {
        // The injected scriptlets JS asks the native core for per-document
        // scriptlets via the bridge; this is how player-side ad logic (e.g.
        // an ad plugin property) gets neutralized before it runs.
        val client = AdBlockClient("scriptlet-test")
        client.loadBasicData(
            "embed.example#%#//scriptlet('abort-on-property-read', 'AdPlayerLib')\n".toByteArray(),
            preserveRules = true,
        )
        val scriptlets = client.getScriptlets("https://embed.example/page")
        assertNotNull(scriptlets, "native core must answer scriptlet queries")
        assertTrue(
            scriptlets!!.any { it.contains("abort-on-property-read") && it.contains("AdPlayerLib") },
            "scriptlet rule must be offered for the embed document",
        )
    }
}