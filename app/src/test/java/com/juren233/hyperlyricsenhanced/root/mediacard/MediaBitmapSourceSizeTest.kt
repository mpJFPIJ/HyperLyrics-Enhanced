package com.juren233.hyperlyricsenhanced.root.mediacard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaBitmapSourceSizeTest {
    @Test
    fun `valid bitmap dimensions are captured once and returned unchanged`() {
        val events = mutableListOf<String>()
        val size = validMediaBitmapSize(
            isRecycled = { events += "recycled"; false },
            width = { events += "width"; 256 },
            height = { events += "height"; 128 },
        )
        assertEquals(256 to 128, size)
        assertEquals(listOf("recycled", "width", "height"), events)
    }

    @Test
    fun `recycled bitmap returns no size without touching dimensions`() {
        val events = mutableListOf<String>()
        val size = validMediaBitmapSize(
            isRecycled = { events += "recycled"; true },
            width = { events += "width"; 256 },
            height = { events += "height"; 128 },
        )
        assertNull(size)
        assertEquals(listOf("recycled"), events)
    }

    @Test
    fun `zero or negative dimensions never authorize allocation`() {
        assertNull(validMediaBitmapSize({ false }, { 0 }, { 128 }))
        assertNull(validMediaBitmapSize({ false }, { 128 }, { -1 }))
    }

    @Test
    fun `throwing native recycled getter fails closed`() {
        assertNull(validMediaBitmapSize(
            isRecycled = { error("native isRecycled") },
            width = { 256 },
            height = { 128 },
        ))
    }

    @Test
    fun `throwing native width or height getter fails closed`() {
        assertNull(validMediaBitmapSize({ false }, { error("width") }, { 128 }))
        assertNull(validMediaBitmapSize({ false }, { 128 }, { error("height") }))
    }

    @Test
    fun `actual Bitmap sampler uses snapshotted size for bounded scaling`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampler.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val bitmapCapture = source.substringAfter("fun sample(bitmap: Bitmap): Bitmap? {")
            .substringBefore("fun sample(drawable: Drawable): Bitmap? {")

        assertTrue(bitmapCapture.contains("validMediaBitmapSize("))
        assertTrue(bitmapCapture.contains("isRecycled = { bitmap.isRecycled }"))
        assertTrue(bitmapCapture.contains("width = { bitmap.width }"))
        assertTrue(bitmapCapture.contains("height = { bitmap.height }"))
        assertTrue(bitmapCapture.contains("sourceWidth.toLong() * sourceHeight"))
        assertTrue(bitmapCapture.contains("Bitmap.createScaledBitmap(bitmap, width, height, true)"))
    }
}
