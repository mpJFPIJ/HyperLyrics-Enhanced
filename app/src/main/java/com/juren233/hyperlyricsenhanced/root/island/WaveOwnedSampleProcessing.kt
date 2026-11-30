/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

/** Finish sample disposal before delivering even a failed palette result to the main thread. */
internal fun <T : Any, R : Any> processOwnedWaveSample(
    sample: T,
    extract: (T) -> R?,
    discard: (T) -> Unit,
    reportFailure: (Throwable) -> Unit = {},
): R? = try {
    runCatching { extract(sample) }
        .onFailure { failure -> runCatching { reportFailure(failure) } }
        .getOrNull()
} finally {
    runCatching { discard(sample) }
}
