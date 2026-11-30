package com.juren233.hyperlyricsenhanced.root.aitrans

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException

/** Cancellation prevents callers from rebuilding and delivering fallback readings after deletion. */
internal fun requireCurrentAiResult(
    expectedGeneration: Int, expectedEpoch: Long, currentGeneration: Int, currentEpoch: Long,
) {
    if (expectedGeneration != currentGeneration || expectedEpoch != currentEpoch) {
        throw CancellationException("Translation cache cleared")
    }
}

/** DB + RAM clear transactions may be waiting for a mutex while a cache reader runs. */
internal class AiCacheClearGate {
    private val inFlight = AtomicInteger(0)

    @Volatile
    private var failedDatabaseDeletion = false

    fun beginClear() {
        inFlight.incrementAndGet()
    }

    /** Called after eviction, even on coroutine cancellation or SQLite failure. */
    fun finishClear(success: Boolean) {
        failedDatabaseDeletion = !success
        inFlight.decrementAndGet()
    }

    fun mayServeCache(): Boolean = inFlight.get() == 0

    fun mayReadDatabase(): Boolean = mayServeCache() && !failedDatabaseDeletion
}

/** A canceled parent can reject a launch before its body (and finally block)
 * ever starts. Completion and coroutine cleanup both call this once-only gate. */
internal class AiCacheClearFinalizer(private val gate: AiCacheClearGate) {
    private val finished = AtomicBoolean(false)

    fun finish(success: Boolean) {
        if (finished.compareAndSet(false, true)) gate.finishClear(success)
    }
}
