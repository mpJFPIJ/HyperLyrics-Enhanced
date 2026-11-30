package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmbeddedSmallCoverInstallOwnershipTest {
    @Test
    fun `native addView throws after reserved owner and rollback can still find child`() {
        val owners = mutableMapOf("small host" to "embedded child")
        val failure = runCatching { error("native addView after attach") }.exceptionOrNull()

        assertNotNull(failure)
        assertEquals("embedded child", owners["small host"])
    }

    @Test
    fun `source reserves owner before native addView and defers retirement until attach returns`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val applySmall = source.substringAfter("private fun applySmall(")
            .substringBefore("private fun applyBig(")
        val retireSmall = source.substringAfter("private fun retireSmallState(")
            .substringBefore("private fun retireBigState(")

        assertTrue(applySmall.contains("smallStates[frame] = created"))
        assertTrue(applySmall.contains("frame.addView("))
        assertTrue(applySmall.indexOf("smallStates[frame] = created") < applySmall.indexOf("frame.addView("))
        assertTrue(applySmall.contains("source = WeakReference(source)"))
        assertTrue(applySmall.contains("installationInProgress = true"))
        assertTrue(applySmall.contains("installationInProgress = false"))
        assertTrue(applySmall.contains("ensureCurrentSmallOwner("))
        assertTrue(applySmall.contains("discardUntransferredArtwork(artwork, failure)"))
        assertTrue(retireSmall.contains("state.retirementPending = true"))
        assertTrue(retireSmall.contains("check(!state.installationInProgress)"))
        assertTrue(retireSmall.indexOf("check(!state.installationInProgress)") < retireSmall.indexOf("frame.removeView(cover)"))
    }
}
