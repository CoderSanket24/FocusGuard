package com.sanketbotre.focusguard.data

import android.content.Context
import android.content.SharedPreferences
import com.sanketbotre.focusguard.rules.AppRule
import com.sanketbotre.focusguard.rules.RuleRegistry
import java.time.LocalDate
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

    fun isProtectionPaused(): Boolean {
        return prefs.getBoolean(KEY_PROTECTION_PAUSED, false)
    }

    fun setProtectionPaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_PROTECTION_PAUSED, paused).apply()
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
        val defaultSchedule = StudySchedule()
        return StudySchedule(
            enabled = enabled,
            startTime = StudySchedule.fromMinutesOfDay(startMinutes, defaultSchedule.startTime),
            endTime = StudySchedule.fromMinutesOfDay(endMinutes, defaultSchedule.endTime)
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
        const val KEY_SCHEDULE_ENABLED = "schedule_enabled"
        const val KEY_SCHEDULE_START_MINUTES = "schedule_start_minutes"
        const val KEY_SCHEDULE_END_MINUTES = "schedule_end_minutes"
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
