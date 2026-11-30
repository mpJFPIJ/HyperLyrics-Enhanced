package com.juren233.hyperlyricsenhanced.root.mediacard.notification

/** Avoid repeated reflective paint exceptions on each native draw frame. */
internal object ProgressColorRetryPolicy {
    const val RETRY_DELAY_MS = 2_000L

    fun canAttempt(nowMs: Long, retryAfterMs: Long?): Boolean =
        retryAfterMs == null || nowMs >= retryAfterMs
}
