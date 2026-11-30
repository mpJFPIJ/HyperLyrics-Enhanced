package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveBitmapInputIdentityTest {
    @Test
    fun `healthy Bitmap metadata preserves stable wave input identity format`() {
        assertEquals(
            "93:7:200x100:true",
            waveBitmapInputToken(93, { 7 }, { 200 }, { 100 }, true),
        )
        assertEquals(
            "93:7:200x100:false",
            waveBitmapInputToken(93, { 7 }, { 200 }, { 100 }, false),
        )
    }

    @Test
    fun `metadata getters are invoked once in a stable order`() {
        val reads = mutableListOf<String>()
        val token = waveBitmapInputToken(
            identity = 3,
            generationId = { reads += "generation"; 5 },
            width = { reads += "width"; 64 },
            height = { reads += "height"; 64 },
            gradient = false,
        )
        assertEquals("3:5:64x64:false", token)
        assertEquals(listOf("generation", "width", "height"), reads)
    }

    @Test
    fun `throwing generation getter stops without touching dimensions`() {
        val reads = mutableListOf<String>()
        val token = waveBitmapInputToken(
            identity = 7,
            generationId = { reads += "generation"; error("native generation") },
            width = { reads += "width"; 64 },
            height = { reads += "height"; 64 },
            gradient = true,
        )
        assertNull(token)
        assertEquals(listOf("generation"), reads)
    }

    @Test
    fun `throwing width or height getter refuses wave input`() {
        assertNull(waveBitmapInputToken(3, { 7 }, { error("width") }, { 64 }, true))
        assertNull(waveBitmapInputToken(3, { 7 }, { 64 }, { error("height") }, true))
    }

    @Test
    fun `nonpositive dimensions refuse wave input before sampling`() {
        assertNull(waveBitmapInputToken(3, { 7 }, { 0 }, { 64 }, false))
        assertNull(waveBitmapInputToken(3, { 7 }, { 64 }, { -1 }, false))
    }

    @Test
    fun `later healthy metadata attempt can recover after an exceptional one`() {
        var reads = 0
        fun get() = waveBitmapInputToken(
            8,
            generationId = { if (++reads == 1) error("transient") else 12 },
            width = { 80 },
            height = { 20 },
            gradient = false,
        )
        assertNull(get())
        assertEquals("8:12:80x20:false", get())
        assertEquals(2, reads)
    }

    @Test
    fun `real wave scheduler checks safe metadata before requesting a sample`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val method = source.substringAfter("private fun scheduleOptimizedColors(")
            .substringBefore("private fun applyOptimizedColors(")
        assertTrue(method.contains("waveBitmapInputToken("))
        assertTrue(method.contains("generationId = { bitmap.generationId }"))
        assertTrue(method.contains("width = { bitmap.width }"))
        assertTrue(method.contains("height = { bitmap.height }"))
        assertTrue(method.indexOf("waveBitmapInputToken(") < method.indexOf("captureWaveSampleToken("))
    }
}
