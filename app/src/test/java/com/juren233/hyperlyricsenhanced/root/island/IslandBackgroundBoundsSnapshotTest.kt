package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Android Drawable getter faults need device injection in A–K; this guards source wiring. */
class IslandBackgroundBoundsSnapshotTest {
    private fun sampledColorSource(): String {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandBackgroundColorResolver.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        return source.substringAfter("private fun sampledColor(drawable: Drawable): Int? {")
            .substringBefore("private fun sampleDrawableNow(")
    }

    @Test
    fun `throwing initial drawable bounds getter is isolated before bitmap allocation`() {
        val sampledColor = sampledColorSource()
        val snapshot = "val bounds = runCatching { Rect(drawable.bounds) }.getOrNull() ?: return null"

        assertTrue(sampledColor.contains(snapshot))
        assertFalse(sampledColor.contains("val bounds = drawable.bounds"))
        assertTrue(sampledColor.indexOf(snapshot) < sampledColor.indexOf("synchronized(sampleCache)"))
        assertTrue(sampledColor.indexOf(snapshot) < sampledColor.indexOf("sampleDrawableNow(drawable, bounds)"))
    }

    @Test
    fun `single copied Rect is reused for eligibility cache identity and rendering`() {
        val sampledColor = sampledColorSource()

        assertTrue(sampledColor.contains("if (bounds.isEmpty) return null"))
        assertTrue(sampledColor.contains("cached.boundsWidth == bounds.width()"))
        assertTrue(sampledColor.contains("cached.boundsHeight == bounds.height()"))
        assertTrue(sampledColor.contains("sampleDrawableNow(drawable, bounds)"))
        assertTrue(sampledColor.contains("boundsWidth = bounds.width()"))
        assertTrue(sampledColor.contains("boundsHeight = bounds.height()"))
    }
}
