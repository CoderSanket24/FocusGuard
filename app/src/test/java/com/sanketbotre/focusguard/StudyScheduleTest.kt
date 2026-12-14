package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.data.StudySchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

class StudyScheduleTest {

    @Test
    fun `disabled schedule always allows blocking regardless of time`() {
        val schedule = StudySchedule(
            enabled = false,
            startTime = LocalTime.of(9, 0),
            endTime = LocalTime.of(17, 0)
        )

        assertTrue(schedule.isBlockingAllowed(LocalTime.of(0, 0)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(12, 0)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(23, 59)))
    }

    @Test
    fun `daytime schedule enforces half-open start inclusive and end exclusive`() {
        val schedule = StudySchedule(
            enabled = true,
            startTime = LocalTime.of(9, 0),
            endTime = LocalTime.of(17, 0)
        )

        assertFalse(schedule.isOvernight)
        assertFalse(schedule.isBlockingAllowed(LocalTime.of(8, 59)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(9, 0)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(13, 30)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(16, 59, 59)))
        assertFalse(schedule.isBlockingAllowed(LocalTime.of(17, 0)))
        assertFalse(schedule.isBlockingAllowed(LocalTime.of(22, 0)))
    }

    @Test
    fun `overnight schedule handles midnight wraparound cleanly`() {
        val schedule = StudySchedule(
            enabled = true,
            startTime = LocalTime.of(22, 0),
            endTime = LocalTime.of(6, 0)
        )

        assertTrue(schedule.isOvernight)
        assertFalse(schedule.isBlockingAllowed(LocalTime.of(21, 59)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(22, 0)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(23, 59)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(0, 0)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(5, 59)))
        assertFalse(schedule.isBlockingAllowed(LocalTime.of(6, 0)))
        assertFalse(schedule.isBlockingAllowed(LocalTime.of(14, 0)))
    }

    @Test
    fun `equal start and end times behave as 24-hour active focus window`() {
        val schedule = StudySchedule(
            enabled = true,
            startTime = LocalTime.of(8, 30),
            endTime = LocalTime.of(8, 30)
        )

        assertTrue(schedule.isBlockingAllowed(LocalTime.of(8, 30)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(23, 0)))
        assertTrue(schedule.isBlockingAllowed(LocalTime.of(3, 0)))
    }

    @Test
    fun `minutes-of-day helpers convert and handle out-of-range inputs safely`() {
        val time = LocalTime.of(14, 45)
        val minutes = StudySchedule.toMinutesOfDay(time)
        assertEquals(14 * 60 + 45, minutes)
        assertEquals(time, StudySchedule.fromMinutesOfDay(minutes, LocalTime.NOON))

        assertEquals(LocalTime.NOON, StudySchedule.fromMinutesOfDay(-1, LocalTime.NOON))
        assertEquals(LocalTime.NOON, StudySchedule.fromMinutesOfDay(1440, LocalTime.NOON))
    }

    @Test
    fun `weekday and overnight schedules handle active day carry-over accurately`() {
        val schedule = StudySchedule(
            enabled = true,
            startTime = LocalTime.of(22, 0),
            endTime = LocalTime.of(6, 0),
            activeDays = StudySchedule.WEEKDAYS
        )

        // Friday 2026-12-11 22:30 -> Friday night is a weekday start -> allowed
        assertTrue(schedule.isBlockingAllowed(LocalDateTime.of(2026, 12, 11, 22, 30)))
        // Saturday 2026-12-12 02:00 -> carries over from Friday night -> allowed
        assertTrue(schedule.isBlockingAllowed(LocalDateTime.of(2026, 12, 12, 2, 0)))
        // Saturday 2026-12-12 22:30 -> Saturday night not in WEEKDAYS -> not allowed
        assertFalse(schedule.isBlockingAllowed(LocalDateTime.of(2026, 12, 12, 22, 30)))
        // Sunday 2026-12-13 02:00 -> carries over from Saturday night (inactive) -> not allowed
        assertFalse(schedule.isBlockingAllowed(LocalDateTime.of(2026, 12, 13, 2, 0)))
        // Monday 2026-12-14 02:00 -> carries over from Sunday night (inactive) -> not allowed
        assertFalse(schedule.isBlockingAllowed(LocalDateTime.of(2026, 12, 14, 2, 0)))
        // Monday 2026-12-14 22:00 -> Monday night starts -> allowed
        assertTrue(schedule.isBlockingAllowed(LocalDateTime.of(2026, 12, 14, 22, 0)))
    }

    @Test
    fun `day encoding decodes cleanly and formats day summaries`() {
        val weekdays = StudySchedule(activeDays = StudySchedule.WEEKDAYS)
        assertEquals("Weekdays (Mon–Fri)", weekdays.formatDaysSummary())

        val encoded = StudySchedule.encodeDays(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), StudySchedule.decodeDays(encoded))
        assertEquals(StudySchedule.ALL_DAYS, StudySchedule.decodeDays(null))
    }
}
