/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.mediacard.island

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpandedAmbientReleaseIsolationEvidenceTest {
    @Test
    fun `expanded ambient release attempts every binder and cache independently`() {
        val relative =
            "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/island/IslandExpandedMediaAmbientFlowHooker.kt"
        val file = listOf(File(relative), File("app/$relative")).first(File::isFile).readText()
        val release = file.substringAfter("fun releaseAll() {")
            .substringBefore("private enum class Action")
        assertTrue(release.contains("runCatching { IslandExpandedMediaBackgroundController.releaseAll() }"))
        assertTrue(release.contains("cleanupActions.add { restoreCardTheme(binder) }"))
        assertTrue(release.contains("cleanupActions.add { restoreMediaElements(binder) }"))
        assertTrue(release.contains("cleanupActions.add { removeCustomFlow(binder) }"))
        assertTrue(release.contains("cleanupActions.add { restoreTrackedTheme(view, api) }"))
        assertTrue(release.contains("cleanupActions.add { removeCustomFakeFlow(view) }"))
        assertTrue(release.contains("cleanupActions.add { lastPlaybackBinder = null }"))
        assertTrue(release.contains("cleanupActions.add { playbackBinderFirstSeenAt.clear() }"))
        assertTrue(release.contains("cleanupActions.add { binderStates.clear() }") == false)
        assertTrue(release.contains("AmbientFlowCleanup.run(cleanupActions"))
        assertTrue(release.contains("clearStates = { binderStates.clear() }"))
    }
}
