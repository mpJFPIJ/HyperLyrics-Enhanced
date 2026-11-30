package com.juren233.hyperlyricsenhanced.online.source.ne

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NeSessionInvalidationPolicyTest {
    @Test fun `rejected login codes with whitespace invalidate cached cookies`() {
        assertTrue(NeSessionInvalidationPolicy.isSessionRejected("{\"code\":301}"))
        assertTrue(NeSessionInvalidationPolicy.isSessionRejected("{\"code\" : 401, \"message\": \"expired\"}"))
        assertFalse(NeSessionInvalidationPolicy.isSessionRejected("{\"code\":200}"))
        assertFalse(NeSessionInvalidationPolicy.isSessionRejected("{\"code\":3010}"))
        assertFalse(NeSessionInvalidationPolicy.isSessionRejected(
            "{\"code\":200,\"data\":{\"code\":301}}",
        ))
        assertFalse(NeSessionInvalidationPolicy.isSessionRejected(
            "{\"code\":200,\"message\":\"\\\"code\\\":401\"}",
        ))
    }
}
