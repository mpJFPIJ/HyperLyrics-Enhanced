/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandAlbumCoverRotationLifecycleEvidenceTest {
    private fun source(): String {
        val path =
            "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverRotationController.kt"
        return listOf(File(path), File("app/$path")).first(File::isFile).readText()
    }

    @Test
    fun `rotation update listener owns only a weak image view and cancels after collection`() {
        val start = source().substringAfter("private fun startIfNeeded(view: ImageView, state: RotationState) {")
            .substringBefore("private fun stopAnimator(")
        assertTrue(start.contains("val viewReference = WeakReference(view)"))
        assertTrue(start.contains("val liveView = viewReference.get()"))
        assertTrue(start.contains("animation.cancel()"))
        assertTrue(start.contains("liveView.rotation = state.angle"))
        assertTrue(!start.contains("view.rotation = state.angle"))
    }

    @Test
    fun `rotation release attempts cancellation and reset after other failures`() {
        val file = source()
        val stop = file.substringAfter("private fun stopAnimator(")
            .substringBefore("private fun ensureCenteredPivot(")
        assertTrue(stop.contains("state.animator = null"))
        assertTrue(stop.contains("animator?.removeAllUpdateListeners()"))
        assertTrue(stop.contains("animator?.cancel()"))
        assertTrue(stop.contains("runCatching { view.rotation = 0f }"))
        val cleanup = file.substringAfter("fun cleanup() {")
            .substringBefore("private fun startIfNeeded(")
        assertTrue(cleanup.contains("runCatching { stopAnimator(view, state, resetRotation = true) }"))
        assertTrue(cleanup.contains("states.clear()"))
    }
}
