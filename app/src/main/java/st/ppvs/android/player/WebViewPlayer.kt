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
import st.ppvs.android.BuildConfig
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.adblock.MediaRequestPolicy
import timber.log.Timber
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

    /**
     * Container the embed's HTML5 fullscreen view is moved into.
     *
     * GONE until [WebChromeClient.onShowCustomView] fires: the hosting screen
     * stacks this container over the WebView at all times, and an opaque
     * (even empty) FrameLayout on top would hide the whole embed page — the
     * black-screen bug where only the stream title and black bars showed.
     * When hidden it must not consume touches either, so the WebView below
     * stays interactive.
     */
    val customViewContainer = FrameLayout(context).apply {
        setBackgroundColor(Color.BLACK)
        visibility = View.GONE
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
    }

    private var adFilter: AdFilterEngine? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    /**
     * Current main-frame document URL, captured on the UI thread in
     * [onPageStarted]. [shouldInterceptRequest] runs on a WebView background
     * thread, where [WebView.getUrl] is illegal (checkThread throws), so the
     * subresource filter reads this volatile snapshot instead.
     */
    @Volatile
    private var currentDocumentUrl: String? = null

    val webView: WebView = WebView(context).apply {
        // Remote WebView debugging (adb inspect) is a dev aid only; enabling
        // it in release builds would expose the embed DOM to anyone with adb.
        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)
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
                // QA-01: never block playback media. The hosted lists match on
                // host/URL and stream CDNs rotate, so a manifest/segment match
                // used to return an empty 204 and hls.js died with
                // manifestLoadError. Media-element requests (Sec-Fetch-Dest)
                // and media-extension URLs bypass the filter regardless of
                // host — no per-CDN exception rules needed.
                if (MediaRequestPolicy.isMediaRequest(request.url.toString(), request.requestHeaders)) {
                    return null
                }
                // view.url is main-thread-only; read the UI-thread snapshot.
                val documentUrl = currentDocumentUrl ?: request.url.toString()
                val blocked = engine.shouldIntercept(request.url.toString(), documentUrl)
                if (blocked) {
                    // QA-01 diagnosability: over-blocking was silent; log what
                    // the filter ate so a broken playback can be traced to a
                    // rule (Timber.d is silent in release until a tree is
                    // planted; this matches the class's other logs).
                    Timber.d("ad-filter blocked: ${request.url}")
                }
                return if (blocked) blockedResponse() else null
            }

            /**
             * Popunder ads navigate the MAIN frame away from the embed host
             * (observed: tap-to-play → onelink.shein.com → m.shein.com
             * replacing the player). On a browser they would open a new tab;
             * in the player WebView they would kill playback, so ignore any
             * main-frame navigation to a different host. Same-host navigations
             * (and the embed's own redirects) still load.
             */
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                if (!request.isForMainFrame) return false
                val docUrl = currentDocumentUrl ?: return false
                val docHost = runCatching { java.net.URI(docUrl).host }.getOrNull()
                    ?: return false
                val navHost = runCatching { java.net.URI(request.url.toString()).host }
                    .getOrNull()
                    ?: return false
                if (navHost == docHost) return false
                Timber.d("blocking off-host main-frame navigation: ${request.url}")
                return true
            }

            override fun onPageFinished(view: WebView, url: String?) {
                // The embed's ad script injects a transparent click-catching
                // <a id="dontfoid"> (position:fixed, z-index max) over the
                // whole player. It swallows tap-to-play — the stream never
                // starts and the tap instead fires an ad navigation. Hide it
                // so taps reach the JW player underneath. (The bundled
                // custom-filter `###dontfoid` rule targets the same element;
                // this injection is the enforcement that survives the ad
                // script re-adding it.)
                view.evaluateJavascript(AD_CLICKOVER_HIDE_JS, null)
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                url ?: return
                Timber.d("onPageStarted: $url")
                // UI thread: snapshot the document URL for the background
                // shouldInterceptRequest filter (which can't call view.url).
                currentDocumentUrl = url
                // Scriptlet/element-hiding rules run off the critical path
                // inside the engine (serialized + hopped to the UI thread).
                adFilter?.performScript(view, url)
                onPageStarted?.invoke(url)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError,
            ) {
                if (request?.isForMainFrame == true) {
                    Timber.w("onReceivedError(main): ${error.errorCode} ${error.description}")
                }
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse,
            ) {
                if (request?.isForMainFrame == true) {
                    Timber.w("onReceivedHttpError(main): ${errorResponse.statusCode}")
                }
            }

            // Intentional fail-soft policy (lint WebViewClientOnReceivedSslError,
            // QA-04): proceed only for EmbedSslPolicy hosts, cancel otherwise;
            // main-frame failures surface via onSourceFailed, sub-resource SSL
            // errors are dropped so ads never pop the retry panel.
            @SuppressLint("WebViewClientOnReceivedSslError")
            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError,
            ) {
                Timber.w("onReceivedSslError: ${error.url} primary=${error.primaryError}")
                // SslError.getUrl() is the stable accessor; parse the host from it.
                val host = runCatching { java.net.URI(error.url).host }.getOrNull()
                if (sslPolicy.shouldProceed(host)) {
                    handler.proceed()
                    return
                }
                // Only the MAIN FRAME failing SSL is a player-killing error worth
                // surfacing (the embed document itself). Third-party ad/tracker
                // sub-resources (observed: usrpubtrk.com) also raise SSL errors,
                // but dropping one just skips that ad — it must NOT pop the
                // retry panel over a otherwise-playing stream. Main-frame == the
                // host of the document we loaded (off-host navigations are already
                // blocked by shouldOverrideUrlLoading, so this comparison holds).
                val docHost = currentDocumentUrl
                    ?.let { runCatching { java.net.URI(it).host }.getOrNull() }
                val isMainFrame = host != null && host == docHost
                handler.cancel()
                if (isMainFrame) {
                    onSourceFailed?.invoke("SSL certificate rejected for $host")
                } else {
                    Timber.d("ignoring sub-resource SSL error for $host (keeping playback)")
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
                customViewContainer.visibility = View.VISIBLE
                webView.visibility = View.GONE
            }

            override fun onHideCustomView() {
                customViewContainer.removeAllViews()
                customViewContainer.visibility = View.GONE
                webView.visibility = View.VISIBLE
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }

            /**
             * Popunder ads in the embed call `window.open()` / use
             * `target=_blank` (observed: a SHEIN page replacing the whole
             * stream). Without this handler the popup navigates the player
             * WebView itself and kills playback; swallow each popup in a
             * throwaway WebView so the stream keeps playing underneath.
             */
            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                userGesture: Boolean,
                resultMsg: android.os.Message,
            ): Boolean {
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                val popup = WebView(view.context)
                popup.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(v: WebView, url: String?) {
                        v.stopLoading()
                        v.destroy()
                    }
                }
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                // DDoS-Guard challenge diagnostics land here when observed.
                consoleMessage ?: return super.onConsoleMessage(consoleMessage)
                Timber.d(
                    "console[${consoleMessage.messageLevel()}]: ${consoleMessage.message()}" +
                        " (${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})",
                )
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

    companion object {
        /** Hides the embed's full-player ad click-overlayer (#dontfoid). */
        private const val AD_CLICKOVER_HIDE_JS =
            "(function(){try{var s=document.getElementById('ppvs-adhide')" +
                "||document.createElement('style');s.id='ppvs-adhide';" +
                "s.textContent='#dontfoid{display:none !important}';" +
                "if(!s.parentNode)document.documentElement.appendChild(s);" +
                "}catch(e){}})()"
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