package com.juren233.hyperlyricsenhanced.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class BackupPayloadIoTest {
    @Test fun `small backup is read as UTF8 across short stream chunks`() {
        val text = "{\"config\":{\"제목\":\"가사\"}}"
        val payload = text.toByteArray(Charsets.UTF_8)
        val input = object : ByteArrayInputStream(payload) {
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, len.coerceAtMost(2))
        }
        assertEquals(text, BackupPayloadIo.readUtf8(input))
    }

    @Test fun `file larger than safe backup limit is rejected before JSON allocation`() {
        val oversized = ByteArray(BackupPayloadIo.MAX_BACKUP_BYTES + 1) { 'x'.code.toByte() }
        assertThrows(IOException::class.java) {
            BackupPayloadIo.readUtf8(ByteArrayInputStream(oversized))
        }
    }

    @Test fun `file exactly at safe backup limit may be read`() {
        val exact = ByteArray(BackupPayloadIo.MAX_BACKUP_BYTES) { 'a'.code.toByte() }
        assertEquals(exact.size, BackupPayloadIo.readUtf8(ByteArrayInputStream(exact)).length)
    }
}
