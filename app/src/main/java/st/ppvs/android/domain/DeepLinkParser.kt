package st.ppvs.android.domain

import java.net.URI
import java.net.URLDecoder

/**
 * Stream deep links: the site's watch URLs are `https://ppv.st/live/<uri_name>`
 * (verified in the site bundle: `` `/live/${uri_name}` ``; slugs may contain
 * slashes, e.g. `nfl/2026-12-19/chi-buf`).
 *
 * [parse] returns the `uri_name` slug for such URLs and null for everything
 * else (OAuth callback, home, unknown hosts) so [st.ppvs.android.MainActivity]
 * can hand the slug to the schedule lookup without ever mistaking an auth
 * redirect for a stream.
 */
object DeepLinkParser {

    const val HOST = "ppv.st"

    /** `https://ppv.st/live/nfl-network` → `"nfl-network"`; null when not a stream URL. */
    fun parse(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        if (uri.scheme != "https" || !uri.host.equals(HOST, ignoreCase = true)) return null
        val segments = uri.rawPath?.trimStart('/').orEmpty().split('/')
        if (segments.firstOrNull() != "live") return null
        val slug = segments.drop(1).filter { it.isNotBlank() }.joinToString("/")
        if (slug.isBlank()) return null
        return runCatching { URLDecoder.decode(slug.replace("+", "%2B"), Charsets.UTF_8.name()) }
            .getOrDefault(slug)
    }

    /** Inverse of [parse]: the shareable site URL for a `uri_name` slug. */
    fun streamUrl(uriName: String): String = "https://$HOST/live/$uriName"
}
