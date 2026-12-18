package st.ppvs.android.domain

import kotlin.math.max
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Countdown formatting for scheduled streams (`ppv-st-research.md` §7):
 * `D days, HH:MM:SS` relative to `starts_at` (unix seconds).
 *
 * Rules:
 * - `starts_at == 0` (or negative) → no countdown; the stream is always-live/unknown.
 * - A start time already in the past → no countdown either: the stream has
 *   started, so callers fall back to their LIVE / 24/7 badge instead of a
 *   stale "00:00:00" (QA 2026-12-18: the live 49ers@Chargers card showed
 *   `00:00:00` because its scheduled start had passed).
 * - Hours/minutes/seconds are zero-padded to two digits; days are not padded.
 */
object Countdown {

    /**
     * Formats [startsAt] (unix seconds) relative to [nowMillis]. Null when
     * there is no known start *or* the start has already passed (the stream
     * is live — a countdown of zero would be a stale artifact, not a fact).
     */
    fun format(startsAt: Long, nowMillis: Long): String? {
        if (startsAt <= 0) return null
        if (nowMillis / 1000 >= startsAt) return null
        val remaining = (startsAt - nowMillis / 1000).seconds
        return format(remaining)
    }

    /** Formats a remaining duration as `D days, HH:MM:SS` (clamped at zero). */
    fun format(remaining: Duration): String {
        val total = max(0L, remaining.inWholeSeconds)
        val days = total / 86_400
        val hours = (total % 86_400) / 3_600
        val minutes = (total % 3_600) / 60
        val seconds = total % 60
        val time = buildString {
            append(hours.toString().padStart(2, '0'))
            append(':')
            append(minutes.toString().padStart(2, '0'))
            append(':')
            append(seconds.toString().padStart(2, '0'))
        }
        // Site format is `D days, HH:MM:SS`; sub-day countdowns are bare `HH:MM:SS`.
        return if (days > 0) "$days ${if (days == 1L) "day" else "days"}, $time" else time
    }
}