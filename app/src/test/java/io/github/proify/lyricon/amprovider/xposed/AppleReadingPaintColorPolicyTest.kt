package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class AppleReadingPaintColorPolicyTest {
    @Test fun nativeZeroOpacityMustMakeWhiteKaraokeFullyTransparentNotOpaqueBlack() {
        val invisible = AppleReadingPaintColorPolicy.monochrome(channel = 255, opacity = 0f)
        assertEquals(0, invisible ushr 24)
        assertEquals(0x00FFFFFF, invisible)
        val half = AppleReadingPaintColorPolicy.monochrome(channel = 255, opacity = 0.5f)
        assertEquals(128, half ushr 24)
        assertEquals(255, half and 0xFF)
        val bright = AppleReadingPaintColorPolicy.monochrome(channel = 255, opacity = 1f)
        assertEquals(0xFFFFFFFF.toInt(), bright)
    }

    @Test fun brightnessAndSourceOpacityAreIndependentPaintDimensions() {
        val opaqueDim = AppleReadingPaintColorPolicy.monochrome(channel = 120, opacity = 1f)
        val transparentBright = AppleReadingPaintColorPolicy.monochrome(
            channel = 255, opacity = 120f / 255f,
        )
        assertNotEquals(opaqueDim, transparentBright)
        assertEquals(255, opaqueDim ushr 24)
        assertEquals(120, transparentBright ushr 24)
    }

    @Test fun verifiedWordCannotLightEveryGlyphBeforeItsSweepGeometryIsMeasured() {
        // Apple native-word timing is not a pixel/syllable split by itself.
        assertEquals(0f, AppleReadingUnmeasuredSweepPolicy.visibleProgress(
            progress = 0.65f, coarseLineClock = false, hasMeasuredGlyph = false,
        ), 0f)
        assertEquals(0.65f, AppleReadingUnmeasuredSweepPolicy.visibleProgress(
            progress = 0.65f, coarseLineClock = false, hasMeasuredGlyph = true,
        ), 0f)
        // Completed words remain fully lit through a genuine native rest.
        assertEquals(1f, AppleReadingUnmeasuredSweepPolicy.visibleProgress(
            progress = 1f, coarseLineClock = false, hasMeasuredGlyph = false,
        ), 0f)
        // Coarse fallback is distinct from verified per-word progression.
        assertEquals(0.65f, AppleReadingUnmeasuredSweepPolicy.visibleProgress(
            progress = 0.65f, coarseLineClock = true, hasMeasuredGlyph = false,
        ), 0f)
        assertEquals(0f, AppleReadingUnmeasuredSweepPolicy.visibleProgress(
            progress = Float.NaN, coarseLineClock = false, hasMeasuredGlyph = false,
        ), 0f)
    }

    @Test fun actualWordProgressCanKeepCompletedGlyphBrightWhileLayoutIsUnmeasured() {
        assertEquals(0f, AppleReadingUnmeasuredSweepPolicy.wordCoverage(
            nativeWordProgress = 0.6f, measured = null,
        ), 0f)
        assertEquals(1f, AppleReadingUnmeasuredSweepPolicy.wordCoverage(
            nativeWordProgress = 1f, measured = null,
        ), 0f)
        assertEquals(0f, AppleReadingUnmeasuredSweepPolicy.wordCoverage(
            nativeWordProgress = Float.NaN, measured = null,
        ), 0f)
        assertEquals(0.5f, AppleReadingUnmeasuredSweepPolicy.wordCoverage(
            nativeWordProgress = 0.5f,
            measured = AppleMeasuredReadingGlyph(
                glyphX = 0f, glyphWidthPx = 10f,
                unitStartPx = 0f, unitWidthPx = 10f,
            ),
        ), 0f)
    }

    @Test fun completedOrReboundGlyphMustNotBeLostToOnePercentProgressHysteresis() {
        assertTrue(AppleReadingUnmeasuredSweepPolicy.shouldUpdateProgress(
            previous = 0.995f, next = 1f, geometryChanged = false,
        ))
        assertTrue(AppleReadingUnmeasuredSweepPolicy.shouldUpdateProgress(
            previous = 0.005f, next = 0f, geometryChanged = false,
        ))
        assertTrue(AppleReadingUnmeasuredSweepPolicy.shouldUpdateProgress(
            previous = 0.6f, next = 0.605f, geometryChanged = true,
        ))
        assertFalse(AppleReadingUnmeasuredSweepPolicy.shouldUpdateProgress(
            previous = 0.6f, next = 0.605f, geometryChanged = false,
        ))
    }
}
