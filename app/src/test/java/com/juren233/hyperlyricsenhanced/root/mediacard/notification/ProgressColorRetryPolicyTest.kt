/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressColorRetryPolicyTest {
    @Test
    fun `first attempt and retry at boundary are allowed`() {
        assertTrue(ProgressColorRetryPolicy.canAttempt(nowMs = 1L, retryAfterMs = null))
        assertTrue(ProgressColorRetryPolicy.canAttempt(nowMs = 2_000L, retryAfterMs = 2_000L))
    }

    @Test
    fun `an incompatible native setter is skipped during short cooldown`() {
        assertFalse(ProgressColorRetryPolicy.canAttempt(nowMs = 1_999L, retryAfterMs = 2_000L))
        assertFalse(ProgressColorRetryPolicy.canAttempt(nowMs = 0L, retryAfterMs = 2_000L))
    }
}
