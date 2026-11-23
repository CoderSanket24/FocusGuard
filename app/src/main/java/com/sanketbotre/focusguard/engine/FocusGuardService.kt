package com.sanketbotre.focusguard.engine

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class FocusGuardService : AccessibilityService() {

    companion object {
        const val TAG = "FocusGuardService"
        @Volatile
        var isRunning: Boolean = false
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        Log.i(TAG, "FocusGuard Accessibility Service connected successfully.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkgName = event.packageName?.toString() ?: return
        val eventType = AccessibilityEvent.eventTypeToString(event.eventType)

        // Phase 1: Stream live events for verification and reconnaissance
        Log.d(TAG, "Event captured -> Type: $eventType | Package: $pkgName")
    }

    override fun onInterrupt() {
        Log.w(TAG, "FocusGuard Accessibility Service interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        Log.i(TAG, "FocusGuard Accessibility Service destroyed.")
    }
}
