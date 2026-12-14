package com.sanketbotre.focusguard.engine

import android.view.accessibility.AccessibilityEvent
import com.sanketbotre.focusguard.rules.UiInspector

/**
 * Coordinates live accessibility event handling with post-cooldown window re-verification.
 *
 * When a user rapidly taps into a short-form feed multiple times during an active cooldown,
 * intermediate events are suppressed by [Debouncer]. If the target player then sits in a
 * static/loading state without emitting further accessibility events, the scheduled post-cooldown
 * re-check inspects the active window once the cooldown expires and triggers exit immediately.
 */
class FocusEventController(
    private val blockingEngine: BlockingEngine,
    private val debouncer: Debouncer,
    private val recheckBufferMs: Long = DEFAULT_RECHECK_BUFFER_MS,
    private val scheduleRecheck: (delayMs: Long, action: () -> Unit) -> Unit,
    private val cancelRecheck: () -> Unit
) {
    private var consecutiveAutoRechecks = 0

    fun handleIncomingEvent(
        eventType: Int,
        eventPackageName: String?,
        rootPackageNameProvider: () -> String?,
        inspectorProvider: () -> UiInspector?,
        enabledPackages: Set<String>,
        isDryRun: Boolean,
        isProtectionPaused: Boolean = false,
        isWithinStudySchedule: Boolean = true,
        remainingAllowanceMsProvider: () -> Long = { 0L },
        onTriggerBack: () -> Boolean,
        recheckWindowCallback: () -> Unit
    ): EngineDecision {
        // Any real incoming event resets the auto-recheck loop cap.
        consecutiveAutoRechecks = 0

        if (isProtectionPaused) {
            return EngineDecision.Ignored("Protection paused by user")
        }

        if (!isWithinStudySchedule) {
            return EngineDecision.Ignored("Outside scheduled study hours")
        }

        if (debouncer.isInCooldown()) {
            val remaining = debouncer.remainingCooldownMs()
            if (eventPackageName != null && eventPackageName in enabledPackages) {
                schedulePostCooldown(remaining + recheckBufferMs, recheckWindowCallback)
            }
            return EngineDecision.InCooldown(eventPackageName.orEmpty(), remaining)
        }

        val decision = blockingEngine.processEvent(
            eventType = eventType,
            eventPackageName = eventPackageName,
            rootPackageName = rootPackageNameProvider(),
            inspectorProvider = inspectorProvider,
            enabledPackages = enabledPackages,
            isDryRun = isDryRun,
            isProtectionPaused = isProtectionPaused,
            isWithinStudySchedule = isWithinStudySchedule,
            remainingAllowanceMsProvider = remainingAllowanceMsProvider,
            onTriggerBack = onTriggerBack
        )

        when (decision) {
            is EngineDecision.Blocked, is EngineDecision.DryRunBlocked -> {
                schedulePostCooldown(
                    debouncer.remainingCooldownMs() + recheckBufferMs,
                    recheckWindowCallback
                )
            }
            is EngineDecision.InCooldown -> {
                if (eventPackageName != null && eventPackageName in enabledPackages) {
                    schedulePostCooldown(decision.remainingMs + recheckBufferMs, recheckWindowCallback)
                }
            }
            else -> Unit
        }

        return decision
    }

    fun handleScheduledRecheck(
        rootPackageName: String?,
        inspectorProvider: () -> UiInspector?,
        enabledPackages: Set<String>,
        isDryRun: Boolean,
        isProtectionPaused: Boolean = false,
        isWithinStudySchedule: Boolean = true,
        remainingAllowanceMsProvider: () -> Long = { 0L },
        onTriggerBack: () -> Boolean,
        recheckWindowCallback: () -> Unit
    ): EngineDecision {
        if (isProtectionPaused) {
            consecutiveAutoRechecks = 0
            return EngineDecision.Ignored("Protection paused by user")
        }

        if (!isWithinStudySchedule) {
            consecutiveAutoRechecks = 0
            return EngineDecision.Ignored("Outside scheduled study hours")
        }

        if (consecutiveAutoRechecks >= MAX_CONSECUTIVE_AUTO_RECHECKS) {
            return EngineDecision.Ignored("Auto-recheck limit reached")
        }
        consecutiveAutoRechecks++

        val decision = blockingEngine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            eventPackageName = rootPackageName,
            rootPackageName = rootPackageName,
            inspectorProvider = inspectorProvider,
            enabledPackages = enabledPackages,
            isDryRun = isDryRun,
            isProtectionPaused = isProtectionPaused,
            isWithinStudySchedule = isWithinStudySchedule,
            remainingAllowanceMsProvider = remainingAllowanceMsProvider,
            onTriggerBack = onTriggerBack
        )

        if (decision is EngineDecision.Blocked || decision is EngineDecision.DryRunBlocked) {
            if (consecutiveAutoRechecks < MAX_CONSECUTIVE_AUTO_RECHECKS) {
                schedulePostCooldown(
                    debouncer.remainingCooldownMs() + recheckBufferMs,
                    recheckWindowCallback
                )
            }
        } else {
            consecutiveAutoRechecks = 0
        }

        return decision
    }

    fun stop() {
        consecutiveAutoRechecks = 0
        cancelRecheck()
    }

    private fun schedulePostCooldown(delayMs: Long, action: () -> Unit) {
        scheduleRecheck(delayMs.coerceAtLeast(recheckBufferMs), action)
    }

    companion object {
        const val DEFAULT_RECHECK_BUFFER_MS = 60L
        const val MAX_CONSECUTIVE_AUTO_RECHECKS = 2
    }
}
