package com.juren233.hyperlyricsenhanced.root.island

import com.juren233.hyperlyricsenhanced.root.utils.RuntimeResourceCleanup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IslandGradientReleaseIsolationTest {
    @Test
    fun `one broken gradient leaves other covers holder and embedded cleanup attempted`() {
        val calls = mutableListOf<String>()
        val cleanup = RuntimeResourceCleanup()
        cleanup.attempt("gradient one") { calls += "gradient one"; error("native layout") }
        cleanup.attempt("gradient two") { calls += "gradient two" }
        cleanup.attempt("holder one") { calls += "holder one"; error("native reflection") }
        cleanup.attempt("holder two") { calls += "holder two" }
        cleanup.attempt("embedded") { calls += "embedded" }
        assertEquals(
            listOf("gradient one", "gradient two", "holder one", "holder two", "embedded"),
            calls
        )
        assertEquals(1, cleanup.failureOrNull()?.suppressed?.size)
    }

    @Test
    fun `source release independently attempts every gradient native holder and registry cleanup`() {
        val gradientPath = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverGradient.kt"
        val hookerPath = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverStyleHooker.kt"
        fun source(path: String) = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val gradientSource = source(gradientPath)
        val gradient = gradientSource.substringAfter("restoreAllGradientCovers() {")
            .substringBefore("internal fun IslandAlbumCoverStyleHooker.restoreGradientState")
        val hooker = source(hookerPath)
        val release = hooker.substringAfter("fun releaseAll() {").substringBefore("fun cleanup() {")
        val cleanup = hooker.substringAfter("fun cleanup() {").substringBefore("private fun applyStyle(")
        assertTrue(gradient.contains("RuntimeResourceCleanup()"))
        assertTrue(gradient.contains("retirement.attempt("))
        assertTrue(gradient.contains("gradientStates.remove(icon)"))
        assertTrue(gradient.contains("if (restored)"))
        val restore = gradientSource.substringAfter("restoreGradientState(state: GradientCoverState) {")
            .substringBefore("internal fun GradientCoverState.applyLayout(")
        assertTrue(restore.contains("state.suspendLayoutForRestore()"))
        assertTrue(restore.indexOf("state.detachFromIcon()") > restore.indexOf("state.restoreCoverVisuals()"))
        assertTrue(gradient.contains("retirement.throwIfFailed()"))
        assertTrue(release.contains("retirement.attempt("))
        assertTrue(release.contains("holders.forEach {"))
        assertTrue(release.contains("restoringNative.remove()"))
        assertTrue(cleanup.contains("retirement.attempt("))
        assertTrue(cleanup.contains("EmbeddedIslandAlbumCoverController.cleanup()"))
        assertTrue(cleanup.contains("retirement.throwIfFailed()"))
    }
}
