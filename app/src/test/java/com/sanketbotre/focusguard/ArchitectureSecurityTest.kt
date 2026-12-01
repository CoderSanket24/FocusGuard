package com.sanketbotre.focusguard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArchitectureSecurityTest {

    @Test
    fun `manifest strictly enforces privacy without INTERNET permission`() {
        val manifestFile = File("src/main/AndroidManifest.xml")
        assertTrue("AndroidManifest.xml must exist", manifestFile.exists())
        val content = manifestFile.readText()

        assertFalse(
            "Security violation: FocusGuard must NEVER request INTERNET permission",
            content.contains("android.permission.INTERNET")
        )
    }

    @Test
    fun `manifest binds FocusGuardService with BIND_ACCESSIBILITY_SERVICE`() {
        val manifestFile = File("src/main/AndroidManifest.xml")
        val content = manifestFile.readText()

        assertTrue(
            "FocusGuardService must be declared in AndroidManifest.xml",
            content.contains(".engine.FocusGuardService")
        )
        assertTrue(
            "Service must require BIND_ACCESSIBILITY_SERVICE permission",
            content.contains("android.permission.BIND_ACCESSIBILITY_SERVICE")
        )
        assertTrue(
            "Service must declare accessibilityservice meta-data",
            content.contains("android.accessibilityservice")
        )
    }

    @Test
    fun `manifest declares battery optimization exemption permission`() {
        val manifestFile = File("src/main/AndroidManifest.xml")
        val content = manifestFile.readText()

        assertTrue(
            "Manifest must declare REQUEST_IGNORE_BATTERY_OPTIMIZATIONS for background stability",
            content.contains("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS")
        )
    }

    @Test
    fun `manifest binds FocusGuardTileService with BIND_QUICK_SETTINGS_TILE`() {
        val manifestFile = File("src/main/AndroidManifest.xml")
        val content = manifestFile.readText()

        assertTrue(
            "FocusGuardTileService must be declared in AndroidManifest.xml",
            content.contains(".tile.FocusGuardTileService")
        )
        assertTrue(
            "Quick Settings tile must require BIND_QUICK_SETTINGS_TILE",
            content.contains("android.permission.BIND_QUICK_SETTINGS_TILE")
        )
        assertTrue(
            "Quick Settings tile must expose QS_TILE action",
            content.contains("android.service.quicksettings.action.QS_TILE")
        )
    }

    @Test
    fun `accessibility config xml has correct event types and window content retrieval`() {
        val configFile = File("src/main/res/xml/accessibility_service_config.xml")
        assertTrue("accessibility_service_config.xml must exist", configFile.exists())
        val content = configFile.readText()

        assertTrue(
            "Config must enable canRetrieveWindowContent",
            content.contains("android:canRetrieveWindowContent=\"true\"")
        )
        assertTrue(
            "Config must listen for window state and content changes",
            content.contains("typeWindowStateChanged") && content.contains("typeWindowContentChanged")
        )
        assertFalse(
            "Least privilege: unused flagRetrieveInteractiveWindows should not be requested",
            content.contains("flagRetrieveInteractiveWindows")
        )
        assertTrue(
            "Config should scope initial packageNames before dynamic update",
            content.contains("android:packageNames=")
        )
    }
}
