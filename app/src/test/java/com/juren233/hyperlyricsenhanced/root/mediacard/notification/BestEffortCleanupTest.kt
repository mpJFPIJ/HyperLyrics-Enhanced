package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import org.junit.Assert.assertEquals
import org.junit.Test

class BestEffortCleanupTest {
    @Test
    fun `failed earlier cleanup cannot skip wakelock and overlay removal`() {
        val attempted = mutableListOf<String>()
        val failures = mutableListOf<String>()
        BestEffortCleanup.run(
            actions = listOf(
                { attempted += "dispose"; error("dispose failed") },
                { attempted += "release wakelock" },
                { attempted += "restore height"; error("height failed") },
                { attempted += "remove view" }
            ),
            onFailure = { failures += it.message.orEmpty() }
        )
        assertEquals(listOf("dispose", "release wakelock", "restore height", "remove view"), attempted)
        assertEquals(listOf("dispose failed", "height failed"), failures)
    }

    @Test
    fun `failing diagnostic logger never skips later cleanup`() {
        val attempted = mutableListOf<Int>()
        BestEffortCleanup.run(
            actions = listOf(
                { attempted += 1; error("step failed") },
                { attempted += 2 }
            ),
            onFailure = { error("logger failed") }
        )
        assertEquals(listOf(1, 2), attempted)
    }
}
