package st.ppvs.android.domain

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * Tolerant boolean for API quirks: `always_live` arrives as JSON `true/false` in the
 * schedule payload but as `1`/`0` on stream objects (and occasionally as strings).
 */
object BoolLikeSerializer : KSerializer<Boolean> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("BoolLike", PrimitiveKind.BOOLEAN)

    override fun deserialize(decoder: Decoder): Boolean =
        (decoder as? JsonDecoder)?.decodeJsonElement().toBoolLike() ?: false

    override fun serialize(encoder: Encoder, value: Boolean) = encoder.encodeBoolean(value)
}

/**
 * Tolerant viewer count: a string in `/api/streams` ("18"), an int in `/api/streams/{id}`
 * (19), possibly missing or null. Parsed to [Long], null when absent/unparseable.
 */
object ViewersSerializer : KSerializer<Long?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("Viewers", PrimitiveKind.LONG).nullable

    override fun deserialize(decoder: Decoder): Long? =
        (decoder as? JsonDecoder)?.decodeJsonElement().toLongOrNull()

    override fun serialize(encoder: Encoder, value: Long?) {
        if (value == null) encoder.encodeNull() else encoder.encodeLong(value)
    }
}

/** Shared tolerant parser used by both serializers above. */
internal fun JsonElement?.toBoolLike(): Boolean = when {
    this == null || this is JsonNull -> false
    // Boolean primitives stringify to "true"/"false"; ints to "1"/"0".
    this is JsonPrimitive -> content == "true" || content == "1"
    else -> false
}

internal fun JsonElement?.toLongOrNull(): Long? = when {
    this == null || this is JsonNull -> null
    this is JsonPrimitive -> content.trim().toLongOrNull()
    else -> null
}