/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

/** A failed native Bitmap metadata probe must not claim an input as scheduled. */
internal fun waveBitmapInputToken(
    identity: Int,
    generationId: () -> Int,
    width: () -> Int,
    height: () -> Int,
    gradient: Boolean,
): String? = runCatching {
    val generation = generationId()
    val sourceWidth = width()
    if (sourceWidth <= 0) return@runCatching null
    val sourceHeight = height()
    if (sourceHeight <= 0) return@runCatching null
    "$identity:$generation:${sourceWidth}x$sourceHeight:$gradient"
}.getOrNull()
