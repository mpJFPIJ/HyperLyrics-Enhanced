package com.juren233.hyperlyricsenhanced.online.source.lunabeat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LunaBeatEtagPolicyTest {
    @Test fun `etag may be sent only if durable index revision matches`() {
        assertFalse(LunaBeatEtagPolicy.canRevalidate("abc", null, "v1"))
        assertFalse(LunaBeatEtagPolicy.canRevalidate("abc", "v2", "v1"))
        assertFalse(LunaBeatEtagPolicy.canRevalidate("abc", "v2", null))
        assertFalse(LunaBeatEtagPolicy.canRevalidate(null, "v2", "v2"))
        assertTrue(LunaBeatEtagPolicy.canRevalidate("abc", "v2", "v2"))
    }
}
