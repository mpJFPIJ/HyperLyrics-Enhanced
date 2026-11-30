package com.juren233.hyperlyricsenhanced.root.mediacard.island

/** Continue independent release work after native View or logger failures. */
internal object AmbientFlowCleanup {
    fun run(actions: List<() -> Unit>, onFailure: (Throwable) -> Unit = {}) {
        actions.forEach { action ->
            runCatching { action() }.onFailure { error ->
                runCatching { onFailure(error) }
            }
        }
    }
}
