/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Native callback liveness must not depend on Xposed module teardown success. */
class NotificationMediaNativeCallbackLivenessEvidenceTest {
    private fun hooker(): String {
        val path =
            "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/NotificationMediaAmbientFlowHooker.kt"
        return listOf(File(path), File("app/$path")).first(File::isFile).readText()
    }

    @Test
    fun `both feature paths invoke guarded module detach before native callback`() {
        val hook = hooker().substringAfter("class ControllerHook(private val action: Action) : Hooker {")
            .substringBefore("enum class Action")
        assertEquals(2, Regex(Regex.escape("cleanupControllerBeforeNativeDetach(controller)"))
            .findAll(hook).count())
        assertEquals(2, Regex(Regex.escape("val result = chain.proceed()"))
            .findAll(hook).count())
        assertTrue(hook.contains("restoreBackgroundBeforeNativeBind(controller)"))
        assertTrue(hook.contains("return result"))
    }

    @Test
    fun `detach attempts each module cleanup even after a native setter throws`() {
        val cleanup = hooker().substringAfter("private fun cleanupControllerBeforeNativeDetach(controller: Any) {")
            .substringBefore("private fun restoreBackgroundBeforeNativeBind(")
        assertTrue(cleanup.contains("BestEffortCleanup.run("))
        assertTrue(cleanup.contains("{ activeControllers.remove(controller) }"))
        assertTrue(cleanup.contains("{ removeView(controller, forgetState = true) }"))
        assertTrue(cleanup.contains("{ NotificationMediaBackgroundController.onDetach(controller) }"))
        assertTrue(cleanup.contains("{ restoreCardTheme(controller) }"))
    }

    @Test
    fun `bind restore and error logger do not block native callback`() {
        val restore = hooker().substringAfter("private fun restoreBackgroundBeforeNativeBind(controller: Any) {")
            .substringBefore("class ControllerHook(")
        assertTrue(restore.contains("BestEffortCleanup.run("))
        assertTrue(restore.contains("NotificationMediaBackgroundController.restoreBeforeNativeBind(controller)"))
        val hook = hooker().substringAfter("class ControllerHook(private val action: Action) : Hooker {")
            .substringBefore("enum class Action")
        assertTrue(hook.contains("runCatching { MediaCardDiagnosticLogger.log("))
        assertTrue(hook.contains("runCatching { HookLogger.e(TAG, \"准备通知中心媒体卡片主题失败\", it) }"))
    }
}
