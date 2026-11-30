package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveRejectedInputPolicyTest {
    @Test
    fun `current rejected wave request can rearm its exact input`() {
        assertTrue(shouldRetryRejectedWaveInput(
            currentRequest = 12,
            rejectedRequest = 12,
            pendingToken = "cover-A",
            rejectedToken = "cover-A",
            inputToken = "art-1",
            rejectedInputToken = "art-1",
        ))
    }

    @Test
    fun `older rejected request cannot clear newer wave input`() {
        assertFalse(shouldRetryRejectedWaveInput(
            currentRequest = 13,
            rejectedRequest = 12,
            pendingToken = "cover-A",
            rejectedToken = "cover-A",
            inputToken = "art-1",
            rejectedInputToken = "art-1",
        ))
    }

    @Test
    fun `replaced pending token prevents stale submission from resetting input`() {
        assertFalse(shouldRetryRejectedWaveInput(
            currentRequest = 12,
            rejectedRequest = 12,
            pendingToken = "cover-B",
            rejectedToken = "cover-A",
            inputToken = "art-1",
            rejectedInputToken = "art-1",
        ))
    }

    @Test
    fun `changed input identity survives old request rejection`() {
        assertFalse(shouldRetryRejectedWaveInput(
            currentRequest = 12,
            rejectedRequest = 12,
            pendingToken = "cover-A",
            rejectedToken = "cover-A",
            inputToken = "art-2",
            rejectedInputToken = "art-1",
        ))
    }

    @Test
    fun `native wave hook resets rejected input inside failure handler`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val queue = source.substringAfter("runCatching {\n            colorExecutor.execute {")
            .substringBefore("private fun applyOptimizedColors(")

        assertTrue(queue.contains("shouldRetryRejectedWaveInput("))
        assertTrue(queue.contains("inputToken = null"))
        assertTrue(queue.contains("pendingToken = null"))
        assertTrue(queue.contains("}.getOrElse { e ->"))
    }
}
