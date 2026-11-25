package com.sanketbotre.focusguard.engine

/**
 * Thread-safe cooldown timer that prevents duplicate GLOBAL_ACTION_BACK dispatches
 * during rapid bursts of accessibility window/content events.
 */
class Debouncer(
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val timeProvider: () -> Long
) {
    init {
        require(cooldownMs >= 0L) { "cooldownMs must be non-negative" }
    }

    private val lock = Any()
    private var lastTriggerTimeMs: Long? = null

    fun isInCooldown(): Boolean = synchronized(lock) {
        remainingCooldownMsLocked() > 0L
    }

    fun remainingCooldownMs(): Long = synchronized(lock) {
        remainingCooldownMsLocked()
    }

    /**
     * Atomically checks cooldown and records a new trigger timestamp if allowed.
     * Returns true if the caller acquired permission to trigger; false if still in cooldown.
     */
    fun tryAcquire(): Boolean = synchronized(lock) {
        if (remainingCooldownMsLocked() > 0L) {
            return@synchronized false
        }
        lastTriggerTimeMs = timeProvider()
        true
    }

    fun reset() = synchronized(lock) {
        lastTriggerTimeMs = null
    }

    private fun remainingCooldownMsLocked(): Long {
        val last = lastTriggerTimeMs ?: return 0L
        val elapsed = timeProvider() - last
        if (elapsed < 0L) {
            // Clock moved backwards (should not happen with elapsedRealtime, recover safely)
            lastTriggerTimeMs = null
            return 0L
        }
        val remaining = cooldownMs - elapsed
        return if (remaining > 0L) remaining else 0L
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 750L
    }
}
