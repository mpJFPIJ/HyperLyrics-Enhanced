/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

/** Recycle faults cannot veto already-available wave color replay. */
internal fun discardWaveSampleSafely(discard: () -> Unit) {
    runCatching(discard)
}
