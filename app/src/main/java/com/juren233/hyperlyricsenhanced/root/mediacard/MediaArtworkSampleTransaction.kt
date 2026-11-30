/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.mediacard

/** The caller owns the sample only after both drawing and source restoration succeed. */
internal fun <T : Any> captureOwnedMediaSample(
    allocate: () -> T,
    draw: (T) -> Unit,
    restore: () -> Unit,
    discard: (T) -> Unit,
): T? {
    val sample = runCatching(allocate).getOrNull() ?: return null
    val drawn = runCatching { draw(sample) }.isSuccess
    val restored = runCatching(restore).isSuccess
    if (!drawn || !restored) {
        runCatching { discard(sample) }
        return null
    }
    return sample
}
