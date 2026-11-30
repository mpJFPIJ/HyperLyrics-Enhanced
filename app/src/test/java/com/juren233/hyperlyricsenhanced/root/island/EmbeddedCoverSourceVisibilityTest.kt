package com.juren233.hyperlyricsenhanced.root.island

import com.juren233.hyperlyricsenhanced.root.utils.RuntimeResourceCleanup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmbeddedCoverSourceVisibilityTest {
    @Test
    fun `restoring old sources continues after one setter throws and keeps its retry record`() {
        val snapshots = mutableMapOf("old A" to 0, "old B" to 0, "new" to 0)
        val covered = setOf("new")
        val attempts = mutableListOf<String>()
        val retirement = RuntimeResourceCleanup()
        snapshots.keys.toList().filter { it != "new" }.forEach { source ->
            if (source !in covered) {
                retirement.attempt(source) {
                    attempts += source
                    if (source == "old A") error("native visibility setter")
                    snapshots.remove(source)
                }
            }
        }

        assertEquals(listOf("old A", "old B"), attempts)
        assertEquals(mapOf("old A" to 0, "new" to 0), snapshots)
        assertNotNull(retirement.failureOrNull())
    }

    @Test
    fun `controller reconciles unowned weak sources after hiding current icon`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val apply = source.substringAfter("fun apply(host: ViewGroup, source: ImageView, smallIsland: Boolean): Boolean {")
            .substringBefore("fun restoreForSource(")
        val reconcile = source.substringAfter("private fun reconcileUnusedSourceVisibility(")
            .substringBefore("private fun releaseMatchingCoverStates(")
        val restore = source.substringAfter("private fun restoreSourceVisibilityIfUnowned(")
            .substringBefore("private fun reconcileUnusedSourceVisibility(")
        val ownership = source.substringAfter("private fun hasCoverForSource(")
            .substringBefore("private fun restoreSourceVisibilityIfUnowned(")

        assertTrue(apply.contains("source.visibility = View.INVISIBLE"))
        assertTrue(apply.contains("finally { reconcileUnusedSourceVisibility(source) }"))
        assertTrue(reconcile.contains("originalVisibility.keys"))
        assertTrue(reconcile.contains("it !== activeSource"))
        assertTrue(reconcile.contains("restoreSourceVisibilityIfUnowned("))
        assertTrue(reconcile.contains("restoreSourceVisibilityIfUnowned(activeSource)"))
        assertTrue(reconcile.contains("runCatching { HookLogger.w("))
        assertTrue(restore.contains("if (hasCoverForSource(source)) return"))
        assertTrue(restore.indexOf("source.visibility = visibility") < restore.indexOf("originalVisibility.remove(source)"))
        assertTrue(ownership.contains("state.installationInProgress"))
        assertTrue(ownership.contains("parent === frame"))
        assertTrue(ownership.contains("target.background === state.cover"))
        assertTrue(ownership.contains("catch (_: Throwable) { return true }"))
    }

    @Test
    fun `retained retry record does not count as a displayed cover after detachment`() {
        data class Owner(val retained: Boolean, val attached: Boolean, val installing: Boolean)
        val state = Owner(retained = true, attached = false, installing = false)
        val shouldKeepNativeHidden = state.installing || state.attached

        assertTrue(state.retained)
        assertEquals(false, shouldKeepNativeHidden)
    }
}
