package com.juren233.hyperlyricsenhanced.root.island

import com.juren233.hyperlyricsenhanced.root.utils.RuntimeResourceCleanup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IslandWaveColorReleaseTest {
    @Test
    fun `retired wave artwork entry is checked before main-thread posting and again on delivery`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val artwork = source.substringAfter("fun onMediaArtworkUpdated(")
            .substringBefore("private fun ensureMediaTriggers()")
        assertTrue(artwork.contains("if (isWaveRetired()) return"))
        assertTrue(artwork.indexOf("if (isWaveRetired()) return") < artwork.indexOf("val sharedPrefs"))
        assertTrue(artwork.contains("runOnMain {\n            if (isWaveRetired()) return@runOnMain"))
        assertTrue(artwork.contains("scheduleOptimizedColors(artwork, sharedPrefs, stamp)"))
    }

    @Test
    fun `common wave scheduler refuses retired owner before restarting shut down worker`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val scheduling = source.substringAfter("private fun scheduleOptimizedColors(")
            .substringBefore("private fun applyOptimizedColors(")
        assertTrue(scheduling.contains("if (isWaveRetired()) return"))
        assertTrue(scheduling.indexOf("if (isWaveRetired()) return") <
            scheduling.indexOf("if (colorExecutor.isShutdown)"))
    }

    @Test
    fun `native rollback error cannot prevent listener and worker teardown attempts`() {
        val attempted = mutableListOf<String>()
        val cleanup = RuntimeResourceCleanup()
        cleanup.attempt("listener") { attempted += "listener"; error("native callback") }
        cleanup.attempt("native colors") { attempted += "native colors"; error("setter") }
        cleanup.attempt("handler") { attempted += "handler" }
        cleanup.attempt("worker") { attempted += "worker" }
        assertEquals(listOf("listener", "native colors", "handler", "worker"), attempted)
        assertNotNull(cleanup.failureOrNull())
    }

    @Test
    fun `lottie invalidation error cannot suppress later tracked views`() {
        val attempted = mutableListOf<Int>()
        val cleanup = RuntimeResourceCleanup()
        listOf(1, 2, 3).forEach { owner ->
            cleanup.attempt("lottie view") {
                attempted += owner
                if (owner == 2) error("detached view")
            }
        }
        assertEquals(listOf(1, 2, 3), attempted)
        assertNotNull(cleanup.failureOrNull())
    }

    @Test
    fun `source teardown retains active native color owner and attempts every phase`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val release = source.substringAfter("internal fun releaseForReload() {")
            .substringBefore("private fun scheduleOptimizedColors(")
        val apply = source.substringAfter("private fun applyOptimizedColors(")
            .substringBefore("private fun reapplyLottieValueCallbacks()")
        val invalidate = source.substringAfter("private fun invalidateTrackedLottieViews() {")
            .substringBefore("private fun invalidateLottieViews(")
        assertTrue(release.contains("RuntimeResourceCleanup()"))
        assertTrue(release.contains("retirement.attempt("))
        assertTrue(release.contains("if (!overrideApplied)"))
        assertTrue(release.contains("nativeColors = null"))
        assertTrue(release.contains("colorAccessor = null"))
        assertTrue(release.contains("retirement.throwIfFailed()"))
        assertTrue(release.contains("check(Looper.myLooper() == Looper.getMainLooper())"))
        assertTrue(apply.contains("overrideApplied = true"))
        assertTrue(apply.contains("accessor.write(colors)"))
        assertTrue(apply.indexOf("overrideApplied = true") < apply.indexOf("accessor.write(colors)"))
        assertTrue(invalidate.contains("retirement.attempt("))
        assertTrue(invalidate.contains("retirement.throwIfFailed()"))
    }
}
