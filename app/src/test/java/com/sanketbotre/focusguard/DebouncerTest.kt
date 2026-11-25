package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.engine.Debouncer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebouncerTest {

    @Test
    fun `first trigger succeeds even when monotonic clock starts at zero`() {
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { 0L })

        assertFalse(debouncer.isInCooldown())
        assertEquals(0L, debouncer.remainingCooldownMs())
        assertTrue(debouncer.tryAcquire())
        assertTrue(debouncer.isInCooldown())
    }

    @Test
    fun `blocks duplicate triggers inside cooldown window and allows after boundary`() {
        var nowMs = 10_000L
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { nowMs })

        assertTrue(debouncer.tryAcquire())

        nowMs += 500L
        assertTrue(debouncer.isInCooldown())
        assertEquals(250L, debouncer.remainingCooldownMs())
        assertFalse(debouncer.tryAcquire())

        // 1ms before boundary
        nowMs += 249L
        assertTrue(debouncer.isInCooldown())
        assertEquals(1L, debouncer.remainingCooldownMs())
        assertFalse(debouncer.tryAcquire())

        // Exact boundary (750ms elapsed)
        nowMs += 1L
        assertFalse(debouncer.isInCooldown())
        assertEquals(0L, debouncer.remainingCooldownMs())
        assertTrue(debouncer.tryAcquire())
    }

    @Test
    fun `reset immediately clears active cooldown`() {
        var nowMs = 1_000L
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { nowMs })

        assertTrue(debouncer.tryAcquire())
        assertTrue(debouncer.isInCooldown())

        debouncer.reset()
        assertFalse(debouncer.isInCooldown())
        assertEquals(0L, debouncer.remainingCooldownMs())
        assertTrue(debouncer.tryAcquire())
    }

    @Test
    fun `zero cooldown never blocks consecutive triggers`() {
        val debouncer = Debouncer(cooldownMs = 0L, timeProvider = { 500L })

        assertTrue(debouncer.tryAcquire())
        assertFalse(debouncer.isInCooldown())
        assertTrue(debouncer.tryAcquire())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative cooldown throws IllegalArgumentException`() {
        Debouncer(cooldownMs = -1L, timeProvider = { 0L })
    }

    @Test
    fun `recovers safely if time provider moves backwards`() {
        var nowMs = 5_000L
        val debouncer = Debouncer(cooldownMs = 750L, timeProvider = { nowMs })

        assertTrue(debouncer.tryAcquire())
        nowMs = 4_000L // Backwards jump
        assertFalse(debouncer.isInCooldown())
        assertTrue(debouncer.tryAcquire())
    }
}
