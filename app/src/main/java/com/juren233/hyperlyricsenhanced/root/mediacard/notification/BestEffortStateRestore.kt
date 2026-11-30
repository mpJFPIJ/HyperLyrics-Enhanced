package com.juren233.hyperlyricsenhanced.root.mediacard.notification

/** Retire old owner state before invoking host setters, then attempt every restore. */
internal object BestEffortStateRestore {
    fun <K, V> restoreAndClear(
        entries: MutableMap<K, V>,
        restore: (K, V) -> Unit,
        onFailure: (Throwable) -> Unit
    ) {
        val saved = entries.map { it.key to it.value }
        entries.clear()
        saved.forEach { (key, value) ->
            runCatching { restore(key, value) }.onFailure { error ->
                runCatching { onFailure(error) }
            }
        }
    }
}
