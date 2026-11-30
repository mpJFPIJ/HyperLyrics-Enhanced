package com.juren233.hyperlyricsenhanced.online.source.kugou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.io.StringReader

class KugouPayloadTextReaderTest {
    @Test fun `normal API metadata text is preserved`() {
        assertEquals("{\"ok\":true}", KugouPayloadTextReader.readBounded(
            StringReader("{\"ok\":true}"), maxChars = 20,
        ))
    }

    @Test fun `compressed KRC expansion beyond cap is rejected`() {
        assertThrows(IOException::class.java) {
            KugouPayloadTextReader.readBounded(StringReader("x".repeat(1_000)), maxChars = 20)
        }
    }
}
