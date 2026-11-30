package com.juren233.hyperlyricsenhanced.root.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleMetadataFlowPrivacyTest {
    @Test fun `song metadata text does not leave the debug formatter verbatim`() {
        val original = "private song"
        val formatted = AppleMetadataFlowDiagnostics.text(original)
        assertFalse(formatted.contains(original))
        assertTrue(formatted.startsWith("p=1,l=12,h="))
    }

    @Test fun `missing and blank text are distinguished without leaking whitespace`() {
        assertEquals("p=0,l=0", AppleMetadataFlowDiagnostics.text(null))
        assertEquals("p=0,l=2", AppleMetadataFlowDiagnostics.text("  "))
    }

    @Test fun `different same length song identities remain distinguishable within one process`() {
        val first = AppleMetadataFlowDiagnostics.text("BLUE")
        val second = AppleMetadataFlowDiagnostics.text("PINK")
        assertNotEquals(first, second)
        assertEquals(first, AppleMetadataFlowDiagnostics.text("BLUE"))
        assertFalse(first.contains("BLUE"))
        assertFalse(second.contains("PINK"))
    }

    @Test fun `unpaired utf16 surrogates cannot alias one diagnostic identity`() {
        assertNotEquals(
            AppleMetadataFlowDiagnostics.text("\uD800"),
            AppleMetadataFlowDiagnostics.text("\uD801"),
        )
    }

    @Test fun `three complete metadata snapshots fit in the bounded checkpoint`() {
        fun snapshot(id: String): String =
            "{id=${AppleMetadataFlowDiagnostics.text(id)}," +
                "title=${AppleMetadataFlowDiagnostics.text("originalTitle")}," +
                "artist=${AppleMetadataFlowDiagnostics.text("localizedArtist")}," +
                "originalArtist=${AppleMetadataFlowDiagnostics.text("originalArtist")}," +
                "source=${AppleMetadataFlowDiagnostics.text("KUGOU")}," +
                "supplement=${AppleMetadataFlowDiagnostics.text("true")},lines=10,obj=123}"

        val buffer = AppleMetadataTraceBuffer()
        val details = "mediaTitle=${AppleMetadataFlowDiagnostics.text("Song")}" +
            " mediaArtist=${AppleMetadataFlowDiagnostics.text("Artist")}" +
            " input=${snapshot("123")}" +
            " published=${snapshot("123")}" +
            " bridge=${snapshot("123")}"
        val checkpoint = buffer.checkpoint(42L, "systemui_media_session") { details }.first()
        assertTrue(checkpoint.contains("bridge={id="))
        assertTrue(checkpoint.endsWith("}"))
    }

    @Test fun `only validated decimal catalog ids remain readable across processes`() {
        assertEquals("123456789", AppleMetadataFlowDiagnostics.id("123456789"))
        assertEquals("p=0,l=0", AppleMetadataFlowDiagnostics.id(null))
        val privateId = AppleMetadataFlowDiagnostics.id("playlist/private-id")
        assertFalse(privateId.contains("playlist"))
        assertTrue(privateId.startsWith("p=1,l="))
    }
}
