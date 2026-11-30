package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IslandNativeArtworkCaptureRollbackTest {
    @Test
    fun `blank drawable capture restores source and disposes temporary bitmap`() {
        val events = mutableListOf<String>()
        val result = captureRestoringSource<Any>(
            capture = { events += "draw and detect no ink"; null },
            restore = { events += "restore" },
            discard = { events += "discard" },
        )

        assertNull(result)
        assertEquals(listOf("draw and detect no ink", "restore", "discard"), events)
    }

    @Test
    fun `native cache capture restores bounds before any ownership handoff`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverArtwork.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val capture = source.substringAfter("internal fun Drawable?.toCaptureBitmap(view: ImageView)")
            .substringBefore("internal fun IslandAlbumCoverStyleHooker.hasVisibleArtworkPixels")

        assertTrue(capture.contains("Rect(drawable.bounds)"))
        assertTrue(capture.indexOf("Rect(drawable.bounds)") < capture.indexOf("createBitmap(width, height)"))
        assertTrue(capture.contains("captureRestoringSource("))
        assertTrue(capture.contains("restore = { drawable.bounds = oldBounds }"))
        assertTrue(capture.contains("if (!bitmap.isRecycled) bitmap.recycle()"))
        assertTrue(capture.contains("CapturedBitmap(it, owned = true)"))
    }
}
