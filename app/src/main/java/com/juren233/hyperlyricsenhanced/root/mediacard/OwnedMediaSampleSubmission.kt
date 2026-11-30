/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.mediacard

/** Transfer an owned sample to an asynchronous consumer only after submission succeeds. */
internal fun <T : Any> submitOwnedMediaSample(
    sample: T,
    submit: (T) -> Unit,
    discard: (T) -> Unit,
    reportFailure: (Throwable) -> Unit = {},
): Boolean {
    val failure = runCatching { submit(sample) }.exceptionOrNull() ?: return true
    runCatching { discard(sample) }
    runCatching { reportFailure(failure) }
    return false
}
