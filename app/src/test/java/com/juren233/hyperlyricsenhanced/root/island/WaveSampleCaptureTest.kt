package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveSampleCaptureTest {
    @Test
    fun `missing sample does not claim a fingerprint or dispose anything`() {
        val events = mutableListOf<String>()
        val acquired = captureWaveSampleToken<Any>(
            sample = { events += "sample"; null },
            fingerprint = { events += "fingerprint"; 42L },
            gradient = true,
            discard = { events += "discard" },
        )
        assertNull(acquired)
        assertEquals(listOf("sample"), events)
    }

    @Test
    fun `throwing sample factory allows a later independent retry`() {
        var attempts = 0
        val sample = Any()
        fun acquire() = captureWaveSampleToken(
            sample = { if (++attempts == 1) error("allocation") else sample },
            fingerprint = { 17L },
            gradient = false,
            discard = {},
        )
        assertNull(acquire())
        assertSame(sample, acquire()?.first)
        assertEquals(2, attempts)
    }

    @Test
    fun `valid owned sample transfers with original fingerprint and gradient suffix`() {
        val sample = Any()
        var discarded = false
        val acquired = captureWaveSampleToken(
            sample = { sample },
            fingerprint = { assertSame(sample, it); 123456789L },
            gradient = true,
            discard = { discarded = true },
        )
        assertSame(sample, acquired?.first)
        assertEquals("123456789:true", acquired?.second)
        assertEquals(false, discarded)
    }

    @Test
    fun `fingerprint failure releases newly owned sample`() {
        val sample = Any()
        val events = mutableListOf<String>()
        val acquired = captureWaveSampleToken(
            sample = { events += "sample"; sample },
            fingerprint = { events += "fingerprint"; error("getPixel failed") },
            gradient = false,
            discard = { assertSame(sample, it); events += "discard" },
        )
        assertNull(acquired)
        assertEquals(listOf("sample", "fingerprint", "discard"), events)
    }

    @Test
    fun `throwing disposer cannot abort later wave sampling`() {
        val events = mutableListOf<String>()
        val acquired = captureWaveSampleToken(
            sample = { Any() },
            fingerprint = { error("fingerprint") },
            gradient = false,
            discard = { events += "discard"; error("recycle") },
        )
        events += "continued"
        assertNull(acquired)
        assertEquals(listOf("discard", "continued"), events)
    }

    @Test
    fun `wave hook records repeated input only after acquiring owned sample and token`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val scheduling = source.substringAfter("val nextInputToken =")
            .substringBefore("val request = colorRequest.incrementAndGet()")

        assertTrue(scheduling.contains("captureWaveSampleToken("))
        assertTrue(scheduling.indexOf("captureWaveSampleToken(") < scheduling.indexOf("inputToken = nextInputToken"))
        assertTrue(scheduling.contains("MediaArtworkSampler.sample(bitmap)"))
        assertTrue(scheduling.contains("MediaArtworkSampler.fingerprint"))
    }
}
