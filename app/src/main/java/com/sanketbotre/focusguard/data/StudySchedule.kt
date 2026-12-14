package com.sanketbotre.focusguard.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Represents an optional recurring focus window during which short-form blocking is enforced.
 * Supports daytime ranges (e.g. 09:00-17:00), overnight ranges (e.g. 22:00-06:00),
 * and day-of-week filtering (e.g. Weekdays, Weekends, or custom days).
 */
data class StudySchedule(
    val enabled: Boolean = false,
    val startTime: LocalTime = LocalTime.of(DEFAULT_START_HOUR, DEFAULT_START_MINUTE),
    val endTime: LocalTime = LocalTime.of(DEFAULT_END_HOUR, DEFAULT_END_MINUTE),
    val activeDays: Set<DayOfWeek> = ALL_DAYS
) {
    val isOvernight: Boolean
        get() = startTime.isAfter(endTime)

    val isDaily: Boolean
        get() = activeDays == ALL_DAYS

    val isWeekdaysOnly: Boolean
        get() = activeDays == WEEKDAYS

    val isWeekendsOnly: Boolean
        get() = activeDays == WEEKENDS

    /**
     * Convenience overload evaluating against the current calendar day at [now].
     */
    fun isBlockingAllowed(now: LocalTime): Boolean {
        return isBlockingAllowed(LocalDateTime.of(LocalDate.now(), now))
    }

    /**
     * Returns true if blocking should be enforced at [dateTime].
     * Always returns true when scheduling is disabled.
     *
     * For overnight ranges (e.g. 22:00-06:00 on Mon-Fri), the morning carry-over
     * between 00:00 and [endTime] checks whether the previous day was active.
     */
    fun isBlockingAllowed(dateTime: LocalDateTime): Boolean {
        if (!enabled) return true
        if (activeDays.isEmpty()) return false

        val now = dateTime.toLocalTime()
        val today = dateTime.dayOfWeek

        if (startTime == endTime) {
            return today in activeDays
        }

        if (startTime.isBefore(endTime)) {
            val inTimeWindow = !now.isBefore(startTime) && now.isBefore(endTime)
            return inTimeWindow && today in activeDays
        }

        return when {
            !now.isBefore(startTime) -> today in activeDays
            now.isBefore(endTime) -> dateTime.toLocalDate().minusDays(1).dayOfWeek in activeDays
            else -> false
        }
    }

    fun formatWindow(): String {
        val startStr = startTime.format(DISPLAY_FORMATTER)
        val endStr = endTime.format(DISPLAY_FORMATTER)
        val base = if (isOvernight) "$startStr – $endStr (overnight)" else "$startStr – $endStr"
        return if (isDaily) base else "$base • ${formatDaysSummary()}"
    }

    fun formatDaysSummary(): String {
        return when {
            activeDays.isEmpty() -> "No days selected"
            isDaily -> "Every day"
            isWeekdaysOnly -> "Weekdays (Mon–Fri)"
            isWeekendsOnly -> "Weekends (Sat–Sun)"
            else -> DayOfWeek.entries
                .filter { it in activeDays }
                .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
        }
    }

    companion object {
        const val DEFAULT_START_HOUR = 9
        const val DEFAULT_START_MINUTE = 0
        const val DEFAULT_END_HOUR = 17
        const val DEFAULT_END_MINUTE = 0
        const val MINUTES_PER_DAY = 24 * 60

        val ALL_DAYS: Set<DayOfWeek> = DayOfWeek.entries.toSet()
        val WEEKDAYS: Set<DayOfWeek> = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY
        )
        val WEEKENDS: Set<DayOfWeek> = setOf(
            DayOfWeek.SATURDAY,
            DayOfWeek.SUNDAY
        )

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

        fun encodeDays(days: Set<DayOfWeek>): Set<String> = days.map { it.name }.toSet()

        fun decodeDays(stored: Set<String>?): Set<DayOfWeek> {
            if (stored == null) return ALL_DAYS
            val parsed = stored.mapNotNull { name ->
                runCatching { DayOfWeek.valueOf(name) }.getOrNull()
            }.toSet()
            return if (parsed.isEmpty()) ALL_DAYS else parsed
        }
    }
}
