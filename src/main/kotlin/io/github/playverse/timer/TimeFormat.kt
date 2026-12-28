package io.github.playverse.timer

import io.github.playverse.timer.api.TimerType
import java.time.Duration

internal object TimeFormat {

    private val PATTERN = Regex("(-?)(?:(\\d{1,6})h)?(?:(\\d{1,6})m)?(?:(\\d{1,6})s?)?")

    /** Countdowns round up, so that they show zero only once they are over. */
    fun seconds(type: TimerType, durationMillis: Long, elapsedMillis: Long): Long =
        if (type == TimerType.STOPWATCH) elapsedMillis / 1000 else ((durationMillis - elapsedMillis).coerceAtLeast(0) + 999) / 1000

    fun format(seconds: Long): String {
        val minutes = seconds / 60 % 60
        return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, minutes, seconds % 60) else "%d:%02d".format(minutes, seconds % 60)
    }

    /** Reads times such as `90`, `1m30s` or `-30s`. */
    fun parse(text: String): Duration? {
        val (sign, hours, minutes, seconds) = PATTERN.matchEntire(text)?.destructured ?: return null
        if (hours.isEmpty() && minutes.isEmpty() && seconds.isEmpty()) return null
        val total = (hours.toLongOrNull() ?: 0) * 3600 + (minutes.toLongOrNull() ?: 0) * 60 + (seconds.toLongOrNull() ?: 0)
        return Duration.ofSeconds(if (sign.isEmpty()) total else -total)
    }
}
