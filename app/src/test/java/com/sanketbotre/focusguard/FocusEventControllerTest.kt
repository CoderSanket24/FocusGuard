package com.sanketbotre.focusguard

import android.view.accessibility.AccessibilityEvent
import com.sanketbotre.focusguard.engine.BlockingEngine
import com.sanketbotre.focusguard.engine.Debouncer
import com.sanketbotre.focusguard.engine.EngineDecision
import com.sanketbotre.focusguard.engine.FocusEventController
import com.sanketbotre.focusguard.reconnaissance.DumpNodeUiInspector
import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures
import com.sanketbotre.focusguard.reconnaissance.UiHierarchyAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FocusEventControllerTest {

    private fun loadInspector(fixtureFilename: String): DumpNodeUiInspector {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/$fixtureFilename")
        val xml = stream?.bufferedReader()?.use { it.readText() }
            ?: File("src/test/resources/fixtures/$fixtureFilename").readText()
        return DumpNodeUiInspector(UiHierarchyAnalyzer.parseDumpXml(xml))
    }

    @Test
    fun `rapid-tap into Shorts during cooldown schedules post-cooldown recheck and catches static loading screen`() {
        var nowMs = 1_000L
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { nowMs })
        val engine = BlockingEngine(debouncer = debouncer)

        var scheduledDelayMs: Long? = null
        var scheduledAction: (() -> Unit)? = null

        val controller = FocusEventController(
            blockingEngine = engine,
            debouncer = debouncer,
            recheckBufferMs = 60L,
            scheduleRecheck = { delayMs, action ->
                scheduledDelayMs = delayMs
                scheduledAction = action
            },
            cancelRecheck = {
                scheduledDelayMs = null
                scheduledAction = null
            }
        )

        val ytShorts = loadInspector("youtube_shorts_player.xml")
        val ytShelf = loadInspector("youtube_home_shelf.xml")
        var currentInspector = ytShorts
        var backPressCount = 0
        var rootLookupCount = 0

        lateinit var recheckCallback: () -> Unit
        recheckCallback = {
            controller.handleScheduledRecheck(
                rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                inspectorProvider = { currentInspector },
                enabledPackages = setOf(TargetAppSignatures.YouTube.PACKAGE_NAME),
                isDryRun = false,
                onTriggerBack = {
                    backPressCount++
                    true
                },
                recheckWindowCallback = recheckCallback
            )
        }

        // 1. Tap 1 opens Shorts -> blocks immediately & schedules recheck
        val tap1 = controller.handleIncomingEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageNameProvider = {
                rootLookupCount++
                TargetAppSignatures.YouTube.PACKAGE_NAME
            },
            inspectorProvider = { currentInspector },
            enabledPackages = setOf(TargetAppSignatures.YouTube.PACKAGE_NAME),
            isDryRun = false,
            onTriggerBack = {
                backPressCount++
                true
            },
            recheckWindowCallback = recheckCallback
        )
        assertTrue(tap1 is EngineDecision.Blocked)
        assertEquals(1, backPressCount)
        assertEquals(1, rootLookupCount)
        assertNotNull(scheduledAction)

        // 2. User rapidly taps Shorts 3 more times inside cooldown (at +150ms, +300ms, +450ms)
        repeat(3) {
            nowMs += 150L
            val rapidDecision = controller.handleIncomingEvent(
                eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                rootPackageNameProvider = {
                    rootLookupCount++
                    TargetAppSignatures.YouTube.PACKAGE_NAME
                },
                inspectorProvider = { currentInspector },
                enabledPackages = setOf(TargetAppSignatures.YouTube.PACKAGE_NAME),
                isDryRun = false,
                onTriggerBack = {
                    backPressCount++
                    true
                },
                recheckWindowCallback = recheckCallback
            )
            assertTrue(rapidDecision is EngineDecision.InCooldown)
        }
        // During cooldown, rootInActiveWindow IPC was not called and no extra back pressed
        assertEquals(1, rootLookupCount)
        assertEquals(1, backPressCount)
        assertEquals(300L + 60L, scheduledDelayMs)

        // 3. Cooldown elapses while Short is sitting in static/loading state with ZERO new events
        nowMs += scheduledDelayMs!!
        val actionToRun = scheduledAction!!
        scheduledAction = null
        actionToRun.invoke()

        // Post-cooldown recheck catches the lingering Short and triggers Back!
        assertEquals(2, backPressCount)

        // 4. Follow-up verification after returning safely to Home shelf sees NoMatch and stops scheduling
        nowMs += scheduledDelayMs!!
        currentInspector = ytShelf
        val followUp = scheduledAction!!
        scheduledAction = null
        followUp.invoke()

        assertEquals(2, backPressCount)
        assertNull("Recheck chain must stop once user is back on safe Home screen", scheduledAction)
    }

    @Test
    fun `scheduled recheck caps consecutive automatic back presses to prevent infinite loops`() {
        var nowMs = 1_000L
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { nowMs })
        val engine = BlockingEngine(debouncer = debouncer)

        var scheduledAction: (() -> Unit)? = null
        val controller = FocusEventController(
            blockingEngine = engine,
            debouncer = debouncer,
            recheckBufferMs = 60L,
            scheduleRecheck = { _, action -> scheduledAction = action },
            cancelRecheck = { scheduledAction = null }
        )

        val ytShorts = loadInspector("youtube_shorts_player.xml")
        var backPressCount = 0

        lateinit var recheckCallback: () -> Unit
        recheckCallback = {
            controller.handleScheduledRecheck(
                rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                inspectorProvider = { ytShorts },
                enabledPackages = setOf(TargetAppSignatures.YouTube.PACKAGE_NAME),
                isDryRun = false,
                onTriggerBack = {
                    backPressCount++
                    false // Simulate OS failing to dismiss window
                },
                recheckWindowCallback = recheckCallback
            )
        }

        controller.handleIncomingEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageNameProvider = { TargetAppSignatures.YouTube.PACKAGE_NAME },
            inspectorProvider = { ytShorts },
            enabledPackages = setOf(TargetAppSignatures.YouTube.PACKAGE_NAME),
            isDryRun = false,
            onTriggerBack = {
                backPressCount++
                false
            },
            recheckWindowCallback = recheckCallback
        )

        // Drain auto rechecks even when Shorts refuses to close
        var steps = 0
        while (scheduledAction != null && steps < 10) {
            nowMs += 810L
            val next = scheduledAction!!
            scheduledAction = null
            next.invoke()
            steps++
        }

        assertEquals(1 + FocusEventController.MAX_CONSECUTIVE_AUTO_RECHECKS, backPressCount)
        assertFalse(scheduledAction != null)
    }

    @Test
    fun `skips root IPC and scheduling when paused or outside study hours`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
        val engine = BlockingEngine(debouncer = debouncer)
        var scheduled = false
        var rootLookups = 0

        val controller = FocusEventController(
            blockingEngine = engine,
            debouncer = debouncer,
            scheduleRecheck = { _, _ -> scheduled = true },
            cancelRecheck = { scheduled = false }
        )

        val ytShorts = loadInspector("youtube_shorts_player.xml")
        val outsideDecision = controller.handleIncomingEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageNameProvider = {
                rootLookups++
                TargetAppSignatures.YouTube.PACKAGE_NAME
            },
            inspectorProvider = { ytShorts },
            enabledPackages = setOf(TargetAppSignatures.YouTube.PACKAGE_NAME),
            isDryRun = false,
            isProtectionPaused = false,
            isWithinStudySchedule = false,
            onTriggerBack = { true },
            recheckWindowCallback = {}
        )

        assertTrue(outsideDecision is EngineDecision.Ignored)
        assertEquals(0, rootLookups)
        assertFalse(scheduled)
    }
}
