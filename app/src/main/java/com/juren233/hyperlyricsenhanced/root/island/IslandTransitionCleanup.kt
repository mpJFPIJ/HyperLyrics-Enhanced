package com.juren233.hyperlyricsenhanced.root.island

/** Complete all independent morph teardown steps even if a host setter fails. */
internal object IslandTransitionCleanup {
    fun run(actions: List<() -> Unit>, onFailure: (Throwable) -> Unit) {
        actions.forEach { action ->
            runCatching { action() }.onFailure { error ->
                runCatching { onFailure(error) }
            }
        }
    }
}
