package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleOverlayClipPolicyTest {
    @Test fun unsupportedTransformRequestsOneImmediateOwnerRecheckPerTransition() {
        val gate = AppleOverlayTransformSupportGate()
        assertFalse(gate.observe(true))
        assertFalse(gate.changed)
        gate.paintedSupported()
        assertTrue(gate.observe(false))
        assertTrue(gate.changed)
        assertFalse(gate.observe(false)) // no frame-by-frame recheck storm
        assertFalse(gate.changed)
        assertFalse(gate.observe(true))
        assertTrue(gate.changed) // native scale restored; wake copied ink
        assertTrue(gate.observe(false)) // a distinct second native transform
        gate.reset()
        assertFalse(gate.changed)
        assertTrue(gate.observe(false)) // even before the next sampled paint
        assertFalse(gate.observe(false))
    }

    @Test fun oneShotClipGeometryDiagnosticsNeverTraverseTextOrPostWorkInRelease() {
        assertFalse(AppleOverlayClipSamplePolicy.shouldSample(
            debugBuild = false, alreadySampled = false,
        ))
        assertFalse(AppleOverlayClipSamplePolicy.shouldSample(
            debugBuild = false, alreadySampled = true,
        ))
        assertTrue(AppleOverlayClipSamplePolicy.shouldSample(
            debugBuild = true, alreadySampled = false,
        ))
        assertFalse(AppleOverlayClipSamplePolicy.shouldSample(
            debugBuild = true, alreadySampled = true,
        ))
    }

    @Test fun mappedDescendantRectAlreadyIncludesNativeTextViewScrollOffsets() {
        // AOSP ViewGroup.offsetDescendantRectToMyCoords already subtracts the
        // child's mScrollX/mScrollY while mapping it into the holder.
        val rawLeft = 25
        val rawTop = 40
        val scrollX = 3
        val scrollY = 6
        val mappedLeft = rawLeft - scrollX
        val mappedTop = rawTop - scrollY
        assertEquals(24, AppleOverlayMappedTextOrigin.left(mappedLeft, paddingLeft = 2))
        assertEquals(36, AppleOverlayMappedTextOrigin.top(mappedTop, paddingTop = 2))
        // Subtracting the child scroll a second time incorrectly moves all
        // three native Hangul/meaning foregrounds by an extra (-3,-6)px.
        assertTrue(AppleOverlayMappedTextOrigin.left(mappedLeft, 2) != mappedLeft + 2 - scrollX)
        assertTrue(AppleOverlayMappedTextOrigin.top(mappedTop, 2) != mappedTop + 2 - scrollY)
    }

    @Test fun `parent and child translations accumulate above legacy scroll aware origin`() {
        // AOSP offsetDescendantRectToMyCoords subtracts child scrolls but
        // excludes view.translationX/Y. For a source at (48,90), with text
        // padding (2,6), +7.5/-4 child translation and -2/+1 parent
        // translation, the visible text origin is (55.5,93).
        val translations = AppleOverlayTranslationOffset()
        assertTrue(translations.include(7.5f, -4f, 1f, 1f, 0f, 0f, 0f))
        assertTrue(translations.include(-2f, 1f, 1f, 1f, 0f, 0f, 0f))
        assertEquals(5.5f, translations.dx, 0.001f)
        assertEquals(-3f, translations.dy, 0.001f)
        assertEquals(55.5f,
            AppleOverlayMappedTextOrigin.left(48, 2) + translations.dx, 0.001f)
        assertEquals(93f,
            AppleOverlayMappedTextOrigin.top(90, 6) + translations.dy, 0.001f)

        translations.reset()
        assertEquals(0f, translations.dx, 0.001f)
        assertEquals(0f, translations.dy, 0.001f)
        assertTrue(translations.include(-0.25f, 0.75f, 1f, 1f, 0f, 0f, 0f))
        assertEquals(-0.25f, translations.dx, 0.001f)
        assertEquals(0.75f, translations.dy, 0.001f)
    }

    @Test fun `scale rotation and invalid translations fail closed instead of misplacing ink`() {
        val translations = AppleOverlayTranslationOffset()
        assertFalse(translations.include(4f, 7f, 0.9f, 1f, 0f, 0f, 0f))
        assertFalse(translations.include(1f, 2f, 1f, 1f, 0f, 0f, 0f))
        translations.reset()
        assertFalse(translations.include(0f, 0f, 1f, 1f, 15f, 0f, 0f))
        translations.reset()
        assertFalse(translations.include(0f, 0f, 1f, 1f, 0f, 5f, 0f))
        translations.reset()
        assertFalse(translations.include(Float.NaN, 0f, 1f, 1f, 0f, 0f, 0f))
        translations.reset()
        assertFalse(translations.include(1f, 0f, 1f, 1f, 0f, 0f, Float.POSITIVE_INFINITY))
    }

    @Test fun `animated translation invalidates only on changed effective offset`() {
        val gate = AppleOverlayMotionInvalidationGate()
        gate.painted(0f, 0f) // actual draw establishes the first baseline
        assertTrue(!gate.observe(0f, 0f))
        assertTrue(gate.observe(0f, 6.5f)) // native child moved after first frame
        assertTrue(!gate.observe(0f, 6.5f)) // steady pre-draw must not loop
        assertTrue(gate.observe(-2f, 6.5f))
        assertTrue(gate.observe(0f, 0f)) // motion ended or transform unsupported
        assertTrue(!gate.observe(0f, 0f))

        gate.reset()
        assertTrue(!gate.observe(9f, -3f)) // resumed painter has a fresh baseline
        assertTrue(!gate.observe(9f, -3f))
        assertTrue(gate.observe(9.25f, -3f))
        assertFalse(gate.observe(Float.NaN, -3f))
        assertFalse(gate.observe(9.25f, -3f))
    }

    @Test fun `native flex relayout without translation triggers one origin gate transition`() {
        // The original watcher recorded only translationX/Y, which remain
        // zero when a native Flex row moves from y=80 to y=116.
        val paintedX = AppleOverlayMappedTextOrigin.paintedLeft(23, 2, 0f)
        val paintedY = AppleOverlayMappedTextOrigin.paintedTop(80, 5, 0f)
        val nextX = AppleOverlayMappedTextOrigin.paintedLeft(23, 2, 0f)
        val nextY = AppleOverlayMappedTextOrigin.paintedTop(116, 5, 0f)
        assertEquals(25f, paintedX, 0.001f)
        assertEquals(85f, paintedY, 0.001f)
        assertEquals(121f, nextY, 0.001f)
        val gate = AppleOverlayMotionInvalidationGate()
        gate.painted(paintedX, paintedY)
        assertTrue(gate.observe(nextX, nextY))
        assertFalse(gate.observe(nextX, nextY)) // no perpetual pre-draw invalidation
        gate.painted(nextX, nextY) // actual paint re-records the new native position
        assertFalse(gate.observe(nextX, nextY))
    }

    @Test fun `native scroll and fractional translation share one painted text origin`() {
        // The mapped Rect already incorporates native descendant scroll;
        // only the additive View translations are composed afterward.
        val firstX = AppleOverlayMappedTextOrigin.paintedLeft(47, 3, 0.25f)
        val firstY = AppleOverlayMappedTextOrigin.paintedTop(91, 4, -0.5f)
        assertEquals(50.25f, firstX, 0.001f)
        assertEquals(94.5f, firstY, 0.001f)

        val gate = AppleOverlayMotionInvalidationGate()
        gate.painted(firstX, firstY)
        assertTrue(gate.observe(
            AppleOverlayMappedTextOrigin.paintedLeft(47, 3, 0.25f),
            AppleOverlayMappedTextOrigin.paintedTop(77, 4, -0.5f),
        )) // native scroll/layout changed mapped y, translation unchanged
        assertFalse(gate.observe(
            AppleOverlayMappedTextOrigin.paintedLeft(47, 3, 0.25f),
            AppleOverlayMappedTextOrigin.paintedTop(77, 4, -0.5f),
        ))
    }

    @Test fun `native flex alpha transition invalidates a stable holder overlay only on change`() {
        // The reading's own alpha=0 while the holder foreground is visible;
        // only shared ancestor alpha may change without moving any view.
        val fadeGate = AppleOverlayMotionInvalidationGate()
        fadeGate.painted(1f, 0f)
        assertTrue(fadeGate.observe(0.5f, 0f))
        assertFalse(fadeGate.observe(0.5f, 0f))
        fadeGate.painted(0.5f, 0f)
        assertTrue(fadeGate.observe(0f, 0f))
        assertFalse(fadeGate.observe(0f, 0f))
        assertTrue(fadeGate.observe(1f, 0f))
        assertFalse(fadeGate.observe(1f, 0f))
    }

    @Test fun `ancestor alpha changes smaller than one rendered channel do not repaint`() {
        val fadeGate = AppleOverlayMotionInvalidationGate()
        val first = AppleReadingOpacityPathPolicy.overlayLayerAlpha(0.5001f).toFloat()
        val second = AppleReadingOpacityPathPolicy.overlayLayerAlpha(0.5009f).toFloat()
        assertEquals(128f, first, 0f)
        assertEquals(128f, second, 0f)
        fadeGate.painted(first, 0f)
        assertFalse(fadeGate.observe(second, 0f))
        assertTrue(fadeGate.observe(
            AppleReadingOpacityPathPolicy.overlayLayerAlpha(0.51f).toFloat(), 0f,
        ))
    }

    @Test fun `actual paint rebases pre draw sample even when native motion changes mid traversal`() {
        val gate = AppleOverlayMotionInvalidationGate()
        gate.painted(0f, 0f)
        assertFalse(gate.observe(0f, 0f)) // pre-draw recorded stillness
        gate.painted(0f, 8f) // later callback moved source before draw
        assertTrue(gate.observe(0f, 0f)) // motion reversed; last painting was at +8
        gate.painted(0f, 0f)
        assertFalse(gate.observe(0f, 0f))
    }

    @Test fun `native word ownership transitions invalidate recorded foreground just once`() {
        val gate = AppleOverlayOwnerInvalidationGate()
        assertFalse(gate.observe(false)) // no old paint was ever recorded
        // A watch armed before its first paint can still notice a source
        // becoming valid later, without fabricating a successful draw.
        assertTrue(gate.observe(true))
        assertFalse(gate.observe(true))
        gate.painted() // valid foreground painted on a current lyric
        assertFalse(gate.observe(true))
        assertTrue(gate.observe(false)) // native word changed; old pixels must be damaged
        assertFalse(gate.observe(false)) // stationary invalid owner must not loop
        assertTrue(gate.observe(true)) // same characters restored; reveal current paint
        assertFalse(gate.observe(true))

        gate.reset() // old observer was disposed during holder detach
        assertFalse(gate.observe(false))
        gate.painted()
        assertTrue(gate.observe(false))
    }

    @Test fun `native fallback watches its paint only while there is no outer foreground`() {
        assertTrue(AppleReadingNativeFallbackWatchPolicy.shouldTrack(
            nativeAlpha = 1f, foregroundAttached = false,
        ))
        assertTrue(AppleReadingNativeFallbackWatchPolicy.shouldTrack(
            nativeAlpha = 0.7f, foregroundAttached = false,
        ))
        assertFalse(AppleReadingNativeFallbackWatchPolicy.shouldTrack(
            nativeAlpha = 0f, foregroundAttached = false,
        ))
        assertFalse(AppleReadingNativeFallbackWatchPolicy.shouldTrack(
            nativeAlpha = 0.7f, foregroundAttached = true,
        ))
        assertFalse(AppleReadingNativeFallbackWatchPolicy.shouldTrack(
            nativeAlpha = Float.NaN, foregroundAttached = false,
        ))
        // A cached native RenderNode cannot be borrowed from the prior
        // foreground-only lifetime without recording a fresh TextView frame.
        assertTrue(AppleReadingNativeFallbackWatchPolicy.mustReRecordOnTakeover(
            previousAlpha = 0f, currentAlpha = 1f, foregroundAttached = false,
        ))
        assertFalse(AppleReadingNativeFallbackWatchPolicy.mustReRecordOnTakeover(
            previousAlpha = 1f, currentAlpha = 1f, foregroundAttached = false,
        ))
        assertFalse(AppleReadingNativeFallbackWatchPolicy.mustReRecordOnTakeover(
            previousAlpha = 0f, currentAlpha = 0f, foregroundAttached = false,
        ))
        assertFalse(AppleReadingNativeFallbackWatchPolicy.mustReRecordOnTakeover(
            previousAlpha = 0f, currentAlpha = 1f, foregroundAttached = true,
        ))
    }

    @Test fun `holder scroll requires viewport clip in holder content coordinates`() {
        // ViewGroup draws ViewOverlay with the holder's own -scrollY Canvas
        // shift. A holder with a 100px viewport scrolled to y=20 can display
        // content at y=100..119. Clipping at [0,100] loses its lower 19px.
        val holderScrollY = 20
        val holderHeight = 100
        val viewport = AppleOverlayHolderViewport()
        viewport.capture(scrollX = 0, scrollY = holderScrollY,
            width = 180, height = holderHeight)
        assertEquals(0, viewport.left)
        assertEquals(holderScrollY, viewport.top)
        assertEquals(180, viewport.right)
        assertEquals(holderScrollY + holderHeight, viewport.bottom)
        assertFalse(viewport.matches(0, 0, 180, holderHeight))
        assertTrue(viewport.matches(0, holderScrollY, 180, holderScrollY + holderHeight))
        viewport.capture(scrollX = 3, scrollY = 25, width = 180, height = holderHeight)
        assertFalse(viewport.matches(0, 20, 180, 120))
        assertTrue(viewport.matches(3, 25, 183, 125))
        viewport.capture(scrollX = 0, scrollY = holderScrollY,
            width = 180, height = holderHeight)
        val oldClip = AppleOverlayClipPolicy.addedInkLoss(
            inkTop = 100, inkBottom = 119,
            inheritedClipTop = holderScrollY,
            inheritedClipBottom = holderScrollY + holderHeight,
            appliedClipTop = 0,
            appliedClipBottom = holderHeight,
        )
        assertEquals(19, oldClip.bottomPx)
        val correctedClip = AppleOverlayClipPolicy.addedInkLoss(
            inkTop = 100, inkBottom = 119,
            inheritedClipTop = holderScrollY,
            inheritedClipBottom = holderScrollY + holderHeight,
            appliedClipTop = viewport.top,
            appliedClipBottom = viewport.bottom,
        )
        assertEquals(0, correctedClip.bottomPx)
    }

    @Test fun `korean meaning fragments combine fractional translations and scrolled holder viewport`() {
        // Korean meaning is a different native Flexbox/gradient from Hangul
        // reading. Its foreground must use the SAME content-space viewport
        // and painted origin, including a translated nested ancestor.
        val translations = AppleOverlayTranslationOffset()
        assertTrue(translations.include(4.25f, -2.5f, 1f, 1f, 0f, 0f, 0f))
        assertTrue(translations.include(-1f, 3f, 1f, 1f, 0f, 0f, 0f))
        assertEquals(3.25f, translations.dx, 0.001f)
        assertEquals(0.5f, translations.dy, 0.001f)

        val paintedX = AppleOverlayMappedTextOrigin.paintedLeft(
            mappedLeft = 40, paddingLeft = 3, dx = translations.dx,
        )
        val paintedY = AppleOverlayMappedTextOrigin.paintedTop(
            mappedTop = 94, paddingTop = 5, dy = translations.dy,
        )
        assertEquals(46.25f, paintedX, 0.001f)
        assertEquals(99.5f, paintedY, 0.001f)

        val viewport = AppleOverlayHolderViewport()
        viewport.capture(scrollX = 2, scrollY = 30, width = 180, height = 80)
        assertTrue(viewport.matches(2, 30, 182, 110))
        assertFalse(viewport.matches(0, 0, 180, 80))

        // A wrapped meaning glyph at y=100..119 is *already* clipped by
        // the host at y=110. Adding [0,80] loses the ten pixels of ink that
        // were still visible inside the inherited host clip.
        val oldLoss = AppleOverlayClipPolicy.addedInkLoss(
            inkTop = 100, inkBottom = 119,
            inheritedClipTop = 30, inheritedClipBottom = 110,
            appliedClipTop = 0, appliedClipBottom = 80,
        )
        assertEquals(10, oldLoss.bottomPx)
        val fixedLoss = AppleOverlayClipPolicy.addedInkLoss(
            inkTop = 100, inkBottom = 119,
            inheritedClipTop = 30, inheritedClipBottom = 110,
            appliedClipTop = viewport.top, appliedClipBottom = viewport.bottom,
        )
        assertEquals(0, fixedLoss.bottomPx)
    }

    @Test fun `holder hard clip reports only additional lost reading ink`() {
        val lost = AppleOverlayClipPolicy.addedInkLoss(
            inkTop = -8, inkBottom = 173,
            inheritedClipTop = -20, inheritedClipBottom = 200,
            appliedClipTop = 0, appliedClipBottom = 160,
        )
        assertEquals(8, lost.topPx)
        assertEquals(13, lost.bottomPx)
    }

    @Test fun `already inherited clipping is not falsely attributed to manual clip`() {
        val inherited = AppleOverlayClipPolicy.addedInkLoss(
            inkTop = -8, inkBottom = 173,
            inheritedClipTop = 0, inheritedClipBottom = 160,
            appliedClipTop = 0, appliedClipBottom = 160,
        )
        assertEquals(0, inherited.topPx)
        assertEquals(0, inherited.bottomPx)

        val partial = AppleOverlayClipPolicy.addedInkLoss(
            inkTop = -8, inkBottom = 173,
            inheritedClipTop = -3, inheritedClipBottom = 168,
            appliedClipTop = 0, appliedClipBottom = 160,
        )
        assertEquals(3, partial.topPx)
        assertEquals(8, partial.bottomPx)
    }

    @Test fun `empty ink extent cannot report phantom clipping`() {
        val lost = AppleOverlayClipPolicy.addedInkLoss(
            inkTop = 100, inkBottom = 100,
            inheritedClipTop = -20, inheritedClipBottom = 200,
            appliedClipTop = 0, appliedClipBottom = 160,
        )
        assertEquals(0, lost.topPx)
        assertEquals(0, lost.bottomPx)
    }
}
