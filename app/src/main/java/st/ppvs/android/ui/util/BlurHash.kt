package st.ppvs.android.ui.util

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.withSign

/**
 * BlurHash decoder — faithful port of the reference algorithm
 * (woltapp/blurhash, `BlurHashDecoder.kt`), the subset needed for card
 * placeholders: decode a hash into a [width]x[height] grid of sRGB colors.
 *
 * The API supplies a `blurhash` per stream (`ppv-st-research.md` §5.1); the
 * decoded grid tints the poster frame while the real image loads.
 *
 * Layout of a blurhash string (reference spec):
 * - char 0: size flag — `numX = enc % 9 + 1`, `numY = enc / 9 + 1`
 * - char 1: quantised max AC value — `(enc + 1) / 166`
 * - chars 2..6: DC component, exact sRGB (no max-AC scaling)
 * - chars 4+i*2 .. 6+i*2: AC components, base-19 RGB, signed-quadratic
 *
 * Basis: `cos(pi*x*i/width) * cos(pi*y*j/height)`; output is converted back
 * from linear light to sRGB bytes.
 */
object BlurHash {

    /** Reference base83 alphabet (digits, A-Z, a-z, punctuation). */
    private const val BASE83 =
        "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz" +
            "#\$%*+,-.:;=?@[]^_{|}~"

    private val INDEX = IntArray(128) { -1 }.also { table ->
        BASE83.forEachIndexed { i, c -> table[c.code] = i }
    }

    /**
     * Decodes [blurHash] into a [width]x[height] grid of sRGB colors, or null
     * when the hash is blank, malformed, or has a length that contradicts its
     * size flag — callers then fall back to a flat color.
     */
    fun decode(blurHash: String, width: Int = 8, height: Int = 8): List<List<Color>>? {
        if (blurHash.isBlank() || blurHash.length < 6) return null
        return runCatching {
            val numCompEnc = decode83(blurHash, 0, 1)
            val numX = numCompEnc % 9 + 1
            val numY = numCompEnc / 9 + 1
            // Reference validates the total length against the component count.
            require(blurHash.length == 4 + 2 * numX * numY) { "blurhash length mismatch" }

            val maxAc = (decode83(blurHash, 1, 2) + 1) / 166f
            val colors = Array(numX * numY) { i ->
                if (i == 0) {
                    val enc = decode83(blurHash, 2, 6)
                    floatArrayOf(
                        srgbToLinear(enc shr 16),
                        srgbToLinear((enc shr 8) and 255),
                        srgbToLinear(enc and 255),
                    )
                } else {
                    val from = 4 + i * 2
                    val enc = decode83(blurHash, from, from + 2)
                    val r = enc / (19 * 19)
                    val g = (enc / 19) % 19
                    val b = enc % 19
                    floatArrayOf(
                        signedPow2((r - 9) / 9f) * maxAc,
                        signedPow2((g - 9) / 9f) * maxAc,
                        signedPow2((b - 9) / 9f) * maxAc,
                    )
                }
            }

            List(height) { y ->
                List(width) { x ->
                    var r = 0f
                    var g = 0f
                    var b = 0f
                    for (j in 0 until numY) {
                        val basisY = cos(PI * y * j / height)
                        for (i in 0 until numX) {
                            val basis = (cos(PI * x * i / width) * basisY).toFloat()
                            val color = colors[i + j * numX]
                            r += color[0] * basis
                            g += color[1] * basis
                            b += color[2] * basis
                        }
                    }
                    Color(
                        linearToSrgb(r) / 255f,
                        linearToSrgb(g) / 255f,
                        linearToSrgb(b) / 255f,
                    )
                }
            }
        }.getOrNull()
    }

    /** Average color of a decoded grid — used as the card accent fallback. */
    fun average(colors: List<Color>): Color {
        if (colors.isEmpty()) return Color.Transparent
        var r = 0f
        var g = 0f
        var b = 0f
        colors.forEach {
            r += it.red
            g += it.green
            b += it.blue
        }
        val n = colors.size
        return Color(r / n, g / n, b / n)
    }

    private fun decode83(str: String, from: Int, to: Int): Int {
        var result = 0
        for (i in from until to) {
            val index = INDEX[str[i].code]
            require(index >= 0) { "invalid base83 character '${str[i]}'" }
            result = result * 83 + index
        }
        return result
    }

    private fun srgbToLinear(colorEnc: Int): Float {
        val v = colorEnc / 255f
        return if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    }

    private fun linearToSrgb(value: Float): Int {
        val v = value.coerceIn(0f, 1f)
        return if (v <= 0.0031308f) {
            (v * 12.92f * 255f + 0.5f).toInt()
        } else {
            ((1.055f * v.pow(1 / 2.4f) - 0.055f) * 255f + 0.5f).toInt()
        }
    }

    private fun signedPow2(value: Float): Float = value.pow(2f).withSign(value)
}
