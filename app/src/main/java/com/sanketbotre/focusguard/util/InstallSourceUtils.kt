package com.sanketbotre.focusguard.util

import android.content.Context
import android.os.Build

/**
 * Inspects the app's installer source to distinguish official app store installs
 * (Samsung Galaxy Store, PhonePe/Indus Appstore, Google Play, F-Droid) from direct APK sideloads.
 */
object InstallSourceUtils {

    val KNOWN_STORE_INSTALLERS = setOf(
        "com.android.vending",              // Google Play Store
        "com.sec.android.app.samsungapps",  // Samsung Galaxy Store
        "com.phonepe.appstore",             // PhonePe Appstore
        "com.indusappstore.store",          // Indus Appstore
        "com.indusos.appstore",             // Indus OS Appstore
        "org.fdroid.fdroid",                // F-Droid
        "org.fdroid.basic"                  // F-Droid Basic
    )

    fun getInstallerPackageName(context: Context): String? {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(context.packageName)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns true if the app was sideloaded outside of a known app store.
     * Used to show Android 13+ "Allow restricted settings" guidance only when needed.
     */
    fun isSideloaded(context: Context): Boolean {
        return isSideloadedInstaller(getInstallerPackageName(context))
    }

    fun isSideloadedInstaller(installerPackageName: String?): Boolean {
        if (installerPackageName.isNullOrBlank()) return true
        return installerPackageName !in KNOWN_STORE_INSTALLERS
    }
}
