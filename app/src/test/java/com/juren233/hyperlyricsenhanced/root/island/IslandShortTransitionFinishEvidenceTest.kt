/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandShortTransitionFinishEvidenceTest {
    private fun source(): String {
        val path =
            "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandShortLyricTransition.kt"
        return listOf(File(path), File("app/$path")).first(File::isFile).readText()
    }

    @Test
    fun `watchdog is independent of view attachment and finish is isolated`() {
        val file = source()
        assertTrue(file.contains("mainHandler.postDelayed(watchdog, duration + 250L)"))
        val finish = file.substringAfter("fun finish() {")
        assertTrue(finish.contains("IslandTransitionCleanup.run("))
        assertTrue(finish.contains("running.removeIfSame(right, this)"))
        assertTrue(finish.contains("mainHandler.removeCallbacks(watchdog)"))
    }

    @Test
    fun `stale transition cannot clear newer slot drawing or cancel callbacks`() {
        val file = source()
        assertTrue(file.contains("left.cancelLayoutRoleTransition = transition.cancelCallback"))
        assertTrue(file.contains("right.layoutRoleDrawing = transition.rightDrawCallback"))
        val finish = file.substringAfter("fun finish() {")
        assertTrue(finish.contains("left.cancelLayoutRoleTransition === cancelCallback"))
        assertTrue(finish.contains("right.cancelLayoutRoleTransition === cancelCallback"))
        assertTrue(finish.contains("left.layoutRoleDrawing === leftDrawCallback"))
        assertTrue(finish.contains("right.layoutRoleDrawing === rightDrawCallback"))
    }
}
