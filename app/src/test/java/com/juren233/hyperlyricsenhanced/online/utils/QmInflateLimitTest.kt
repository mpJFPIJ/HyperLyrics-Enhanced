package com.juren233.hyperlyricsenhanced.online.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.DeflaterOutputStream

class QmInflateLimitTest {
    @Test
    fun `valid qrc zlib bytes decode at exactly the limit`() {
        val raw = "안녕".toByteArray(Charsets.UTF_8)
        val compressed = ByteArrayOutputStream().also { output ->
            DeflaterOutputStream(output).use { it.write(raw) }
        }.toByteArray()

        assertEquals("안녕", QmInflateLimit.decode(compressed, 6))
        assertThrows(IllegalArgumentException::class.java) {
            QmInflateLimit.decode(compressed, 5)
        }
    }

    @Test
    fun `invalid qrc zlib bytes fail instead of retrying forever`() {
        assertThrows(DataFormatException::class.java) {
            QmInflateLimit.decode(byteArrayOf(1, 2, 3, 4), 100)
        }
    }
}
