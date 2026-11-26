package com.sanketbotre.focusguard.data

import android.content.Context
import android.content.SharedPreferences
import com.sanketbotre.focusguard.rules.AppRule
import com.sanketbotre.focusguard.rules.RuleRegistry

/**
 * Thin, thread-safe wrapper around [SharedPreferences] that persists per-app toggle states,
 * diagnostic flags, and future FocusGuard configuration.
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

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val PREFS_NAME = "focusguard_prefs"
        const val KEY_DRY_RUN_MODE = "dry_run_mode"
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
