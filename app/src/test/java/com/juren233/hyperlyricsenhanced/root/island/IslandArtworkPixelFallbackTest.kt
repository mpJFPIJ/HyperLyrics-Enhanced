package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IslandArtworkPixelFallbackTest {
    @Test
    fun `normal successful sample does not allocate a copied bitmap`() {
        val events = mutableListOf<String>()
        val visible = primaryThenCopiedSample(
            samplePrimary = { events += "primary"; false },
            copy = { events += "copy"; Any() },
            sampleCopy = { events += "fallback"; true },
            releaseCopy = { events += "release" },
        )

        assertFalse(visible)
        assertEquals(listOf("primary"), events)
    }

    @Test
    fun `one hardware pixel read error invokes exactly one software copy and release`() {
        val events = mutableListOf<String>()
        val visible = primaryThenCopiedSample(
            samplePrimary = { events += "primary"; error("hardware getPixel") },
            copy = { events += "copy"; Any() },
            sampleCopy = { events += "fallback"; true },
            releaseCopy = { events += "release" },
        )

        assertTrue(visible)
        assertEquals(listOf("primary", "copy", "fallback", "release"), events)
    }

    @Test
    fun `failed copy allocation returns false without recursive retry`() {
        val events = mutableListOf<String>()
        val visible = primaryThenCopiedSample<Any>(
            samplePrimary = { events += "primary"; error("hardware pixel") },
            copy = { events += "copy"; error("out of native memory") },
            sampleCopy = { events += "fallback"; true },
            releaseCopy = { events += "release" },
        )

        assertFalse(visible)
        assertEquals(listOf("primary", "copy"), events)
    }

    @Test
    fun `software copied pixel failure still releases the one temporary copy`() {
        val events = mutableListOf<String>()
        val visible = primaryThenCopiedSample(
            samplePrimary = { error("primary") },
            copy = { events += "copy"; Any() },
            sampleCopy = { events += "fallback"; error("copy pixel") },
            releaseCopy = { events += "release" },
        )

        assertFalse(visible)
        assertEquals(listOf("copy", "fallback", "release"), events)
    }

    @Test
    fun `copy recycle failure cannot override a valid opaque pixel result`() {
        val events = mutableListOf<String>()
        val visible = primaryThenCopiedSample(
            samplePrimary = { error("primary") },
            copy = { Any() },
            sampleCopy = { true },
            releaseCopy = { events += "release"; error("bitmap recycle") },
        )

        assertTrue(visible)
        assertEquals(listOf("release"), events)
    }

    @Test
    fun `four by four sampled grid retains the original alpha and coordinate policy`() {
        val sampled = mutableListOf<Pair<Int, Int>>()
        val visible = hasVisibleSampledPixels(width = 7, height = 5) { x, y ->
            sampled += x to y
            0x00ffffff
        }

        assertFalse(visible)
        assertEquals(16, sampled.size)
        assertEquals(listOf(0, 2, 4, 6), sampled.take(4).map { it.first })
        assertEquals(listOf(0, 1, 2, 4), sampled.chunked(4).map { it.first().second })
        assertTrue(hasVisibleSampledPixels(7, 5) { x, y ->
            if (x == 4 && y == 2) 0xff123456.toInt() else 0x00123456
        })
    }

    @Test
    fun `native bitmap visibility no longer invokes recursively on a copied bitmap`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverArtwork.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val body = source.substringAfter("internal fun IslandAlbumCoverStyleHooker.hasVisibleArtworkPixels(bitmap: Bitmap)")
            .substringBefore("internal data class CapturedBitmap(")

        assertTrue(body.contains("primaryThenCopiedSample("))
        assertTrue(body.contains("hasVisibleSampledPixels("))
        assertFalse(body.contains("hasVisibleArtworkPixels(copy)"))
    }
}
