package com.sanketbotre.focusguard.data

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Represents an optional daily focus window during which short-form blocking is enforced.
 * Supports both daytime ranges (e.g. 09:00-17:00) and overnight ranges (e.g. 22:00-06:00).
 */
data class StudySchedule(
    val enabled: Boolean = false,
    val startTime: LocalTime = LocalTime.of(DEFAULT_START_HOUR, DEFAULT_START_MINUTE),
    val endTime: LocalTime = LocalTime.of(DEFAULT_END_HOUR, DEFAULT_END_MINUTE)
) {
    val isOvernight: Boolean
        get() = startTime.isAfter(endTime)

    /**
     * Returns true if blocking should be enforced at [now].
     * Always returns true when scheduling is disabled or startTime == endTime (24-hour window).
     */
    fun isBlockingAllowed(now: LocalTime): Boolean {
        if (!enabled) return true
        if (startTime == endTime) return true

        return if (startTime.isBefore(endTime)) {
            !now.isBefore(startTime) && now.isBefore(endTime)
        } else {
            !now.isBefore(startTime) || now.isBefore(endTime)
        }
    }

    fun formatWindow(): String {
        val startStr = startTime.format(DISPLAY_FORMATTER)
        val endStr = endTime.format(DISPLAY_FORMATTER)
        return if (isOvernight) "$startStr – $endStr (overnight)" else "$startStr – $endStr"
    }

    companion object {
        const val DEFAULT_START_HOUR = 9
        const val DEFAULT_START_MINUTE = 0
        const val DEFAULT_END_HOUR = 17
        const val DEFAULT_END_MINUTE = 0
        const val MINUTES_PER_DAY = 24 * 60

        private val DISPLAY_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

        fun fromMinutesOfDay(minutes: Int, fallback: LocalTime): LocalTime {
            return if (minutes in 0 until MINUTES_PER_DAY) {
                LocalTime.of(minutes / 60, minutes % 60)
            } else {
                fallback
            }
        }

        fun toMinutesOfDay(time: LocalTime): Int = time.hour * 60 + time.minute
    }
}
