/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.mediacard

/** Consume one owned scaled source, either returning it intact or transferring an independent copy. */
internal fun <T : Any> normalizeOwnedScaledArtwork(
    sample: T,
    isAccepted: (T) -> Boolean,
    convert: (T) -> T?,
    discard: (T) -> Unit,
): T? {
    if (runCatching { isAccepted(sample) }.getOrDefault(false)) return sample
    val converted = runCatching { convert(sample) }.getOrNull()?.takeUnless { it === sample }
    runCatching { discard(sample) }
    return converted
}
