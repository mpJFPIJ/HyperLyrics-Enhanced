package com.juren233.hyperlyricsenhanced.root.mediacard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnedScaledArtworkNormalizationTest {
    @Test
    fun `accepted scaled format transfers exact sample without copying or disposal`() {
        val sample = Any()
        val events = mutableListOf<String>()
        val result = normalizeOwnedScaledArtwork(
            sample = sample,
            isAccepted = { events += "config"; true },
            convert = { events += "convert"; Any() },
            discard = { events += "discard" },
        )
        assertSame(sample, result)
        assertEquals(listOf("config"), events)
    }

    @Test
    fun `unsupported scaled format transfers a copy and disposes source`() {
        val sample = Any()
        val copy = Any()
        val events = mutableListOf<String>()
        val result = normalizeOwnedScaledArtwork(
            sample = sample,
            isAccepted = { false },
            convert = { assertSame(sample, it); events += "copy"; copy },
            discard = { assertSame(sample, it); events += "discard" },
        )
        assertSame(copy, result)
        assertEquals(listOf("copy", "discard"), events)
    }

    @Test
    fun `throwing native config getter still permits software copy fallback`() {
        val copy = Any()
        val events = mutableListOf<String>()
        val result = normalizeOwnedScaledArtwork(
            sample = Any(),
            isAccepted = { error("native config failed") },
            convert = { events += "copy"; copy },
            discard = { events += "discard" },
        )
        assertSame(copy, result)
        assertEquals(listOf("copy", "discard"), events)
    }

    @Test
    fun `failed ARGB conversion discards original sample and returns null`() {
        val events = mutableListOf<String>()
        val result = normalizeOwnedScaledArtwork(
            sample = Any(),
            isAccepted = { false },
            convert = { events += "copy"; error("copy failed") },
            discard = { events += "discard" },
        )
        assertNull(result)
        assertEquals(listOf("copy", "discard"), events)
    }

    @Test
    fun `throwing recycle cannot discard an independently converted return`() {
        val copy = Any()
        val events = mutableListOf<String>()
        val result = normalizeOwnedScaledArtwork(
            sample = Any(),
            isAccepted = { false },
            convert = { copy },
            discard = { events += "recycle"; error("recycle fault") },
        )
        assertSame(copy, result)
        assertEquals(listOf("recycle"), events)
    }

    @Test
    fun `converter cannot pass off original disposable sample as a new copy`() {
        val sample = Any()
        var discarded = false
        val result = normalizeOwnedScaledArtwork(
            sample = sample,
            isAccepted = { false },
            convert = { sample },
            discard = { discarded = true },
        )
        assertNull(result)
        assertTrue(discarded)
    }

    @Test
    fun `actual bitmap sampler normalizes only owned scaled bitmap`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampler.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val bitmapCapture = source.substringAfter("fun sample(bitmap: Bitmap): Bitmap? {")
            .substringBefore("fun sample(drawable: Drawable): Bitmap? {")

        assertTrue(bitmapCapture.contains("normalizeOwnedScaledArtwork("))
        assertTrue(bitmapCapture.contains("Bitmap.Config.ARGB_8888"))
        assertTrue(bitmapCapture.contains("scaled.copy(Bitmap.Config.ARGB_8888, false)"))
        assertTrue(bitmapCapture.contains("scaled.recycle()"))
        assertTrue(bitmapCapture.indexOf("Bitmap.createScaledBitmap") < bitmapCapture.indexOf("normalizeOwnedScaledArtwork("))
    }
}
