package com.sanketbotre.focusguard.engine

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.sanketbotre.focusguard.data.PrefsManager
import com.sanketbotre.focusguard.rules.RuleRegistry

class FocusGuardService : AccessibilityService() {

    private lateinit var prefsManager: PrefsManager

    @Volatile
    private var enabledPackages: Set<String> = emptySet()

    @Volatile
    private var dryRunMode: Boolean = false

    private val debouncer = Debouncer(
        cooldownMs = Debouncer.DEFAULT_COOLDOWN_MS,
        timeProvider = { SystemClock.elapsedRealtime() }
    )

    private val blockingEngine = BlockingEngine(
        ruleRegistry = RuleRegistry,
        debouncer = debouncer
    )

    // Keep strong reference: SharedPreferences uses WeakHashMap internally for listeners.
    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        Log.d(TAG, "Preference changed ($key); updating dynamic package filter.")
        syncPreferencesAndFilter()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefsManager = PrefsManager.getInstance(this)
        prefsManager.unregisterListener(prefChangeListener)
        prefsManager.registerListener(prefChangeListener)
        isRunning = true
        debouncer.reset()
        syncPreferencesAndFilter()
        Log.i(
            TAG,
            "FocusGuard Accessibility Service connected. Loaded ${RuleRegistry.allRules.size} rules."
        )
    }

    private fun syncPreferencesAndFilter() {
        if (!isRunning || !::prefsManager.isInitialized) return

        val packages = prefsManager.getEnabledPackages()
        val isDryRun = prefsManager.isDryRunMode()

        enabledPackages = packages
        dryRunMode = isDryRun
        activeMonitoredPackages = packages

        try {
            val updatedInfo = ServicePackageFilter.applyFilter(serviceInfo, packages)
            serviceInfo = updatedInfo
            Log.i(
                TAG,
                "Dynamic filter applied -> packageNames=${updatedInfo.packageNames?.joinToString()}, dryRun=$isDryRun"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update AccessibilityServiceInfo packageNames", e)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkgName = event.packageName?.toString() ?: return

        if (debouncer.isInCooldown()) {
            Log.v(TAG, "[COOLDOWN] Skipping $pkgName (${debouncer.remainingCooldownMs()}ms left)")
            return
        }

        val rootNode = try {
            rootInActiveWindow
        } catch (e: Exception) {
            Log.w(TAG, "Failed to retrieve rootInActiveWindow", e)
            null
        }

        val rootPkgName = try {
            rootNode?.packageName?.toString()
        } catch (_: Exception) {
            null
        }

        val decision = blockingEngine.processEvent(
            eventType = event.eventType,
            eventPackageName = pkgName,
            rootPackageName = rootPkgName,
            inspectorProvider = { rootNode?.let { AccessibilityNodeUiInspector(it) } },
            enabledPackages = enabledPackages,
            isDryRun = dryRunMode,
            onTriggerBack = {
                try {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                } catch (e: Exception) {
                    Log.w(TAG, "performGlobalAction(GLOBAL_ACTION_BACK) threw exception", e)
                    false
                }
            }
        )

        logDecision(decision)
    }

    private fun logDecision(decision: EngineDecision) {
        when (decision) {
            is EngineDecision.Blocked -> {
                if (decision.backActionSucceeded) {
                    Log.i(
                        TAG,
                        "[BLOCKED] ${decision.rule.appName} -> GLOBAL_ACTION_BACK triggered (${decision.result.reason})"
                    )
                } else {
                    Log.w(
                        TAG,
                        "[BLOCK_FAILED] ${decision.rule.appName} -> performGlobalAction(GLOBAL_ACTION_BACK) returned false"
                    )
                }
            }
            is EngineDecision.DryRunBlocked -> {
                Log.i(
                    TAG,
                    "[DRY-RUN] Would trigger GLOBAL_ACTION_BACK for ${decision.rule.appName} (${decision.result.reason})"
                )
            }
            is EngineDecision.NoMatch -> {
                if (decision.result.guardViewId != null) {
                    Log.d(TAG, "[SAFE_GUARD] ${decision.packageName}: ${decision.result.reason}")
                } else {
                    Log.v(TAG, "[NO_MATCH] ${decision.packageName}: ${decision.result.reason}")
                }
            }
            is EngineDecision.InCooldown -> {
                Log.v(TAG, "[COOLDOWN] ${decision.packageName} (${decision.remainingMs}ms remaining)")
            }
            is EngineDecision.Ignored -> {
                Log.v(TAG, "[IGNORED] ${decision.reason}")
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "FocusGuard Accessibility Service interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::prefsManager.isInitialized) {
            prefsManager.unregisterListener(prefChangeListener)
        }
        activeMonitoredPackages = emptySet()
        isRunning = false
        debouncer.reset()
        Log.i(TAG, "FocusGuard Accessibility Service destroyed.")
    }

    companion object {
        const val TAG = "FocusGuardService"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var activeMonitoredPackages: Set<String> = emptySet()
            private set
    }
}
