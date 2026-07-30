package com.obey.spike

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Dirt-simple shared state between the Activity and the Service.
 *
 * They live in the same process, so a singleton is enough for a spike. The real
 * app will use the AppContainer + DataStore instead.
 */
object SpikeState {
    /** Package name of whatever is in the foreground right now. */
    val foregroundPackage = MutableStateFlow<String?>(null)

    /** The app the user picked to trigger the overlay on. */
    val targetPackage = MutableStateFlow<String?>(null)

    val serviceRunning = MutableStateFlow(false)

    /** Counts successful polls, so the UI can prove the loop is really ticking. */
    val pollCount = MutableStateFlow(0)
}
