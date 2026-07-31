package com.obey.app.data.reader

/**
 * Accumulates time spent reading.
 *
 * Deliberately dependency-free: the clock and the persist call are both
 * injected, so the accounting is unit testable with a fake clock and no Android
 * involved.
 *
 * Two correctness decisions worth keeping:
 *  - the clock must be MONOTONIC (SystemClock.elapsedRealtime), never wall
 *    time. An NTP correction or the user changing the clock would otherwise
 *    add or remove reading time that never happened.
 *  - elapsed spans longer than [MAX_PLAUSIBLE_SPAN_SECONDS] are discarded. A
 *    single span that long means the screen was left open and forgotten, not
 *    that anyone read for that long.
 */
class ReadingTimer(
    private val monotonicMillis: () -> Long,
    private val persist: suspend (seconds: Long) -> Unit,
) {

    private var runningSince: Long? = null

    /** Whole seconds observed but not yet persisted. */
    private var unflushedSeconds: Long = 0

    /** Sub-second remainder, carried so repeated flushes don't lose fractions. */
    private var carriedMillis: Long = 0

    val isRunning: Boolean get() = runningSince != null

    fun start() {
        if (runningSince != null) return
        runningSince = monotonicMillis()
    }

    /**
     * Fold elapsed time into the pending total and persist it.
     * Safe to call while running -- the timer keeps going from now.
     */
    suspend fun flush() {
        accumulate()
        val seconds = unflushedSeconds
        if (seconds <= 0) return
        unflushedSeconds = 0
        persist(seconds)
    }

    /** Stop counting and persist whatever is outstanding. */
    suspend fun stop() {
        accumulate()
        runningSince = null
        val seconds = unflushedSeconds
        unflushedSeconds = 0
        carriedMillis = 0
        if (seconds > 0) persist(seconds)
    }

    private fun accumulate() {
        val startedAt = runningSince ?: return
        val now = monotonicMillis()
        runningSince = now

        val elapsed = now - startedAt
        // Negative would mean the monotonic clock went backwards; ignore rather
        // than subtract time the user did spend reading.
        if (elapsed <= 0) return
        if (elapsed > MAX_PLAUSIBLE_SPAN_SECONDS * 1_000) return

        val total = elapsed + carriedMillis
        unflushedSeconds += total / 1_000
        carriedMillis = total % 1_000
    }

    private companion object {
        /** 2 hours in one uninterrupted span is left-open, not reading. */
        const val MAX_PLAUSIBLE_SPAN_SECONDS = 2L * 60 * 60
    }
}
