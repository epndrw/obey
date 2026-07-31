package com.obey.app.limits

import java.util.concurrent.atomic.AtomicReference

/**
 * Tracks an in-progress "read for N minutes to continue" challenge.
 *
 * The requirement is that only GENUINE foreground reading counts. That is why
 * this measures nothing itself: it is fed by the reader's existing
 * ReadingTimer, which is driven by Activity lifecycle and already stops on
 * pause. Backgrounding the reader stops the timer, so seconds cannot accrue
 * while the user is somewhere else — which is exactly the loophole a naive
 * wall-clock deadline would leave open.
 *
 * Process-global because the overlay (service), the reader (activity) and the
 * grant (repository) are three different components observing one challenge.
 */
object ReadToContinue {

    data class Challenge(
        val packageName: String,
        val requiredSeconds: Int,
        val accruedSeconds: Int = 0,
    ) {
        val isComplete: Boolean get() = accruedSeconds >= requiredSeconds
        val remainingSeconds: Int get() = (requiredSeconds - accruedSeconds).coerceAtLeast(0)
    }

    private val current = AtomicReference<Challenge?>(null)

    val active: Challenge? get() = current.get()

    fun begin(packageName: String, minutes: Int) {
        current.set(Challenge(packageName, minutes * 60))
    }

    /**
     * Feed in genuinely-read seconds.
     * @return the challenge if this completed it, else null.
     */
    fun credit(seconds: Long): Challenge? {
        while (true) {
            val existing = current.get() ?: return null
            if (existing.isComplete) return null

            val updated = existing.copy(
                accruedSeconds = existing.accruedSeconds + seconds.toInt(),
            )
            if (current.compareAndSet(existing, updated)) {
                return if (updated.isComplete) updated else null
            }
        }
    }

    fun clear() {
        current.set(null)
    }

    /** Reading earned by the challenge buys a real working session, not seconds. */
    const val GRANT_MILLIS = 30 * 60_000L
}
