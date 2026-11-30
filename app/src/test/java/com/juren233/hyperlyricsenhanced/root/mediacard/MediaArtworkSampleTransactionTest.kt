package com.juren233.hyperlyricsenhanced.root.mediacard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class MediaArtworkSampleTransactionTest {
    @Test
    fun `successful draw and restore transfers the exact temporary sample`() {
        val sample = Any()
        val events = mutableListOf<String>()
        val adopted = captureOwnedMediaSample(
            allocate = { events += "allocate"; sample },
            draw = { assertSame(sample, it); events += "draw" },
            restore = { events += "restore" },
            discard = { events += "discard" },
        )
        assertSame(sample, adopted)
        assertEquals(listOf("allocate", "draw", "restore"), events)
    }

    @Test
    fun `failed sample allocation does not mutate or restore source`() {
        val events = mutableListOf<String>()
        val adopted = captureOwnedMediaSample<Any>(
            allocate = { events += "allocate"; error("out of bitmap memory") },
            draw = { events += "draw" },
            restore = { events += "restore" },
            discard = { events += "discard" },
        )
        assertNull(adopted)
        assertEquals(listOf("allocate"), events)
    }

    @Test
    fun `failed drawable draw restores bounds and discards owned sample`() {
        val events = mutableListOf<String>()
        val adopted = captureOwnedMediaSample(
            allocate = { events += "allocate"; Any() },
            draw = { events += "draw"; error("host drawable draw failed") },
            restore = { events += "restore" },
            discard = { events += "discard" },
        )
        assertNull(adopted)
        assertEquals(listOf("allocate", "draw", "restore", "discard"), events)
    }

    @Test
    fun `failed source restoration discards drawn sample instead of returning it`() {
        val sample = Any()
        val events = mutableListOf<String>()
        val adopted = captureOwnedMediaSample(
            allocate = { events += "allocate"; sample },
            draw = { events += "draw" },
            restore = { events += "restore"; error("OEM bounds setter failed") },
            discard = { assertSame(sample, it); events += "discard" },
        )
        assertNull(adopted)
        assertEquals(listOf("allocate", "draw", "restore", "discard"), events)
    }

    @Test
    fun `failing sample release cannot escape or skip subsequent capture`() {
        val events = mutableListOf<String>()
        val adopted = captureOwnedMediaSample(
            allocate = { Any() },
            draw = { error("draw failed") },
            restore = { events += "restore" },
            discard = { events += "discard"; error("recycle failed") },
        )
        events += "after"
        assertNull(adopted)
        assertEquals(listOf("restore", "discard", "after"), events)
    }

    @Test
    fun `actual media sampler snapshots bounds before allocating and uses rollback transaction`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampler.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val drawableCapture = source.substringAfter("fun sample(drawable: Drawable): Bitmap? {")
            .substringBefore("fun fingerprint(bitmap: Bitmap)")

        assertEquals(true, drawableCapture.contains("Rect(drawable.bounds)"))
        assertEquals(true, drawableCapture.contains("captureOwnedMediaSample("))
        assertEquals(true, drawableCapture.indexOf("Rect(drawable.bounds)") < drawableCapture.indexOf("Bitmap.createBitmap"))
        assertEquals(true, drawableCapture.contains("restore ="))
        assertEquals(true, drawableCapture.contains("discard ="))
    }
}
