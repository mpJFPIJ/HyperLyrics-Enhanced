/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source-only lifecycle contract; native animator cancellation needs the final gate. */
class NotificationMediaFlowFadeOwnerEvidenceTest {
    private fun source(fileName: String): String {
        val path =
            "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/$fileName.kt"
        return listOf(File(path), File("app/$path")).first(File::isFile).readText()
    }

    @Test
    fun `graceful fade transfers the view to a lease before dropping active owner`() {
        val fade = source("NotificationMediaAmbientFlowHooker")
            .substringAfter("private fun removeFlowGracefully(controller: Any) {")
            .substringBefore("private fun stopAndRemoveFlowView(")
        val createLease = fade.indexOf("state.pendingFade = pending")
        val clearActive = fade.indexOf("state.view = null")
        assertTrue(createLease >= 0 && createLease < clearActive)
        assertTrue(fade.contains("withEndAction { disposePendingFade(state, pending) }"))
        assertTrue("淡出启动失败同样必须回收 lease", fade.contains("disposePendingFade(state, pending)\n        }"))
    }

    @Test
    fun `pending lease drains on rebind and forced disposal`() {
        val hooker = source("NotificationMediaAmbientFlowHooker")
        val ensure = hooker.substringAfter("private fun ensureView(controller: Any): View? {")
            .substringBefore("val holder = readField(controller")
        val dispose = hooker.substringAfter("private fun disposeState(state: AmbientFlowControllerState) {")
            .substringBefore("private fun stopView(")
        assertTrue(ensure.contains("disposePendingFade(state)"))
        assertTrue(ensure.contains("if (state.pendingFade != null) return null"))
        assertTrue(ensure.contains("disposeState(state)"))
        assertTrue(dispose.contains("disposePendingFade(state)"))
        assertTrue(dispose.contains("val view = state.view ?: return"))
    }

    @Test
    fun `fade completion only retires matching lease and always attempts root removal`() {
        val hooker = source("NotificationMediaAmbientFlowHooker")
        val stop = hooker.substringAfter("private fun stopAndRemoveFlowView(")
            .substringBefore("private fun disposeState(")
        assertTrue(stop.contains("BestEffortCleanup.run("))
        assertTrue(stop.contains("{ view.animate().cancel() }"))
        assertTrue(stop.contains("{ stopView(view, nativeApi) }"))
        assertTrue(stop.contains("{ (view.parent as? ViewGroup)?.removeView(view) }"))
        val pending = hooker.substringAfter("private fun disposePendingFade(")
            .substringBefore("private fun stopView(")
        assertTrue(pending.contains("state.pendingFade === pending"))
        assertTrue(pending.contains("pending.view.parent == null"))
        assertTrue("动画取消与完成回调重入不得重复清理", pending.contains("pending.disposing = true"))
        assertTrue(pending.contains("pending.disposing = false"))
        assertTrue(source("NotificationMediaAmbientFlowInternals").contains("var pendingFade: PendingFlowFade? = null"))
    }
}
