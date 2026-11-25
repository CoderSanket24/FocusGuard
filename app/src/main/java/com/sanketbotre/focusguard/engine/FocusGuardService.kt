package com.sanketbotre.focusguard.engine

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.sanketbotre.focusguard.rules.RuleRegistry

class FocusGuardService : AccessibilityService() {

    private val debouncer = Debouncer(
        cooldownMs = Debouncer.DEFAULT_COOLDOWN_MS,
        timeProvider = { SystemClock.elapsedRealtime() }
    )

    private val blockingEngine = BlockingEngine(
        ruleRegistry = RuleRegistry,
        debouncer = debouncer
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        debouncer.reset()
        Log.i(
            TAG,
            "FocusGuard Accessibility Service connected. Loaded ${RuleRegistry.allRules.size} rules. Dry-run=${isDryRunMode}"
        )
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

        val decision = blockingEngine.processEvent(
            eventType = event.eventType,
            eventPackageName = pkgName,
            rootPackageName = rootNode?.packageName?.toString(),
            inspectorProvider = { rootNode?.let { AccessibilityNodeUiInspector(it) } },
            isDryRun = isDryRunMode,
            onTriggerBack = { performGlobalAction(GLOBAL_ACTION_BACK) }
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
        var isDryRunMode: Boolean = false
    }
}
