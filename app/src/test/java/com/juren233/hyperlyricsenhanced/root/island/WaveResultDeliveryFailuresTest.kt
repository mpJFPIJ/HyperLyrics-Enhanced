package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveResultDeliveryFailuresTest {
    @Test
    fun `accepted UI post does not mark failed result delivery`() {
        var failed = false
        assertTrue(postWaveResultOrRecord(post = { true }, failed = { failed = true }))
        assertFalse(failed)
    }

    @Test
    fun `rejected UI post records a failure`() {
        var failures = 0
        assertFalse(postWaveResultOrRecord(post = { false }, failed = { failures++ }))
        assertEquals(1, failures)
    }

    @Test
    fun `throwing UI post still records a failure without escaping`() {
        var failures = 0
        assertFalse(postWaveResultOrRecord(post = { error("Handler closed") }, failed = { failures++ }))
        assertEquals(1, failures)
    }

    @Test
    fun `failure reporter exception cannot break wave worker`() {
        val events = mutableListOf<String>()
        assertFalse(postWaveResultOrRecord(
            post = { false },
            failed = { events += "record"; error("report failed") },
        ))
        events += "continued"
        assertEquals(listOf("record", "continued"), events)
    }

    @Test
    fun `matching failed UI delivery rearms exact current request once`() {
        val mailbox = WaveResultDeliveryFailures()
        mailbox.record(request = 5, token = "cover-A", input = "bitmap-1")
        assertTrue(mailbox.consumeIfCurrent(5, "cover-A", "bitmap-1"))
        assertFalse(mailbox.consumeIfCurrent(5, "cover-A", "bitmap-1"))
    }

    @Test
    fun `old failed UI delivery does not erase newer request or input`() {
        val mailbox = WaveResultDeliveryFailures()
        mailbox.record(request = 5, token = "cover-A", input = "bitmap-1")
        assertFalse(mailbox.consumeIfCurrent(6, "cover-B", "bitmap-2"))
        assertFalse(mailbox.consumeIfCurrent(5, "cover-A", "bitmap-1"))
    }

    @Test
    fun `last rejected UI post wins when several worker deliveries fail`() {
        val mailbox = WaveResultDeliveryFailures()
        mailbox.record(request = 5, token = "cover-A", input = "bitmap-1")
        mailbox.record(request = 6, token = "cover-B", input = "bitmap-2")
        assertTrue(mailbox.consumeIfCurrent(6, "cover-B", "bitmap-2"))
    }

    @Test
    fun `cleanup discards deferred wave recovery marker`() {
        val mailbox = WaveResultDeliveryFailures()
        mailbox.record(request = 5, token = "cover-A", input = "bitmap-1")
        mailbox.clear()
        assertFalse(mailbox.consumeIfCurrent(5, "cover-A", "bitmap-1"))
    }

    @Test
    fun `real wave worker records rejected UI posts and recovers before input dedupe`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val scheduling = source.substringAfter("private fun scheduleOptimizedColors(")
            .substringBefore("private fun applyOptimizedColors(")

        assertTrue(scheduling.contains("waveResultDeliveryFailures.consumeIfCurrent("))
        assertTrue(scheduling.indexOf("waveResultDeliveryFailures.consumeIfCurrent(") <
            scheduling.indexOf("if (inputToken == nextInputToken)"))
        assertTrue(scheduling.contains("postWaveResultOrRecord("))
        assertTrue(scheduling.contains("mainHandler.post uiResult@{"))
        assertTrue(scheduling.contains("waveResultDeliveryFailures.record("))
        assertTrue(source.contains("waveResultDeliveryFailures.clear()"))
    }
}
