package st.ppvs.android.data.failover

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Mirror/API host directory with a remote kill-switch.
 *
 * Production behavior: [refresh] fetches the mirror list from `mirrors.st`
 * (JSON array of domains, or an HTML page we scrape for mirror domains).
 * On success the remote list *replaces* the bundled one — an empty remote
 * list therefore acts as a kill-switch disabling all mirrors. On any failure
 * the bundled fallback list is used, so the app never loses failover.
 */
class MirrorDirectory(
    private val client: OkHttpClient,
    private val remoteUrl: String = DEFAULT_REMOTE_URL,
) {

    @Volatile
    private var remoteMirrors: List<String>? = null

    /** Current mirror domains (remote list when fetched, bundled otherwise). */
    fun mirrors(): List<String> = remoteMirrors ?: BUNDLED_MIRRORS

    /** Full API host candidate order for [DomainFailoverInterceptor]. */
    fun apiHosts(): List<String> =
        listOf(PRIMARY_API, SECONDARY_API) + mirrors().map { "api.$it" }

    /** Fetch and apply the remote mirror list. Never throws. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        val parsed = runCatching {
            val request = Request.Builder()
                .url(remoteUrl)
                .header("Accept", "application/json, text/html;q=0.9, */*;q=0.5")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                parseMirrors(response.body?.string().orEmpty())
            }
        }.getOrNull()

        if (parsed != null) remoteMirrors = parsed
    }

    companion object {
        const val DEFAULT_REMOTE_URL = "https://mirrors.st/"
        const val PRIMARY_API = "api.ppv.st"
        const val SECONDARY_API = "api.ppv.cx"

        /** Bundled fallback — mirrors observed during research (2026-12-09). */
        val BUNDLED_MIRRORS = listOf("ppv.tj", "ppvs.pk", "ppv.rw", "ppv.ms", "ppv.bi", "ppv.ug")

        private val MIRROR_PATTERN = Regex("""(?:api\.)?(?:ppv|ppvs)\.[a-z]{2}\b""")

        /**
         * Accepts either a JSON array of domain strings or the mirrors.st HTML
         * page; extracts bare mirror domains, dropping the primaries and
         * duplicates while preserving order.
         */
        fun parseMirrors(body: String): List<String>? {
            val trimmed = body.trim()
            val candidates: List<String> = if (trimmed.startsWith("[")) {
                runCatching {
                    Json.parseToJsonElement(trimmed).jsonArray.map { it.jsonPrimitive.content }
                }.getOrNull() ?: return null
            } else {
                MIRROR_PATTERN.findAll(trimmed).map { it.value }.toList()
            }

            return candidates
                .map { it.removePrefix("api.") }
                .filter { it != "ppv.st" && it != "ppv.cx" }
                .distinct()
        }
    }
}