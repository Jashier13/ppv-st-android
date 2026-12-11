package st.ppvs.android.adblock

import android.webkit.WebView

/**
 * Ad-blocking engine abstraction (tech-stack doc §2.6/§5.3).
 *
 * v1 ships the Edsuns/AdblockAndroid implementation ([EdsunsAdFilterEngine]);
 * the documented upgrade path is brave/adblock-rust behind this same
 * interface. The player only ever sees this interface via
 * [st.ppvs.android.player.PlayerView.setAdFilter].
 *
 * Threading contract (matches the WebView callbacks that drive it):
 * - [shouldIntercept] is called from `WebViewClient.shouldInterceptRequest`,
 *   which WebView runs on a **background** thread — implementations must be
 *   thread-safe and must not touch the view.
 * - [performScript] is called from `WebViewClient.onPageStarted` (UI thread);
 *   implementations must not block it and must never throw (a broken rule
 *   must never break the page).
 */
interface AdFilterEngine {

    /**
     * True when [url] should be blocked (network request interception).
     * [documentUrl] is the origin of the request — same-origin/`$third-party`
     * rules need it; defaults to the request URL itself.
     */
    fun shouldIntercept(url: String, documentUrl: String = url): Boolean

    /**
     * Run element-hiding/scriptlet filtering for the page at [url]. Called
     * from `WebViewClient.onPageStarted`; [webView] is the view the script
     * is injected into (null = nothing to inject into). Must not throw.
     */
    fun performScript(webView: WebView?, url: String)

    /**
     * One-time per-WebView setup (JS bridges for element hiding/scriptlets).
     * Called from [st.ppvs.android.player.PlayerView.setAdFilter]. Default
     * no-op for engines that need no bridge.
     */
    fun setupWebView(webView: WebView) {}

    /**
     * Add custom filter rules (ABP syntax, one per entry). Idempotent:
     * rules already present are ignored. Used to seed the bundled ppv.st
     * list and by the "report an ad" hook. Default no-op.
     */
    fun addCustomRules(rules: List<String>) {}

    /**
     * "Report an ad" hook: register a single custom rule (e.g. a URL pattern
     * for an ad host observed in the embed). Default no-op.
     */
    fun reportAd(rule: String) = addCustomRules(listOf(rule))

    /** Master on/off switch (settings toggle). Default no-op. */
    fun setEnabled(enabled: Boolean) {}
}

/** No-op engine — used when ad blocking is disabled or unavailable. */
object NoOpAdFilter : AdFilterEngine {
    override fun shouldIntercept(url: String, documentUrl: String): Boolean = false
    override fun performScript(webView: WebView?, url: String) = Unit
}