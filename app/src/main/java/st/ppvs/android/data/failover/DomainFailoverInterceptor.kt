package st.ppvs.android.data.failover

import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.Request
import java.io.IOException

/**
 * Retries requests across API hosts on failure:
 * `api.ppv.st` → `api.ppv.cx` → mirror-derived hosts (`api.ppv.tj`, `api.ppvs.pk`,
 * `api.ppv.rw`, `api.ppv.ms`, `api.ppv.bi`, `api.ppv.ug`).
 *
 * The host list comes from [MirrorDirectory] (remote kill-switch aware). Only
 * IO failures and 5xx responses trigger a retry; client errors and successes
 * pass through untouched. Application-interceptor semantics allow repeated
 * `chain.proceed` calls; all endpoints are GETs so bodies are never consumed.
 */
class DomainFailoverInterceptor(
    private val hostsProvider: () -> List<String>,
    private val maxAttempts: Int = 8,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val hosts = hostsProvider().take(maxAttempts)
        if (hosts.isEmpty()) return chain.proceed(original)

        var lastError: IOException? = null
        hosts.forEach { hostSpec ->
            // Retarget even the first attempt so the host list is the single source of truth.
            val request = original.retargeted(hostSpec, original.url)
            try {
                val response = chain.proceed(request)
                if (response.code < 500) return response
                response.close()
                lastError = IOException("HTTP ${response.code} from $hostSpec")
            } catch (io: IOException) {
                lastError = io
            }
        }
        throw lastError ?: IOException("Domain failover exhausted for ${original.url}")
    }

    /** Rewrite scheme host/port to [hostSpec] (`host` or `host:port`), keeping path/query. */
    private fun Request.retargeted(hostSpec: String, base: okhttp3.HttpUrl): Request {
        val host = hostSpec.substringBefore(':')
        val port = hostSpec.substringAfter(':', base.port.toString()).toIntOrNull() ?: base.port
        return newBuilder()
            .url(base.newBuilder().host(host).port(port).build())
            .build()
    }
}