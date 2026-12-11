package st.ppvs.android.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import st.ppvs.android.adblock.AdFilterEngine
import java.io.ByteArrayInputStream

/**
 * v1 player: a fullscreen [WebView] loading the API-provided iframe embed
 * (`iframe` / `sources[].data`) — the embed host is never hardcoded.
 *
 * Wiring per tech-stack doc §5.3:
 * - `shouldInterceptRequest` → [AdFilterEngine.shouldIntercept] (Phase 4);
 * - `onPageStarted` → [AdFilterEngine.performScript], off the critical path;
 * - `onReceivedSslError` → [EmbedSslPolicy]: proceed for known embed hosts
 *   only, otherwise cancel and surface [onSourceFailed] (fail soft + retry).
 *
 * DDoS-Guard behaviour (task item "monitor; document observed cases"):
 * the challenge is a JS/cookie gate in front of embed hosts. This player keeps
 * cookies enabled, JavaScript on and DOM storage on, and never strips
 * redirects, so the challenge resolves itself the same way it does in a
 * browser. [onPageStarted] is the monitoring hook: log/inspect URLs here when
 * challenge behaviour is observed (observed cases are recorded in the
 * tasklist's Phase 3 blockquote). The API hosts themselves are challenge-free
 * (preconnected in the site HTML), so only embed loads can trigger it.
 *
 * HTML5 fullscreen inside the embed (Clappr's fullscreen button) is handled by
 * [onShowCustomView]: the video view is moved into [customViewContainer],
 * which the hosting composable places over the WebView.
 */
@SuppressLint("SetJavaScriptEnabled")
class WebViewPlayer(
    context: Context,
) : PlayerView {

    /**
     * SSL policy for the embeds about to be loaded. The screen refreshes it
     * with the host of each API-provided source before [load] (the API is the
     * source of truth for embed hosts; observed hosts are the floor).
     */
    var sslPolicy: EmbedSslPolicy = EmbedSslPolicy()

    /** Fired when a load fails soft (SSL rejected, or the page errored out). */
    var onSourceFailed: ((String) -> Unit)? = null

    /** Monitoring hook: every page start URL (DDoS-Guard challenge observation). */
    var onPageStarted: ((String) -> Unit)? = null

    /** Container the embed's HTML5 fullscreen view is moved into. */
    val customViewContainer = FrameLayout(context).apply {
        setBackgroundColor(Color.BLACK)
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
    }

    private var adFilter: AdFilterEngine? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    val webView: WebView = WebView(context).apply {
        setBackgroundColor(Color.BLACK)
        isVerticalScrollBarEnabled = false
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true // Clappr state + DDoS-Guard
            mediaPlaybackRequiresUserGesture = false // embeds autoplay
            useWideViewPort = true
            loadWithOverviewMode = true
            // DDoS-Guard sets __ddg1/__ddg8/__ddg10 cookies; keep them.
            // (Accepted by default; made explicit for the challenge requirement.)
            android.webkit.CookieManager.getInstance().setAcceptCookie(true)
        }
        webViewClient = object : WebViewClient() {

            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val engine = adFilter ?: return null
                // Never block the embed document itself — the embed host rotates
                // and is API-provided; only subresources are filtered (same
                // guard the Edsuns engine applies for its WebView overload).
                if (request.isForMainFrame) return null
                val documentUrl = view.url ?: request.url.toString()
                return if (engine.shouldIntercept(request.url.toString(), documentUrl)) {
                    blockedResponse()
                } else {
                    null
                }
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                url ?: return
                // Scriptlet/element-hiding rules run off the critical path
                // inside the engine (serialized + hopped to the UI thread).
                adFilter?.performScript(view, url)
                onPageStarted?.invoke(url)
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError,
            ) {
                // SslError.getUrl() is the stable accessor; parse the host from it.
                val host = runCatching { java.net.URI(error.url).host }.getOrNull()
                if (sslPolicy.shouldProceed(host)) {
                    handler.proceed()
                } else {
                    // Fail soft: cancel and let the UI offer a retry.
                    handler.cancel()
                    onSourceFailed?.invoke("SSL certificate rejected for $host")
                }
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View?, callback: WebChromeClient.CustomViewCallback?) {
                if (view == null) return
                customViewCallback = callback
                customViewContainer.removeAllViews()
                customViewContainer.addView(
                    view,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                webView.visibility = View.GONE
            }

            override fun onHideCustomView() {
                customViewContainer.removeAllViews()
                webView.visibility = View.VISIBLE
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                // DDoS-Guard challenge diagnostics land here when observed.
                return super.onConsoleMessage(consoleMessage)
            }
        }
    }

    override fun load(source: PlayerSource) {
        webView.loadUrl(source.url)
    }

    override fun setAdFilter(engine: AdFilterEngine?) {
        adFilter = engine
        // One-time per-WebView setup: Edsuns registers its element-hiding /
        // scriptlet JS bridges here.
        engine?.setupWebView(webView)
    }

    override fun setKeepScreenOn(enabled: Boolean) {
        webView.keepScreenOn = enabled
    }

    override fun release() {
        webView.stopLoading()
        webView.destroy()
    }

    /** Empty 204 response — standard ad-block shape for blocked requests. */
    private fun blockedResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "Blocked",
        emptyMap(),
        ByteArrayInputStream(ByteArray(0)),
    )
}