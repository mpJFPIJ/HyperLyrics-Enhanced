package com.juren233.hyperlyricsenhanced.online

import com.juren233.hyperlyricsenhanced.lyric.LrcLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StrictOnlineLyricProjectionTest {
    private val lines = listOf(LrcLine(startTimeMs = 1_000L, content = "Lyric"))

    @Test
    fun `verified online outcome remains available to generic callers`() {
        val outcome = OnlineLyricTargeter.FetchOutcome(lines = lines)

        assertEquals(lines, outcome.verifiedLinesOrNull())
    }

    @Test
    fun `provisional near miss never becomes a generic lyric or cache entry`() {
        val outcome = OnlineLyricTargeter.FetchOutcome(
            lines = lines,
            nearMiss = OnlineLyricTargeter.NearMissCandidate(
                score = 65,
                lines = lines,
                durationVerified = true,
            ),
        )

        assertNull(outcome.verifiedLinesOrNull())
        assertEquals(lines, outcome.nearMiss?.lines)
    }

    @Test
    fun `missing lyrics remain missing regardless of near miss metadata`() {
        assertNull(OnlineLyricTargeter.FetchOutcome().verifiedLinesOrNull())
        assertNull(OnlineLyricTargeter.FetchOutcome(
            nearMiss = OnlineLyricTargeter.NearMissCandidate(
                score = 55, lines = lines, durationVerified = false,
            ),
        ).verifiedLinesOrNull())
    }
}
