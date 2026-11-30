package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

class EmbeddedArtworkReplacementTransferTest {
    @Test
    fun `old bitmap recycle error before adoption discards incoming temporary artwork`() {
        val events = mutableListOf<String>()
        val failure = assertThrows(IllegalStateException::class.java) {
            transferArtworkOrDiscardIfUnadopted(
                transfer = { events += "update"; error("old bitmap recycle") },
                adopted = { events += "probe"; false },
                discard = { events += "discard new" },
            )
        }

        assertEquals("old bitmap recycle", failure.message)
        assertEquals(listOf("update", "probe", "discard new"), events)
    }

    @Test
    fun `post-adoption native invalidate error never recycles the new owned bitmap`() {
        val events = mutableListOf<String>()
        val failure = assertThrows(IllegalStateException::class.java) {
            transferArtworkOrDiscardIfUnadopted(
                transfer = { events += "update"; error("native invalidate") },
                adopted = { events += "probe"; true },
                discard = { events += "discard new" },
            )
        }

        assertEquals("native invalidate", failure.message)
        assertEquals(listOf("update", "probe"), events)
    }

    @Test
    fun `uncertain adoption and a failing probe retain the bitmap and original update failure`() {
        val events = mutableListOf<String>()
        val primary = IllegalStateException("native mutation")
        val failure = assertThrows(IllegalStateException::class.java) {
            transferArtworkOrDiscardIfUnadopted(
                transfer = { events += "update"; throw primary },
                adopted = { events += "probe"; error("probe failed") },
                discard = { events += "discard new" },
            )
        }

        assertSame(primary, failure)
        assertEquals(listOf("update", "probe"), events)
        assertEquals("probe failed", failure.suppressed.single().message)
    }

    @Test
    fun `failed new bitmap discard is suppressed instead of masking original update error`() {
        val primary = IllegalStateException("old bitmap")
        val failure = assertThrows(IllegalStateException::class.java) {
            transferArtworkOrDiscardIfUnadopted(
                transfer = { throw primary },
                adopted = { false },
                discard = { error("new bitmap recycle") },
            )
        }

        assertSame(primary, failure)
        assertEquals("new bitmap recycle", failure.suppressed.single().message)
    }

    @Test
    fun `successful update does not probe adoption or dispose artwork`() {
        val events = mutableListOf<String>()
        transferArtworkOrDiscardIfUnadopted(
            transfer = { events += "update" },
            adopted = { events += "probe"; false },
            discard = { events += "discard new" },
        )

        assertEquals(listOf("update"), events)
    }

    @Test
    fun `both embedded cover callers probe actual adopted bitmap before cleanup`() {
        fun source(name: String) = listOf(
            File("src/main/java/com/juren233/hyperlyricsenhanced/root/island/$name"),
            File("app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/$name"),
        ).first { it.isFile }.readText()

        val controller = source("EmbeddedIslandAlbumCoverController.kt")
        val small = controller.substringAfter("private fun applySmall(").substringBefore("private fun applyBig(")
        val big = controller.substringAfter("private fun applyBig(").substringBefore("private fun monitorBackgroundOwnership(")
        val smallView = source("EmbeddedIslandAlbumCoverView.kt")
        val bigDrawable = source("EmbeddedIslandAlbumCoverDrawable.kt")

        assertTrue(small.contains("transferArtworkOrDiscardIfUnadopted("))
        assertTrue(small.contains("cover.hasAdoptedArtwork(artwork)"))
        assertTrue(big.contains("transferArtworkOrDiscardIfUnadopted("))
        assertTrue(big.contains("state.cover.hasAdoptedArtwork(artwork)"))
        assertTrue(smallView.contains("fun hasAdoptedArtwork(artwork: EmbeddedIslandArtwork)"))
        assertTrue(bigDrawable.contains("fun hasAdoptedArtwork(artwork: EmbeddedIslandArtwork)"))
    }
}
