package st.ppvs.android.data.analytics

import kotlinx.serialization.Serializable
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/**
 * Product analytics abstraction (Phase 6).
 *
 * **Decision (task: "Plausible endpoint or Firebase Analytics — decide before
 * shipping"): the site's self-hosted Plausible**, not Firebase Analytics:
 * - parity — ppv.st already runs Plausible at `mumbai.television.st`; app
 *   pageviews land in the same dashboard as site traffic (one place to look);
 * - zero setup — the events ingest endpoint is public (no API key, no project
 *   to create), so analytics work the day the app ships, unlike Firebase
 *   Analytics which needs a real Firebase project (same reason Crashlytics
 *   ships with a placeholder config in v1);
 * - privacy — no SDK weight, no persistent IDs, no cookies; one JSON POST per
 *   screen view, opt-out toggle in Settings;
 * - the failover interceptor owns the REST client's hosts, so analytics ride
 *   the plain client with a fixed host (see [PlausibleAnalytics]).
 */
interface AnalyticsReporter {

    /** Master switch, driven by the Settings preference (default: on). */
    fun setEnabled(enabled: Boolean)

    /**
     * Record a screen view. [path] is app-internal, e.g. `/android/home` or
     * `/android/player/18172`; it is reported as `https://ppv.st<path>` so the
     * event shows up under the site's domain in the Plausible dashboard.
     */
    fun trackPageView(path: String)
}

/** Plausible events-API payload (the shape the site's own analytics script posts). */
@Serializable
data class PlausibleEvent(
    val name: String,
    val url: String,
    val domain: String,
    val referrer: String,
    val language: String,
)

/**
 * Posts pageview events to the site's self-hosted Plausible
 * (`https://mumbai.television.st/api/events`) over the **plain** OkHttp
 * client — the failover client retargets every request to the API host list,
 * which would rewrite the analytics host away.
 *
 * Fire-and-forget by contract: events are enqueued async and every failure is
 * swallowed — analytics must never affect the app (no retries, no queue).
 */
@Singleton
class PlausibleAnalytics @Inject constructor(
    @Named("plain") private val client: OkHttpClient,
    private val json: Json,
    private val apiHost: String = DEFAULT_API_HOST,
) : AnalyticsReporter {

    @Volatile
    private var enabled: Boolean = false

    override fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }

    override fun trackPageView(path: String) {
        if (!enabled) return
        runCatching {
            val event = PlausibleEvent(
                name = "pageview",
                url = "$SITE_ORIGIN${path.ifBlank { "/android/home" }}",
                domain = SITE_DOMAIN,
                referrer = APP_REFERRER,
                language = Locale.getDefault().toLanguageTag(),
            )
            val request = Request.Builder()
                .url("$apiHost/api/events")
                .post(
                    json.encodeToString(PlausibleEvent.serializer(), event)
                        .toRequestBody(JSON_MEDIA),
                )
                .build()
            // OkHttp 5: async calls go through Call.Factory.newCall(...).enqueue(...).
            client.newCall(request).enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) = Unit // best-effort

                    override fun onResponse(call: Call, response: Response) {
                        response.close()
                    }
                },
            )
        }
    }

    companion object {
        /** The site's self-hosted Plausible apiHost (ppv-st-research.md §2/§9). */
        const val DEFAULT_API_HOST = "https://mumbai.television.st"
        const val SITE_DOMAIN = "ppv.st"
        const val SITE_ORIGIN = "https://ppv.st"
        const val APP_REFERRER = "ppv-st-android"
        private val JSON_MEDIA = "application/json".toMediaType()
    }
}