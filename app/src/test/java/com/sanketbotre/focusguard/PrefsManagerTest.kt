package com.sanketbotre.focusguard

import android.content.SharedPreferences
import com.sanketbotre.focusguard.data.PrefsManager
import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures
import com.sanketbotre.focusguard.rules.LinkedInVideoRule
import com.sanketbotre.focusguard.rules.YouTubeShortsRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrefsManagerTest {

    private class FakeSharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()
        private val listeners = mutableSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
            @Suppress("UNCHECKED_CAST")
            return (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        }
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                if (key != null) pending[key] = values?.toSet()
            }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
            override fun clear() = apply { clearAll = true }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) data.clear()
                val changedKeys = mutableListOf<String>()
                for ((k, v) in pending) {
                    if (v == null) {
                        data.remove(k)
                    } else {
                        data[k] = v
                    }
                    changedKeys.add(k)
                }
                for (key in changedKeys) {
                    listeners.toList().forEach { it.onSharedPreferenceChanged(this@FakeSharedPreferences, key) }
                }
            }
        }

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
            if (listener != null) listeners.add(listener)
        }

        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
            if (listener != null) listeners.remove(listener)
        }
    }

    @Test
    fun `defaults enable all supported rules and disable dry-run mode`() {
        val prefsManager = PrefsManager(FakeSharedPreferences())

        assertTrue(prefsManager.isRuleEnabled(YouTubeShortsRule))
        assertTrue(prefsManager.isRuleEnabled(LinkedInVideoRule))
        assertFalse(prefsManager.isDryRunMode())
        assertEquals(
            setOf(TargetAppSignatures.YouTube.PACKAGE_NAME, TargetAppSignatures.LinkedIn.PACKAGE_NAME),
            prefsManager.getEnabledPackages()
        )
    }

    @Test
    fun `toggling rules independently updates enabled packages without affecting other rules`() {
        val prefsManager = PrefsManager(FakeSharedPreferences())

        prefsManager.setRuleEnabled(LinkedInVideoRule, false)

        assertTrue(prefsManager.isRuleEnabled(YouTubeShortsRule))
        assertFalse(prefsManager.isRuleEnabled(LinkedInVideoRule))
        assertTrue(prefsManager.isPackageEnabled(TargetAppSignatures.YouTube.PACKAGE_NAME))
        assertFalse(prefsManager.isPackageEnabled(TargetAppSignatures.LinkedIn.PACKAGE_NAME))
        assertEquals(setOf(TargetAppSignatures.YouTube.PACKAGE_NAME), prefsManager.getEnabledPackages())

        prefsManager.setRuleEnabled(YouTubeShortsRule, false)
        assertTrue(prefsManager.getEnabledPackages().isEmpty())

        prefsManager.setRuleEnabled(LinkedInVideoRule, true)
        assertEquals(setOf(TargetAppSignatures.LinkedIn.PACKAGE_NAME), prefsManager.getEnabledPackages())
    }

    @Test
    fun `unsupported package always reports disabled`() {
        val prefsManager = PrefsManager(FakeSharedPreferences())
        assertFalse(prefsManager.isPackageEnabled("com.android.chrome"))
    }

    @Test
    fun `persists dry-run mode state and notifies registered listeners`() {
        val prefsManager = PrefsManager(FakeSharedPreferences())
        val changedKeys = mutableListOf<String?>()

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            changedKeys.add(key)
        }

        prefsManager.registerListener(listener)
        prefsManager.setRuleEnabled(YouTubeShortsRule, false)
        prefsManager.setDryRunMode(true)

        assertTrue(prefsManager.isDryRunMode())
        assertEquals(listOf(YouTubeShortsRule.prefKey, PrefsManager.KEY_DRY_RUN_MODE), changedKeys)

        prefsManager.unregisterListener(listener)
        prefsManager.setDryRunMode(false)
        assertEquals(2, changedKeys.size)
    }
}
