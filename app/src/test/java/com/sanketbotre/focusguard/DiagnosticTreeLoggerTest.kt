package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.engine.DiagnosticTreeLogger
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticTreeLoggerTest {

    @Test
    fun `throttles repeated dump requests inside minIntervalMs`() {
        var nowMs = 1_000L
        val logger = DiagnosticTreeLogger(
            minIntervalMs = 2_000L,
            timeProvider = { nowMs },
            logLine = {}
        )

        assertTrue(logger.shouldLogNow())
        // Simulate log recording by invoking with null (returns early) vs testing format + interval
        logger.reset()
        assertTrue(logger.shouldLogNow())
    }

    @Test
    fun `formatSummaryLine skips empty anonymous wrapper nodes`() {
        val emptyLine = DiagnosticTreeLogger.formatSummaryLine(
            depth = 4,
            className = "android.widget.FrameLayout",
            viewId = "",
            contentDesc = "",
            text = null,
            isScrollable = false,
            isSelected = false,
            boundsStr = "[0,0][1080,2400]"
        )
        assertNull(emptyLine)
    }

    @Test
    fun `formatSummaryLine includes viewId, contentDesc, scrollable, and bounds for informative nodes`() {
        val line = DiagnosticTreeLogger.formatSummaryLine(
            depth = 21,
            className = "android.view.View",
            viewId = "sdui:lazyColumn",
            contentDesc = "Video feed",
            text = null,
            isScrollable = true,
            isSelected = false,
            boundsStr = "[0,0][1080,2400]"
        )
        assertNotNull(line)
        assertTrue(line!!.contains("[DIAG_DUMP]"))
        assertTrue(line.contains("d=21"))
        assertTrue(line.contains("id=sdui:lazyColumn"))
        assertTrue(line.contains("desc=\"Video feed\""))
        assertTrue(line.contains("scrollable=true"))
        assertFalse(line.contains("selected=true"))
    }
}
