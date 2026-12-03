package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleSoftWrapResumePolicyTest {
    @Test fun oldInlinePainterCannotRestoreAReusedSourcesSpacing() {
        val owners = AppleSoftWrapSpacingOwners()
        val source = Any()
        val otherSource = Any()
        val first = Any()
        val later = Any()
        var restored = 0
        assertTrue(owners.claim(source, first))
        assertTrue(owners.claim(otherSource, later))
        assertFalse(owners.claim(source, later))
        assertFalse(owners.restoreAndRelease(source, later) { restored++ })
        assertTrue(owners.restoreAndRelease(source, first) {
            restored++
            assertFalse(owners.claim(source, later))
        })
        assertTrue(owners.claim(source, later))
        assertFalse(owners.restoreAndRelease(source, first) { restored++ })
        assertTrue(owners.restoreAndRelease(source, later) { restored++ })
        assertTrue(owners.restoreAndRelease(otherSource, later) { restored++ })
        assertEquals(3, restored)
    }

    @Test fun failedSpacingRestorationDoesNotLeakTheClaim() {
        val owners = AppleSoftWrapSpacingOwners()
        val source = Any()
        val token = Any()
        assertTrue(owners.claim(source, token))
        assertTrue(runCatching {
            owners.restoreAndRelease(source, token) { error("restore failure") }
        }.isFailure)
        assertTrue(owners.claim(source, Any()))
    }

    private val original = AppleSoftWrapResumeGeometry(
        text = "かなかな",
        width = 410,
        textSizePx = 38f,
        lineBounds = listOf(0 to 2, 2 to 4),
        lineSpacingExtra = 0f,
        lineSpacingMultiplier = 1f,
    )

    @Test fun nativePainterRejectsRecycledTextBeforeTheNextHighlightPulse() {
        val sameBreaks = listOf(0 to 2, 2 to 4)
        fun matches(text: CharSequence, lines: List<Pair<Int, Int>>): Boolean =
            AppleSoftWrapResumePolicy.sameSourceAndLines(
                savedText = original.text,
                currentText = text,
                savedLineBounds = original.lineBounds,
                currentLineCount = lines.size,
                getLineStart = { lines[it].first },
                getLineEnd = { lines[it].second },
            )

        assertTrue(matches("かなかな", sameBreaks))
        // Same length and same two physical lines: lineCount alone used to
        // let the previous lyric's Hangul overlay survive the native rebind.
        assertFalse(matches("よるよる", sameBreaks))
        assertFalse(matches("かなかな", listOf(0 to 1, 1 to 4)))
        assertFalse(matches("かなかな", listOf(0 to 4)))
    }

    @Test fun installedPainterFastPathChecksLiveGeometryWithoutAllocatingANewSnapshot() {
        var checks = 0
        fun fast(
            installed: Boolean = true, attached: Boolean = true,
            ownerCurrent: Boolean = true, layoutPending: Boolean = false,
            text: String = "かなかな", lines: List<Pair<Int, Int>> = original.lineBounds,
        ): Boolean = AppleSoftWrapResumePolicy.fastInstalled(
            installed = installed,
            readingAttached = attached,
            sourceAttached = attached,
            holderAttached = attached,
            layoutPending = layoutPending,
            ownerCurrent = ownerCurrent,
        ) {
            checks++
            AppleSoftWrapResumePolicy.sameSourceAndLines(
                savedText = original.text, currentText = text,
                savedLineBounds = original.lineBounds,
                currentLineCount = lines.size,
                getLineStart = { lines[it].first },
                getLineEnd = { lines[it].second },
            )
        }

        assertTrue(fast())
        assertFalse(fast(text = "よるよる"))
        assertFalse(fast(lines = listOf(0 to 3, 3 to 4)))
        assertEquals(3, checks)
        assertFalse(fast(installed = false))
        assertFalse(fast(attached = false))
        assertFalse(fast(ownerCurrent = false))
        assertFalse(fast(layoutPending = true))
        // No geometry or text allocation is even requested for a detached,
        // settling or revoked painter; the normal resume policy handles it.
        assertEquals(3, checks)
    }

    @Test fun settlingSoftWrapAndRevokedHolderDecideBeforeReadingSourceGeometry() {
        fun preflight(
            attached: Boolean = true, pending: Boolean = false,
            currentOwner: Boolean = true,
        ) = AppleSoftWrapResumePolicy.preflight(
            readingAttached = attached,
            sourceAttached = attached,
            holderAttached = attached,
            layoutPending = pending,
            ownerCurrent = currentOwner,
        )
        assertEquals(AppleSoftWrapResumeDecision.WAIT, preflight(pending = true))
        assertEquals(AppleSoftWrapResumeDecision.WAIT, preflight(attached = false))
        assertEquals(AppleSoftWrapResumeDecision.REBIND, preflight(currentOwner = false))
        assertEquals(null, preflight())
    }

    @Test fun detachedAndReattachedHolderCanRestoreTheSameTwoMeasuredJapaneseLines() {
        assertTrue(AppleSoftWrapResumePolicy.canResume(
            saved = original, current = original,
            sourceAttached = true, holderAttached = true, layoutPending = false,
        ))
    }

    @Test fun matchingLineCountCannotHideDifferentUtf16WrapBoundaries() {
        assertFalse(AppleSoftWrapResumePolicy.canResume(
            saved = original,
            current = original.copy(lineBounds = listOf(0 to 1, 1 to 4)),
            sourceAttached = true, holderAttached = true, layoutPending = false,
        ))
    }

    @Test fun recycledNativeCellOrNewFontGeometryCannotReuseOldHangulOverlay() {
        val changes = listOf(
            original.copy(text = "よるよる"),
            original.copy(width = 380),
            original.copy(textSizePx = 44f),
            original.copy(lineBounds = listOf(0 to 4)),
        )
        changes.forEach { changed ->
            assertFalse(AppleSoftWrapResumePolicy.canResume(
                saved = original, current = changed,
                sourceAttached = true, holderAttached = true, layoutPending = false,
            ))
        }
    }

    @Test fun reattachWaitsForBothViewsAndTheirNativeLayoutToBeMeasured() {
        assertFalse(AppleSoftWrapResumePolicy.canResume(
            saved = original, current = original,
            sourceAttached = false, holderAttached = true, layoutPending = false,
        ))
        assertFalse(AppleSoftWrapResumePolicy.canResume(
            saved = original, current = original,
            sourceAttached = true, holderAttached = false, layoutPending = false,
        ))
        assertFalse(AppleSoftWrapResumePolicy.canResume(
            saved = original, current = original,
            sourceAttached = true, holderAttached = true, layoutPending = true,
        ))
    }

    @Test fun anotherLineSpacingOwnerCannotBeOverwrittenOnReattachment() {
        assertFalse(AppleSoftWrapResumePolicy.canResume(
            saved = original,
            current = original.copy(lineSpacingExtra = 15f),
            sourceAttached = true, holderAttached = true, layoutPending = false,
        ))
        assertFalse(AppleSoftWrapResumePolicy.canResume(
            saved = original,
            current = original.copy(lineSpacingMultiplier = 1.25f),
            sourceAttached = true, holderAttached = true, layoutPending = false,
        ))
    }

    @Test fun settledButIncompatibleGeometryRequiresRebindingRatherThanWaitingForever() {
        assertTrue(AppleSoftWrapResumePolicy.decision(
            saved = original,
            current = original.copy(textSizePx = 38.6f),
            readingAttached = true, sourceAttached = true, holderAttached = true,
            layoutPending = false, ownerCurrent = true,
        ) == AppleSoftWrapResumeDecision.REBIND)
        assertTrue(AppleSoftWrapResumePolicy.decision(
            saved = original, current = original,
            readingAttached = true, sourceAttached = true, holderAttached = true,
            layoutPending = true, ownerCurrent = true,
        ) == AppleSoftWrapResumeDecision.WAIT)
    }

    @Test fun detachedReadingCannotReinstallItsOwnPainterEvenWithAttachedSource() {
        assertTrue(AppleSoftWrapResumePolicy.decision(
            saved = original, current = original,
            readingAttached = false, sourceAttached = true, holderAttached = true,
            layoutPending = false, ownerCurrent = true,
        ) == AppleSoftWrapResumeDecision.WAIT)
    }

    @Test fun sameLyricTextFromAnotherSongOrHolderGenerationMustNotRestore() {
        assertTrue(AppleSoftWrapResumePolicy.decision(
            saved = original, current = original,
            readingAttached = true, sourceAttached = true, holderAttached = true,
            layoutPending = false, ownerCurrent = false,
        ) == AppleSoftWrapResumeDecision.REBIND)
    }

    @Test fun sameUtf16WrapsMustNotHideChangedSourceLineFontGeometry() {
        val old = listOf(-26 to 6, -28 to 8)
        fun same(current: List<Pair<Int, Int>>) =
            AppleSoftWrapResumePolicy.sameSourceLineMetrics(
                saved = old,
                currentLineCount = current.size,
                getLineAscent = { current[it].first },
                getSpacingFreeDescent = { current[it].second },
            )
        assertTrue(same(old))
        // An unchanged Japanese string and wrap offsets do not prove the
        // same glyph metrics after a MetricAffectingSpan or fallback reflow.
        assertFalse(same(listOf(-26 to 18, -28 to 8)))
        assertFalse(same(listOf(-26 to 6, -40 to 8)))
        assertFalse(same(listOf(-26 to 6)))
    }

    @Test fun sameWrapOffsetsButChangedTypefacePaddingOrGlyphWidthInvalidatesPainter() {
        val changes = listOf(
            original.copy(typefaceIdentity = "new-font"),
            original.copy(contentWidth = 392),
            original.copy(compoundPaddingLeft = 9),
            original.copy(compoundPaddingRight = 7),
            original.copy(letterSpacing = 0.08f),
            original.copy(textScaleX = 1.1f),
        )
        changes.forEach { changed ->
            assertTrue(AppleSoftWrapResumePolicy.decision(
                saved = original, current = changed,
                readingAttached = true, sourceAttached = true, holderAttached = true,
                layoutPending = false, ownerCurrent = true,
            ) == AppleSoftWrapResumeDecision.REBIND)
        }
    }

    @Test fun readingInkStartsBelowJapaneseInkEvenWhenStaticLayoutInkOverhangsItsOrigin() {
        val sourceBaseline = 98f
        val sourceFontBottom = 6f
        val sourceInkBottom = sourceBaseline + sourceFontBottom
        val sourceFontDescent = 4f
        val readingSizePx = 20f
        val firstBaseline = 16
        val fontTop = -22
        // Previous placement used inkBottom + 0.12 * readingSize directly as
        // the Layout origin. Here the reading's actual top landed at 98.4px,
        // inside the source glyph's ink ending at 104px.
        val oldInkTop = sourceBaseline + sourceFontDescent +
            readingSizePx * 0.12f + firstBaseline + fontTop
        assertTrue(oldInkTop < sourceInkBottom)
        assertEquals(98.4f, oldInkTop, 0.001f)

        val origin = AppleSoftWrapInkPlacementPolicy.originY(
            sourceBaseline = sourceBaseline,
            sourceFontBottom = sourceFontBottom,
            firstBaseline = firstBaseline,
            fontTop = fontTop,
            readingTextPx = readingSizePx,
        )
        assertEquals(113f, origin, 0.001f)
        assertEquals(107f, origin + firstBaseline + fontTop, 0.001f)
    }

    @Test fun reservedGapCoversActualInkOverhangRatherThanJustStaticLayoutHeight() {
        // StaticLayout(includePad=false) can report 20px height even though
        // top=-22 and bottom=6 span 28px of font ink around its baseline.
        assertEquals(34, AppleSoftWrapInkPlacementPolicy.reserveGapPx(
            layoutHeight = 20,
            firstBaseline = 16,
            lastBaseline = 16,
            fontTop = -22,
            fontBottom = 6,
            nativeInkClearancePx = 0f,
            readingTextPx = 20f,
        ))
        // Ordinary ink entirely inside layout: preserve layout-based spacing.
        assertEquals(28, AppleSoftWrapInkPlacementPolicy.reserveGapPx(
            layoutHeight = 22,
            firstBaseline = 16,
            lastBaseline = 16,
            fontTop = -18,
            fontBottom = 4,
            nativeInkClearancePx = 12f,
            readingTextPx = 20f,
        ))
    }

    @Test fun multilineReadingReservesWholeMeasuredInkAcrossBothBaselines() {
        assertEquals(52, AppleSoftWrapInkPlacementPolicy.reserveGapPx(
            layoutHeight = 38,
            firstBaseline = 16,
            lastBaseline = 34,
            fontTop = -22,
            fontBottom = 6,
            nativeInkClearancePx = 0f,
            readingTextPx = 20f,
        ))
    }

    @Test fun fallbackHangulAscentAndDescentOverrideTheJapaneseTypefaceMetrics() {
        // A Japanese source typeface can draw Hangul through a taller fallback.
        // Layout.paint.fontMetricsInt alone (-22,+6) misses both glyph edges.
        val envelope = AppleSoftWrapInkPlacementPolicy.measuredFontEnvelope(
            baseFontTop = -22,
            baseFontBottom = 6,
            lines = listOf(AppleSoftWrapMeasuredLine(
                baseline = 16, ascent = -35, descent = 14,
            )),
        )
        assertEquals(-35 to 14, envelope)
        val origin = AppleSoftWrapInkPlacementPolicy.originY(
            sourceBaseline = 98f,
            sourceFontBottom = 6f,
            firstBaseline = 16,
            fontTop = envelope.first,
            readingTextPx = 20f,
        )
        assertEquals(126f, origin, 0.001f)
        assertEquals(107f, origin + 16 + envelope.first, 0.001f)
        assertEquals(55, AppleSoftWrapInkPlacementPolicy.reserveGapPx(
            layoutHeight = 20,
            firstBaseline = 16,
            lastBaseline = 16,
            fontTop = envelope.first,
            fontBottom = envelope.second,
            nativeInkClearancePx = 100f,
            readingTextPx = 20f,
        ))
    }

    @Test fun middleFallbackLineCanExtendAboveFirstAndBelowLastLine() {
        // Adversarial compact-baseline stress geometry (NOT the normal
        // nonoverlapping StaticLayout line arrangement after fallback spacing).
        // The pure envelope must not assume that only edge lines can exceed.
        val envelope = AppleSoftWrapInkPlacementPolicy.measuredFontEnvelope(
            baseFontTop = -22,
            baseFontBottom = 6,
            lines = listOf(
                AppleSoftWrapMeasuredLine(16, -18, 4),
                AppleSoftWrapMeasuredLine(36, -45, 35),
                AppleSoftWrapMeasuredLine(56, -18, 4),
            ),
        )
        assertEquals(-25 to 15, envelope)
        assertEquals(86, AppleSoftWrapInkPlacementPolicy.reserveGapPx(
            layoutHeight = 60,
            firstBaseline = 16,
            lastBaseline = 56,
            fontTop = envelope.first,
            fontBottom = envelope.second,
            nativeInkClearancePx = 100f,
            readingTextPx = 20f,
        ))
    }

    @Test fun nativeJapaneseFallbackLinesMustContributeToTheirInkClearance() {
        // Adversarial host leading: original baselines differ by 35px even
        // though the two measured font boxes span 18px below and 40px above.
        // Their 23px overlap requires explicit negative source line spacing.
        assertEquals(18f, AppleSoftWrapInkPlacementPolicy.nativeSourceBottomPx(
            sourceFontBottom = 6f, currentLineDescent = 18,
        ), 0.001f)
        assertEquals(7f, AppleSoftWrapInkPlacementPolicy.nativeInkClearancePx(
            currentBaseline = 100, nextBaseline = 135,
            sourceFontTop = -22f, sourceFontBottom = 6f,
        ), 0.001f)
        assertEquals(-23f, AppleSoftWrapInkPlacementPolicy.nativeInkClearancePx(
            currentBaseline = 100, nextBaseline = 135,
            sourceFontTop = -22f, sourceFontBottom = 6f,
            nextLineAscent = -40, currentLineDescent = 18,
        ), 0.001f)
    }

    @Test fun signedHostLeadingMustNotMasqueradeAsActualJapaneseFontDescent() {
        // Actual baseline=100 and fallback bottom=118 => descent +18.
        // Android's legacy getLineDescent includes host extra=-12, so it
        // reports +6; an added overlay gap=50 would make it report +56.
        assertEquals(18, AppleSoftWrapInkPlacementPolicy.spacingFreeSourceDescent(
            reportedDescent = 6, baseline = 100, bottomWithoutLineSpacing = 118,
            originalExtra = -12f, originalMultiplier = 1f, installedGapPx = 0,
        ))
        assertEquals(18, AppleSoftWrapInkPlacementPolicy.spacingFreeSourceDescent(
            reportedDescent = 56, baseline = 100, bottomWithoutLineSpacing = 118,
            originalExtra = -12f, originalMultiplier = 1f, installedGapPx = 50,
        ))
        // API 33 cannot subtract arbitrary signed native line extras exactly:
        // reject this unsafe painter and let the caller use its normal row.
        assertTrue(runCatching {
            AppleSoftWrapInkPlacementPolicy.spacingFreeSourceDescent(
                reportedDescent = 6, baseline = 100, bottomWithoutLineSpacing = null,
                originalExtra = -12f, originalMultiplier = 1f, installedGapPx = 0,
            )
        }.isFailure)
        assertEquals(18, AppleSoftWrapInkPlacementPolicy.spacingFreeSourceDescent(
            reportedDescent = 68, baseline = 100, bottomWithoutLineSpacing = null,
            originalExtra = 10f, originalMultiplier = 1f, installedGapPx = 50,
        ))
        // A legacy StaticLayout normally omits injected extra on its last
        // line. The caller passes zero addedGapPx for that boundary line.
        assertEquals(8, AppleSoftWrapInkPlacementPolicy.spacingFreeSourceDescent(
            reportedDescent = 8, baseline = 140, bottomWithoutLineSpacing = null,
            originalExtra = 10f, originalMultiplier = 1f, installedGapPx = 0,
        ))
        assertTrue(runCatching {
            AppleSoftWrapInkPlacementPolicy.spacingFreeSourceDescent(
                reportedDescent = 6, baseline = 100, bottomWithoutLineSpacing = null,
                originalExtra = 0f, originalMultiplier = 0.85f, installedGapPx = 0,
            )
        }.isFailure)
    }

    @Test fun actualFallbackGlyphBoundsCanExpandNominalFontInkWithoutShrinkingIt() {
        val measured = AppleSoftWrapInkPlacementPolicy.includeDrawingBounds(
            firstBaseline = 16, lastBaseline = 16,
            fontTop = -22, fontBottom = 6,
            drawingTop = -10.2f, drawingBottom = 27.3f,
        )
        // Whole-Layout drawing box is layout-relative; outward rounding gives
        // top=-11,bottom=28. Relative to baseline16, top=-27,bottom=12.
        assertEquals(-27 to 12, measured)
        assertEquals(-22 to 6, AppleSoftWrapInkPlacementPolicy.includeDrawingBounds(
            firstBaseline = 16, lastBaseline = 16,
            fontTop = -22, fontBottom = 6,
            drawingTop = 0f, drawingBottom = 20f,
        ))
        assertTrue(runCatching {
            AppleSoftWrapInkPlacementPolicy.includeDrawingBounds(
                firstBaseline = 16, lastBaseline = 16,
                fontTop = -22, fontBottom = 6,
                drawingTop = Float.NaN, drawingBottom = 20f,
            )
        }.isFailure)
    }

    @Test fun regularFontsMustKeepTheExistingFloatRoundedGuardEvenAtFiftyPixels() {
        // Legacy native spacing evaluated this multiplication in Float.
        // 50f * 0.3f rounds slightly ABOVE 15: ceil must stay 16, not 15.
        assertEquals(16, kotlin.math.ceil(50f * 0.3f).toInt())
        assertEquals(74, AppleSoftWrapInkPlacementPolicy.reserveGapPx(
            layoutHeight = 58,
            firstBaseline = 35,
            lastBaseline = 35,
            fontTop = -35,
            fontBottom = 20,
            nativeInkClearancePx = 100f,
            readingTextPx = 50f,
        ))
    }

    @Test fun installedSpacingMustActuallyReserveTheMeasuredReadingInk() {
        fun hasRoom(next: Int, bottom: Float = 9f, nextTop: Float = -20f): Boolean =
            AppleSoftWrapInkPlacementPolicy.hasMeasuredInkRoom(
                currentBaseline = 100, nextBaseline = next,
                currentSourceBottom = bottom, nextSourceTop = nextTop,
                readingFirstBaseline = 15, readingLastBaseline = 35,
                readingFontTop = -18, readingFontBottom = 7,
                readingTextPx = 25f,
            )
        // Reading ink: 20 + 18 + 7 = 45 px, separation: 3 px.
        // Required baseline advance: 9 + 20 + 48 = 77 px.
        assertFalse(hasRoom(176))
        assertTrue(hasRoom(177))
        assertTrue(hasRoom(190))
        assertFalse(hasRoom(177, nextTop = -24f))
        assertFalse(hasRoom(177, bottom = 13f))
        assertFalse(hasRoom(100))
        assertFalse(hasRoom(90))
        assertFalse(hasRoom(200, bottom = Float.NaN))
    }

    @Test fun compactJapaneseLineAdvanceMustNotCollideWithReadingInkBelowPreviousLine() {
        // A Japanese font envelope can exceed the *measured* adjacent baseline
        // advance even when the StaticLayout that paints the Korean is fine.
        // Native baselines 100 and 128 with source top=-25,bottom=23 yield a
        // 20px source-ink overlap before we add extra line spacing.
        val nativeClearance = AppleSoftWrapInkPlacementPolicy.nativeInkClearancePx(
            currentBaseline = 100,
            nextBaseline = 128,
            sourceFontTop = -25f,
            sourceFontBottom = 23f,
        )
        assertEquals(-20f, nativeClearance, 0.001f)
        val gap = AppleSoftWrapInkPlacementPolicy.reserveGapPx(
            layoutHeight = 20,
            firstBaseline = 16,
            lastBaseline = 16,
            fontTop = -22,
            fontBottom = 6,
            nativeInkClearancePx = nativeClearance,
            readingTextPx = 20f,
        )
        // Old reading-only reserve was 34px; it would leave 14px clearance,
        // less than the reading's 28px ink span plus a 3px source separation.
        assertEquals(52, gap)
        assertTrue(nativeClearance + gap >= 28 + 3 + 1)
    }

    @Test fun invalidFontMeasurementsFailClosedInsteadOfCreatingBrokenNativeLineSpacing() {
        assertTrue(runCatching {
            AppleSoftWrapInkPlacementPolicy.reserveGapPx(
                layoutHeight = 0,
                firstBaseline = 16,
                lastBaseline = 16,
                fontTop = -22,
                fontBottom = 6,
                nativeInkClearancePx = 0f,
                readingTextPx = 20f,
            )
        }.isFailure)
        assertTrue(runCatching {
            AppleSoftWrapInkPlacementPolicy.nativeInkClearancePx(
                currentBaseline = 100,
                nextBaseline = 100,
                sourceFontTop = -25f,
                sourceFontBottom = 23f,
            )
        }.isFailure)
        assertTrue(runCatching {
            AppleSoftWrapInkPlacementPolicy.originY(
                sourceBaseline = 98f,
                sourceFontBottom = 6f,
                firstBaseline = 16,
                fontTop = -22,
                readingTextPx = Float.NaN,
            )
        }.isFailure)
    }
}
