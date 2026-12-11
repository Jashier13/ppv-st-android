package st.ppvs.android.adblock

import android.webkit.WebView
import io.github.edsuns.adfilter.AdFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [AdFilterEngine] backed by Edsuns/AdblockAndroid (`io.github.edsuns.adfilter`).
 *
 * The library's native core descends from brave/ad-block; the documented
 * upgrade path (adblock-rust, MPL-2.0) swaps this class without touching the
 * player layer.
 *
 * Threading:
 * - [shouldIntercept] delegates straight to the engine's detector (native,
 *   thread-safe; WebView calls it from its background interception thread).
 * - [performScript] is serialized on [scriptScope] and hopped to the main
 *   thread before reaching the library: Edsuns evaluates cached JS via
 *   `WebView.evaluateJavascript`, which must run on the UI thread (the
 *   library itself posts to the view for element hiding). The hop is a
 *   no-op when already on main (`Dispatchers.Main.immediate`), so the
 *   `onPageStarted` caller is never blocked.
 *
 * Every entry point is wrapped in `runCatching`: a broken rule or a missing
 * native lib must degrade to "nothing blocked", never crash the player.
 */
class EdsunsAdFilterEngine(
    val adFilter: AdFilter,
    private val scriptScope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : AdFilterEngine {

    override fun shouldIntercept(url: String, documentUrl: String): Boolean =
        runCatching { adFilter.shouldIntercept(url, documentUrl).shouldBlock }
            .getOrDefault(false)

    override fun performScript(webView: WebView?, url: String) {
        scriptScope.launch {
            withContext(Dispatchers.Main.immediate) {
                runCatching { adFilter.performScript(webView, url) }
            }
        }
    }

    override fun setupWebView(webView: WebView) {
        runCatching { adFilter.setupWebView(webView) }
    }

    override fun addCustomRules(rules: List<String>) {
        runCatching {
            val custom = adFilter.customFilter
            val fresh = rules.filter { it.isNotBlank() && !custom.contains(it) }
            if (fresh.isNotEmpty()) {
                fresh.forEach { custom.append(it) }
                custom.flush()
            }
            adFilter.viewModel.enableCustomFilter()
        }
    }

    override fun setEnabled(enabled: Boolean) {
        runCatching { adFilter.viewModel.isEnabled.value = enabled }
    }
}