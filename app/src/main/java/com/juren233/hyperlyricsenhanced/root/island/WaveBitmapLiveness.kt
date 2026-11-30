/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

/** Native Bitmap liveness faults mean unavailable artwork, not a failed host callback. */
internal fun isWaveBitmapNotRecycled(isRecycled: () -> Boolean): Boolean =
    runCatching { !isRecycled() }.getOrDefault(false)
