package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IslandColorSampleRollbackTest {
    @Test
    fun `successful background color sampling always releases its temporary bitmap`() {
        val events = mutableListOf<String>()
        val color = 0xff323232.toInt()
        val sampled = sampleRestoringSource(
            sample = { events += "sample"; color },
            restore = { events += "restore" },
            release = { events += "recycle" },
        )

        assertEquals(color, sampled)
        assertEquals(listOf("sample", "restore", "recycle"), events)
    }

    @Test
    fun `throwing native bounds restore still attempts bitmap recycle and rejects color`() {
        val events = mutableListOf<String>()
        val reports = mutableListOf<String>()
        val sampled = sampleRestoringSource(
            sample = { events += "sample"; 0xff000000.toInt() },
            restore = { events += "restore"; error("restore failed") },
            release = { events += "recycle" },
            reportCleanupFailure = { reports += it.message.orEmpty() },
        )

        assertNull(sampled)
        assertEquals(listOf("sample", "restore", "recycle"), events)
        assertEquals(listOf("restore failed"), reports)
    }

    @Test
    fun `sampling restore recycle and logging failures never escape or skip cleanup`() {
        val events = mutableListOf<String>()
        val reports = mutableListOf<String>()
        val sampled = sampleRestoringSource<Int>(
            sample = { events += "sample"; error("native draw") },
            restore = { events += "restore"; error("native bounds") },
            release = { events += "recycle"; error("native bitmap") },
            reportCleanupFailure = { reports += it.message.orEmpty(); error("log failed") },
        )

        assertNull(sampled)
        assertEquals(listOf("sample", "restore", "recycle"), events)
        assertEquals(listOf("native bounds", "native bitmap"), reports)
    }

    @Test
    fun `native background sampler snapshots bounds before allocation and always disposes`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandBackgroundColorResolver.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val body = source.substringAfter("private fun sampleDrawableNow(drawable: Drawable, bounds: Rect)")
            .substringBefore("private fun opaqueOrNull(")

        assertTrue(body.indexOf("Rect(bounds)") < body.indexOf("Bitmap.createBitmap("))
        assertTrue(body.contains("sampleRestoringSource("))
        assertTrue(body.contains("restore = { drawable.bounds = oldBounds }"))
        assertTrue(body.contains("release = { if (!bitmap.isRecycled) bitmap.recycle() }"))
    }
}
