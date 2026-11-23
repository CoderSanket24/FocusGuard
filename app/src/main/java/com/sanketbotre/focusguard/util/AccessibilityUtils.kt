package com.sanketbotre.focusguard.util

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.sanketbotre.focusguard.engine.FocusGuardService

object AccessibilityUtils {

    /**
     * Determines whether the specified AccessibilityService is currently enabled and active.
     */
    fun isServiceEnabled(
        context: Context,
        serviceClass: Class<out AccessibilityService> = FocusGuardService::class.java
    ): Boolean {
        // Fast path: In-process running indicator
        if (serviceClass == FocusGuardService::class.java && FocusGuardService.isRunning) {
            return true
        }

        // Check via AccessibilityManager
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        if (am != null) {
            val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            val expectedComponent = ComponentName(context, serviceClass)
            for (service in enabledServices) {
                val serviceInfo = service.resolveInfo?.serviceInfo
                if (serviceInfo != null &&
                    serviceInfo.packageName == expectedComponent.packageName &&
                    serviceInfo.name == expectedComponent.className
                ) {
                    return true
                }
            }
        }

        // Fallback: Check Settings.Secure ENABLED_ACCESSIBILITY_SERVICES
        return isServiceEnabledFromSettings(context, serviceClass)
    }

    /**
     * Reads Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES and checks if the service component is present.
     */
    fun isServiceEnabledFromSettings(
        context: Context,
        serviceClass: Class<out AccessibilityService>
    ): Boolean {
        val enabledServices = try {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        } catch (_: Exception) {
            null
        }

        return isComponentInEnabledServicesSetting(
            settingValue = enabledServices,
            packageName = context.packageName,
            serviceClassName = serviceClass.name
        )
    }

    /**
     * Pure Kotlin function to check whether a given package and service class name exist in
     * the colon-delimited ENABLED_ACCESSIBILITY_SERVICES string.
     * Fully unit-testable without Android framework mocks.
     *
     * Format examples:
     * - "com.example.app/com.example.app.MyService:com.sanketbotre.focusguard/.engine.FocusGuardService"
     * - "com.sanketbotre.focusguard/com.sanketbotre.focusguard.engine.FocusGuardService"
     */
    fun isComponentInEnabledServicesSetting(
        settingValue: String?,
        packageName: String,
        serviceClassName: String
    ): Boolean {
        if (settingValue.isNullOrBlank()) return false

        val entries = settingValue.split(':')
        for (rawEntry in entries) {
            val entry = rawEntry.trim()
            if (entry.isEmpty()) continue

            val slashIndex = entry.indexOf('/')
            if (slashIndex <= 0 || slashIndex == entry.length - 1) continue

            val entryPkg = entry.substring(0, slashIndex)
            if (entryPkg != packageName) continue

            val entryClass = entry.substring(slashIndex + 1)
            val fullClassName = if (entryClass.startsWith('.')) {
                "$entryPkg$entryClass"
            } else {
                entryClass
            }

            if (fullClassName == serviceClassName) {
                return true
            }
        }
        return false
    }

    /**
     * Creates an Intent to navigate directly to the System Accessibility settings.
     */
    fun getAccessibilitySettingsIntent(): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    /**
     * Creates an Intent to navigate directly to the app's system details (App Info) page.
     * Essential for Android 13+ restricted settings unlock.
     */
    fun getAppDetailsSettingsIntent(packageName: String): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }
}
