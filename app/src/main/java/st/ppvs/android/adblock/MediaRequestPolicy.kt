package st.ppvs.android.adblock

import java.net.URI

/**
 * QA-01: playback media must never be ad-blocked.
 *
 * The hosted filter lists (AdGuard Base + EasyList) match on URL/host and the
 * stream CDNs rotate, so a rule that happens to match the embed's HLS manifest
 * or segment host used to return an empty 204 and hls.js died with
 * `manifestLoadError` (playback dead with the default "Block ads" ON, fine
 * with it OFF). The fix is a type-based exemption in
 * [st.ppvs.android.player.WebViewPlayer]: a request is playback media when it
 * is a media-element request (Sec-Fetch-Dest) or its path carries a media
 * extension — regardless of host, so rotating CDNs stay covered without
 * per-host exception rules in `assets/filters/ppv-st.txt`.
 *
 * Pure function on purpose: unit-testable on the JVM, unlike the native
 * ad-filter core (see `AdFilterEngineIntegrationTest`'s assumeTrue skips).
 */
object MediaRequestPolicy {

    /** Path extensions that are always playback, never ads. */
    private val MEDIA_EXTENSIONS = setOf(
        "m3u8", "m3u", "ts", "mp4", "m4s", "m4v", "mkv", "webm", "mov",
        "mpd", "aac", "mp3", "m4a", "oga", "ogg", "wav", "flv", "3gp",
    )

    /** Sec-Fetch-Dest values that mark a media-element request. */
    private val MEDIA_DESTINATIONS = setOf("media", "video", "audio")

    /**
     * True when [url] (with [requestHeaders] as passed to
     * `WebViewClient.shouldInterceptRequest`) is playback media and must
     * bypass the ad filter.
     */
    fun isMediaRequest(url: String, requestHeaders: Map<String, String>): Boolean =
        hasMediaDestination(requestHeaders) || hasMediaExtension(url)

    private fun hasMediaDestination(headers: Map<String, String>): Boolean =
        // Header names arrive in whatever case Chromium chose; match loosely.
        headers.entries.any { (name, value) ->
            name.equals("Sec-Fetch-Dest", ignoreCase = true) &&
                value.trim().lowercase() in MEDIA_DESTINATIONS
        }

    private fun hasMediaExtension(url: String): Boolean {
        // URI.path excludes query and fragment, so `manifest.m3u8?token=…`
        // still resolves. Unparseable URLs are not exempt (filter applies).
        val path = runCatching { URI(url).path }.getOrNull() ?: return false
        val dot = path.lastIndexOf('.')
        if (dot < 0 || dot == path.length - 1) return false
        return path.substring(dot + 1).lowercase() in MEDIA_EXTENSIONS
    }
}