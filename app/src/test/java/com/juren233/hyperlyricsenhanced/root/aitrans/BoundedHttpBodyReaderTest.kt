package com.juren233.hyperlyricsenhanced.root.aitrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.io.BufferedReader
import java.io.Reader
import java.io.StringReader

class BoundedHttpBodyReaderTest {
    @Test fun `bounded success accepts exactly the cap`() {
        assertEquals("12345", BoundedHttpBodyReader.readBounded(StringReader("12345"), 5))
    }

    @Test fun `bounded success rejects one extra character before buffering all input`() {
        val reader = CountingReader(remaining = 1_000_000)
        assertThrows(IOException::class.java) {
            BoundedHttpBodyReader.readBounded(reader, 32)
        }
        assertEquals(33, reader.consumed)
    }

    @Test fun `error prefix never reads beyond classification limit`() {
        val reader = CountingReader(remaining = 1_000_000)
        assertEquals(20, BoundedHttpBodyReader.readPrefix(reader, 20).length)
        assertEquals(20, reader.consumed)
    }

    @Test fun `streaming SSE line cap is enforced before building a huge event`() {
        val reader = BufferedReader(CountingReader(remaining = 1_000_000))
        assertThrows(BoundedHttpBodyReader.LimitExceeded::class.java) {
            BoundedHttpBodyReader.readLineBounded(reader, 64)
        }
    }

    @Test fun `SSE line reader preserves LF CRLF and EOF semantics`() {
        val reader = BufferedReader(StringReader("data: one\r\ndata: two\nlast"))
        assertEquals("data: one", BoundedHttpBodyReader.readLineBounded(reader, 30))
        assertEquals("data: two", BoundedHttpBodyReader.readLineBounded(reader, 30))
        assertEquals("last", BoundedHttpBodyReader.readLineBounded(reader, 30))
        assertEquals(null, BoundedHttpBodyReader.readLineBounded(reader, 30))
    }

    private class CountingReader(var remaining: Int) : Reader() {
        var consumed = 0
        override fun read(cbuf: CharArray, off: Int, len: Int): Int {
            if (remaining == 0) return -1
            val count = minOf(remaining, len)
            cbuf.fill('x', off, off + count)
            remaining -= count
            consumed += count
            return count
        }
        override fun close() = Unit
    }
}
