package st.ppvs.android.adblock

/**
 * Ad-blocking engine abstraction (tech-stack doc §2.6/§5.3).
 *
 * v1 ships the Edsuns/AdblockAndroid implementation (Phase 4); the documented
 * upgrade path is brave/adblock-rust behind this same interface. The player
 * only ever sees this interface via [st.ppvs.android.player.PlayerView.setAdFilter].
 *
 * Implementations must be thread-safe: [performScript] is called from the
 * WebView's UI thread but the engine may run its own background matching.
 */
interface AdFilterEngine {

    /** True when [url] should be blocked (network request interception). */
    fun shouldIntercept(url: String): Boolean

    /**
     * Run scriptlet/cosmetic filtering for the page at [url]. Called on
     * `WebViewClient.onPageStarted`; must be safe to call off the UI thread
     * and must not throw (a broken rule must never break the page).
     */
    fun performScript(url: String)
}

/** No-op engine — used when ad blocking is disabled in settings. */
object NoOpAdFilter : AdFilterEngine {
    override fun shouldIntercept(url: String): Boolean = false
    override fun performScript(url: String) = Unit
}