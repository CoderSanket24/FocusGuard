package com.sanketbotre.focusguard.engine

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.sanketbotre.focusguard.BuildConfig
import com.sanketbotre.focusguard.data.EffectiveProtectionStatus
import com.sanketbotre.focusguard.data.PrefsManager
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.tile.FocusGuardTileService
import java.time.LocalDate
import java.time.LocalDateTime

class FocusGuardService : AccessibilityService() {

    private lateinit var prefsManager: PrefsManager
    private var powerManager: PowerManager? = null

    @Volatile
    private var enabledPackages: Set<String> = emptySet()

    @Volatile
    private var dryRunMode: Boolean = false

    @Volatile
    private var protectionPaused: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRecheckAction: Runnable? = null
    private var pendingBoundarySyncAction: Runnable? = null
    private var isAllowanceTickScheduled: Boolean = false

    private val allowanceTracker = AllowanceSessionTracker()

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

    private val allowanceTickRunnable = Runnable {
        isAllowanceTickScheduled = false
        handleAllowanceTick()
    }

    // Keep strong reference: SharedPreferences uses WeakHashMap internally for listeners.
    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PrefsManager.KEY_DAILY_BLOCKS_COUNT ||
            key == PrefsManager.KEY_DAILY_BLOCKS_DATE ||
            key == PrefsManager.KEY_TOTAL_BLOCKS_COUNT ||
            key == PrefsManager.KEY_ALLOWANCE_USED_MS ||
            key == PrefsManager.KEY_ALLOWANCE_USED_DATE ||
            key?.startsWith(PrefsManager.KEY_PREFIX_APP_BLOCKS) == true
        ) {
            return@OnSharedPreferenceChangeListener
        }
        Log.d(TAG, "Preference changed ($key); updating dynamic filter and policy state.")
        syncPreferencesAndFilter()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefsManager = PrefsManager.getInstance(this)
        powerManager = getSystemService(POWER_SERVICE) as? PowerManager
        prefsManager.unregisterListener(prefChangeListener)
        prefsManager.registerListener(prefChangeListener)
        isRunning = true
        debouncer.reset()
        allowanceTracker.reset()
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

        val status = prefsManager.getEffectiveProtectionStatus()
        val isPaused = status.isEffectivelyPaused
        val packages = if (isPaused) emptySet() else prefsManager.getEnabledPackages()
        val isDryRun = prefsManager.isDryRunMode()

        protectionPaused = isPaused
        enabledPackages = packages
        dryRunMode = isDryRun
        activeMonitoredPackages = packages
        if (packages.isEmpty() || !status.isAllowanceBypassActiveNow) {
            flushAndStopAllowanceSession()
        }
        if (packages.isEmpty()) {
            eventController.stop()
        }

        try {
            val updatedInfo = ServicePackageFilter.applyFilter(serviceInfo, packages)
            serviceInfo = updatedInfo
            Log.i(
                TAG,
                "Dynamic filter applied -> packageNames=${updatedInfo.packageNames?.joinToString()}, paused=$isPaused, focusSession=${status.isFocusSessionActive}, windowActive=${status.isBlockingWindowActive}, dryRun=$isDryRun"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update AccessibilityServiceInfo packageNames", e)
        }

        scheduleNextBoundarySync(status)
        FocusGuardTileService.requestTileUpdate(this)
    }

    private fun scheduleNextBoundarySync(status: EffectiveProtectionStatus) {
        pendingBoundarySyncAction?.let { mainHandler.removeCallbacks(it) }
        pendingBoundarySyncAction = null

        val delays = buildList {
            if (status.pauseRemainingMs > 0L) add(status.pauseRemainingMs)
            if (status.focusSessionRemainingMs > 0L) add(status.focusSessionRemainingMs)
        }
        val nextDelayMs = delays.minOrNull() ?: return
        val clampedDelay = (nextDelayMs + BOUNDARY_SYNC_BUFFER_MS).coerceIn(
            BOUNDARY_SYNC_BUFFER_MS,
            MAX_BOUNDARY_HANDLER_DELAY_MS
        )

        val runnable = Runnable {
            pendingBoundarySyncAction = null
            syncPreferencesAndFilter()
        }
        pendingBoundarySyncAction = runnable
        mainHandler.postDelayed(runnable, clampedDelay)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkgName = event.packageName?.toString() ?: return
        val status = prefsManager.getEffectiveProtectionStatus()
        val rootNode by lazy(LazyThreadSafetyMode.NONE) { safeGetRootNode() }

        if (BuildConfig.DEBUG &&
            dryRunMode &&
            !status.isEffectivelyPaused &&
            status.isBlockingWindowActive &&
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
            isProtectionPaused = status.isEffectivelyPaused,
            isWithinStudySchedule = status.isBlockingWindowActive,
            remainingAllowanceMsProvider = { status.remainingAllowanceMsNow },
            onTriggerBack = ::safePerformBack,
            recheckWindowCallback = ::performScheduledRecheck
        )

        handlePostDecisionAllowance(decision, isDryRun = BuildConfig.DEBUG && dryRunMode)
        recordStatsIfBlocked(decision)
        logDecision(decision)
    }

    private fun performScheduledRecheck() {
        if (!isRunning) return

        val status = prefsManager.getEffectiveProtectionStatus()
        val rootNode = safeGetRootNode()
        val rootPkgName = safeGetPackageName(rootNode)

        val decision = eventController.handleScheduledRecheck(
            rootPackageName = rootPkgName,
            inspectorProvider = { rootNode?.let { AccessibilityNodeUiInspector(it) } },
            enabledPackages = enabledPackages,
            isDryRun = BuildConfig.DEBUG && dryRunMode,
            isProtectionPaused = status.isEffectivelyPaused,
            isWithinStudySchedule = status.isBlockingWindowActive,
            remainingAllowanceMsProvider = { status.remainingAllowanceMsNow },
            onTriggerBack = ::safePerformBack,
            recheckWindowCallback = ::performScheduledRecheck
        )

        if (BuildConfig.DEBUG && (decision is EngineDecision.Blocked || decision is EngineDecision.DryRunBlocked)) {
            Log.i(TAG, "[POST_COOLDOWN_RECHECK] Caught static/loading short-form screen")
        }
        handlePostDecisionAllowance(decision, isDryRun = BuildConfig.DEBUG && dryRunMode)
        recordStatsIfBlocked(decision)
        logDecision(decision)
    }

    private fun handlePostDecisionAllowance(decision: EngineDecision, isDryRun: Boolean) {
        when (decision) {
            is EngineDecision.AllowedUnderQuota -> {
                if (isDryRun) return
                val nowMs = System.currentTimeMillis()
                val delta = allowanceTracker.onMatchedFrame(decision.rule.packageName, nowMs)
                if (delta > 0L) {
                    val updated = prefsManager.addAllowanceUsageMs(delta, LocalDate.now())
                    if (updated.remainingQuotaIfActive(
                            prefsManager.getFocusSessionState(nowMs).isActive(nowMs)
                        ) <= 0L
                    ) {
                        stopAllowanceSession()
                        triggerQuotaExhaustedBlock(decision.rule.packageName)
                        return
                    }
                }
                ensureAllowanceTickScheduled()
            }
            is EngineDecision.InCooldown -> Unit
            else -> flushAndStopAllowanceSession()
        }
    }

    private fun handleAllowanceTick() {
        if (!isRunning || !::prefsManager.isInitialized) return
        val sessionPkg = allowanceTracker.activePackage ?: return

        val pm = powerManager
        if (pm != null && !pm.isInteractive) {
            flushAndStopAllowanceSession()
            return
        }

        val nowMs = System.currentTimeMillis()
        val today = LocalDate.now()
        val nowDateTime = LocalDateTime.now()
        val status = prefsManager.getEffectiveProtectionStatus(nowMs, nowDateTime)
        if (!status.isBlockingWindowActive || sessionPkg !in enabledPackages) {
            flushAndStopAllowanceSession()
            return
        }

        val rule = RuleRegistry.getRuleForPackage(sessionPkg)
        val rootNode = safeGetRootNode()
        val rootPkg = safeGetPackageName(rootNode)
        val stillInShortForm = rule != null &&
            rootNode != null &&
            rootPkg == sessionPkg &&
            runCatching { rule.evaluate(AccessibilityNodeUiInspector(rootNode)).isMatch }.getOrDefault(false)

        if (!stillInShortForm) {
            flushAndStopAllowanceSession()
            return
        }

        val delta = allowanceTracker.onMatchedFrame(sessionPkg, nowMs)
        val updatedState = if (delta > 0L) {
            prefsManager.addAllowanceUsageMs(delta, today)
        } else {
            prefsManager.getDailyAllowanceState(today)
        }

        if (updatedState.remainingQuotaIfActive(status.isFocusSessionActive) <= 0L) {
            stopAllowanceSession()
            triggerQuotaExhaustedBlock(sessionPkg)
            return
        }

        ensureAllowanceTickScheduled()
    }

    private fun triggerQuotaExhaustedBlock(packageName: String) {
        if (BuildConfig.DEBUG && dryRunMode) return
        val rule = RuleRegistry.getRuleForPackage(packageName) ?: return
        if (!debouncer.tryAcquire()) return
        val backSucceeded = safePerformBack()
        if (backSucceeded && ::prefsManager.isInitialized) {
            prefsManager.recordBlockPrevented(LocalDate.now(), packageName)
        }
        if (BuildConfig.DEBUG) {
            Log.i(TAG, "[QUOTA_EXHAUSTED] ${rule.appName} -> GLOBAL_ACTION_BACK (succeeded=$backSucceeded)")
        }
        val nextAction = Runnable { performScheduledRecheck() }
        pendingRecheckAction?.let { mainHandler.removeCallbacks(it) }
        pendingRecheckAction = nextAction
        mainHandler.postDelayed(
            nextAction,
            Debouncer.DEFAULT_COOLDOWN_MS + FocusEventController.DEFAULT_RECHECK_BUFFER_MS
        )
    }

    private fun ensureAllowanceTickScheduled() {
        if (isAllowanceTickScheduled) return
        isAllowanceTickScheduled = true
        mainHandler.postDelayed(allowanceTickRunnable, AllowanceSessionTracker.TICK_INTERVAL_MS)
    }

    private fun flushAndStopAllowanceSession() {
        if (allowanceTracker.isActive && ::prefsManager.isInitialized && !(BuildConfig.DEBUG && dryRunMode)) {
            val finalDelta = allowanceTracker.stopSession(System.currentTimeMillis())
            if (finalDelta > 0L) {
                prefsManager.addAllowanceUsageMs(finalDelta, LocalDate.now())
            }
        } else {
            allowanceTracker.reset()
        }
        stopAllowanceTickOnly()
    }

    private fun stopAllowanceSession() {
        allowanceTracker.reset()
        stopAllowanceTickOnly()
    }

    private fun stopAllowanceTickOnly() {
        isAllowanceTickScheduled = false
        mainHandler.removeCallbacks(allowanceTickRunnable)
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
            is EngineDecision.AllowedUnderQuota -> {
                Log.d(
                    TAG,
                    "[QUOTA_ALLOWED] ${decision.rule.appName}: ${decision.remainingAllowanceMs}ms remaining today"
                )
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
            flushAndStopAllowanceSession()
        } else {
            stopAllowanceSession()
        }
        mainHandler.removeCallbacksAndMessages(null)
        pendingRecheckAction = null
        pendingBoundarySyncAction = null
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
        private const val BOUNDARY_SYNC_BUFFER_MS = 250L
        private const val MAX_BOUNDARY_HANDLER_DELAY_MS = 3_600_000L

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var activeMonitoredPackages: Set<String> = emptySet()
            private set
    }
}
