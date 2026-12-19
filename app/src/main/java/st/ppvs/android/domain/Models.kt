package st.ppvs.android.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------
// GET /api/streams — full schedule (the core endpoint)
// ---------------------------------------------------------------------------

@Serializable
data class ScheduleResponse(
    val success: Boolean = false,
    val timestamp: Long = 0,
    val streams: List<StreamCategory> = emptyList(),
)

@Serializable
data class StreamCategory(
    val category: String = "",
    val id: Int = 0,
    /** Category-level flag is a real boolean; stream-level is 0/1 — both handled. */
    @Serializable(with = BoolLikeSerializer::class)
    @SerialName("always_live")
    val alwaysLive: Boolean = false,
    @SerialName("streams")
    val streams: List<Stream> = emptyList(),
)

@Serializable
data class Stream(
    val id: Long,
    val name: String = "",
    val tag: String? = null,
    @SerialName("source_tag") val sourceTag: String? = null,
    val poster: String? = null,
    val blurhash: String? = null,
    /** Dominant colors extracted from the poster — used for card theming. */
    val colors: List<String> = emptyList(),
    @SerialName("uri_name") val uriName: String? = null,
    /** Unix seconds; 0 = always-live / unknown schedule. */
    @SerialName("starts_at") val startsAt: Long = 0,
    @SerialName("ends_at") val endsAt: Long = 0,
    @Serializable(with = BoolLikeSerializer::class)
    @SerialName("always_live")
    val alwaysLive: Boolean = false,
    val locale: String? = null,
    @SerialName("category_name") val categoryName: String? = null,
    /** Player embed URL — never hardcode the host, it rotates. */
    val iframe: String? = null,
    val substreams: List<Substream> = emptyList(),
    /** String in the list endpoint ("18") — tolerant parser handles int too. */
    @Serializable(with = ViewersSerializer::class)
    val viewers: Long? = null,
) {
    /** `starts_at == 0` means always-live or unknown; only then is there a countdown. */
    val hasKnownStart: Boolean get() = startsAt > 0
}

@Serializable
data class Substream(
    val id: Long = 0,
    val name: String = "",
    val tag: String? = null,
    @SerialName("uri_name") val uriName: String? = null,
    @SerialName("source_tag") val sourceTag: String? = null,
    val locale: String? = null,
    val iframe: String? = null,
    /** Only populated on the detail endpoint. */
    val sources: List<StreamSource> = emptyList(),
    @Serializable(with = ViewersSerializer::class)
    val viewers: Long? = null,
)

// ---------------------------------------------------------------------------
// GET /api/streams/{id} — stream detail
// ---------------------------------------------------------------------------

@Serializable
data class StreamDetailResponse(
    val success: Boolean = false,
    val data: StreamDetail? = null,
)

@Serializable
data class StreamDetail(
    val id: Long,
    val name: String = "",
    val poster: String? = null,
    val tag: String? = null,
    @SerialName("source_tag") val sourceTag: String? = null,
    @SerialName("source_tag_raw") val sourceTagRaw: String? = null,
    val description: String? = null,
    /** Direct HLS URL when present (Phase 8 native playback trigger). */
    val m3u8: String? = null,
    @SerialName("source_type") val sourceType: String? = null,
    /** Typed source list — `type: "iframe"` today, `m3u8` possible later. */
    val sources: List<StreamSource> = emptyList(),
    val substreams: List<Substream> = emptyList(),
    @SerialName("start_timestamp") val startTimestamp: Long = 0,
    @SerialName("end_timestamp") val endTimestamp: Long = 0,
    val locale: String? = null,
    val category: Int = 0,
    @SerialName("vip_stream") val vipStream: Boolean = false,
    val auth: Boolean = false,
    @SerialName("server_id") val serverId: Long = 0,
    val uri: String? = null,
    val uuid: String? = null,
    val token: String? = null,
    @SerialName("vip_mpegts") val vipMpegts: String? = null,
    /** Int in the detail endpoint — tolerant parser handles string too. */
    @Serializable(with = ViewersSerializer::class)
    val viewers: Long? = null,
)

@Serializable
data class StreamSource(
    val name: String = "",
    @SerialName("default") val isDefault: Boolean = false,
    /** "iframe" today; "m3u8"/playlist in the future. */
    val type: String = "iframe",
    /** Resolved embed/playlist URL — read at runtime, never hardcoded. */
    val data: String = "",
)

// ---------------------------------------------------------------------------
// GET /api/vods — VOD library, grouped by category
// ---------------------------------------------------------------------------

@Serializable
data class VodsResponse(
    val success: Boolean = false,
    val vods: List<VodCategory> = emptyList(),
)

@Serializable
data class VodCategory(
    val category: String = "",
    val id: Int = 0,
    val vods: List<Vod> = emptyList(),
)

@Serializable
data class Vod(
    val id: Long,
    val name: String = "",
    val tag: String? = null,
    val poster: String? = null,
    @SerialName("uri_name") val uriName: String? = null,
    val added: Long = 0,
    @SerialName("event_date") val eventDate: Long = 0,
    val views: Long = 0,
)

@Serializable
data class VodDetailResponse(
    val success: Boolean = false,
    val data: VodDetail? = null,
)

@Serializable
data class VodDetail(
    val id: Long,
    val name: String = "",
    val poster: String? = null,
    val tag: String? = null,
    val description: String? = null,
    /** Playable source — `type: "playlist"` (HLS) today; `iframe` handled too. */
    val source: VodSource? = null,
    val views: Long = 0,
    @SerialName("recommended_vods") val recommendedVods: List<RecommendedVod> = emptyList(),
)

@Serializable
data class VodSource(
    /** "playlist" (HLS) or "iframe". */
    val type: String = "",
    val data: String = "",
)

/** A recommended VOD in the detail payload — no `id` (join by `uri_name` against the list endpoint). */
@Serializable
data class RecommendedVod(
    val name: String = "",
    val poster: String? = null,
    @SerialName("uri_name") val uriName: String? = null,
    val views: Long = 0,
)

// ---------------------------------------------------------------------------
// GET /api/user/search — paginated user search (shape kept deliberately loose)
// ---------------------------------------------------------------------------

@Serializable
data class UserSearchResponse(
    val success: Boolean = false,
    val data: List<UserResult> = emptyList(),
)

@Serializable
data class UserResult(
    val id: Long = 0,
    val username: String = "",
    val username_color: String? = null,
)

// ---------------------------------------------------------------------------
// POST /api/streams/request — stream/event request (Phase 6)
// ---------------------------------------------------------------------------

/**
 * Request payload for the site's `/request` feature. The endpoint is
 * auth-gated ("You must be logged in to perform this action." — verified
 * live 2026-12-11, before any field validation), so the exact field names
 * the site posts are not observable without an account; this shape mirrors
 * the form and is the contract the Phase-7 auth work will confirm.
 */
@Serializable
data class StreamRequest(
    val name: String,
    val url: String? = null,
    val notes: String? = null,
)

@Serializable
data class RequestResponse(
    val success: Boolean = false,
    val error: String? = null,
)