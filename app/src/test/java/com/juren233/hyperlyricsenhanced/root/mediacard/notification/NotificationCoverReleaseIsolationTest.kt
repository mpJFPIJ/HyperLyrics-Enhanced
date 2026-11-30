package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NotificationCoverReleaseIsolationTest {
    @Test
    fun `failed native layout and cover setters cannot leave rotation cleanup unattempted`() {
        val actions = mutableListOf<String>()
        BestEffortCleanup.run(
            actions = listOf(
                { actions += "layout-a"; error("reflection") },
                { actions += "layout-b" },
                { actions += "cover-a"; error("native View") },
                { actions += "cover-b" },
                { actions += "rotation" },
                { actions += "clear-state" },
                { actions += "clear-cache" }
            ),
            onFailure = { error("broken logger") }
        )
        assertEquals(
            listOf("layout-a", "layout-b", "cover-a", "cover-b", "rotation",
                "clear-state", "clear-cache"),
            actions
        )
    }

    @Test
    fun `release action list isolates each owner before retiring cache`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/NotificationMediaCoverStyleHooker.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val release = source.substringAfter("fun releaseAll() {")
            .substringBefore("private class ControllerHook(")
        assertTrue(release.contains("layouts.forEach { controller ->"))
        assertTrue(release.contains("controllers.forEach { controller ->"))
        assertTrue(release.contains("cleanupActions.add { restoreStyle(controller) }"))
        assertTrue(release.contains("cleanupActions.add { MediaCoverRotationController.cleanup() }"))
        assertTrue(release.contains("cleanupActions.add { nativeApis.clear() }"))
        assertTrue(release.contains("BestEffortCleanup.run("))
        assertTrue(release.contains("restoringNativeLayout.remove()"))
        assertTrue(release.contains("Looper.myLooper() == Looper.getMainLooper()"))
    }
}
