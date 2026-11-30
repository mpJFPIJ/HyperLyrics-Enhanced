package com.juren233.hyperlyricsenhanced.root.island

/**
 * The publisher must return true once a sample becomes cache-owned,
 * including when any post-commit notification or diagnostic fails.
 */
internal fun <T : Any> publishOwnedCapture(
    sample: T,
    owned: Boolean,
    publish: (T) -> Boolean,
    complete: () -> Unit,
    discard: (T) -> Unit,
    reportFailure: (Throwable) -> Unit = {},
): Boolean {
    val accepted = runCatching { publish(sample) }.getOrElse { failure ->
        runCatching { reportFailure(failure) }
        false
    }

    if (accepted) {
        runCatching(complete).onFailure { failure ->
            runCatching { reportFailure(failure) }
        }
    } else if (owned) {
        runCatching { discard(sample) }.onFailure { failure ->
            runCatching { reportFailure(failure) }
        }
    }
    return accepted
}
