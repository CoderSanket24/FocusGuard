package com.sanketbotre.focusguard.engine

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.sanketbotre.focusguard.BuildConfig
import com.sanketbotre.focusguard.data.PrefsManager
import com.sanketbotre.focusguard.data.StudySchedule
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.tile.FocusGuardTileService
import java.time.LocalDate
import java.time.LocalTime

class FocusGuardService : AccessibilityService() {

    private lateinit var prefsManager: PrefsManager

    @Volatile
    private var enabledPackages: Set<String> = emptySet()

    @Volatile
    private var dryRunMode: Boolean = false

    @Volatile
    private var protectionPaused: Boolean = false

    @Volatile
    private var studySchedule: StudySchedule = StudySchedule()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRecheckAction: Runnable? = null

    private val debouncer = Debouncer(
        cooldownMs = Debouncer.DEFAULT_COOLDOWN_MS,
        timeProvider = { SystemClock.elapsedRealtime() }
    )

    private val diagnosticTreeLogger = DiagnosticTreeLogger(
        timeProvider = { SystemClock.elapsedRealtime() },
        logLine = { line -> Log.i(TAG, line) }
    )

    private val blockingEngine = BlockingEngine(
        ruleRegistry = RuleRegistry,
        debouncer = debouncer
    )

    private val eventController = FocusEventController(
        blockingEngine = blockingEngine,
        debouncer = debouncer,
        scheduleRecheck = { delayMs, action ->
            pendingRecheckAction?.let { mainHandler.removeCallbacks(it) }
            val runnable = Runnable { action() }
            pendingRecheckAction = runnable
            mainHandler.postDelayed(runnable, delayMs)
        },
        cancelRecheck = {
            pendingRecheckAction?.let { mainHandler.removeCallbacks(it) }
            pendingRecheckAction = null
        }
    )

    // Keep strong reference: SharedPreferences uses WeakHashMap internally for listeners.
    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PrefsManager.KEY_DAILY_BLOCKS_COUNT ||
            key == PrefsManager.KEY_DAILY_BLOCKS_DATE ||
            key == PrefsManager.KEY_TOTAL_BLOCKS_COUNT ||
            key?.startsWith(PrefsManager.KEY_PREFIX_APP_BLOCKS) == true
        ) {
            return@OnSharedPreferenceChangeListener
        }
        Log.d(TAG, "Preference changed ($key); updating dynamic filter and V2 state.")
        syncPreferencesAndFilter()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefsManager = PrefsManager.getInstance(this)
        prefsManager.unregisterListener(prefChangeListener)
        prefsManager.registerListener(prefChangeListener)
        isRunning = true
        debouncer.reset()
        eventController.stop()
        syncPreferencesAndFilter()
        FocusGuardTileService.requestTileUpdate(this)
        Log.i(
            TAG,
            "FocusGuard Accessibility Service connected. Loaded ${RuleRegistry.allRules.size} rules."
        )
    }

    private fun syncPreferencesAndFilter() {
        if (!isRunning || !::prefsManager.isInitialized) return

        val isPaused = prefsManager.isProtectionPaused()
        val packages = if (isPaused) emptySet() else prefsManager.getEnabledPackages()
        val isDryRun = prefsManager.isDryRunMode()
        val schedule = prefsManager.getStudySchedule()

        protectionPaused = isPaused
        enabledPackages = packages
        dryRunMode = isDryRun
        studySchedule = schedule
        activeMonitoredPackages = packages
        if (packages.isEmpty()) {
            eventController.stop()
        }

        try {
            val updatedInfo = ServicePackageFilter.applyFilter(serviceInfo, packages)
            serviceInfo = updatedInfo
            Log.i(
                TAG,
                "Dynamic filter applied -> packageNames=${updatedInfo.packageNames?.joinToString()}, paused=$isPaused, scheduleEnabled=${schedule.enabled}, dryRun=$isDryRun"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update AccessibilityServiceInfo packageNames", e)
        }

        FocusGuardTileService.requestTileUpdate(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkgName = event.packageName?.toString() ?: return
        val withinSchedule = studySchedule.isBlockingAllowed(LocalTime.now())
        val rootNode by lazy(LazyThreadSafetyMode.NONE) { safeGetRootNode() }

        if (BuildConfig.DEBUG &&
            dryRunMode &&
            !protectionPaused &&
            withinSchedule &&
            pkgName in enabledPackages &&
            diagnosticTreeLogger.shouldLogNow()
        ) {
            diagnosticTreeLogger.logWindowTree(
                rootNode = rootNode,
                eventPackageName = pkgName,
                eventClassName = event.className?.toString(),
                eventTypeName = AccessibilityEvent.eventTypeToString(event.eventType)
            )
        }

        val decision = eventController.handleIncomingEvent(
            eventType = event.eventType,
            eventPackageName = pkgName,
            rootPackageNameProvider = { safeGetPackageName(rootNode) },
            inspectorProvider = { rootNode?.let { AccessibilityNodeUiInspector(it) } },
            enabledPackages = enabledPackages,
            isDryRun = BuildConfig.DEBUG && dryRunMode,
            isProtectionPaused = protectionPaused,
            isWithinStudySchedule = withinSchedule,
            onTriggerBack = ::safePerformBack,
            recheckWindowCallback = ::performScheduledRecheck
        )

        recordStatsIfBlocked(decision)
        logDecision(decision)
    }

    private fun performScheduledRecheck() {
        if (!isRunning) return

        val withinSchedule = studySchedule.isBlockingAllowed(LocalTime.now())
        val rootNode = safeGetRootNode()
        val rootPkgName = safeGetPackageName(rootNode)

        val decision = eventController.handleScheduledRecheck(
            rootPackageName = rootPkgName,
            inspectorProvider = { rootNode?.let { AccessibilityNodeUiInspector(it) } },
            enabledPackages = enabledPackages,
            isDryRun = BuildConfig.DEBUG && dryRunMode,
            isProtectionPaused = protectionPaused,
            isWithinStudySchedule = withinSchedule,
            onTriggerBack = ::safePerformBack,
            recheckWindowCallback = ::performScheduledRecheck
        )

        if (BuildConfig.DEBUG && (decision is EngineDecision.Blocked || decision is EngineDecision.DryRunBlocked)) {
            Log.i(TAG, "[POST_COOLDOWN_RECHECK] Caught static/loading short-form screen")
        }
        recordStatsIfBlocked(decision)
        logDecision(decision)
    }

    private fun recordStatsIfBlocked(decision: EngineDecision) {
        if (decision is EngineDecision.Blocked && decision.backActionSucceeded && ::prefsManager.isInitialized) {
            val dailyCount = prefsManager.recordBlockPrevented(LocalDate.now(), decision.rule.packageName)
            if (BuildConfig.DEBUG) {
                Log.i(TAG, "[STATS] Daily blocks prevented today: $dailyCount")
            }
        }
    }

    private fun safeGetRootNode() = try {
        rootInActiveWindow
    } catch (e: Exception) {
        Log.w(TAG, "Failed to retrieve rootInActiveWindow", e)
        null
    }

    private fun safeGetPackageName(rootNode: android.view.accessibility.AccessibilityNodeInfo?): String? {
        return try {
            rootNode?.packageName?.toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun safePerformBack(): Boolean {
        return try {
            performGlobalAction(GLOBAL_ACTION_BACK)
        } catch (e: Exception) {
            Log.w(TAG, "performGlobalAction(GLOBAL_ACTION_BACK) threw exception", e)
            false
        }
    }

    private fun logDecision(decision: EngineDecision) {
        if (!BuildConfig.DEBUG) return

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
        eventController.stop()
        diagnosticTreeLogger.reset()
        activeMonitoredPackages = emptySet()
        isRunning = false
        debouncer.reset()
        FocusGuardTileService.requestTileUpdate(this)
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
