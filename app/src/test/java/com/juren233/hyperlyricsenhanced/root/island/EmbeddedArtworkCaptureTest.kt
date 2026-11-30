package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmbeddedArtworkCaptureTest {
    @Test
    fun `successful capture restores source and transfers ownership without disposal`() {
        val events = mutableListOf<String>()
        val artwork = Any()

        val result = captureRestoringSource(
            capture = { events += "capture"; artwork },
            restore = { events += "restore" },
            discard = { events += "discard" },
        )

        assertSame(artwork, result)
        assertEquals(listOf("capture", "restore"), events)
    }

    @Test
    fun `draw failure still attempts source restoration and temporary bitmap disposal`() {
        val events = mutableListOf<String>()

        val result = captureRestoringSource(
            capture = { events += "capture"; error("native draw") },
            restore = { events += "restore" },
            discard = { events += "discard" },
        )

        assertNull(result)
        assertEquals(listOf("capture", "restore", "discard"), events)
    }

    @Test
    fun `throwing bounds restoration rejects successful capture and discards it`() {
        val events = mutableListOf<String>()
        val reports = mutableListOf<String>()

        val result = captureRestoringSource(
            capture = { events += "capture"; Any() },
            restore = { events += "restore"; error("native bounds") },
            discard = { events += "discard" },
            reportCleanupFailure = { reports += it.message.orEmpty() },
        )

        assertNull(result)
        assertEquals(listOf("capture", "restore", "discard"), events)
        assertEquals(listOf("native bounds"), reports)
    }

    @Test
    fun `combined capture restore and recycle failures cannot bypass cleanup diagnostics`() {
        val events = mutableListOf<String>()
        val reported = mutableListOf<String>()

        val result = captureRestoringSource<Any>(
            capture = { events += "capture"; error("native draw") },
            restore = { events += "restore"; error("native bounds") },
            discard = { events += "discard"; error("native recycle") },
            reportCleanupFailure = {
                reported += it.message.orEmpty()
                error("logger failed")
            },
        )

        assertNull(result)
        assertEquals(listOf("capture", "restore", "discard"), events)
        assertEquals(listOf("native bounds", "native recycle"), reported)
    }

    @Test
    fun `source bounds snapshot precedes bitmap allocation and helper owns restore and recycle`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val artwork = source.substringAfter("private fun artworkFrom(source: ImageView)")
            .substringBefore("private fun artworkFingerprint(")

        assertTrue(artwork.contains("Rect(drawable.bounds)"))
        assertTrue(artwork.indexOf("Rect(drawable.bounds)") < artwork.indexOf("Bitmap.createBitmap("))
        assertTrue(artwork.contains("captureRestoringSource("))
        assertTrue(artwork.contains("restore = { drawable.bounds = oldBounds }"))
        assertTrue(artwork.contains("if (!bitmap.isRecycled) bitmap.recycle()"))
    }
}
