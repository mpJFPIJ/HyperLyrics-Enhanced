package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveOwnedSampleProcessingTest {
    @Test
    fun `successful worker extraction preserves result and disposes sample once`() {
        val sample = Any()
        val events = mutableListOf<String>()
        val result = processOwnedWaveSample(
            sample = sample,
            extract = { assertSame(sample, it); events += "extract"; "colors" },
            discard = { assertSame(sample, it); events += "recycle" },
            reportFailure = { events += "warn" },
        )
        assertEquals("colors", result)
        assertEquals(listOf("extract", "recycle"), events)
    }

    @Test
    fun `extractor error reports original failure then releases owned sample`() {
        val original = IllegalStateException("native getPixel")
        val events = mutableListOf<String>()
        var reported: Throwable? = null
        val result = processOwnedWaveSample<Any, String>(
            sample = Any(),
            extract = { events += "extract"; throw original },
            discard = { events += "recycle" },
            reportFailure = { events += "warn"; reported = it },
        )
        assertNull(result)
        assertSame(original, reported)
        assertEquals(listOf("extract", "warn", "recycle"), events)
    }

    @Test
    fun `throwing warning logger cannot prevent temporary bitmap cleanup`() {
        val events = mutableListOf<String>()
        val result = processOwnedWaveSample<Any, String>(
            sample = Any(),
            extract = { error("extraction") },
            discard = { events += "recycle" },
            reportFailure = { events += "warn"; error("logger") },
        )
        assertNull(result)
        assertEquals(listOf("warn", "recycle"), events)
    }

    @Test
    fun `recycler error cannot override successful palette result`() {
        val events = mutableListOf<String>()
        val result = processOwnedWaveSample(
            sample = Any(),
            extract = { "colors" },
            discard = { events += "recycle"; error("recycle failed") },
        )
        events += "post"
        assertEquals("colors", result)
        assertEquals(listOf("recycle", "post"), events)
    }

    @Test
    fun `recycler error after extraction failure still allows nullable result post`() {
        val events = mutableListOf<String>()
        val result = processOwnedWaveSample<Any, String>(
            sample = Any(),
            extract = { error("extract failed") },
            discard = { error("recycle failed") },
        )
        events += "post-null"
        assertNull(result)
        assertEquals(listOf("post-null"), events)
    }

    @Test
    fun `actual native wave worker processes owned sample before guarded UI post`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val worker = source.substringAfter("colorExecutor.execute {")
            .substringBefore("}.getOrElse { e ->")
        assertTrue(worker.contains("processOwnedWaveSample("))
        assertTrue(worker.contains("postWaveResultOrRecord("))
        // The stale-request early exit has its own post BEFORE extraction.
        // Only the successfully extracted palette's post must follow it.
        val extraction = worker.indexOf("processOwnedWaveSample(")
        assertTrue(extraction < worker.indexOf("postWaveResultOrRecord(", extraction))
        assertTrue(worker.contains("runCatching { if (!sample.isRecycled) sample.recycle() }"))
    }
}
