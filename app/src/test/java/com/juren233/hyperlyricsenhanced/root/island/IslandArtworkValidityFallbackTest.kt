package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IslandArtworkValidityFallbackTest {
    @Test
    fun `visible native artwork is not considered missing`() {
        assertTrue(nativeArtworkProbeOrFalse { true })
    }

    @Test
    fun `known missing native pixels permit cached artwork recovery`() {
        assertFalse(nativeArtworkProbeOrFalse { false })
    }

    @Test
    fun `throwing native image or drawable getter permits cached artwork recovery`() {
        assertFalse(nativeArtworkProbeOrFalse { error("OEM drawable getter") })
    }

    @Test
    fun `native image getter and intrinsic or bitmap validation use same safe policy`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverArtwork.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val continuity = source.substringAfter("internal fun IslandAlbumCoverStyleHooker.ensureArtworkContinuity(")
            .substringBefore("internal fun Drawable?.hasUsableArtworkPixels()")
        val validity = source.substringAfter("internal fun Drawable?.hasUsableArtworkPixels()")
            .substringBefore("internal fun IslandAlbumCoverStyleHooker.scheduleNativeArtworkCapture(")

        assertTrue(continuity.contains("nativeArtworkProbeOrFalse { imageView.drawable.hasUsableArtworkPixels() }"))
        assertTrue(continuity.indexOf("nativeArtworkProbeOrFalse") < continuity.indexOf("MediaMetadataHelper.currentCachedArtwork("))
        assertTrue(validity.contains("nativeArtworkProbeOrFalse {"))
        assertTrue(validity.contains("drawable.intrinsicWidth > 0"))
        assertTrue(validity.contains("drawable.intrinsicHeight > 0"))
        assertTrue(validity.contains("IslandAlbumCoverStyleHooker.hasVisibleArtworkPixels(bitmap)"))
    }
}
