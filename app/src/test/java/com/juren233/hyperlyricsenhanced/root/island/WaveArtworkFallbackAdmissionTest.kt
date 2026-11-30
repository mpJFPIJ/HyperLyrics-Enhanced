package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveArtworkFallbackAdmissionTest {
    private val source by lazy {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        listOf(File(path), File("app/$path")).first { it.isFile }.readText()
    }

    private val artworkIngress by lazy {
        source.substringAfter("fun onMediaArtworkUpdated(")
            .substringBefore("private fun ensureMediaTriggers()")
    }

    @Test
    fun `old MediaSession title and artist are rejected for new lyric song`() {
        assertTrue(IslandSlotContentAssembler.shouldRejectArtworkForTitleMismatch(
            lyricTitle = "Next Song",
            mediaTitle = "Previous Song",
            lyricArtist = "Singer B",
            mediaArtist = "Singer A",
            mediaAlbum = "Album A",
        ))
    }

    @Test
    fun `matching media title remains admitted even if formatting differs`() {
        assertFalse(IslandSlotContentAssembler.shouldRejectArtworkForTitleMismatch(
            lyricTitle = "Next Song",
            mediaTitle = " nextsong ",
        ))
    }

    @Test
    fun `renderer mismatch returns before replacing last accepted fallback artwork`() {
        val rejected = artworkIngress.substringAfter(
            "if (IslandSlotContentAssembler.shouldRejectArtworkForTitleMismatch("
        )
        assertTrue(rejected.contains("scheduleDeferredMediaRecheck()"))
        assertTrue(rejected.indexOf("scheduleDeferredMediaRecheck()") < rejected.indexOf("return"))
        assertTrue(rejected.indexOf("return") < rejected.indexOf("rememberAcceptedArtwork(artwork, stamp)"))
        assertTrue(rejected.indexOf("rememberAcceptedArtwork(artwork, stamp)") < rejected.indexOf("runOnMain {"))
    }

    @Test
    fun `disabled feature only remembers metadata admitted artwork and schedules no palette`() {
        assertTrue(artworkIngress.indexOf("if (IslandSlotContentAssembler.shouldRejectArtworkForTitleMismatch(") <
            artworkIngress.indexOf("rememberAcceptedArtwork(artwork, stamp)"))
        assertTrue(artworkIngress.indexOf("rememberAcceptedArtwork(artwork, stamp)") <
            artworkIngress.indexOf("if (!isEnabled(sharedPrefs)) return"))
        assertTrue(artworkIngress.indexOf("if (!isEnabled(sharedPrefs)) return") <
            artworkIngress.indexOf("runOnMain {"))
    }

    @Test
    fun `MediaSession refresh already validates title before retaining art`() {
        val direct = source.substringAfter("private fun refreshColorsFromMediaSession(")
            .substringBefore("private fun deferredRetryFailure(")
        assertTrue(direct.indexOf("if (IslandSlotContentAssembler.shouldRejectArtworkForTitleMismatch(") <
            direct.indexOf("rememberAcceptedArtwork(artwork, stamp)"))
    }
}
