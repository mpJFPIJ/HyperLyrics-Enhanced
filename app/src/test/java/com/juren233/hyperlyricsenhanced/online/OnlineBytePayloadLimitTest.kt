package com.juren233.hyperlyricsenhanced.online

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class OnlineBytePayloadLimitTest {
    @Test fun `small provider response is returned intact`() {
        val bytes = byteArrayOf(4, 3, 2, 1)
        assertArrayEquals(bytes, OnlineBytePayloadLimit.read(ByteArrayInputStream(bytes), 4))
    }

    @Test fun `larger encrypted response fails before parsing or decrypting`() {
        assertThrows(IOException::class.java) {
            OnlineBytePayloadLimit.read(ByteArrayInputStream(ByteArray(64)), 4)
        }
    }
}
