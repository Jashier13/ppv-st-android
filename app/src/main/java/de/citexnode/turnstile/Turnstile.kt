package de.citexnode.turnstile

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.DialogInterface
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Cloudflare Turnstile in a native Android app.
 *
 * Cloudflare ships no native SDK, and the reason is structural rather than an
 * oversight: the challenge *is* JavaScript, running in a browser and reading
 * browser signals. The documented way to use it from an app is a WebView on a
 * page that hosts the widget. This library is that WebView, plus the plumbing
 * to hand the token back and get out of the way.
 *
 * Not affiliated with or endorsed by Cloudflare.
 *
 * ```kotlin
 * val token = Turnstile.token(
 *     siteKey = "0x4AAA…",
 *     origin = "https://example.com",
 *     fragments = supportFragmentManager,
 * )
 * ```
 *
 * The `origin` is the part people get wrong. A site key is registered for a
 * hostname, and Turnstile checks it — so the WebView has to *be* on that
 * hostname. Passing it here makes the embedded page claim that origin, which is
 * what the base URL of [WebView.loadDataWithBaseURL] is for. Get it wrong and
 * the widget renders and then refuses, with nothing in the app to say why.
 */
object Turnstile {

    enum class Theme { AUTO, LIGHT, DARK }

    /**
     * Present the challenge and suspend until there is a token.
     *
     * Cancelling the coroutine dismisses the sheet.
     *
     * @param siteKey the public site key from the Turnstile dashboard.
     * @param origin the hostname the site key is registered for.
     * @param language a Turnstile language code, or null to let it choose.
     * @param hostedPage a page you host that renders the widget yourself. Leave
     *   it null and the widget renders from HTML carried in this library, which
     *   is why using it needs nothing on a server. Set it when you would rather
     *   serve the page over real TLS from the real origin; the page must hand
     *   the token back the same way, see README.
     */
    suspend fun token(
        siteKey: String,
        origin: String,
        fragments: FragmentManager,
        language: String? = null,
        theme: Theme = Theme.AUTO,
        hostedPage: String? = null,
    ): String = suspendCancellableCoroutine { continuation ->
        val dialog = ChallengeDialog(siteKey, origin, language, theme, hostedPage) { result ->
            when (result) {
                is TurnstileResult.Token -> continuation.resume(result.value)
                is TurnstileResult.Refused ->
                    continuation.resumeWith(Result.failure(TurnstileRefused(result.reason)))
                TurnstileResult.Cancelled ->
                    continuation.resumeWith(Result.failure(TurnstileCancelled()))
            }
        }
        continuation.invokeOnCancellation { dialog.dismissAllowingStateLoss() }
        dialog.show(fragments, TAG)
    }

    /** The same thing with a callback, for code that is not in a coroutine. */
    fun solve(
        siteKey: String,
        origin: String,
        fragments: FragmentManager,
        language: String? = null,
        theme: Theme = Theme.AUTO,
        hostedPage: String? = null,
        onResult: (TurnstileResult) -> Unit,
    ) {
        ChallengeDialog(siteKey, origin, language, theme, hostedPage, onResult)
            .show(fragments, TAG)
    }

    private const val TAG = "de.citexnode.turnstile"
}

sealed interface TurnstileResult {
    data class Token(val value: String) : TurnstileResult

    /**
     * Turnstile refused. The reason is Cloudflare's own where there is one —
     * most often `expired`, meaning the token aged out before it was spent.
     */
    data class Refused(val reason: String) : TurnstileResult

    data object Cancelled : TurnstileResult
}

class TurnstileRefused(val reason: String) : Exception("Turnstile refused: $reason")

class TurnstileCancelled : Exception("the challenge was dismissed")

// MARK: -

internal class ChallengeDialog(
    private val siteKey: String,
    private val origin: String,
    private val language: String?,
    private val theme: Turnstile.Theme,
    private val hostedPage: String?,
    private val onResult: (TurnstileResult) -> Unit,
) : DialogFragment() {

    private var finished = false
    private var web: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val view = WebView(requireContext()).also { web = it }
        view.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )

        view.settings.javaScriptEnabled = true
        // Turnstile keeps state in DOM storage and cookies between attempts.
        // Without these three it sees a brand new visitor every time, which is
        // precisely the shape it is built to distrust — the challenge then never
        // passes and nothing anywhere says why.
        view.settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)

        view.addJavascriptInterface(Bridge(), "TurnstileBridge")
        view.webViewClient = object : WebViewClient() {
            /**
             * The belt to the JavascriptInterface's braces.
             *
             * A page hosted elsewhere cannot rely on an interface this library
             * registered, so it signals by navigating to
             * `turnstile://token?value=…`. Both routes fire for the embedded
             * page; [finish] makes sure the second is ignored.
             */
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val target = request?.url ?: return false
                if (target.scheme != "turnstile") return false
                val value = target.getQueryParameter("value")
                finish(
                    if (value != null) TurnstileResult.Token(value)
                    else TurnstileResult.Refused(target.getQueryParameter("error") ?: "error")
                )
                return true
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                // Only the main document. A blocked sub-resource is Turnstile's
                // own business and routinely happens without the challenge
                // failing.
                if (request?.isForMainFrame == true) finish(TurnstileResult.Refused("unreachable"))
            }
        }

        if (hostedPage != null) {
            view.loadUrl(hostedPage)
        } else {
            // The base URL is what gives the page its origin. Without it the
            // widget loads and then refuses, because the site key is registered
            // for a hostname and a null base URL is not it.
            view.loadDataWithBaseURL(
                origin,
                ChallengePage.html(siteKey, language, theme.name.lowercase()),
                "text/html",
                "utf-8",
                null,
            )
        }

        return Dialog(requireContext()).apply { setContentView(view) }
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onToken(token: String) = post(TurnstileResult.Token(token))

        @JavascriptInterface
        fun onError(reason: String) = post(TurnstileResult.Refused(reason))

        // The bridge is called on the WebView's own JavaScript thread, never
        // the main one. Touching fragment state from there is a crash waiting
        // for a slow device.
        private fun post(result: TurnstileResult) {
            web?.post { finish(result) }
        }
    }

    override fun onCancel(dialog: DialogInterface) = finish(TurnstileResult.Cancelled)

    private fun finish(result: TurnstileResult) {
        if (finished) return
        finished = true
        // Removed before dismissing: a live interface keeps the WebView, and
        // the WebView keeps this fragment, for as long as the process runs.
        web?.removeJavascriptInterface("TurnstileBridge")
        onResult(result)
        dismissAllowingStateLoss()
    }
}
