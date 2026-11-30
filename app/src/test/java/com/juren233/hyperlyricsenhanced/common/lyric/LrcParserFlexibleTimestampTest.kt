package com.juren233.hyperlyricsenhanced.common.lyric

import org.junit.Assert.assertEquals
import org.junit.Test

class LrcParserFlexibleTimestampTest {
    @Test fun `whole second tags preserve lyrics with no fractional timestamp`() {
        val parsed = LrcParser.parse("[00:01]first\n[01:23]second")
        assertEquals(listOf(1_000L, 83_000L), parsed.map { it.startTimeMs })
        assertEquals(listOf("first", "second"), parsed.map { it.content })
    }

    @Test fun `one two and three digit fractions have correct units`() {
        val parsed = LrcParser.parse(
            "[00:01.1]tenths\n[00:02.12]hundredths\n[00:03.123]millis",
        )
        assertEquals(listOf(1_100L, 2_120L, 3_123L), parsed.map { it.startTimeMs })
    }

    @Test fun `colon centiseconds and multiple tags are accepted`() {
        val parsed = LrcParser.parse("[00:27:76]Netease\n[00:10][00:12]repeated")
        assertEquals(listOf(10_000L, 12_000L, 27_760L), parsed.map { it.startTimeMs })
        assertEquals(listOf("repeated", "repeated", "Netease"), parsed.map { it.content })
    }

    @Test fun `metadata headers remain unrendered`() {
        val parsed = LrcParser.parse("[ar:Artist]\n[offset:100]\n[00:00]hello")
        assertEquals(1, parsed.size)
        assertEquals("hello", parsed.single().content)
    }
}
