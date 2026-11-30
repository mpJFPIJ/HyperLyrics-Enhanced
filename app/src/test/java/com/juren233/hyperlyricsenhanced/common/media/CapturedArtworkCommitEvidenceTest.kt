package com.juren233.hyperlyricsenhanced.common.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CapturedArtworkCommitEvidenceTest {
    @Test
    fun `observed insertion remains accepted even after concurrent cache replacement`() {
        var probed = 0
        val retained = retainArtworkAfterFailedCacheWrite(inserted = true) {
            probed++
            false // The entry was replaced after another consumer acquired it.
        }

        assertTrue(retained)
        assertEquals(0, probed)
    }

    @Test
    fun `unconfirmed insertion with current exact bitmap identity remains accepted`() {
        assertTrue(retainArtworkAfterFailedCacheWrite(inserted = false) { true })
    }

    @Test
    fun `unconfirmed insertion with a definite absent bitmap can be safely rejected`() {
        assertFalse(retainArtworkAfterFailedCacheWrite(inserted = false) { false })
    }

    @Test
    fun `throwing cache identity probe conservatively retains potentially escaped bitmap`() {
        val retained = retainArtworkAfterFailedCacheWrite(inserted = false) {
            error("native cache probe failed")
        }

        assertTrue(retained)
    }

    @Test
    fun `native writer records insertion under its lock before any eviction`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/common/media/MediaMetadataHelper.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val writer = source.substringAfter("private fun cacheArtwork(")
            .substringBefore("private fun cachedArtwork(")
        val captured = source.substringAfter("fun cacheCapturedArtwork(")
            .substringBefore("fun getNextMediaInfo(")

        assertTrue(writer.contains("onInserted: (() -> Unit)? = null"))
        assertTrue(writer.contains("return synchronized(artworkLock) {"))
        assertTrue(writer.indexOf("artworkCache[cacheKey] = ArtworkCacheEntry(") < writer.indexOf("onInserted?.invoke()"))
        assertTrue(writer.indexOf("onInserted?.invoke()") < writer.indexOf("trimArtworkCache()"))
        assertTrue(captured.contains("onInserted = { inserted = true }"))
        assertTrue(captured.contains("retainArtworkAfterFailedCacheWrite("))
    }
}
