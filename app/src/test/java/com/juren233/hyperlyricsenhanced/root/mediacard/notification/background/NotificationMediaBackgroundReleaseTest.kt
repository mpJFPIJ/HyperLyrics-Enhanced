package com.juren233.hyperlyricsenhanced.root.mediacard.notification.background

import com.juren233.hyperlyricsenhanced.root.mediacard.notification.BestEffortCleanup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NotificationMediaBackgroundReleaseTest {
    @Test fun `native drawable replacement restores module geometry before resnapshot`() {
        // Host B overwrote drawable A on the same ImageView but left the
        // module's padding=(0,0,0,0), clip=true untouched. Restore only those
        // properties; NEVER replace B with the old captured native drawable.
        assertTrue(NotificationMediaBackgroundGeometryOwnership.shouldRestorePadding(
            moduleTouchedGeometry = true,
            currentPadding = listOf(0, 0, 0, 0),
        ))
        assertTrue(NotificationMediaBackgroundGeometryOwnership.shouldRestoreClip(
            moduleTouchedGeometry = true, currentClipToOutline = true,
        ))
        assertFalse(NotificationMediaBackgroundGeometryOwnership.shouldRestorePadding(
            moduleTouchedGeometry = false,
            currentPadding = listOf(0, 0, 0, 0),
        ))
    }

    @Test fun `host changed native padding or clipping wins over old module snapshot`() {
        assertFalse(NotificationMediaBackgroundGeometryOwnership.shouldRestorePadding(
            moduleTouchedGeometry = true,
            currentPadding = listOf(9, 4, 9, 4),
        ))
        assertFalse(NotificationMediaBackgroundGeometryOwnership.shouldRestoreClip(
            moduleTouchedGeometry = true, currentClipToOutline = false,
        ))
    }

    @Test
    fun `overlapping notification releases cannot restore a superseded controller`() {
        val older = 7L
        val newer = 8L
        assertTrue(NotificationMediaReleaseOwnership.isCurrent(older, older))
        assertFalse(NotificationMediaReleaseOwnership.isCurrent(older, newer))
        assertFalse(NotificationMediaReleaseOwnership.isCurrent(older, null))
    }

    @Test
    fun `recolored seekbar cannot be reset by a previously queued release`() {
        val captured = 11L
        val recolored = 12L
        assertFalse(NotificationMediaReleaseOwnership.isCurrent(captured, recolored))
        assertTrue(NotificationMediaReleaseOwnership.isCurrent(recolored, recolored))
    }

    @Test
    fun `failed native card restoration cannot skip other cards and seekbars`() {
        val actions = mutableListOf<String>()
        BestEffortCleanup.run(
            actions = listOf(
                { actions += "card-old"; throw IllegalStateException("native") },
                { actions += "card-new" },
                { actions += "seekbar-old"; throw IllegalStateException("seekbar") },
                { actions += "seekbar-new" }
            ),
            onFailure = { throw IllegalStateException("logger") }
        )
        assertEquals(listOf("card-old", "card-new", "seekbar-old", "seekbar-new"), actions)
    }

    @Test
    fun `controller release serializes native snapshot clear and restore on main`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/background/NotificationMediaBackgroundController.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val release = source.substringAfter("fun releaseAll() {").substringBefore("private data class AppliedBackground")
        val beforeCleanup = release.substringBefore("val cleanup = Runnable")
        val mainCleanup = release.substringAfter("val cleanup = Runnable")
        assertFalse(beforeCleanup.contains("states.clear()"))
        assertFalse(beforeCleanup.contains("seekBarStates.clear()"))
        assertTrue(beforeCleanup.contains("executor.shutdownNow()"))
        assertTrue(mainCleanup.contains("states.clear()"))
        assertTrue(mainCleanup.contains("seekBarStates.clear()"))
        assertTrue(mainCleanup.indexOf("states.clear()") < mainCleanup.indexOf("restoreMediaBackground(state)"))
        assertTrue(mainCleanup.contains("BestEffortCleanup.run("))
        assertTrue(mainCleanup.contains("NotificationMediaReleaseOwnership.isCurrent("))
        assertTrue(mainCleanup.contains("restoreMediaBackground(state)"))
        assertTrue(mainCleanup.contains("restoreSeekBarState(seekBar, state)"))
        assertTrue(mainCleanup.contains("Looper.myLooper() == Looper.getMainLooper()"))
        assertTrue(mainCleanup.contains("mainHandler.post { drainPendingReleases() }"))
        assertTrue(mainCleanup.contains("pendingReleases.addLast(cleanup)"))
        assertTrue(source.contains("fun onBind(controller: Any, mediaData: Any?) {\n        if (!drainPendingReleases())"))
        assertTrue(source.contains("fun restoreBeforeNativeBind(controller: Any) {\n        if (!drainPendingReleases()) return"))
        assertTrue(source.contains("if (releaseCleanupActive) return false"))
        assertFalse(source.contains("mainHandler.post { onBind(controller, mediaData) }"))
        assertFalse(source.contains("mainHandler.post { refresh(controllers, refreshNative) }"))
        assertTrue(source.contains("fun applySeekBarColor(seekBar: Any) {\n        // Never perform a whole native teardown"))
    }
}
