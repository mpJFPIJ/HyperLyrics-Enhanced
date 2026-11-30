package com.juren233.hyperlyricsenhanced.online.source.kuwo

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class KuwoPayloadReadLimitTest {
    @Test fun `small raw or inflated payload is preserved`() {
        val data = byteArrayOf(1, 2, 3)
        assertArrayEquals(data, KuwoPayloadReadLimit.read(ByteArrayInputStream(data), 3))
    }

    @Test fun `larger than max payload fails during read`() {
        assertThrows(IOException::class.java) {
            KuwoPayloadReadLimit.read(ByteArrayInputStream(ByteArray(100)), 5)
        }
    }
}
