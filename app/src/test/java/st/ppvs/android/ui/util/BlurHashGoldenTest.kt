package st.ppvs.android.ui.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Golden-file tests for [BlurHash]: decodes the reference vectors in
 * `golden/blurhash.json` and compares the 2x2 grid against expected sRGB bytes.
 */
class BlurHashGoldenTest {

    data class Vector(val blurhash: String, val note: String, val expected2x2: List<List<List<Int>>>)

    data class Golden(val vectors: List<Vector>)

    private val golden: Golden by lazy {
        val file = File("src/test/resources/golden/blurhash.json")
        check(file.exists()) { "golden file missing: ${file.absolutePath}" }
        parseGolden(file.readText())
    }

    @Test
    fun `decodes reference vectors to expected 2x2 grids`() {
        for (vector in golden.vectors) {
            val grid = BlurHash.decode(vector.blurhash, width = 2, height = 2)
            assertNotNull(grid, "decode returned null for ${vector.blurhash} (${vector.note})")
            grid!!.forEachIndexed { y, row ->
                row.forEachIndexed { x, color ->
                    val expected = vector.expected2x2[y][x]
                    val argb = color.toArgb()
                    assertEquals(
                        expected[0],
                        (argb shr 16) and 0xFF,
                        "red mismatch at ($x,$y) for ${vector.blurhash}",
                    )
                    assertEquals(
                        expected[1],
                        (argb shr 8) and 0xFF,
                        "green mismatch at ($x,$y) for ${vector.blurhash}",
                    )
                    assertEquals(
                        expected[2],
                        argb and 0xFF,
                        "blue mismatch at ($x,$y) for ${vector.blurhash}",
                    )
                }
            }
        }
    }

    @Test
    fun `default decode size is 8x8`() {
        val grid = BlurHash.decode("LEHV6nWB2yk8pyo0adR*.7kCMdnj")
        assertNotNull(grid)
        assertEquals(8, grid!!.size)
        assertEquals(8, grid[0].size)
    }

    @Test
    fun `blank or malformed hashes decode to null`() {
        assertNull(BlurHash.decode(""))
        assertNull(BlurHash.decode("   "))
        assertNull(BlurHash.decode("LE"))
        // Length contradicts the size flag (4x3 components need 28 chars).
        assertNull(BlurHash.decode("LEHV6nWB2yk8pyo0adR*.7kCMdn"))
        // Character outside the base83 alphabet.
        assertNull(BlurHash.decode("L!HV6nWB2yk8pyo0adR*.7kCMdnj"))
    }

    @Test
    fun `average of decoded grid is a real color`() {
        val grid = BlurHash.decode("LEHV6nWB2yk8pyo0adR*.7kCMdnj")!!
        val avg = BlurHash.average(grid.flatten())
        assertTrue(avg.red in 0f..1f && avg.green in 0f..1f && avg.blue in 0f..1f)
    }
}

/**
 * Tiny purpose-built parser for the golden JSON — avoids pulling a second
 * serialization dependency into the test source set for a fixed shape.
 */
private fun parseGolden(text: String): BlurHashGoldenTest.Golden {
    val vectorRegex = Regex(
        """"blurhash"\s*:\s*"([^"]+)"\s*,\s*"note"\s*:\s*"([^"]*)"\s*,\s*"expected2x2"\s*:\s*(\[.*?\])\s*\}""",
        RegexOption.DOT_MATCHES_ALL,
    )
    val rowRegex = Regex(
        """\[\s*\[\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*\]\s*,\s*\[\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*\]\s*]""",
    )
    val vectors = vectorRegex.findAll(text).map { match ->
        val rows = rowRegex.findAll(match.groupValues[3]).map { row ->
            listOf(
                listOf(row.groupValues[1].toInt(), row.groupValues[2].toInt(), row.groupValues[3].toInt()),
                listOf(row.groupValues[4].toInt(), row.groupValues[5].toInt(), row.groupValues[6].toInt()),
            )
        }.toList()
        check(rows.size == 2) { "expected a 2x2 grid for ${match.groupValues[1]}" }
        BlurHashGoldenTest.Vector(match.groupValues[1], match.groupValues[2], rows)
    }.toList()
    check(vectors.isNotEmpty()) { "no vectors parsed from golden file" }
    return BlurHashGoldenTest.Golden(vectors)
}