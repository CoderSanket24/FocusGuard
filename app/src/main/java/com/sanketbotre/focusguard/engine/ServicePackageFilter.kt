package com.sanketbotre.focusguard.engine

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityEvent

/**
 * Builds and applies dynamic package filter configurations for [FocusGuardService].
 */
object ServicePackageFilter {

    /**
     * Sentinel package name applied when all app toggles are OFF.
     * Passing null or an empty array to AccessibilityServiceInfo.packageNames instructs Android
     * to wake the service for ALL apps on the device; passing an uninstalled sentinel package
     * ensures zero background wakeups when all blocking toggles are disabled.
     */
    const val DORMANT_PACKAGE_NAME = "com.sanketbotre.focusguard.dormant"

    fun buildPackageNamesArray(enabledPackages: Set<String>): Array<String> {
        return if (enabledPackages.isEmpty()) {
            arrayOf(DORMANT_PACKAGE_NAME)
        } else {
            enabledPackages.sorted().toTypedArray()
        }
    }

    fun applyFilter(
        currentInfo: AccessibilityServiceInfo?,
        enabledPackages: Set<String>
    ): AccessibilityServiceInfo {
        val info = currentInfo ?: createDefaultServiceInfo()
        info.packageNames = buildPackageNamesArray(enabledPackages)
        return info
    }

    private fun createDefaultServiceInfo(): AccessibilityServiceInfo {
        return AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.DEFAULT or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            notificationTimeout = 100L
        }
    }
}
