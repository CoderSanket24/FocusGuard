package com.sanketbotre.focusguard.engine

/**
 * Pure state machine tracking wall-clock consumption during an active Daily Mindful Allowance
 * short-form viewing session. Clamps per-tick elapsed deltas so device sleep or Doze delays
 * never drain a user's daily quota unfairly.
 */
class AllowanceSessionTracker(
    private val maxTickDeltaMs: Long = DEFAULT_MAX_TICK_DELTA_MS
) {
    var activePackage: String? = null
        private set

    private var lastTickWallMs: Long = 0L

    val isActive: Boolean
        get() = activePackage != null

    /**
     * Begins a session for [packageName] or advances the active session and returns the clamped
     * elapsed milliseconds to charge since the previous update.
     */
    @Synchronized
    fun onMatchedFrame(packageName: String, nowWallMs: Long): Long {
        if (activePackage != packageName) {
            activePackage = packageName
            lastTickWallMs = nowWallMs
            return 0L
        }
        val elapsed = (nowWallMs - lastTickWallMs).coerceIn(0L, maxTickDeltaMs)
        lastTickWallMs = nowWallMs
        return elapsed
    }

    /**
     * Closes the active session (if any) and returns final clamped elapsed milliseconds to charge.
     */
    @Synchronized
    fun stopSession(nowWallMs: Long): Long {
        if (activePackage == null) return 0L
        val elapsed = (nowWallMs - lastTickWallMs).coerceIn(0L, maxTickDeltaMs)
        activePackage = null
        lastTickWallMs = 0L
        return elapsed
    }

    @Synchronized
    fun reset() {
        activePackage = null
        lastTickWallMs = 0L
    }

    companion object {
        const val DEFAULT_MAX_TICK_DELTA_MS = 2_500L
        const val TICK_INTERVAL_MS = 1_500L
    }
}
