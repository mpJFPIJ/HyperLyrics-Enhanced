package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandArtworkDiagnosticIsolationTest {
    @Test
    fun `successful diagnostic runs exactly once without warning`() {
        val events = mutableListOf<String>()
        runIslandArtworkDiagnostic(
            action = { events += "inspect" },
            reportFailure = { events += "warn" },
        )
        assertEquals(listOf("inspect"), events)
    }

    @Test
    fun `throwing native getter cannot interrupt diagnostic caller`() {
        val original = IllegalStateException("native drawable getter")
        var reported: Throwable? = null
        runIslandArtworkDiagnostic(
            action = { throw original },
            reportFailure = { reported = it },
        )
        assertSame(original, reported)
    }

    @Test
    fun `throwing warning reporter cannot escape to native style bind`() {
        val events = mutableListOf<String>()
        runIslandArtworkDiagnostic(
            action = { events += "inspect"; error("native inspect failed") },
            reportFailure = { events += "warn"; error("native logger failed") },
        )
        events += "style continued"
        assertEquals(listOf("inspect", "warn", "style continued"), events)
    }

    @Test
    fun `failed diagnostic cannot suppress the following one`() {
        val events = mutableListOf<String>()
        runIslandArtworkDiagnostic(action = { error("first getter") })
        runIslandArtworkDiagnostic(action = { events += "second inspected" })
        assertEquals(listOf("second inspected"), events)
    }

    @Test
    fun `actual artwork binding diagnostic wraps native reads and debug logger`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverStyleHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val method = source.substringAfter("internal fun logArtworkBindingState(")
            .substringBefore("private class SetIconHook(")
        assertTrue(method.contains("runIslandArtworkDiagnostic("))
        assertTrue(method.indexOf("runIslandArtworkDiagnostic(") < method.indexOf("imageView.drawable"))
        assertTrue(method.contains("reportFailure ="))
        assertTrue(method.contains("HookLogger.d("))
    }

    @Test
    fun `SetIconHook DEBUG entry logging is isolated before ambient and album work`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverStyleHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val hook = source.substringAfter("private class SetIconHook(")
            .substringBefore("private class TemplateGeometryHook")
        assertTrue(hook.contains("if (BuildConfig.DEBUG && mediaAlbum) {"))
        assertTrue(hook.contains("runIslandArtworkDiagnostic("))
        assertTrue(hook.indexOf("runIslandArtworkDiagnostic(") < hook.indexOf("applyStyle(accessor"))
    }

    @Test
    fun `album-style DEBUG exit summary is isolated after styling`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverStyleHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val style = source.substringAfter("private fun applyStyle(")
            .substringBefore("private fun applyCircleOutline(")
        assertTrue(style.contains("if (BuildConfig.DEBUG) {"))
        assertTrue(style.contains("runIslandArtworkDiagnostic("))
        assertTrue(style.indexOf("runIslandArtworkDiagnostic(") > style.indexOf("when (style)"))
        assertTrue(style.contains("reportFailure ="))
    }
}
