package com.juren233.hyperlyricsenhanced.root.mediacard.notification

/** Every independent resource release gets an attempt, even after a host failure. */
internal object BestEffortCleanup {
    fun run(actions: List<() -> Unit>, onFailure: (Throwable) -> Unit) {
        actions.forEach { action ->
            runCatching { action() }.onFailure { error ->
                runCatching { onFailure(error) }
            }
        }
    }
}
