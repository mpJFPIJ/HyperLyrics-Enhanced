package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveBitmapLivenessTest {
    @Test
    fun `fresh native Bitmap is allowed through artwork ingress`() {
        assertTrue(isWaveBitmapNotRecycled { false })
    }

    @Test
    fun `recycled native Bitmap is not used for color refresh`() {
        assertFalse(isWaveBitmapNotRecycled { true })
    }

    @Test
    fun `throwing native liveness getter is treated as unavailable`() {
        assertFalse(isWaveBitmapNotRecycled { error("OEM recycled query failed") })
    }

    @Test
    fun `failed getter does not poison later healthy media callback`() {
        var attempts = 0
        val probe = {
            isWaveBitmapNotRecycled {
                if (++attempts == 1) error("transient native getter") else false
            }
        }
        assertFalse(probe())
        assertTrue(probe())
        assertEquals(2, attempts)
    }

    @Test
    fun `actual wave artwork ingress uses safe getter with existing fallbacks`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        assertTrue(Regex("lastBitmap != null &&\\s*isWaveBitmapNotRecycled\\(").containsMatchIn(source))
        assertTrue(source.contains("artwork == null || !isWaveBitmapNotRecycled("))
        assertTrue(source.contains("if (artwork == null || !isWaveBitmapNotRecycled("))
        assertTrue(source.contains("return deferredRetryFailure(allowDeferredRetry)"))
        // The native callback's bitmap is diagnostic-only now; the actual
        // fallback must validate the provenance-checked weak artwork ref.
        assertTrue(source.contains("if (remembered != null && verifiedArt != null &&"))
        assertTrue(source.contains("isWaveBitmapNotRecycled(isRecycled = { verifiedArt.isRecycled })"))
    }
}
