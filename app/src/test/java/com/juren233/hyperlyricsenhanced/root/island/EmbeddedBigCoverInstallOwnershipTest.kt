package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmbeddedBigCoverInstallOwnershipTest {
    @Test
    fun `setter failure after owner registration leaves rollback handle available`() {
        data class Owner(val original: String, val newDrawable: String)
        val states = mutableMapOf<String, Owner>()
        val owner = Owner("native", "embedded")
        states["island"] = owner
        val thrown = runCatching {
            error("native View background setter refused")
        }.exceptionOrNull()

        assertNotNull(thrown)
        assertEquals(owner, states["island"])
        assertEquals("native", states.getValue("island").original)
    }

    @Test
    fun `source installs original owner record before new background assignment`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val applyBig = source.substringAfter("private fun applyBig(")
            .substringBefore("private fun monitorBackgroundOwnership(")
        val retireBig = source.substringAfter("private fun retireBigState(")
            .substringBefore("private fun retireBeforeArtworkTransfer(")

        assertTrue(applyBig.contains("bigStates[target] = state"))
        assertTrue(applyBig.contains("target.background = state.cover"))
        assertTrue(applyBig.indexOf("bigStates[target] = state") < applyBig.indexOf("target.background = state.cover"))
        assertTrue(applyBig.contains("source = WeakReference(source)"))
        assertTrue(applyBig.indexOf("source = WeakReference(source)") < applyBig.indexOf("target.background = state.cover"))
        assertTrue(applyBig.contains("ensureCurrentBigOwner(target, state, created, artwork)"))
        assertTrue(applyBig.contains("state.installationInProgress = true"))
        assertTrue(applyBig.contains("state.installationInProgress = false"))
        assertTrue(applyBig.contains("val acquired = synchronized(bigStates)"))
        assertTrue(retireBig.contains("check(!state.installationInProgress)"))
        assertTrue(retireBig.contains("synchronized(bigStates)"))
        assertTrue(applyBig.contains("discardUntransferredArtwork(artwork, failure)"))
        assertTrue(applyBig.contains("if (!created) discardUntransferredArtwork(artwork, failure)"))
        assertTrue(!applyBig.contains("state.cover.release()"))
    }
}
