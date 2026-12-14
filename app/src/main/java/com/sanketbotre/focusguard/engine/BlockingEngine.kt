package com.sanketbotre.focusguard.engine

import android.view.accessibility.AccessibilityEvent
import com.sanketbotre.focusguard.rules.AppRule
import com.sanketbotre.focusguard.rules.RuleMatchResult
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.rules.UiInspector

sealed class EngineDecision {
    data class Ignored(val reason: String) : EngineDecision()
    data class InCooldown(val packageName: String, val remainingMs: Long) : EngineDecision()
    data class NoMatch(val packageName: String, val result: RuleMatchResult) : EngineDecision()
    data class AllowedUnderQuota(
        val rule: AppRule,
        val result: RuleMatchResult,
        val remainingAllowanceMs: Long
    ) : EngineDecision()
    data class DryRunBlocked(val rule: AppRule, val result: RuleMatchResult) : EngineDecision()
    data class Blocked(
        val rule: AppRule,
        val result: RuleMatchResult,
        val backActionSucceeded: Boolean
    ) : EngineDecision()
}

/**
 * Coordinates event filtering, active-window safety checks, rule evaluation,
 * debouncing, dry-run logging, and back-action dispatch.
 */
class BlockingEngine(
    private val ruleRegistry: RuleRegistry = RuleRegistry,
    private val debouncer: Debouncer
) {

    fun processEvent(
        eventType: Int,
        eventPackageName: String?,
        rootPackageName: String?,
        inspectorProvider: () -> UiInspector?,
        enabledPackages: Set<String> = ruleRegistry.getSupportedPackages(),
        isDryRun: Boolean = false,
        isProtectionPaused: Boolean = false,
        isWithinStudySchedule: Boolean = true,
        remainingAllowanceMsProvider: () -> Long = { 0L },
        onTriggerBack: () -> Boolean
    ): EngineDecision {
        if (isProtectionPaused) {
            return EngineDecision.Ignored("Protection paused by user")
        }

        if (!isWithinStudySchedule) {
            return EngineDecision.Ignored("Outside scheduled study hours")
        }

        if (!isRelevantEventType(eventType)) {
            return EngineDecision.Ignored("Unsupported event type: $eventType")
        }

        if (eventPackageName.isNullOrBlank()) {
            return EngineDecision.Ignored("Missing event package name")
        }

        if (eventPackageName !in enabledPackages) {
            return EngineDecision.Ignored("Package disabled or unmonitored: $eventPackageName")
        }

        val rule = ruleRegistry.getRuleForPackage(eventPackageName)
            ?: return EngineDecision.Ignored("No rule registered for package: $eventPackageName")

        if (rootPackageName != null && rootPackageName != rule.packageName) {
            return EngineDecision.Ignored(
                "Active root window belongs to $rootPackageName, expected ${rule.packageName}"
            )
        }

        if (debouncer.isInCooldown()) {
            return EngineDecision.InCooldown(rule.packageName, debouncer.remainingCooldownMs())
        }

        val inspector = try {
            inspectorProvider()
        } catch (e: Exception) {
            return EngineDecision.Ignored("UI inspection provider failed: ${e.javaClass.simpleName}")
        } ?: return EngineDecision.Ignored("Active window root unavailable")

        val matchResult = try {
            rule.evaluate(inspector)
        } catch (e: Exception) {
            return EngineDecision.Ignored("Rule evaluation failed: ${e.javaClass.simpleName}")
        }
        if (!matchResult.isMatch) {
            return EngineDecision.NoMatch(rule.packageName, matchResult)
        }

        val remainingAllowanceMs = remainingAllowanceMsProvider().coerceAtLeast(0L)
        if (remainingAllowanceMs > 0L) {
            return EngineDecision.AllowedUnderQuota(rule, matchResult, remainingAllowanceMs)
        }

        if (!debouncer.tryAcquire()) {
            return EngineDecision.InCooldown(rule.packageName, debouncer.remainingCooldownMs())
        }

        if (isDryRun) {
            return EngineDecision.DryRunBlocked(rule, matchResult)
        }

        val succeeded = try {
            onTriggerBack()
        } catch (_: Exception) {
            false
        }
        return EngineDecision.Blocked(rule, matchResult, succeeded)
    }

    private fun isRelevantEventType(eventType: Int): Boolean {
        return eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
    }
}
