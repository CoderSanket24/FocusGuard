package com.sanketbotre.focusguard

import android.view.accessibility.AccessibilityEvent
import com.sanketbotre.focusguard.engine.BlockingEngine
import com.sanketbotre.focusguard.engine.Debouncer
import com.sanketbotre.focusguard.engine.EngineDecision
import com.sanketbotre.focusguard.reconnaissance.DumpNodeUiInspector
import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures
import com.sanketbotre.focusguard.reconnaissance.UiHierarchyAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BlockingEngineTest {

    private fun loadInspector(fixtureFilename: String): DumpNodeUiInspector {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/$fixtureFilename")
        val xml = stream?.bufferedReader()?.use { it.readText() }
            ?: File("src/test/resources/fixtures/$fixtureFilename").readText()
        val nodes = UiHierarchyAnalyzer.parseDumpXml(xml)
        return DumpNodeUiInspector(nodes)
    }

    @Test
    fun `rapid burst of YouTube Shorts events triggers GLOBAL_ACTION_BACK exactly once within cooldown`() {
        var nowMs = 1_000L
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { nowMs })
        val engine = BlockingEngine(debouncer = debouncer)
        val shortsInspector = loadInspector("youtube_shorts_player.xml")

        var backPressCount = 0
        var inspectorLookups = 0

        // Burst of 5 events in 100ms
        val decisions = mutableListOf<EngineDecision>()
        repeat(5) { idx ->
            val eventType = if (idx == 0) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            } else {
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            }
            decisions.add(
                engine.processEvent(
                    eventType = eventType,
                    eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                    rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                    inspectorProvider = {
                        inspectorLookups++
                        shortsInspector
                    },
                    isDryRun = false,
                    onTriggerBack = {
                        backPressCount++
                        true
                    }
                )
            )
            nowMs += 25L
        }

        assertEquals(1, backPressCount)
        assertEquals(1, inspectorLookups)
        assertTrue(decisions[0] is EngineDecision.Blocked)
        assertTrue((decisions[0] as EngineDecision.Blocked).backActionSucceeded)
        for (i in 1..4) {
            assertTrue("Event $i should be debounced", decisions[i] is EngineDecision.InCooldown)
        }

        // Advance past cooldown (total elapsed >= 750ms) and verify re-entry blocks again
        nowMs = 1_750L
        val nextDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { shortsInspector },
            isDryRun = false,
            onTriggerBack = {
                backPressCount++
                true
            }
        )
        assertTrue(nextDecision is EngineDecision.Blocked)
        assertEquals(2, backPressCount)
    }

    @Test
    fun `dry-run mode detects match and debounces without triggering back navigation`() {
        var nowMs = 2_000L
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { nowMs })
        val engine = BlockingEngine(debouncer = debouncer)
        val shortsInspector = loadInspector("youtube_shorts_player.xml")

        var backPressCount = 0

        val first = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { shortsInspector },
            isDryRun = true,
            onTriggerBack = {
                backPressCount++
                true
            }
        )

        assertTrue(first is EngineDecision.DryRunBlocked)
        assertEquals(0, backPressCount)

        // Duplicate event 50ms later should still debounce even in dry-run mode
        nowMs += 50L
        val second = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { shortsInspector },
            isDryRun = true,
            onTriggerBack = {
                backPressCount++
                true
            }
        )

        assertTrue(second is EngineDecision.InCooldown)
        assertEquals(0, backPressCount)
    }

    @Test
    fun `home feed shelves never trigger back navigation`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
        val engine = BlockingEngine(debouncer = debouncer)
        var backPressCount = 0

        val ytShelfInspector = loadInspector("youtube_home_shelf.xml")
        val ytDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { ytShelfInspector },
            onTriggerBack = {
                backPressCount++
                true
            }
        )
        assertTrue(ytDecision is EngineDecision.NoMatch)
        assertFalse(debouncer.isInCooldown())

        val lnFeedInspector = loadInspector("linkedin_home_feed.xml")
        val lnDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            eventPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
            inspectorProvider = { lnFeedInspector },
            onTriggerBack = {
                backPressCount++
                true
            }
        )
        assertTrue(lnDecision is EngineDecision.NoMatch)
        assertEquals(0, backPressCount)
    }

    @Test
    fun `ignores irrelevant event types without inspecting window`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
        val engine = BlockingEngine(debouncer = debouncer)
        var inspectorCalled = false

        val decision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = {
                inspectorCalled = true
                null
            },
            onTriggerBack = { true }
        )

        assertTrue(decision is EngineDecision.Ignored)
        assertFalse(inspectorCalled)
    }

    @Test
    fun `ignores event when active root window belongs to a different app such as SystemUI`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
        val engine = BlockingEngine(debouncer = debouncer)
        var inspectorCalled = false
        var backPressCount = 0

        val decision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = "com.android.systemui",
            inspectorProvider = {
                inspectorCalled = true
                null
            },
            onTriggerBack = {
                backPressCount++
                true
            }
        )

        assertTrue(decision is EngineDecision.Ignored)
        assertFalse(inspectorCalled)
        assertEquals(0, backPressCount)
    }

    @Test
    fun `respects enabledPackages filter and disables blocking when package excluded`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
        val engine = BlockingEngine(debouncer = debouncer)
        val lnInspector = loadInspector("linkedin_video_player.xml")
        var backPressCount = 0

        val decision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
            inspectorProvider = { lnInspector },
            enabledPackages = setOf(TargetAppSignatures.YouTube.PACKAGE_NAME),
            onTriggerBack = {
                backPressCount++
                true
            }
        )

        assertTrue(decision is EngineDecision.Ignored)
        assertEquals(0, backPressCount)
    }

    @Test
    fun `handles null root window safely without activating cooldown`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
        val engine = BlockingEngine(debouncer = debouncer)

        val decision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = null,
            inspectorProvider = { null },
            onTriggerBack = { true }
        )

        assertTrue(decision is EngineDecision.Ignored)
        assertFalse(debouncer.isInCooldown())
    }

    @Test
    fun `records cooldown even if performGlobalAction returns false to avoid tight retry loops`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
        val engine = BlockingEngine(debouncer = debouncer)
        val lnInspector = loadInspector("linkedin_video_player.xml")

        val decision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
            inspectorProvider = { lnInspector },
            onTriggerBack = { false }
        )

        assertTrue(decision is EngineDecision.Blocked)
        assertFalse((decision as EngineDecision.Blocked).backActionSucceeded)
        assertTrue(debouncer.isInCooldown())
    }

    @Test
    fun `ignores events when protection is paused or outside scheduled study hours`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
        val engine = BlockingEngine(debouncer = debouncer)
        val ytShorts = loadInspector("youtube_shorts_player.xml")
        var inspectorCalls = 0
        var backCalls = 0

        val pausedDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = {
                inspectorCalls++
                ytShorts
            },
            isProtectionPaused = true,
            isWithinStudySchedule = true,
            onTriggerBack = {
                backCalls++
                true
            }
        )
        assertTrue(pausedDecision is EngineDecision.Ignored)

        val outsideScheduleDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = {
                inspectorCalls++
                ytShorts
            },
            isProtectionPaused = false,
            isWithinStudySchedule = false,
            onTriggerBack = {
                backCalls++
                true
            }
        )
        assertTrue(outsideScheduleDecision is EngineDecision.Ignored)
        assertEquals(0, inspectorCalls)
        assertEquals(0, backCalls)
    }

    @Test
    fun `daily allowance grants AllowedUnderQuota without debouncing then blocks immediately when exhausted`() {
        var nowMs = 10_000L
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { nowMs })
        val engine = BlockingEngine(debouncer = debouncer)
        val ytShorts = loadInspector("youtube_shorts_player.xml")

        var remainingAllowanceMs = 5_000L
        var backCalls = 0

        val allowedDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { ytShorts },
            remainingAllowanceMsProvider = { remainingAllowanceMs },
            onTriggerBack = {
                backCalls++
                true
            }
        )
        assertTrue(allowedDecision is EngineDecision.AllowedUnderQuota)
        assertEquals(5_000L, (allowedDecision as EngineDecision.AllowedUnderQuota).remainingAllowanceMs)
        assertEquals(0, backCalls)
        assertFalse(debouncer.isInCooldown())

        // Quota reaches zero 50ms later -> blocks immediately with no leftover cooldown delay
        nowMs += 50L
        remainingAllowanceMs = 0L
        val exhaustedDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { ytShorts },
            remainingAllowanceMsProvider = { remainingAllowanceMs },
            onTriggerBack = {
                backCalls++
                true
            }
        )
        assertTrue(exhaustedDecision is EngineDecision.Blocked)
        assertEquals(1, backCalls)
    }
}
