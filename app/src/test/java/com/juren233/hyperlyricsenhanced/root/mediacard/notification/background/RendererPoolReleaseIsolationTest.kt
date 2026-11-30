package com.juren233.hyperlyricsenhanced.root.mediacard.notification.background

import com.juren233.hyperlyricsenhanced.root.mediacard.notification.BestEffortCleanup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RendererPoolReleaseIsolationTest {
    @Test
    fun `failing renderer close and logger cannot skip second renderer`() {
        val released = mutableListOf<String>()
        BestEffortCleanup.run(
            actions = listOf(
                { released += "renderer-a"; error("bitmap recycle") },
                { released += "renderer-b" }
            ),
            onFailure = { error("logger") }
        )
        assertEquals(listOf("renderer-a", "renderer-b"), released)
    }

    @Test
    fun `pool and renderer both isolate close phases`() {
        val poolPath = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/background/MediaBackgroundRendererPool.kt"
        val rendererPath = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/background/NotificationMediaBackgroundRenderer.kt"
        fun source(path: String) = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val poolRelease = source(poolPath).substringAfter("fun releaseAll() {")
        val renderer = source(rendererPath)
        val rendererClose = renderer.substringAfter("fun close() {").substringBefore("private fun monetApi()")
        assertTrue(poolRelease.contains("renderers.clear()"))
        assertTrue(poolRelease.contains("BestEffortCleanup.run("))
        assertTrue(poolRelease.contains("renderer.close()"))
        assertTrue(rendererClose.contains("renderCache.evictAll()"))
        assertTrue(rendererClose.contains("profileCache.evictAll()"))
        assertTrue(rendererClose.contains("BestEffortCleanup.run("))
        assertTrue(renderer.contains("bitmap.recycle()"))
    }
}
