package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveSampleDiscardTest {
    @Test
    fun `successful owned sample discard runs exactly once`() {
        var discards = 0
        discardWaveSampleSafely { discards++ }
        assertEquals(1, discards)
    }

    @Test
    fun `throwing native recycler never aborts following cached-color replay`() {
        val events = mutableListOf<String>()
        discardWaveSampleSafely {
            events += "discard"
            error("native Bitmap.recycle")
        }
        events += "replay"
        assertEquals(listOf("discard", "replay"), events)
    }

    @Test
    fun `throwing disposed-state getter never aborts pending shortcut return`() {
        val events = mutableListOf<String>()
        discardWaveSampleSafely {
            events += "check_recycled"
            error("native Bitmap.isRecycled")
        }
        events += "pending_unchanged"
        assertEquals(listOf("check_recycled", "pending_unchanged"), events)
    }

    @Test
    fun `independent subsequent sample can still be discarded after exception`() {
        var attempts = 0
        discardWaveSampleSafely {
            attempts++
            error("transient")
        }
        discardWaveSampleSafely { attempts++ }
        assertEquals(2, attempts)
    }

    @Test
    fun `actual wave desired pending and cached shortcuts all contain discard failures`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val reuse = source.substringAfter("if (desiredToken == token && liveDesiredColors() != null) {")
            .substringBefore("val request = colorRequest.incrementAndGet()")
        assertEquals(3, Regex("discardWaveSampleSafely\\s*\\{").findAll(reuse).count())
        assertTrue(reuse.contains("liveDesiredColors()?.let { applyOptimizedColors(it, token, song) }"))
        assertTrue(reuse.contains("applyOptimizedColors(colors, token, song)"))
    }
}
