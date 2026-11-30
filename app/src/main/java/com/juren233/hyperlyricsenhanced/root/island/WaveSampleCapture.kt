/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

/** Unsuccessful sampling never creates a handled input token or leaks its owned sample. */
internal fun <T : Any> captureWaveSampleToken(
    sample: () -> T?,
    fingerprint: (T) -> Long,
    gradient: Boolean,
    discard: (T) -> Unit,
): Pair<T, String>? {
    val owned = runCatching(sample).getOrNull() ?: return null
    val token = runCatching { "${fingerprint(owned)}:$gradient" }.getOrNull()
    if (token == null) {
        runCatching { discard(owned) }
        return null
    }
    return owned to token
}
