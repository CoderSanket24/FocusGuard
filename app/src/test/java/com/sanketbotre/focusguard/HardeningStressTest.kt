package com.sanketbotre.focusguard

import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.sanketbotre.focusguard.engine.BlockingEngine
import com.sanketbotre.focusguard.engine.Debouncer
import com.sanketbotre.focusguard.engine.EngineDecision
import com.sanketbotre.focusguard.reconnaissance.DumpNodeUiInspector
import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures
import com.sanketbotre.focusguard.reconnaissance.UiHierarchyAnalyzer
import com.sanketbotre.focusguard.rules.UiInspector
import com.sanketbotre.focusguard.util.BatteryOptimizationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class HardeningStressTest {

    private fun loadInspector(fixtureFilename: String): DumpNodeUiInspector {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/$fixtureFilename")
        val xml = stream?.bufferedReader()?.use { it.readText() }
            ?: File("src/test/resources/fixtures/$fixtureFilename").readText()
        return DumpNodeUiInspector(UiHierarchyAnalyzer.parseDumpXml(xml))
    }

    @Test
    fun `rapid-tap and long study session stress test avoids false exits and double-backs`() {
        var nowMs = 0L
        val debouncer = Debouncer(cooldownMs = Debouncer.DEFAULT_COOLDOWN_MS, timeProvider = { nowMs })
        val engine = BlockingEngine(debouncer = debouncer)

        val ytShorts = loadInspector("youtube_shorts_player.xml")
        val ytShelf = loadInspector("youtube_home_shelf.xml")
        val lnVideo = loadInspector("linkedin_video_player.xml")
        val lnFeed = loadInspector("linkedin_home_feed.xml")

        var totalBacks = 0

        // Simulate 10 separate study-session temptations interleaved with heavy feed browsing
        repeat(10) { cycle ->
            // 1. User browses YouTube Home Feed with Shorts shelf visible (20 rapid scroll content events)
            repeat(20) {
                nowMs += 30L
                val decision = engine.processEvent(
                    eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                    eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                    rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                    inspectorProvider = { ytShelf },
                    onTriggerBack = {
                        totalBacks++
                        true
                    }
                )
                assertTrue(decision is EngineDecision.NoMatch)
            }

            // 2. User taps a Short -> bursts 15 rapid events within 300ms
            val backsBeforeShort = totalBacks
            repeat(15) { idx ->
                nowMs += 20L
                engine.processEvent(
                    eventType = if (idx == 0) {
                        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    } else {
                        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                    },
                    eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                    rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                    inspectorProvider = { ytShorts },
                    onTriggerBack = {
                        totalBacks++
                        true
                    }
                )
            }
            assertEquals("Cycle $cycle: 15 rapid Shorts events must produce 1 back", backsBeforeShort + 1, totalBacks)

            // Wait out cooldown and browse LinkedIn feed safely
            nowMs += 1_000L
            repeat(15) {
                nowMs += 40L
                val decision = engine.processEvent(
                    eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                    eventPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
                    rootPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
                    inspectorProvider = { lnFeed },
                    onTriggerBack = {
                        totalBacks++
                        true
                    }
                )
                assertTrue(decision is EngineDecision.NoMatch)
            }

            // 3. User opens LinkedIn immersive video -> bursts 10 events in 200ms
            val backsBeforeLn = totalBacks
            repeat(10) {
                nowMs += 20L
                engine.processEvent(
                    eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                    eventPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
                    rootPackageName = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
                    inspectorProvider = { lnVideo },
                    onTriggerBack = {
                        totalBacks++
                        true
                    }
                )
            }
            assertEquals("Cycle $cycle: 10 rapid LinkedIn video events must produce 1 back", backsBeforeLn + 1, totalBacks)

            // Advance 1 minute between study cycles
            nowMs += 60_000L
        }

        assertEquals(20, totalBacks)
    }

    @Test
    fun `concurrent threads racing on Debouncer allow only one acquisition per cooldown`() {
        val threadCount = 8
        val executor = Executors.newFixedThreadPool(threadCount)
        try {
            val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
            val startLatch = CountDownLatch(1)
            val doneLatch = CountDownLatch(threadCount)
            val acquiredCount = AtomicInteger(0)

            repeat(threadCount) {
                executor.submit {
                    startLatch.await()
                    if (debouncer.tryAcquire()) {
                        acquiredCount.incrementAndGet()
                    }
                    doneLatch.countDown()
                }
            }

            startLatch.countDown()
            assertTrue(doneLatch.await(5, TimeUnit.SECONDS))
            assertEquals("Only one concurrent caller may acquire inside cooldown", 1, acquiredCount.get())
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `split-screen and PiP cross-window events never trigger back on foreground third-party apps`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 10_000L })
        val engine = BlockingEngine(debouncer = debouncer)
        val ytShorts = loadInspector("youtube_shorts_player.xml")
        var backs = 0

        val foreignWindows = listOf(
            "com.whatsapp",
            "com.android.systemui",
            "com.google.android.inputmethod.latin",
            "com.android.launcher"
        )

        for (foreignPkg in foreignWindows) {
            val decision = engine.processEvent(
                eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
                rootPackageName = foreignPkg,
                inspectorProvider = { ytShorts },
                onTriggerBack = {
                    backs++
                    true
                }
            )
            assertTrue("Expected Ignored for active window $foreignPkg", decision is EngineDecision.Ignored)
        }
        assertEquals(0, backs)
        assertFalse(debouncer.isInCooldown())
    }

    @Test
    fun `handles stale AccessibilityNodeInfo and callback exceptions gracefully without crashing`() {
        var nowMs = 1_000L
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { nowMs })
        val engine = BlockingEngine(debouncer = debouncer)

        // 1. inspectorProvider throws IllegalStateException (stale window)
        val staleProviderDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { throw IllegalStateException("Window already closed") },
            onTriggerBack = { true }
        )
        assertTrue(staleProviderDecision is EngineDecision.Ignored)
        assertFalse(debouncer.isInCooldown())

        // 2. rule.evaluate throws SecurityException mid-inspection
        val throwingInspector = object : UiInspector {
            override fun findFirstPresentViewId(viewIds: Collection<String>): String? {
                throw SecurityException("Transient permission error")
            }

            override fun findFirstMatchingContentDescription(descriptions: Collection<String>): String? = null
        }
        val throwingRuleDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { throwingInspector },
            onTriggerBack = { true }
        )
        assertTrue(throwingRuleDecision is EngineDecision.Ignored)
        assertFalse(debouncer.isInCooldown())

        // 3. onTriggerBack throws exception on valid match -> returns Blocked(succeeded=false) & enters cooldown
        val ytShorts = loadInspector("youtube_shorts_player.xml")
        val backExceptionDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { ytShorts },
            onTriggerBack = { throw RuntimeException("System binder timeout") }
        )
        assertTrue(backExceptionDecision is EngineDecision.Blocked)
        assertFalse((backExceptionDecision as EngineDecision.Blocked).backActionSucceeded)
        assertTrue(debouncer.isInCooldown())

        // 4. Engine continues operating normally once cooldown elapses
        nowMs += 1_000L
        val recoveredDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { ytShorts },
            onTriggerBack = { true }
        )
        assertTrue(recoveredDecision is EngineDecision.Blocked)
        assertTrue((recoveredDecision as EngineDecision.Blocked).backActionSucceeded)
    }

    @Test
    fun `rejects blank whitespace packages and respects mid-session toggle disable`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 5_000L })
        val engine = BlockingEngine(debouncer = debouncer)
        val ytShorts = loadInspector("youtube_shorts_player.xml")

        val blankDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = "   ",
            rootPackageName = null,
            inspectorProvider = { ytShorts },
            onTriggerBack = { true }
        )
        assertTrue(blankDecision is EngineDecision.Ignored)

        val disabledDecision = engine.processEvent(
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            rootPackageName = TargetAppSignatures.YouTube.PACKAGE_NAME,
            inspectorProvider = { ytShorts },
            enabledPackages = emptySet(),
            onTriggerBack = { true }
        )
        assertTrue(disabledDecision is EngineDecision.Ignored)
    }

    @Test
    fun `battery optimization fallback chain prioritizes direct prompt then list then app details`() {
        val expectedOrder = listOf(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        )
        assertEquals(expectedOrder, BatteryOptimizationUtils.getFallbackIntentActionOrder())
    }
}
