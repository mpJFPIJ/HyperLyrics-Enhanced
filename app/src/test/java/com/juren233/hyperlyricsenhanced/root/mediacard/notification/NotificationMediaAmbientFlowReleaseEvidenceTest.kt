/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source-level release contract; Android host behavior belongs to the final device gate. */
class NotificationMediaAmbientFlowReleaseEvidenceTest {
    private fun source(): String {
        val path =
            "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/NotificationMediaAmbientFlowHooker.kt"
        return listOf(File(path), File("app/$path")).first(File::isFile).readText()
    }

    @Test
    fun `release isolates peer teardown and still schedules main cleanup`() {
        val release = source().substringAfter("fun releaseAll() {")
            .substringBefore("class ControllerHook")
        assertTrue(release.contains("BestEffortCleanup.run("))
        assertTrue(release.contains("{ colorExecutor.shutdownNow() }"))
        assertTrue(release.contains("{ NotificationMediaBackgroundController.releaseAll() }"))
        assertTrue(release.contains("{ NotificationMediaMaterialThemeHooker.releaseAll() }"))
        assertTrue(release.contains("cleanup.run()"))
        assertTrue(release.contains("mainHandler.post(cleanup)"))
    }

    @Test
    fun `release isolates each controller state and reflection cache`() {
        val release = source().substringAfter("val cleanup = Runnable {")
            .substringBefore("class ControllerHook")
        assertTrue(release.contains("{ restoreCardTheme(controller) }"))
        assertTrue(release.contains("{ disposeState(state) }"))
        assertTrue(release.contains("{ themeStates.clear() }"))
        assertTrue(release.contains("{ nativeApis.clear() }"))
        assertTrue(release.contains("{ themeApis.clear() }"))
        assertTrue(release.contains("{ nativeUnavailableClassLoaders.clear() }"))
        assertTrue(release.contains("BestEffortCleanup.run(cleanupActions"))
    }

    @Test
    fun `flow disposal attempts removal even if native pause throws`() {
        val dispose = source().substringAfter("private fun disposeState(state: AmbientFlowControllerState) {")
            .substringBefore("private fun stopView(")
        assertTrue(dispose.contains("{ stopView(view, state.nativeApi) }"))
        assertTrue(dispose.contains("{ (view.parent as? ViewGroup)?.removeView(view) }"))
        assertTrue(dispose.contains("BestEffortCleanup.run("))
        assertTrue(dispose.contains("if (state.view === view && view.parent == null)"))
    }
}
