/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

/** An old failed enqueue must never clear the input token of a newer wave request. */
internal fun shouldRetryRejectedWaveInput(
    currentRequest: Int,
    rejectedRequest: Int,
    pendingToken: String?,
    rejectedToken: String,
    inputToken: String?,
    rejectedInputToken: String,
): Boolean = currentRequest == rejectedRequest &&
    pendingToken == rejectedToken &&
    inputToken == rejectedInputToken
