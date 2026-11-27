package com.sanketbotre.focusguard.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Utilities for inspecting and requesting Android battery optimization exemptions so OEM
 * background killers do not silently terminate FocusGuard during long study sessions.
 */
object BatteryOptimizationUtils {

    /**
     * Returns true if FocusGuard is currently whitelisted from Doze / battery optimization.
     */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = try {
            context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        } catch (_: Exception) {
            null
        } ?: return false

        return try {
            powerManager.isIgnoringBatteryOptimizations(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Direct system dialog intent asking the user to exempt FocusGuard from battery optimization.
     */
    fun getRequestIgnoreBatteryOptimizationsIntent(packageName: String): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    /**
     * Fallback system battery optimization list intent for OEMs blocking the direct prompt.
     */
    fun getBatteryOptimizationSettingsIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    /**
     * Ordered list of intent actions to attempt when requesting battery exemption.
     */
    fun getFallbackIntentActionOrder(): List<String> = listOf(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS
    )

    /**
     * Launches the battery exemption prompt, gracefully falling back to system battery settings
     * or App Info if an OEM blocks the direct dialog. Returns true if an activity launched.
     */
    fun openBatteryOptimizationExemption(context: Context): Boolean {
        val candidates = listOf(
            getRequestIgnoreBatteryOptimizationsIntent(context.packageName),
            getBatteryOptimizationSettingsIntent(),
            AccessibilityUtils.getAppDetailsSettingsIntent(context.packageName)
        )

        for (intent in candidates) {
            if (safeStartActivity(context, intent)) {
                return true
            }
        }
        return false
    }

    fun safeStartActivity(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}
