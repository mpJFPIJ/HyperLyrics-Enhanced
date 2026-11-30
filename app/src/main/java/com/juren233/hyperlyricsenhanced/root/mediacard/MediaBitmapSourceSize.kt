/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.mediacard

/** Snapshot valid source dimensions before allocating any owned artwork copy. */
internal fun validMediaBitmapSize(
    isRecycled: () -> Boolean,
    width: () -> Int,
    height: () -> Int,
): Pair<Int, Int>? = runCatching {
    if (isRecycled()) return@runCatching null
    val sourceWidth = width().takeIf { it > 0 } ?: return@runCatching null
    val sourceHeight = height().takeIf { it > 0 } ?: return@runCatching null
    sourceWidth to sourceHeight
}.getOrNull()
