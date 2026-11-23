package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.util.AccessibilityUtils
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityUtilsTest {

    private val targetPackage = "com.sanketbotre.focusguard"
    private val targetService = "com.sanketbotre.focusguard.engine.FocusGuardService"

    @Test
    fun `isComponentInEnabledServicesSetting returns false when setting string is null or blank`() {
        assertFalse(AccessibilityUtils.isComponentInEnabledServicesSetting(null, targetPackage, targetService))
        assertFalse(AccessibilityUtils.isComponentInEnabledServicesSetting("", targetPackage, targetService))
        assertFalse(AccessibilityUtils.isComponentInEnabledServicesSetting("   ", targetPackage, targetService))
    }

    @Test
    fun `isComponentInEnabledServicesSetting matches full component name`() {
        val setting = "com.sanketbotre.focusguard/com.sanketbotre.focusguard.engine.FocusGuardService"
        val isEnabled = AccessibilityUtils.isComponentInEnabledServicesSetting(
            settingValue = setting,
            packageName = targetPackage,
            serviceClassName = targetService
        )
        assertTrue(isEnabled)
    }

    @Test
    fun `isComponentInEnabledServicesSetting matches shorthand dot component name`() {
        val setting = "com.sanketbotre.focusguard/.engine.FocusGuardService"
        val isEnabled = AccessibilityUtils.isComponentInEnabledServicesSetting(
            settingValue = setting,
            packageName = targetPackage,
            serviceClassName = targetService
        )
        assertTrue(isEnabled)
    }

    @Test
    fun `isComponentInEnabledServicesSetting finds target in multiple enabled services`() {
        val setting = listOf(
            "com.google.android.marvin.talkback/.TalkBackService",
            "com.sanketbotre.focusguard/.engine.FocusGuardService",
            "com.android.switchaccess/.SwitchAccessService"
        ).joinToString(":")

        val isEnabled = AccessibilityUtils.isComponentInEnabledServicesSetting(
            settingValue = setting,
            packageName = targetPackage,
            serviceClassName = targetService
        )
        assertTrue(isEnabled)
    }

    @Test
    fun `isComponentInEnabledServicesSetting finds target when first or last in list`() {
        val settingFirst = "com.sanketbotre.focusguard/.engine.FocusGuardService:com.other.app/.OtherService"
        assertTrue(AccessibilityUtils.isComponentInEnabledServicesSetting(settingFirst, targetPackage, targetService))

        val settingLast = "com.other.app/.OtherService:com.sanketbotre.focusguard/.engine.FocusGuardService"
        assertTrue(AccessibilityUtils.isComponentInEnabledServicesSetting(settingLast, targetPackage, targetService))
    }

    @Test
    fun `isComponentInEnabledServicesSetting returns false for different package or service`() {
        val differentPkg = "com.malicious.fake/.engine.FocusGuardService"
        assertFalse(AccessibilityUtils.isComponentInEnabledServicesSetting(differentPkg, targetPackage, targetService))

        val differentService = "com.sanketbotre.focusguard/.other.SomeOtherService"
        assertFalse(AccessibilityUtils.isComponentInEnabledServicesSetting(differentService, targetPackage, targetService))

        val packagePrefixOverlap = "com.sanketbotre.focusguard.pro/.engine.FocusGuardService"
        assertFalse(AccessibilityUtils.isComponentInEnabledServicesSetting(packagePrefixOverlap, targetPackage, targetService))
    }

    @Test
    fun `isComponentInEnabledServicesSetting handles malformed entries gracefully`() {
        val malformedSetting = ":::invalid/:/invalid:com.sanketbotre.focusguard/:com.sanketbotre.focusguard/.engine.FocusGuardService::"
        assertTrue(AccessibilityUtils.isComponentInEnabledServicesSetting(malformedSetting, targetPackage, targetService))

        assertFalse(AccessibilityUtils.isComponentInEnabledServicesSetting("justastringwithoutslash", targetPackage, targetService))
        assertFalse(AccessibilityUtils.isComponentInEnabledServicesSetting("com.sanketbotre.focusguard/", targetPackage, targetService))
        assertFalse(AccessibilityUtils.isComponentInEnabledServicesSetting("/.engine.FocusGuardService", targetPackage, targetService))
    }
}
