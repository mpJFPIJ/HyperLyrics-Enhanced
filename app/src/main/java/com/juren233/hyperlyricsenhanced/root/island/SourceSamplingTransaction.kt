package com.juren233.hyperlyricsenhanced.root.island

/** A scalar sample never owns the temporary source resource after returning. */
internal fun <T : Any> sampleRestoringSource(
    sample: () -> T?,
    restore: () -> Unit,
    release: () -> Unit,
    reportCleanupFailure: (Throwable) -> Unit = {},
): T? {
    val sampled = runCatching(sample)
    val restoreFailure = runCatching(restore).exceptionOrNull()
    val releaseFailure = runCatching(release).exceptionOrNull()
    restoreFailure?.let { failure ->
        runCatching { reportCleanupFailure(failure) }
    }
    releaseFailure?.let { failure ->
        runCatching { reportCleanupFailure(failure) }
    }
    if (restoreFailure != null || releaseFailure != null) return null
    return sampled.getOrNull()
}
