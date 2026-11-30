package com.juren233.hyperlyricsenhanced.root.island

/**
 * A temporary drawable capture is transferable only after its source was restored.
 * `discard` owns only the still-temporary sample; never call it after a successful
 * return because the caller then owns that sample.
 */
internal fun <T : Any> captureRestoringSource(
    capture: () -> T?,
    restore: () -> Unit,
    discard: () -> Unit,
    reportCleanupFailure: (Throwable) -> Unit = {},
): T? {
    val captured = runCatching(capture)
    val restoreFailure = runCatching(restore).exceptionOrNull()
    restoreFailure?.let { failure ->
        runCatching { reportCleanupFailure(failure) }
    }

    // A valid but empty capture (for example, transparent artwork) owns no
    // returnable sample, and must release the temporary allocation too.
    if (captured.getOrNull() == null || restoreFailure != null) {
        runCatching(discard).exceptionOrNull()?.let { failure ->
            runCatching { reportCleanupFailure(failure) }
        }
        return null
    }
    return captured.getOrNull()
}
