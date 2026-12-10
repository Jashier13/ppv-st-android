package st.ppvs.android.player

import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamDetail
import st.ppvs.android.domain.Substream

/**
 * Pure resolution of a playable [PlayerSource] from API payloads — kept free
 * of Android types so it is unit-testable, and the single place that encodes
 * the source-preference order:
 *
 *  1. the detail's default `iframe` source,
 *  2. any other `iframe` source,
 *  3. the direct `m3u8` field (Phase 8 native-playback trigger),
 *  4. the first substream that has a playable source.
 */
object PlayerSourceResolver {

    fun resolve(detail: StreamDetail): PlayerSource? {
        detail.sources
            .firstOrNull { it.isDefault && it.type == TYPE_IFRAME && it.data.isNotBlank() }
            ?.let { return PlayerSource.Iframe(it.data, it.name) }
        detail.sources
            .firstOrNull { it.type == TYPE_IFRAME && it.data.isNotBlank() }
            ?.let { return PlayerSource.Iframe(it.data, it.name) }
        detail.m3u8?.takeIf { it.isNotBlank() }
            ?.let { return PlayerSource.Hls(it, detail.sourceType) }
        return detail.substreams.firstNotNullOfOrNull { resolve(it) }
    }

    /** Schedule-card fallback: the stream's own `iframe` field. */
    fun resolve(stream: Stream): PlayerSource? =
        stream.iframe?.takeIf { it.isNotBlank() }?.let { PlayerSource.Iframe(it, stream.sourceTag) }

    /** "Change Stream" switcher: a substream's sources, else its `iframe` field. */
    fun resolve(substream: Substream): PlayerSource? {
        substream.sources
            .firstOrNull { it.type == TYPE_IFRAME && it.data.isNotBlank() }
            ?.let { return PlayerSource.Iframe(it.data, substream.sourceTag ?: it.name) }
        substream.sources
            .firstOrNull { it.type == TYPE_M3U8 && it.data.isNotBlank() }
            ?.let { return PlayerSource.Hls(it.data, substream.sourceTag) }
        return substream.iframe?.takeIf { it.isNotBlank() }
            ?.let { PlayerSource.Iframe(it, substream.sourceTag) }
    }

    private const val TYPE_IFRAME = "iframe"
    private const val TYPE_M3U8 = "m3u8"
}