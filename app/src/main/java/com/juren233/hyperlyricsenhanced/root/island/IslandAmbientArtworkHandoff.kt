/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

/** The optional expanded-island palette fast path cannot gate native album-cover styling. */
internal fun <T> tryDispatchAmbientArtwork(
    read: () -> T,
    dispatch: (T) -> Unit,
    reportFailure: (Throwable) -> Unit = {},
) {
    runCatching { dispatch(read()) }.onFailure { failure ->
        runCatching { reportFailure(failure) }
    }
}
