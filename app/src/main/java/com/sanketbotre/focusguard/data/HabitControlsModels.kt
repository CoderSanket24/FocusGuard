package com.sanketbotre.focusguard.data

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDateTime
import kotlin.math.ceil

/**
 * Timed or indefinite protection pause state.
 * When [pauseUntilEpochMs] <= 0 while [isPaused] is true, pause stays active until resumed.
 */
data class PauseState(
    val isPaused: Boolean = false,
    val pauseUntilEpochMs: Long = 0L
) {
    val isTimed: Boolean
        get() = isPaused && pauseUntilEpochMs > 0L

    fun isExpired(nowEpochMs: Long): Boolean {
        return isPaused && pauseUntilEpochMs > 0L && nowEpochMs >= pauseUntilEpochMs
    }

    fun isEffectivelyPaused(nowEpochMs: Long): Boolean {
        return isPaused && (pauseUntilEpochMs <= 0L || nowEpochMs < pauseUntilEpochMs)
    }

    fun remainingMs(nowEpochMs: Long): Long {
        if (!isEffectivelyPaused(nowEpochMs) || pauseUntilEpochMs <= 0L) return 0L
        return (pauseUntilEpochMs - nowEpochMs).coerceAtLeast(0L)
    }
}

/**
 * Active one-tap Deep Focus session (Pomodoro / Focus Timer).
 * Forces blocking active regardless of scheduled standby hours until [untilEpochMs].
 */
data class FocusSessionState(
    val untilEpochMs: Long = 0L,
    val durationMinutes: Int = 0
) {
    fun isActive(nowEpochMs: Long): Boolean = untilEpochMs > nowEpochMs

    fun remainingMs(nowEpochMs: Long): Long = (untilEpochMs - nowEpochMs).coerceAtLeast(0L)

    fun progressFraction(nowEpochMs: Long): Float {
        if (!isActive(nowEpochMs) || durationMinutes <= 0) return 0f
        val totalMs = durationMinutes * 60_000L
        if (totalMs <= 0L) return 0f
        return (remainingMs(nowEpochMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    }
}

enum class StrictUnlockMethod(val label: String) {
    WAIT_DELAY("15s Mindful Wait"),
    PIN_LOCK("4-Digit PIN")
}

enum class StrictLockScope(val label: String) {
    DURING_ACTIVE_FOCUS("During Focus & Schedule"),
    ALWAYS("Always Locked")
}

/**
 * Configuration for Strict Mode (Anti-Impulse Lock), guarding actions that weaken protection.
 */
data class StrictModeConfig(
    val enabled: Boolean = false,
    val unlockMethod: StrictUnlockMethod = StrictUnlockMethod.WAIT_DELAY,
    val lockScope: StrictLockScope = StrictLockScope.DURING_ACTIVE_FOCUS,
    val pinHash: String? = null,
    val pinSalt: String? = null
) {
    val hasPinConfigured: Boolean
        get() = !pinHash.isNullOrBlank() && !pinSalt.isNullOrBlank()

    fun effectiveUnlockMethod(): StrictUnlockMethod {
        return if (unlockMethod == StrictUnlockMethod.PIN_LOCK && !hasPinConfigured) {
            StrictUnlockMethod.WAIT_DELAY
        } else {
            unlockMethod
        }
    }

    fun isCurrentlyEnforced(isBlockingWindowActive: Boolean): Boolean {
        if (!enabled) return false
        return when (lockScope) {
            StrictLockScope.ALWAYS -> true
            StrictLockScope.DURING_ACTIVE_FOCUS -> isBlockingWindowActive
        }
    }

    companion object {
        const val MINDFUL_WAIT_SECONDS = 15
        const val EMERGENCY_FORGOT_PIN_WAIT_SECONDS = 60
    }
}

/**
 * Salted SHA-256 hashing for local 4-digit Strict Mode PINs with zero external storage.
 */
object StrictPinHelper {
    private val secureRandom = SecureRandom()

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length == PIN_LENGTH && pin.all { it.isDigit() }
    }

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, expectedHash: String?, salt: String?): Boolean {
        if (!isValidPinFormat(pin) || expectedHash.isNullOrBlank() || salt.isNullOrBlank()) {
            return false
        }
        val actual = hashPin(pin, salt).toByteArray(Charsets.UTF_8)
        val expected = expectedHash.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(actual, expected)
    }

    const val PIN_LENGTH = 4
}

/**
 * Daily mindful quota configuration and consumption state.
 * [dailyLimitMinutes] == 0 enforces strict zero-tolerance blocking.
 */
data class DailyAllowanceState(
    val dailyLimitMinutes: Int = 0,
    val usedMsToday: Long = 0L,
    val enforceStrictInFocusSession: Boolean = true
) {
    val isEnabled: Boolean
        get() = dailyLimitMinutes > 0

    val limitMs: Long
        get() = dailyLimitMinutes.coerceAtLeast(0) * 60_000L

    fun remainingMs(): Long {
        if (!isEnabled) return 0L
        return (limitMs - usedMsToday.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun hasRemainingQuota(): Boolean = isEnabled && remainingMs() > 0L

    fun shouldBypassBlockingNow(isFocusSessionActive: Boolean): Boolean {
        if (!hasRemainingQuota()) return false
        if (enforceStrictInFocusSession && isFocusSessionActive) return false
        return true
    }

    fun remainingQuotaIfActive(isFocusSessionActive: Boolean): Long {
        return if (shouldBypassBlockingNow(isFocusSessionActive)) remainingMs() else 0L
    }

    fun progressFractionUsed(): Float {
        if (!isEnabled || limitMs <= 0L) return 0f
        return (usedMsToday.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
    }

    companion object {
        val PRESET_MINUTES: List<Int> = listOf(0, 5, 10, 15, 30)
    }
}

/**
 * Combined runtime status evaluated consistently by the AccessibilityService, Quick Settings tile,
 * and dashboard UI.
 */
data class EffectiveProtectionStatus(
    val isEffectivelyPaused: Boolean,
    val pauseRemainingMs: Long,
    val isFocusSessionActive: Boolean,
    val focusSessionRemainingMs: Long,
    val isWithinSchedule: Boolean,
    val isBlockingWindowActive: Boolean,
    val isAllowanceBypassActiveNow: Boolean,
    val remainingAllowanceMsNow: Long
)

object ProtectionPolicyResolver {
    fun resolve(
        pauseState: PauseState,
        focusSession: FocusSessionState,
        studySchedule: StudySchedule,
        dailyAllowance: DailyAllowanceState,
        nowEpochMs: Long,
        nowDateTime: LocalDateTime
    ): EffectiveProtectionStatus {
        val effectivelyPaused = pauseState.isEffectivelyPaused(nowEpochMs)
        val pauseRemainingMs = pauseState.remainingMs(nowEpochMs)
        val focusActive = focusSession.isActive(nowEpochMs)
        val focusRemainingMs = focusSession.remainingMs(nowEpochMs)
        val withinSchedule = studySchedule.isBlockingAllowed(nowDateTime)

        val blockingWindowActive = !effectivelyPaused && (focusActive || withinSchedule)
        val remainingNow = if (blockingWindowActive) {
            dailyAllowance.remainingQuotaIfActive(focusActive)
        } else {
            0L
        }

        return EffectiveProtectionStatus(
            isEffectivelyPaused = effectivelyPaused,
            pauseRemainingMs = pauseRemainingMs,
            isFocusSessionActive = focusActive,
            focusSessionRemainingMs = focusRemainingMs,
            isWithinSchedule = withinSchedule,
            isBlockingWindowActive = blockingWindowActive,
            isAllowanceBypassActiveNow = remainingNow > 0L,
            remainingAllowanceMsNow = remainingNow
        )
    }
}

object HabitDurationFormatter {
    fun formatCountdownMmSs(remainingMs: Long): String {
        val totalSeconds = ceil(remainingMs.coerceAtLeast(0L) / 1000.0).toLong()
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun formatCompactRemaining(remainingMs: Long): String {
        val clamped = remainingMs.coerceAtLeast(0L)
        if (clamped == 0L) return "0m"
        val totalMinutes = ceil(clamped / 60_000.0).toLong()
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            clamped < 60_000L -> "<1m"
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            else -> "${totalMinutes}m"
        }
    }

    fun formatSecondsAsDuration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return when {
            minutes > 0L && seconds > 0L -> "${minutes}m ${seconds}s"
            minutes > 0L -> "${minutes}m"
            else -> "${seconds}s"
        }
    }
}
