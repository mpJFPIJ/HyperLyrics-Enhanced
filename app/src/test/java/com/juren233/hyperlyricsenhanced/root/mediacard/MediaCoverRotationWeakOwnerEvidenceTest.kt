/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.mediacard

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCoverRotationWeakOwnerEvidenceTest {
    private fun source(): String {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaCoverRotationController.kt"
        return listOf(File(path), File("app/$path")).first(File::isFile).readText()
    }

    @Test
    fun `rotation animator holds image weakly with original timing`() {
        val start = source().substringAfter("private fun startIfNeeded(view: ImageView, state: RotationState) {")
            .substringBefore("private fun pause(")
        assertTrue(start.contains("val viewReference = WeakReference(view)"))
        assertTrue(start.contains("ValueAnimator.ofFloat(view.rotation, view.rotation + 360f)"))
        assertTrue(start.contains("val liveView = viewReference.get()"))
        assertTrue(start.contains("liveView.rotation = animation.animatedValue as Float"))
        assertTrue(start.contains("duration = ROTATION_DURATION_MS"))
        assertTrue(start.contains("repeatCount = ValueAnimator.INFINITE"))
        assertTrue(start.contains("repeatMode = ValueAnimator.RESTART"))
        assertFalse(start.contains("ObjectAnimator.ofFloat(view,"))
    }

    @Test
    fun `detach cancels animator without resetting angle and global cleanup continues`() {
        val source = source()
        assertTrue(source.contains("stopAnimator(imageView, it, resetRotation = false)"))
        val stop = source.substringAfter("private fun stopAnimator(")
            .substringBefore("private fun runOnMain(")
        assertTrue(stop.contains("state.animator = null"))
        assertTrue(stop.contains("animator?.removeAllUpdateListeners()"))
        assertTrue(stop.contains("animator?.cancel()"))
        assertTrue(stop.contains("runCatching { view.rotation = 0f }"))
        val cleanup = source.substringAfter("fun cleanup() {")
            .substringBefore("private fun startIfNeeded(")
        assertTrue(cleanup.contains("runCatching { stopAnimator(view, state, resetRotation = true) }"))
        assertTrue(cleanup.contains("states.clear()"))
    }
}
