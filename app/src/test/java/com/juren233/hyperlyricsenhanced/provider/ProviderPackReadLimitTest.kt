package com.juren233.hyperlyricsenhanced.provider

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class ProviderPackReadLimitTest {
    @Test fun `a pack exactly within the limit is read completely`() {
        val data = byteArrayOf(1, 2, 3, 4)
        assertArrayEquals(data, ProviderPackReadLimit.read(ByteArrayInputStream(data), maxBytes = 4))
    }

    @Test fun `a corrupt oversized remote pack is rejected before the rest is allocated`() {
        val input = ByteArrayInputStream(ByteArray(100))
        assertThrows(IOException::class.java) {
            ProviderPackReadLimit.read(input, maxBytes = 8)
        }
        assertEquals(91, input.available()) // only cap + one byte consumed
    }
}
