package com.juren233.hyperlyricsenhanced.root.island

import com.juren233.hyperlyricsenhanced.root.utils.RuntimeResourceCleanup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IslandViewInvalidationIsolationTest {
    @Test
    fun `one OEM invalidate failure does not skip later cover and progress views`() {
        val visited = mutableListOf<Int>()
        val retirement = RuntimeResourceCleanup()
        listOf(1, 2, 3, 4).forEach { id ->
            retirement.attempt("native view") {
                visited += id
                if (id == 2) error("OEM invalidation")
            }
        }

        assertEquals(listOf(1, 2, 3, 4), visited)
        assertNotNull(retirement.failureOrNull())
    }

    @Test
    fun `embedded covers snapshot both registries and keep Handler errors contained`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val invalidate = source.substringAfter("private fun invalidateAllCovers() {")
            .substringBefore("fun apply(host: ViewGroup")

        assertTrue(invalidate.contains("val smallViews ="))
        assertTrue(invalidate.contains("val bigViews ="))
        assertTrue(invalidate.contains("smallViews.forEach"))
        assertTrue(invalidate.contains("bigViews.forEach"))
        assertTrue(invalidate.contains("retirement.attempt("))
        assertTrue(invalidate.contains("retirement.failureOrNull()"))
        assertTrue(invalidate.contains("runCatching { HookLogger.w("))
        assertTrue(invalidate.indexOf("val bigViews =") < invalidate.indexOf("smallViews.forEach"))
        assertTrue(invalidate.indexOf("val smallViews =") < invalidate.indexOf("smallViews.forEach"))
    }

    @Test
    fun `progress glow clears registry then attempts every native invalidate`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandProgressGlowHooker.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val release = source.substringAfter("fun clearAllMediaProgress() {")
            .substringBefore("class BackgroundDrawHook")

        assertTrue(release.contains("stateByBackgroundView.clear()"))
        assertTrue(release.contains("views.forEach"))
        assertTrue(release.contains("retirement.attempt("))
        assertTrue(release.contains("retirement.throwIfFailed()"))
        assertTrue(release.indexOf("stateByBackgroundView.clear()") < release.indexOf("views.forEach"))
    }
}
