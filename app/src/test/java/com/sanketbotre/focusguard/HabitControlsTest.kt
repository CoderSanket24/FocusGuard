package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.data.DailyAllowanceState
import com.sanketbotre.focusguard.data.FocusSessionState
import com.sanketbotre.focusguard.data.HabitDurationFormatter
import com.sanketbotre.focusguard.data.PauseState
import com.sanketbotre.focusguard.data.ProtectionPolicyResolver
import com.sanketbotre.focusguard.data.StrictLockScope
import com.sanketbotre.focusguard.data.StrictModeConfig
import com.sanketbotre.focusguard.data.StrictPinHelper
import com.sanketbotre.focusguard.data.StrictUnlockMethod
import com.sanketbotre.focusguard.data.StudySchedule
import com.sanketbotre.focusguard.engine.AllowanceSessionTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

class HabitControlsTest {

    @Test
    fun `timed pause honors expiry deadline while indefinite pause stays paused`() {
        val timed = PauseState(isPaused = true, pauseUntilEpochMs = 60_000L)
        assertTrue(timed.isTimed)
        assertTrue(timed.isEffectivelyPaused(59_999L))
        assertFalse(timed.isExpired(59_999L))
        assertEquals(1_000L, timed.remainingMs(59_000L))

        assertTrue(timed.isExpired(60_000L))
        assertFalse(timed.isEffectivelyPaused(60_000L))
        assertEquals(0L, timed.remainingMs(60_000L))

        val indefinite = PauseState(isPaused = true, pauseUntilEpochMs = 0L)
        assertFalse(indefinite.isTimed)
        assertFalse(indefinite.isExpired(Long.MAX_VALUE))
        assertTrue(indefinite.isEffectivelyPaused(1_000_000L))
        assertEquals(0L, indefinite.remainingMs(1_000L))
    }

    @Test
    fun `focus session calculates progress and active window accurately`() {
        val session = FocusSessionState(untilEpochMs = 1_500_000L, durationMinutes = 25)
        assertTrue(session.isActive(0L))
        assertEquals(1f, session.progressFraction(0L), 0.01f)
        assertEquals(0.5f, session.progressFraction(750_000L), 0.01f)
        assertFalse(session.isActive(1_500_000L))
        assertEquals(0f, session.progressFraction(1_500_000L), 0.001f)
    }

    @Test
    fun `strict pin helper validates format, hashes with unique salts, and verifies cleanly`() {
        assertTrue(StrictPinHelper.isValidPinFormat("1234"))
        assertFalse(StrictPinHelper.isValidPinFormat("123"))
        assertFalse(StrictPinHelper.isValidPinFormat("12a4"))

        val salt1 = StrictPinHelper.generateSalt()
        val salt2 = StrictPinHelper.generateSalt()
        assertNotEquals(salt1, salt2)

        val hash1 = StrictPinHelper.hashPin("4829", salt1)
        val hash2 = StrictPinHelper.hashPin("4829", salt2)
        assertNotEquals(hash1, hash2)

        assertTrue(StrictPinHelper.verifyPin("4829", hash1, salt1))
        assertFalse(StrictPinHelper.verifyPin("0000", hash1, salt1))
        assertFalse(StrictPinHelper.verifyPin("4829", hash1, null))
    }

    @Test
    fun `strict mode config respects scope and safe PIN fallback`() {
        val unconfiguredPin = StrictModeConfig(
            enabled = true,
            unlockMethod = StrictUnlockMethod.PIN_LOCK,
            lockScope = StrictLockScope.DURING_ACTIVE_FOCUS,
            pinHash = null,
            pinSalt = null
        )
        assertEquals(StrictUnlockMethod.WAIT_DELAY, unconfiguredPin.effectiveUnlockMethod())
        assertFalse(unconfiguredPin.isCurrentlyEnforced(isBlockingWindowActive = false))
        assertTrue(unconfiguredPin.isCurrentlyEnforced(isBlockingWindowActive = true))

        val alwaysLocked = unconfiguredPin.copy(lockScope = StrictLockScope.ALWAYS)
        assertTrue(alwaysLocked.isCurrentlyEnforced(isBlockingWindowActive = false))
    }

    @Test
    fun `protection policy resolver lets Focus Session override standby and enforce strict zero quota`() {
        val schedule = StudySchedule(
            enabled = true,
            startTime = LocalTime.of(9, 0),
            endTime = LocalTime.of(17, 0),
            activeDays = StudySchedule.ALL_DAYS
        )
        val allowance = DailyAllowanceState(
            dailyLimitMinutes = 10,
            usedMsToday = 120_000L,
            enforceStrictInFocusSession = true
        )
        val eveningTime = LocalDateTime.of(2026, 12, 14, 21, 0)

        // Outside schedule with no Focus Session -> standby, allowance doesn't burn
        val standbyStatus = ProtectionPolicyResolver.resolve(
            pauseState = PauseState(),
            focusSession = FocusSessionState(),
            studySchedule = schedule,
            dailyAllowance = allowance,
            nowEpochMs = 10_000L,
            nowDateTime = eveningTime
        )
        assertFalse(standbyStatus.isWithinSchedule)
        assertFalse(standbyStatus.isBlockingWindowActive)
        assertFalse(standbyStatus.isAllowanceBypassActiveNow)

        // Active Focus Session during evening overrides standby and enforces 0m strict mode
        val focusStatus = ProtectionPolicyResolver.resolve(
            pauseState = PauseState(),
            focusSession = FocusSessionState(untilEpochMs = 600_000L, durationMinutes = 10),
            studySchedule = schedule,
            dailyAllowance = allowance,
            nowEpochMs = 10_000L,
            nowDateTime = eveningTime
        )
        assertTrue(focusStatus.isFocusSessionActive)
        assertTrue(focusStatus.isBlockingWindowActive)
        assertFalse(focusStatus.isAllowanceBypassActiveNow)
        assertEquals(0L, focusStatus.remainingAllowanceMsNow)

        // Inside schedule with no Focus Session -> allowance grants remaining 8m
        val morningTime = LocalDateTime.of(2026, 12, 14, 11, 0)
        val allowanceActiveStatus = ProtectionPolicyResolver.resolve(
            pauseState = PauseState(),
            focusSession = FocusSessionState(),
            studySchedule = schedule,
            dailyAllowance = allowance,
            nowEpochMs = 10_000L,
            nowDateTime = morningTime
        )
        assertTrue(allowanceActiveStatus.isBlockingWindowActive)
        assertTrue(allowanceActiveStatus.isAllowanceBypassActiveNow)
        assertEquals(480_000L, allowanceActiveStatus.remainingAllowanceMsNow)
    }

    @Test
    fun `allowance session tracker clamps sleep gaps and flushes on stop`() {
        val tracker = AllowanceSessionTracker(maxTickDeltaMs = 2_500L)

        // First frame opens session with zero upfront deduction
        assertEquals(0L, tracker.onMatchedFrame("com.google.android.youtube", 1_000L))
        assertTrue(tracker.isActive)

        // Normal 1.5s tick
        assertEquals(1_500L, tracker.onMatchedFrame("com.google.android.youtube", 2_500L))

        // Long gap (e.g. phone slept 10 minutes) is clamped at maxTickDeltaMs
        assertEquals(2_500L, tracker.onMatchedFrame("com.google.android.youtube", 602_500L))

        // Stopping flushes final interval and clears active package
        assertEquals(1_000L, tracker.stopSession(603_500L))
        assertFalse(tracker.isActive)
        assertEquals(0L, tracker.stopSession(605_000L))
    }

    @Test
    fun `duration formatters render countdowns and compact durations cleanly`() {
        assertEquals("05:00", HabitDurationFormatter.formatCountdownMmSs(300_000L))
        assertEquals("00:01", HabitDurationFormatter.formatCountdownMmSs(100L))
        assertEquals("1:05:00", HabitDurationFormatter.formatCountdownMmSs(3_900_000L))

        assertEquals("<1m", HabitDurationFormatter.formatCompactRemaining(25_000L))
        assertEquals("15m", HabitDurationFormatter.formatCompactRemaining(900_000L))
        assertEquals("1h 10m", HabitDurationFormatter.formatCompactRemaining(4_200_000L))
        assertEquals("2m 15s", HabitDurationFormatter.formatSecondsAsDuration(135_000L))
    }
}
