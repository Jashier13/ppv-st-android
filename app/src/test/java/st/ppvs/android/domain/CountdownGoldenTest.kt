package st.ppvs.android.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Golden-file tests for [Countdown]: lines of `golden/countdown.txt` pair a
 * remaining-seconds value with the expected `D days, HH:MM:SS` rendering.
 */
class CountdownGoldenTest {

    private val golden: List<Pair<Long, String>> by lazy {
        val file = File("src/test/resources/golden/countdown.txt")
        check(file.exists()) { "golden file missing: ${file.absolutePath}" }
        file.readLines()
            .filter { it.isNotBlank() }
            .map { line ->
                // "123456 -> 3 days, 18:07:55"
                val (input, expected) = line.split("->").map { it.trim() }
                input.toLong() to expected
            }
    }

    @Test
    fun `matches golden countdown strings`() {
        for ((seconds, expected) in golden) {
            assertEquals(expected, Countdown.format(seconds.seconds), "for $seconds s")
        }
    }

    @Test
    fun `format from unix starts_at uses nowMillis`() {
        // 2026-12-12 12:00:00 UTC = 1797163200; now = 2026-12-09 12:00:00 UTC.
        val startsAt = 1_797_163_200L
        val now = (startsAt - 3 * 86_400 - (18 * 3_600 + 7 * 60 + 55)) * 1_000
        assertEquals("3 days, 18:07:55", Countdown.format(startsAt, now))
    }

    @Test
    fun `zero or negative starts_at means no countdown`() {
        assertNull(Countdown.format(0, System.currentTimeMillis()))
        assertNull(Countdown.format(-5, System.currentTimeMillis()))
    }

    @Test
    fun `past start clamps to zero`() {
        assertEquals("00:00:00", Countdown.format((-42).seconds))
        assertEquals("00:00:00", Countdown.format(Duration.ZERO))
    }

    @Test
    fun `passed starts_at yields no countdown (stream is live, not a stale zero badge)`() {
        // QA 2026-12-18: a live stream whose scheduled start had passed showed
        // a stale "00:00:00" badge; the starts_at overload must return null so
        // callers fall back to LIVE / 24/7.
        val startsAt = 1_797_163_200L
        assertNull(Countdown.format(startsAt, (startsAt + 1) * 1_000))
        assertNull(Countdown.format(startsAt, startsAt * 1_000))
        // One second before the start still counts down.
        assertEquals("00:00:01", Countdown.format(startsAt, (startsAt - 1) * 1_000))
    }

    @Test
    fun `single day is singular`() {
        assertEquals("1 day, 01:00:00", Countdown.format(90_000.seconds))
    }
}