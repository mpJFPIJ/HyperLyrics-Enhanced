/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Optional colorFilter faults must not suppress the underlying native draw. */
class NotificationMediaProgressDrawLivenessEvidenceTest {
    private fun source(): String {
        val path =
            "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/NotificationMediaAmbientFlowHooker.kt"
        return listOf(File(path), File("app/$path")).first(File::isFile).readText()
    }

    @Test
    fun `progress draw catches module paint setter exceptions before native callback`() {
        val hook = source().substringAfter("class ProgressDrawHook : Hooker {")
            .substringBefore("fun refreshCardTheme()")
        assertTrue(hook.contains("runCatching { NotificationMediaBackgroundController.applySeekBarColor(owner) }"))
        assertTrue(hook.contains("return chain.proceed()"))
        // An early retired-hook bypass is valid; the guarded setter must
        // precede the normal native callback at the end of intercept().
        assertTrue(hook.indexOf("runCatching {") < hook.lastIndexOf("return chain.proceed()"))
        assertTrue(hook.contains("progressColorFailures.add(owner)"))
        assertTrue(hook.contains("ProgressColorRetryPolicy.canAttempt("))
    }

    @Test
    fun `progress color failure diagnostics cannot retain views or outlive release`() {
        val all = source()
        val weakSet = all.substringAfter("private val progressColorFailures =")
            .substringBefore("internal val themeStates")
        assertTrue(weakSet.contains("WeakHashMap<Any, Boolean>()"))
        assertTrue(all.contains("progressColorFailures.clear()"))
        assertTrue(all.contains("progressColorRetryAfter.clear()"))
        assertTrue(all.contains("WeakHashMap<Any, Long>()"))
        val hook = all.substringAfter("class ProgressDrawHook : Hooker {")
            .substringBefore("fun refreshCardTheme()")
        val report = hook.substringAfter(".onFailure { error ->")
        assertTrue(report.contains("runCatching {"))
        assertTrue(report.contains("if (progressColorFailures.add(owner))"))
        assertTrue(report.contains("HookLogger.e(TAG, \"通知媒体进度条颜色恢复失败\", error)"))
    }
}
