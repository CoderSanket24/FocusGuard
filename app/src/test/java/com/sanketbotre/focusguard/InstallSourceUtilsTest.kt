package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.util.InstallSourceUtils
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallSourceUtilsTest {

    @Test
    fun `treats null, blank, and adb shell installers as sideloaded`() {
        assertTrue(InstallSourceUtils.isSideloadedInstaller(null))
        assertTrue(InstallSourceUtils.isSideloadedInstaller(""))
        assertTrue(InstallSourceUtils.isSideloadedInstaller("   "))
        assertTrue(InstallSourceUtils.isSideloadedInstaller("com.android.shell"))
        assertTrue(InstallSourceUtils.isSideloadedInstaller("com.google.android.packageinstaller"))
    }

    @Test
    fun `recognizes PhonePe Appstore, Galaxy Store, Play Store, and F-Droid as official stores`() {
        assertFalse(InstallSourceUtils.isSideloadedInstaller("com.phonepe.appstore"))
        assertFalse(InstallSourceUtils.isSideloadedInstaller("com.indusappstore.store"))
        assertFalse(InstallSourceUtils.isSideloadedInstaller("com.sec.android.app.samsungapps"))
        assertFalse(InstallSourceUtils.isSideloadedInstaller("com.android.vending"))
        assertFalse(InstallSourceUtils.isSideloadedInstaller("org.fdroid.fdroid"))
    }
}
