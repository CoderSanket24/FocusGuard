package com.sanketbotre.focusguard.data

import android.content.Context
import android.content.SharedPreferences
import com.sanketbotre.focusguard.rules.AppRule
import com.sanketbotre.focusguard.rules.RuleRegistry
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Thin, thread-safe wrapper around [SharedPreferences] that persists per-app toggle states,
 * diagnostic flags, Quick Settings pause state, study-hour schedules, and daily block stats.
 */
class PrefsManager(
    private val prefs: SharedPreferences,
    private val ruleRegistry: RuleRegistry = RuleRegistry
) {

    fun isRuleEnabled(rule: AppRule): Boolean {
        return prefs.getBoolean(rule.prefKey, DEFAULT_RULE_ENABLED)
    }

    fun setRuleEnabled(rule: AppRule, enabled: Boolean) {
        prefs.edit().putBoolean(rule.prefKey, enabled).apply()
    }

    fun isPackageEnabled(packageName: String): Boolean {
        val rule = ruleRegistry.getRuleForPackage(packageName) ?: return false
        return isRuleEnabled(rule)
    }

    fun getEnabledPackages(): Set<String> {
        return ruleRegistry.allRules
            .asSequence()
            .filter { isRuleEnabled(it) }
            .map { it.packageName }
            .toSet()
    }

    fun getAllRuleStates(): Map<String, Boolean> {
        return ruleRegistry.allRules.associate { rule ->
            rule.prefKey to isRuleEnabled(rule)
        }
    }

    fun isDryRunMode(): Boolean {
        return prefs.getBoolean(KEY_DRY_RUN_MODE, false)
    }

    fun setDryRunMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DRY_RUN_MODE, enabled).apply()
    }

    @Synchronized
    fun isProtectionPaused(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return getPauseState(nowEpochMs).isPaused
    }

    @Synchronized
    fun getPauseState(nowEpochMs: Long = System.currentTimeMillis()): PauseState {
        val paused = prefs.getBoolean(KEY_PROTECTION_PAUSED, false)
        val pauseUntil = prefs.getLong(KEY_PAUSE_UNTIL_EPOCH_MS, 0L)
        if (!paused) {
            return PauseState(isPaused = false, pauseUntilEpochMs = 0L)
        }
        val state = PauseState(isPaused = true, pauseUntilEpochMs = pauseUntil)
        if (state.isExpired(nowEpochMs)) {
            prefs.edit()
                .putBoolean(KEY_PROTECTION_PAUSED, false)
                .putLong(KEY_PAUSE_UNTIL_EPOCH_MS, 0L)
                .apply()
            return PauseState(isPaused = false, pauseUntilEpochMs = 0L)
        }
        return state
    }

    @Synchronized
    fun setProtectionPaused(paused: Boolean) {
        prefs.edit()
            .putBoolean(KEY_PROTECTION_PAUSED, paused)
            .putLong(KEY_PAUSE_UNTIL_EPOCH_MS, 0L)
            .apply()
    }

    @Synchronized
    fun pauseForDuration(durationMinutes: Int, nowEpochMs: Long = System.currentTimeMillis()): PauseState {
        if (durationMinutes <= 0) {
            setProtectionPaused(true)
            return PauseState(isPaused = true, pauseUntilEpochMs = 0L)
        }
        val pauseUntil = nowEpochMs + durationMinutes * 60_000L
        prefs.edit()
            .putBoolean(KEY_PROTECTION_PAUSED, true)
            .putLong(KEY_PAUSE_UNTIL_EPOCH_MS, pauseUntil)
            .apply()
        return PauseState(isPaused = true, pauseUntilEpochMs = pauseUntil)
    }

    @Synchronized
    fun resumeProtection() {
        setProtectionPaused(false)
    }

    fun hasAcceptedAccessibilityDisclosure(): Boolean {
        return prefs.getBoolean(KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED, false)
    }

    fun setAccessibilityDisclosureAccepted(accepted: Boolean) {
        prefs.edit().putBoolean(KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED, accepted).apply()
    }

    fun getStudySchedule(): StudySchedule {
        val enabled = prefs.getBoolean(KEY_SCHEDULE_ENABLED, false)
        val startMinutes = prefs.getInt(
            KEY_SCHEDULE_START_MINUTES,
            StudySchedule.DEFAULT_START_HOUR * 60 + StudySchedule.DEFAULT_START_MINUTE
        )
        val endMinutes = prefs.getInt(
            KEY_SCHEDULE_END_MINUTES,
            StudySchedule.DEFAULT_END_HOUR * 60 + StudySchedule.DEFAULT_END_MINUTE
        )
        val storedDays = prefs.getStringSet(KEY_SCHEDULE_DAYS, null)
        val defaultSchedule = StudySchedule()
        return StudySchedule(
            enabled = enabled,
            startTime = StudySchedule.fromMinutesOfDay(startMinutes, defaultSchedule.startTime),
            endTime = StudySchedule.fromMinutesOfDay(endMinutes, defaultSchedule.endTime),
            activeDays = StudySchedule.decodeDays(storedDays)
        )
    }

    fun setScheduleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCHEDULE_ENABLED, enabled).apply()
    }

    fun setScheduleTimes(startTime: LocalTime, endTime: LocalTime) {
        prefs.edit()
            .putInt(KEY_SCHEDULE_START_MINUTES, StudySchedule.toMinutesOfDay(startTime))
            .putInt(KEY_SCHEDULE_END_MINUTES, StudySchedule.toMinutesOfDay(endTime))
            .apply()
    }

    fun setScheduleDays(days: Set<DayOfWeek>) {
        val safeDays = if (days.isEmpty()) StudySchedule.ALL_DAYS else days
        prefs.edit()
            .putStringSet(KEY_SCHEDULE_DAYS, StudySchedule.encodeDays(safeDays))
            .apply()
    }

    @Synchronized
    fun getFocusSessionState(nowEpochMs: Long = System.currentTimeMillis()): FocusSessionState {
        val untilMs = prefs.getLong(KEY_FOCUS_SESSION_UNTIL_EPOCH_MS, 0L)
        val durationMin = prefs.getInt(KEY_FOCUS_SESSION_DURATION_MINUTES, 0)
        if (untilMs <= 0L || nowEpochMs >= untilMs) {
            if (untilMs != 0L || durationMin != 0) {
                prefs.edit()
                    .putLong(KEY_FOCUS_SESSION_UNTIL_EPOCH_MS, 0L)
                    .putInt(KEY_FOCUS_SESSION_DURATION_MINUTES, 0)
                    .apply()
            }
            return FocusSessionState()
        }
        return FocusSessionState(untilEpochMs = untilMs, durationMinutes = durationMin)
    }

    @Synchronized
    fun startFocusSession(durationMinutes: Int, nowEpochMs: Long = System.currentTimeMillis()): FocusSessionState {
        val clampedMinutes = durationMinutes.coerceIn(1, 24 * 60)
        val untilMs = nowEpochMs + clampedMinutes * 60_000L
        prefs.edit()
            .putBoolean(KEY_PROTECTION_PAUSED, false)
            .putLong(KEY_PAUSE_UNTIL_EPOCH_MS, 0L)
            .putLong(KEY_FOCUS_SESSION_UNTIL_EPOCH_MS, untilMs)
            .putInt(KEY_FOCUS_SESSION_DURATION_MINUTES, clampedMinutes)
            .apply()
        return FocusSessionState(untilEpochMs = untilMs, durationMinutes = clampedMinutes)
    }

    @Synchronized
    fun stopFocusSession() {
        prefs.edit()
            .putLong(KEY_FOCUS_SESSION_UNTIL_EPOCH_MS, 0L)
            .putInt(KEY_FOCUS_SESSION_DURATION_MINUTES, 0)
            .apply()
    }

    @Synchronized
    fun getStrictModeConfig(): StrictModeConfig {
        val enabled = prefs.getBoolean(KEY_STRICT_ENABLED, false)
        val methodName = prefs.getString(KEY_STRICT_UNLOCK_METHOD, null)
        val scopeName = prefs.getString(KEY_STRICT_LOCK_SCOPE, null)
        val unlockMethod = methodName
            ?.let { runCatching { StrictUnlockMethod.valueOf(it) }.getOrNull() }
            ?: StrictUnlockMethod.WAIT_DELAY
        val lockScope = scopeName
            ?.let { runCatching { StrictLockScope.valueOf(it) }.getOrNull() }
            ?: StrictLockScope.DURING_ACTIVE_FOCUS
        return StrictModeConfig(
            enabled = enabled,
            unlockMethod = unlockMethod,
            lockScope = lockScope,
            pinHash = prefs.getString(KEY_STRICT_PIN_HASH, null),
            pinSalt = prefs.getString(KEY_STRICT_PIN_SALT, null)
        )
    }

    @Synchronized
    fun setStrictModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STRICT_ENABLED, enabled).apply()
    }

    @Synchronized
    fun setStrictUnlockMethod(method: StrictUnlockMethod) {
        prefs.edit().putString(KEY_STRICT_UNLOCK_METHOD, method.name).apply()
    }

    @Synchronized
    fun setStrictLockScope(scope: StrictLockScope) {
        prefs.edit().putString(KEY_STRICT_LOCK_SCOPE, scope.name).apply()
    }

    @Synchronized
    fun setStrictPin(pin: String) {
        require(StrictPinHelper.isValidPinFormat(pin)) { "PIN must be exactly 4 digits" }
        val salt = StrictPinHelper.generateSalt()
        val hash = StrictPinHelper.hashPin(pin, salt)
        prefs.edit()
            .putString(KEY_STRICT_PIN_SALT, salt)
            .putString(KEY_STRICT_PIN_HASH, hash)
            .putString(KEY_STRICT_UNLOCK_METHOD, StrictUnlockMethod.PIN_LOCK.name)
            .apply()
    }

    @Synchronized
    fun verifyStrictPin(pin: String): Boolean {
        val config = getStrictModeConfig()
        return StrictPinHelper.verifyPin(pin, config.pinHash, config.pinSalt)
    }

    @Synchronized
    fun clearStrictPin() {
        prefs.edit()
            .remove(KEY_STRICT_PIN_HASH)
            .remove(KEY_STRICT_PIN_SALT)
            .putString(KEY_STRICT_UNLOCK_METHOD, StrictUnlockMethod.WAIT_DELAY.name)
            .apply()
    }

    @Synchronized
    fun getDailyAllowanceLimitMinutes(): Int {
        return prefs.getInt(KEY_DAILY_ALLOWANCE_MINUTES, 0).coerceAtLeast(0)
    }

    @Synchronized
    fun setDailyAllowanceLimitMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_DAILY_ALLOWANCE_MINUTES, minutes.coerceAtLeast(0)).apply()
    }

    @Synchronized
    fun isStrictInFocusSession(): Boolean {
        return prefs.getBoolean(KEY_ALLOWANCE_STRICT_IN_FOCUS, true)
    }

    @Synchronized
    fun setStrictInFocusSession(strict: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOWANCE_STRICT_IN_FOCUS, strict).apply()
    }

    @Synchronized
    fun getAllowanceUsedMs(today: LocalDate = LocalDate.now()): Long {
        val storedDate = prefs.getString(KEY_ALLOWANCE_USED_DATE, null)
        return if (storedDate == today.toString()) {
            prefs.getLong(KEY_ALLOWANCE_USED_MS, 0L).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    @Synchronized
    fun getDailyAllowanceState(today: LocalDate = LocalDate.now()): DailyAllowanceState {
        return DailyAllowanceState(
            dailyLimitMinutes = getDailyAllowanceLimitMinutes(),
            usedMsToday = getAllowanceUsedMs(today),
            enforceStrictInFocusSession = isStrictInFocusSession()
        )
    }

    @Synchronized
    fun addAllowanceUsageMs(deltaMs: Long, today: LocalDate = LocalDate.now()): DailyAllowanceState {
        val safeDelta = deltaMs.coerceAtLeast(0L)
        val limitMinutes = getDailyAllowanceLimitMinutes()
        val limitMs = limitMinutes * 60_000L
        val currentUsed = getAllowanceUsedMs(today)
        val updatedUsed = if (limitMs > 0L) {
            (currentUsed + safeDelta).coerceAtMost(limitMs)
        } else {
            currentUsed + safeDelta
        }
        prefs.edit()
            .putString(KEY_ALLOWANCE_USED_DATE, today.toString())
            .putLong(KEY_ALLOWANCE_USED_MS, updatedUsed)
            .apply()
        return DailyAllowanceState(
            dailyLimitMinutes = limitMinutes,
            usedMsToday = updatedUsed,
            enforceStrictInFocusSession = isStrictInFocusSession()
        )
    }

    @Synchronized
    fun resetAllowanceUsage(today: LocalDate = LocalDate.now()) {
        prefs.edit()
            .putString(KEY_ALLOWANCE_USED_DATE, today.toString())
            .putLong(KEY_ALLOWANCE_USED_MS, 0L)
            .apply()
    }

    fun getEffectiveProtectionStatus(
        nowEpochMs: Long = System.currentTimeMillis(),
        nowDateTime: LocalDateTime = LocalDateTime.now()
    ): EffectiveProtectionStatus {
        return ProtectionPolicyResolver.resolve(
            pauseState = getPauseState(nowEpochMs),
            focusSession = getFocusSessionState(nowEpochMs),
            studySchedule = getStudySchedule(),
            dailyAllowance = getDailyAllowanceState(nowDateTime.toLocalDate()),
            nowEpochMs = nowEpochMs,
            nowDateTime = nowDateTime
        )
    }

    @Synchronized
    fun getDailyBlocksCount(today: LocalDate = LocalDate.now()): Int {
        val storedDate = prefs.getString(KEY_DAILY_BLOCKS_DATE, null)
        return if (storedDate == today.toString()) {
            prefs.getInt(KEY_DAILY_BLOCKS_COUNT, 0).coerceAtLeast(0)
        } else {
            0
        }
    }

    @Synchronized
    fun getTotalBlocksCount(): Int {
        return prefs.getInt(KEY_TOTAL_BLOCKS_COUNT, 0).coerceAtLeast(0)
    }

    @Synchronized
    fun getAppBlocksCount(packageName: String): Int {
        return prefs.getInt("$KEY_PREFIX_APP_BLOCKS$packageName", 0).coerceAtLeast(0)
    }

    @Synchronized
    fun getAllAppBlockCounts(): Map<String, Int> {
        return ruleRegistry.allRules.associate { rule ->
            rule.packageName to getAppBlocksCount(rule.packageName)
        }
    }

    /**
     * Atomically increments today's block counter (rolling over cleanly at midnight),
     * the all-time block counter, and optionally the per-app counter. Returns updated daily count.
     */
    @Synchronized
    fun recordBlockPrevented(
        today: LocalDate = LocalDate.now(),
        packageName: String? = null
    ): Int {
        val todayIso = today.toString()
        val currentDaily = getDailyBlocksCount(today)
        val newDaily = currentDaily + 1
        val newTotal = getTotalBlocksCount() + 1

        val editor = prefs.edit()
            .putString(KEY_DAILY_BLOCKS_DATE, todayIso)
            .putInt(KEY_DAILY_BLOCKS_COUNT, newDaily)
            .putInt(KEY_TOTAL_BLOCKS_COUNT, newTotal)

        if (!packageName.isNullOrBlank()) {
            val newAppCount = getAppBlocksCount(packageName) + 1
            editor.putInt("$KEY_PREFIX_APP_BLOCKS$packageName", newAppCount)
        }

        editor.apply()
        return newDaily
    }

    @Synchronized
    fun resetDailyBlocksCount(today: LocalDate = LocalDate.now()) {
        prefs.edit()
            .putString(KEY_DAILY_BLOCKS_DATE, today.toString())
            .putInt(KEY_DAILY_BLOCKS_COUNT, 0)
            .apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val PREFS_NAME = "focusguard_prefs"
        const val KEY_DRY_RUN_MODE = "dry_run_mode"
        const val KEY_PROTECTION_PAUSED = "protection_paused"
        const val KEY_PAUSE_UNTIL_EPOCH_MS = "pause_until_epoch_ms"
        const val KEY_SCHEDULE_ENABLED = "schedule_enabled"
        const val KEY_SCHEDULE_START_MINUTES = "schedule_start_minutes"
        const val KEY_SCHEDULE_END_MINUTES = "schedule_end_minutes"
        const val KEY_SCHEDULE_DAYS = "schedule_active_days"
        const val KEY_FOCUS_SESSION_UNTIL_EPOCH_MS = "focus_session_until_epoch_ms"
        const val KEY_FOCUS_SESSION_DURATION_MINUTES = "focus_session_duration_minutes"
        const val KEY_STRICT_ENABLED = "strict_mode_enabled"
        const val KEY_STRICT_UNLOCK_METHOD = "strict_unlock_method"
        const val KEY_STRICT_LOCK_SCOPE = "strict_lock_scope"
        const val KEY_STRICT_PIN_HASH = "strict_pin_hash"
        const val KEY_STRICT_PIN_SALT = "strict_pin_salt"
        const val KEY_DAILY_ALLOWANCE_MINUTES = "daily_allowance_minutes"
        const val KEY_ALLOWANCE_USED_MS = "allowance_used_ms"
        const val KEY_ALLOWANCE_USED_DATE = "allowance_used_date"
        const val KEY_ALLOWANCE_STRICT_IN_FOCUS = "allowance_strict_in_focus"
        const val KEY_DAILY_BLOCKS_COUNT = "daily_blocks_count"
        const val KEY_DAILY_BLOCKS_DATE = "daily_blocks_date"
        const val KEY_TOTAL_BLOCKS_COUNT = "total_blocks_count"
        const val KEY_PREFIX_APP_BLOCKS = "app_blocks_count_"
        const val KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED = "accessibility_disclosure_accepted"
        const val DEFAULT_RULE_ENABLED = true

        @Volatile
        private var instance: PrefsManager? = null

        fun getInstance(context: Context): PrefsManager {
            return instance ?: synchronized(this) {
                instance ?: PrefsManager(
                    prefs = context.applicationContext.getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE
                    )
                ).also { instance = it }
            }
        }
    }
}
