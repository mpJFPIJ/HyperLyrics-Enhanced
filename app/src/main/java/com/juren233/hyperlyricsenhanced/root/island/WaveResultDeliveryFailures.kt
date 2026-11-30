/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

import java.util.concurrent.atomic.AtomicReference

/** Worker-side delivery failure notice containing no Android Views or bitmaps. */
internal class WaveResultDeliveryFailures {
    private data class Failure(val request: Int, val token: String, val input: String)

    private val latest = AtomicReference<Failure?>(null)

    fun record(request: Int, token: String, input: String) {
        latest.set(Failure(request, token, input))
    }

    fun consumeIfCurrent(currentRequest: Int, pendingToken: String?, inputToken: String?): Boolean {
        val failure = latest.getAndSet(null) ?: return false
        return shouldRetryRejectedWaveInput(
            currentRequest = currentRequest,
            rejectedRequest = failure.request,
            pendingToken = pendingToken,
            rejectedToken = failure.token,
            inputToken = inputToken,
            rejectedInputToken = failure.input,
        )
    }

    fun clear() {
        latest.set(null)
    }
}

internal fun postWaveResultOrRecord(
    post: () -> Boolean,
    failed: () -> Unit,
): Boolean {
    val accepted = runCatching(post).getOrDefault(false)
    if (!accepted) runCatching(failed)
    return accepted
}
