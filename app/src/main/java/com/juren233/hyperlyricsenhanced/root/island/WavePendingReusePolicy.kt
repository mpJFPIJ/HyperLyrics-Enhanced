/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

/** Reusing B cannot leave an unrelated A worker authorized to overwrite B. */
internal fun shouldRetirePendingWaveOnReuse(pendingToken: String?, reusedToken: String): Boolean =
    pendingToken != null && pendingToken != reusedToken
