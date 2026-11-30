package com.juren233.hyperlyricsenhanced.root.mediacard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDrawableMetadataProbeTest {
    @Test
    fun `valid drawable metadata getter preserves its result`() {
        val source = Any()
        assertEquals(source, safeMediaDrawableRead { source })
    }

    @Test
    fun `throwing BitmapDrawable bitmap getter cannot escape sampling probe`() {
        assertNull(safeMediaDrawableRead<Any> { error("OEM bitmap getter") })
    }

    @Test
    fun `positive native intrinsic size remains usable`() {
        assertEquals(256, positiveMediaDrawableDimension { 256 })
        assertEquals(1, positiveMediaDrawableDimension { 1 })
    }

    @Test
    fun `missing or negative intrinsic size cannot allocate capture`() {
        assertNull(positiveMediaDrawableDimension { 0 })
        assertNull(positiveMediaDrawableDimension { -1 })
    }

    @Test
    fun `throwing OEM intrinsic size getter is rejected`() {
        assertNull(positiveMediaDrawableDimension { error("intrinsic size") })
    }

    @Test
    fun `real shared sampler checks BitmapDrawable and dimensions before allocation`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampler.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val drawableCapture = source.substringAfter("fun sample(drawable: Drawable): Bitmap? {")
            .substringBefore("fun fingerprint(bitmap: Bitmap)")

        assertTrue(drawableCapture.contains("safeMediaDrawableRead { drawable.bitmap }"))
        assertTrue(drawableCapture.contains("positiveMediaDrawableDimension { drawable.intrinsicWidth }"))
        assertTrue(drawableCapture.contains("positiveMediaDrawableDimension { drawable.intrinsicHeight }"))
        assertTrue(drawableCapture.indexOf("positiveMediaDrawableDimension") < drawableCapture.indexOf("Bitmap.createBitmap"))
    }
}
