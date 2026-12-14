package com.sanketbotre.focusguard

import android.service.quicksettings.Tile
import com.sanketbotre.focusguard.tile.TileStateResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TileStateResolverTest {

    @Test
    fun `returns STATE_UNAVAILABLE and opens app when accessibility service is disabled`() {
        val presentation = TileStateResolver.resolve(
            isAccessibilityEnabled = false,
            isProtectionPaused = false,
            enabledAppCount = 2,
            isWithinSchedule = true
        )

        assertEquals(Tile.STATE_UNAVAILABLE, presentation.state)
        assertEquals("Setup required", presentation.subtitle)
        assertTrue(presentation.opensAppOnClick)
    }

    @Test
    fun `returns STATE_INACTIVE and opens app when zero apps are enabled`() {
        val presentation = TileStateResolver.resolve(
            isAccessibilityEnabled = true,
            isProtectionPaused = false,
            enabledAppCount = 0,
            isWithinSchedule = true
        )

        assertEquals(Tile.STATE_INACTIVE, presentation.state)
        assertEquals("No apps enabled", presentation.subtitle)
        assertTrue(presentation.opensAppOnClick)
    }

    @Test
    fun `returns STATE_INACTIVE with toggleable pause when protection is paused`() {
        val presentation = TileStateResolver.resolve(
            isAccessibilityEnabled = true,
            isProtectionPaused = true,
            enabledAppCount = 2,
            isWithinSchedule = true
        )

        assertEquals(Tile.STATE_INACTIVE, presentation.state)
        assertEquals("Paused", presentation.subtitle)
        assertFalse(presentation.opensAppOnClick)
    }

    @Test
    fun `returns STATE_INACTIVE when outside scheduled study hours`() {
        val presentation = TileStateResolver.resolve(
            isAccessibilityEnabled = true,
            isProtectionPaused = false,
            enabledAppCount = 2,
            isWithinSchedule = false
        )

        assertEquals(Tile.STATE_INACTIVE, presentation.state)
        assertEquals("Outside study hours", presentation.subtitle)
        assertTrue(presentation.opensAppOnClick)
    }

    @Test
    fun `returns STATE_ACTIVE with singular or plural app count when monitoring`() {
        val singleApp = TileStateResolver.resolve(
            isAccessibilityEnabled = true,
            isProtectionPaused = false,
            enabledAppCount = 1,
            isWithinSchedule = true
        )
        assertEquals(Tile.STATE_ACTIVE, singleApp.state)
        assertEquals("Active • 1 app", singleApp.subtitle)
        assertFalse(singleApp.opensAppOnClick)

        val multiApps = TileStateResolver.resolve(
            isAccessibilityEnabled = true,
            isProtectionPaused = false,
            enabledAppCount = 2,
            isWithinSchedule = true
        )
        assertEquals(Tile.STATE_ACTIVE, multiApps.state)
        assertEquals("Active • 2 apps", multiApps.subtitle)
        assertFalse(multiApps.opensAppOnClick)
    }

    @Test
    fun `reflects timed pause, focus session countdown, and strict mode lock on tile`() {
        val timedPaused = TileStateResolver.resolve(
            isAccessibilityEnabled = true,
            isProtectionPaused = true,
            enabledAppCount = 3,
            isWithinSchedule = true,
            pauseRemainingMs = 840_000L
        )
        assertEquals(Tile.STATE_INACTIVE, timedPaused.state)
        assertEquals("Paused • 14m", timedPaused.subtitle)
        assertFalse(timedPaused.opensAppOnClick)

        val focusStrictLocked = TileStateResolver.resolve(
            isAccessibilityEnabled = true,
            isProtectionPaused = false,
            enabledAppCount = 3,
            isWithinSchedule = true,
            isFocusSessionActive = true,
            focusSessionRemainingMs = 1_500_000L,
            isStrictLocked = true
        )
        assertEquals(Tile.STATE_ACTIVE, focusStrictLocked.state)
        assertEquals("Focus • 25m", focusStrictLocked.subtitle)
        assertTrue(focusStrictLocked.opensAppOnClick)

        val activeStrictLocked = TileStateResolver.resolve(
            isAccessibilityEnabled = true,
            isProtectionPaused = false,
            enabledAppCount = 3,
            isWithinSchedule = true,
            isStrictLocked = true
        )
        assertEquals("Active • Locked", activeStrictLocked.subtitle)
        assertTrue(activeStrictLocked.opensAppOnClick)
    }
}
