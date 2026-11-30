/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.mediacard

/** OEM Drawable metadata is a best-effort hint, not a reason to abort island styling. */
internal fun <T> safeMediaDrawableRead(read: () -> T): T? =
    runCatching(read).getOrNull()

internal fun positiveMediaDrawableDimension(read: () -> Int): Int? =
    safeMediaDrawableRead(read)?.takeIf { it > 0 }
