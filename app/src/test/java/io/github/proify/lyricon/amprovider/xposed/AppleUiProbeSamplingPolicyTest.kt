package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppleUiProbeSamplingPolicyTest {
    @Test fun postedMaskCaptureRequiresTheSameOwnersAndMeasuredGeometry() {
        val first = Any()
        val second = Any()
        val sameValueDifferentIdentity = String(charArrayOf('a'))
        val originalValue = String(charArrayOf('a'))
        val drawn = AppleNativeMaskCaptureGeometry(listOf(first, second), listOf(10, 20, 30))
        assertTrue(drawn.matches(AppleNativeMaskCaptureGeometry(
            listOf(first, second), listOf(10, 20, 30))))
        assertFalse(drawn.matches(null))
        assertFalse(drawn.matches(drawn.copy(geometry = listOf(10, 21, 30))))
        assertFalse(drawn.matches(drawn.copy(owners = listOf(second, first))))
        assertFalse(drawn.matches(drawn.copy(owners = listOf(first, second, Any()))))
        assertFalse(AppleNativeMaskCaptureGeometry(listOf(originalValue), emptyList()).matches(
            AppleNativeMaskCaptureGeometry(listOf(sameValueDifferentIdentity), emptyList())))
    }

    @Test fun oneMaskCaptureIdOverridesDivergedPerStageOrdinals() {
        // If one earlier E-stage threw, stage ordinals can desynchronize.
        // A shared posted-callback capture number prevents a false offline join.
        assertEquals(17, AppleUiProbeCaptureSamplePolicy.emittedSample(1, 17) ?: -1)
        assertEquals(17, AppleUiProbeCaptureSamplePolicy.emittedSample(2, 17) ?: -1)
        assertEquals(5, AppleUiProbeCaptureSamplePolicy.emittedSample(5, null) ?: -1)
        assertNull(AppleUiProbeCaptureSamplePolicy.emittedSample(3, 0))
        assertNull(AppleUiProbeCaptureSamplePolicy.emittedSample(3, -1))
        assertNull(AppleUiProbeCaptureSamplePolicy.emittedSample(0, 17))
    }

    @Test fun ordinarySingleLineMaskHasIndependentDiagnosticBudget() {
        assertEquals(AppleNativeGradientMaskTargetClass.ORDINARY_SINGLE_LINE,
            AppleNativeGradientMaskSamplingPolicy.targetClass(1, 1, 1, 1, true))
        assertEquals(AppleNativeGradientMaskTargetClass.ORDINARY_SINGLE_LINE,
            AppleNativeGradientMaskSamplingPolicy.targetClass(4, 1, 1, 1, true))
        assertEquals(AppleNativeGradientMaskTargetClass.WRAPPED_OR_MULTIROW,
            AppleNativeGradientMaskSamplingPolicy.targetClass(1, 1, 2, 1, true))
        assertEquals(AppleNativeGradientMaskTargetClass.WRAPPED_OR_MULTIROW,
            AppleNativeGradientMaskSamplingPolicy.targetClass(3, 2, 1, 1, true))
        assertNull(AppleNativeGradientMaskSamplingPolicy.targetClass(0, 1, 1, 1, true))
        assertNull(AppleNativeGradientMaskSamplingPolicy.targetClass(1, null, 1, 1, true))
        assertNull(AppleNativeGradientMaskSamplingPolicy.targetClass(1, 1, 1, 0, true))
        assertNull(AppleNativeGradientMaskSamplingPolicy.targetClass(
            2, 1, 1, 1, allSourceLayoutsReady = false,
        ))
        assertEquals("linewide_host_gradient_mask",
            AppleUiProbeSampleBudgetPolicy.counterKey("linewide_host_gradient_mask", null))
        assertEquals("linewide_host_gradient_mask#ORDINARY_MASK",
            AppleUiProbeSampleBudgetPolicy.counterKey(
                "linewide_host_gradient_mask", AppleUiProbeSampleBudget.ORDINARY_MASK))
    }

    @Test fun ordinaryAndWrappedProbesRetainSeparateOneShotShapes() {
        val ordinary = AppleNativeGradientMaskProbeGate()
        val wrapped = AppleNativeGradientMaskProbeGate()
        val singleShape = AppleNativeGradientMaskProbeShape(
            300, 80, 2, 0, 80, 1, false,
        )
        assertTrue(ordinary.shouldInspect(singleShape))
        ordinary.markQueued()
        assertTrue(ordinary.isQueued)
        ordinary.markSubmitted()
        assertFalse(ordinary.isQueued)
        wrapped.noteNonTargetShape(singleShape)
        assertFalse(ordinary.shouldInspect(singleShape))
        assertFalse(wrapped.shouldInspect(singleShape))
        val wrappedShape = singleShape.copy(readingLines = 2, hostHeight = 160)
        assertTrue(wrapped.shouldInspect(wrappedShape))
        wrapped.markQueued()
        wrapped.markSubmitted()
        assertFalse(wrapped.shouldInspect(wrappedShape))
    }

    @Test fun allFiveNativeMaskEventsCarryOnePostedCaptureId() {
        val file = listOf(
            File("app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt"),
            File("src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt"),
        ).first(File::isFile)
        val callback = file.readText()
            .substringAfter("val posted = holderRoot.post {")
            .substringBefore("if (!posted) targetGate.markAborted()")
        assertTrue(callback.contains("val maskCapture = AppleLyricUiRuntimeProbe.nextMaskCapture()"))
        assertTrue(callback.contains(
            "val sampleBudget = if (ordinary) AppleUiProbeSampleBudget.ORDINARY_MASK else null",
        ))
        assertTrue(callback.contains("val probeClass = if (ordinary) 0 else 1"))
        assertTrue(callback.contains("probeClass="))
        for (stage in listOf(
            "linewide_host_gradient_mask", "linewide_host_mask_cache_keys",
            "linewide_host_mask_immutable", "linewide_host_mask_rect_state",
            "linewide_host_mask_composition",
        )) {
            val call = Regex(
                "recordLazy\\(\\s*\"$stage\",\\s*holderRoot,\\s*maskCapture,\\s*sampleBudget",
            )
            assertTrue("missing shared capture on $stage", call.containsMatchIn(callback))
        }
    }

    @Test fun immutableMaskEvidenceRejectsForeignFlexOwnersBeforeComparison() {
        val source = listOf(
            File("app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt"),
            File("src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt"),
        ).first(File::isFile).readText()
        val immutableReader = source.substringAfter(
            "private fun nativeMaskImmutableGeometryDetails(flex: ViewGroup): String {",
        ).substringBefore("private fun nativeMaskDrawRectStateDetails(flex: ViewGroup): String {")
        // An owner mismatch must invalidate the complete inventory; counting
        // it as a normal immutable edge difference produces false E-8 evidence.
        // Obfuscated identifiers live in the pinned host profile, not in
        // the diagnostics. The same immutable owner gate still applies.
        val profile = listOf(
            File("app/src/main/java/io/github/proify/lyricon/amprovider/xposed/AppleMusicHookProfiles.kt"),
            File("src/main/java/io/github/proify/lyricon/amprovider/xposed/AppleMusicHookProfiles.kt"),
        ).first(File::isFile).readText()
        assertTrue(profile.contains("const val MASK_OWNER = \"k\""))
        assertTrue(immutableReader.contains(
            "AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_OWNER) !== flex",
        ))
        assertTrue(immutableReader.contains("return@runCatching null"))
    }

    @Test fun postedMaskCaptureRechecksSourceClassBeforeSubmittingLabel() {
        val file = listOf(
            File("app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt"),
            File("src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt"),
        ).first(File::isFile)
        val callback = file.readText()
            .substringAfter("val posted = holderRoot.post {")
            .substringBefore("if (!posted) targetGate.markAborted()")
        val reread = callback.indexOf("val postTargetClass =")
        val compare = callback.indexOf("if (postTargetClass != targetClass) {")
        val abort = callback.indexOf("targetGate.markAborted()", compare)
        val submit = callback.indexOf("targetGate.markSubmitted()")
        assertTrue(reread >= 0 && reread < compare)
        assertTrue(compare < abort && abort < submit)
    }

    @Test fun ordinaryDiagnosticGateIsNotAllocatedBeforeReleaseShortCircuit() {
        val source = listOf(
            File("app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt"),
            File("src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt"),
        ).first(File::isFile).readText()
        assertTrue(source.contains(
            "private var ordinaryGradientProbeGate: AppleNativeGradientMaskProbeGate? = null",
        ))
        val callback = source.substringAfter("private fun sampleNativeGradientMaskAfterDraw() {")
            .substringBefore("override fun setAlpha(")
        val releaseGate = callback.indexOf(
            "if (!AppleUiProbeExecutionPolicy.enabled(BuildConfig.DEBUG)) return",
        )
        val allocation = callback.indexOf(
            "ordinaryGradientProbeGate ?: AppleNativeGradientMaskProbeGate()",
        )
        assertTrue(releaseGate >= 0 && allocation > releaseGate)
        assertTrue(callback.contains(
            "val sourceShape = AppleNativeGradientMaskSamplingPolicy.boundSourceShape(",
        ))
        assertTrue(callback.contains("wrappedBoundSource = sourceShape.maxLines > 1"))
        assertTrue(callback.contains(
            "boundSourceLayoutsReady = sourceShape.allLayoutsReady",
        ))
        assertTrue(callback.contains("nativeSourceMaxLines = sourceShape.maxLines"))
    }

    @Test fun releaseBuildCannotEnterDiagnosticGeometryOrMaskReflection() {
        assertFalse(AppleUiProbeExecutionPolicy.enabled(debugBuild = false))
        assertTrue(AppleUiProbeExecutionPolicy.enabled(debugBuild = true))
        // The debug probe still retains the existing sparse stage budget.
        assertTrue(AppleUiProbeSamplingPolicy.shouldRecord(5))
        assertFalse(AppleUiProbeSamplingPolicy.shouldRecord(4))
    }

    @Test fun aggregateOnlyMaskStagesDoNotSpendTimeTraversingViewTree() {
        assertFalse(AppleUiProbeViewShapePolicy.needsSummary(
            "linewide_host_mask_immutable",
        ))
        assertFalse(AppleUiProbeViewShapePolicy.needsSummary(
            "linewide_host_mask_rect_state",
        ))
        assertFalse(AppleUiProbeViewShapePolicy.needsSummary(
            "linewide_host_mask_composition",
        ))
        assertTrue(AppleUiProbeViewShapePolicy.needsSummary(
            "linewide_host_gradient_mask",
        ))
        assertTrue(AppleUiProbeViewShapePolicy.needsSummary(
            "linewide_host_mask_cache_keys",
        ))
        assertTrue(AppleUiProbeViewShapePolicy.needsSummary(
            "linewide_measured_geometry",
        ))
    }

    @Test fun rootlessFollowAndMeaningOwnerCountersAvoidDebugViewTreeWalks() {
        // These stages already emit the actual numeric answer from their
        // owner. A 120-descendant survey would waste UI-thread time just
        // before a native scroll or translation handoff is repainted.
        for (stage in listOf(
            "native_follow_offscreen_candidate", "translation_painter_active",
            "translation_painter_inactive", "meaning_native_alpha_takeover",
        )) {
            assertFalse(stage, AppleUiProbeViewShapePolicy.needsSummary(stage))
        }
        assertTrue(AppleUiProbeViewShapePolicy.needsSummary(
            "linewide_measured_geometry",
        ))
    }

    @Test fun lateWrappedLyricsRemainObservableWithoutUnboundedSampling() {
        val selected = (1..300).filter(AppleUiProbeSamplingPolicy::shouldRecord)
        assertEquals(listOf(1, 2, 3, 5, 8, 13, 21, 34, 55, 89, 144, 233), selected)
        assertTrue(AppleUiProbeSamplingPolicy.shouldRecord(21))
        assertTrue(AppleUiProbeSamplingPolicy.shouldRecord(89))
        assertFalse(AppleUiProbeSamplingPolicy.shouldRecord(300))
    }

    @Test fun laterSongsStillProduceBoundedGeometryCheckpoints() {
        // This process can play many songs without ever restarting its hooks.
        // The first 233 callbacks must not consume the entire diagnostic budget.
        assertTrue(AppleUiProbeSamplingPolicy.shouldRecord(466))
        assertTrue(AppleUiProbeSamplingPolicy.shouldRecord(699))
        assertFalse(AppleUiProbeSamplingPolicy.shouldRecord(467))
        assertFalse(AppleUiProbeSamplingPolicy.shouldRecord(0))
    }

    @Test fun nativeGradientProbeBudgetIsReservedForProblematicWrappedLyrics() {
        // Most short lyric rows are one-line; spending Fibonacci checkpoints
        // on those would miss the user's rare four-original/four-reading row.
        assertFalse(AppleNativeGradientMaskSamplingPolicy.shouldSample(1, 1, 1, 1))
        assertFalse(AppleNativeGradientMaskSamplingPolicy.shouldSample(4, 1, 1, 1))
        assertTrue(AppleNativeGradientMaskSamplingPolicy.shouldSample(4, 3, 1, 1))
        // A multi-child host whose measured bounds disagree is a diagnostic
        // target even if the row classifier cannot prove a safe placement.
        assertTrue(AppleNativeGradientMaskSamplingPolicy.shouldSample(3, null, 1, 1))
        assertFalse(AppleNativeGradientMaskSamplingPolicy.shouldSample(1, null, 1, 1))
        assertTrue(AppleNativeGradientMaskSamplingPolicy.shouldSample(1, 1, 3, 1))
        // A single native TextView can itself wrap the Japanese source even
        // when the Hangul fallback happens to fit in one output line.
        assertTrue(AppleNativeGradientMaskSamplingPolicy.shouldSample(1, 1, 1, 3))
    }

    @Test fun oneBoundSourceScanSuppliesBothReadinessAndMaximumLineCount() {
        data class Source(val lines: Int)
        val source = listOf(Source(1), Source(2), Source(1))
        var reads = 0
        val measured = AppleNativeGradientMaskSamplingPolicy.boundSourceShape(source) {
            reads++
            it.lines
        }
        assertEquals(3, reads)
        assertEquals(2, measured.maxLines)
        assertTrue(measured.allLayoutsReady)
        val pending = AppleNativeGradientMaskSamplingPolicy.boundSourceShape(
            listOf(Source(0), Source(1)),
        ) { it.lines }
        assertEquals(1, pending.maxLines)
        assertFalse(pending.allLayoutsReady)
        val empty = AppleNativeGradientMaskSamplingPolicy.boundSourceShape(
            emptyList<Source>(),
        ) { it.lines }
        assertEquals(0, empty.maxLines)
        assertFalse(empty.allLayoutsReady)
    }

    @Test fun nestedBoundJapaneseWordTriggersMaskProbeEvenWithOneFlexRow() {
        // The host's immediate Flex child is an opaque wrapper ViewGroup,
        // but the binding has already resolved its nested Japanese TextView.
        data class BoundWord(val lines: Int, val nestedInNativeCell: Boolean)
        val bound = listOf(BoundWord(lines = 2, nestedInNativeCell = true))
        val maxLines = AppleNativeGradientMaskSamplingPolicy.maxBoundSourceLines(
            bound,
        ) { it.lines }
        assertTrue(bound.single().nestedInNativeCell)
        assertEquals(2, maxLines)
        assertTrue(AppleNativeGradientMaskSamplingPolicy.shouldSample(
            nativeCellCount = 1, nativeOnlyRows = 1,
            readingLines = 1, nativeSourceMaxLines = maxLines,
        ))
        assertEquals(0, AppleNativeGradientMaskSamplingPolicy.maxBoundSourceLines(
            emptyList<BoundWord>(),
        ) { it.lines })
    }

    @Test fun gradientProbeCanObserveWrapAfterEarlierOrdinaryRow() {
        val gate = AppleNativeGradientMaskProbeGate()
        val single = AppleNativeGradientMaskProbeShape(
            hostWidth = 500, hostHeight = 80, childCount = 3,
            firstChildTop = 0, lastChildBottom = 80, readingLines = 1,
        )
        val wrapped = single.copy(hostWidth = 240, hostHeight = 240,
            lastChildBottom = 240, readingLines = 3)

        assertTrue(gate.shouldInspect(single))
        // A normal one-row lyric does not spend the one-shot probe budget.
        assertFalse(AppleNativeGradientMaskSamplingPolicy.shouldSample(2, 1, 1, 1))
        assertFalse(gate.shouldInspect(single))
        assertTrue(gate.shouldInspect(wrapped))
        assertTrue(AppleNativeGradientMaskSamplingPolicy.shouldSample(2, 2, 3, 1))
        gate.markSubmitted()
        // Once the wrapped evidence is queued, even further relayouts cannot
        // generate an unbounded sequence of diagnostics from this drawable.
        assertFalse(gate.shouldInspect(wrapped.copy(hostWidth = 200)))
    }

    @Test fun gradientProbeResamplesOnlyWhenMeasuredHostShapeChanges() {
        val gate = AppleNativeGradientMaskProbeGate()
        val first = AppleNativeGradientMaskProbeShape(
            hostWidth = 400, hostHeight = 100, childCount = 2,
            firstChildTop = 0, lastChildBottom = 100, readingLines = 1,
        )
        assertTrue(gate.shouldInspect(first))
        assertFalse(gate.shouldInspect(first))
        assertTrue(gate.shouldInspect(first.copy(childCount = 4)))
        assertFalse(gate.shouldInspect(first.copy(childCount = 4)))
        assertTrue(gate.shouldInspect(first.copy(childCount = 4, lastChildBottom = 140)))
    }

    @Test fun gradientProbeRechecksWordWrapWithinSameFixedHostRectangle() {
        val gate = AppleNativeGradientMaskProbeGate()
        val single = AppleNativeGradientMaskProbeShape(
            hostWidth = 420, hostHeight = 120, childCount = 2,
            firstChildTop = 0, lastChildBottom = 120,
            readingLines = 1, wrappedBoundSource = false,
        )
        assertTrue(gate.shouldInspect(single))
        assertFalse(gate.shouldInspect(single))
        // A fixed-height native wrapper may keep precisely the same outer
        // geometry when its nested Japanese TextView wraps from one line
        // to two. The per-frame shape gate must let that new target through.
        val newlyWrapped = single.copy(wrappedBoundSource = true)
        assertTrue(gate.shouldInspect(newlyWrapped))
        assertFalse(gate.shouldInspect(newlyWrapped))
    }

    @Test fun ordinaryMaskProbeRetriesWhenNativeSourceLayoutBecomesReady() {
        val gate = AppleNativeGradientMaskProbeGate()
        val unready = AppleNativeGradientMaskProbeShape(
            hostWidth = 420, hostHeight = 120, childCount = 2,
            firstChildTop = 0, lastChildBottom = 120, readingLines = 1,
            wrappedBoundSource = false, boundSourceLayoutsReady = false,
        )
        assertTrue(gate.shouldInspect(unready))
        gate.noteNonTargetShape(unready)
        assertFalse(gate.mayInspect(unready))
        // Neither source/reading line count nor host dimensions need change;
        // only an originally null source TextView.layout has become valid.
        val ready = unready.copy(boundSourceLayoutsReady = true)
        assertTrue(gate.mayInspect(ready))
        assertTrue(gate.shouldInspect(ready))
        assertFalse(gate.shouldInspect(ready))
    }

    @Test fun gradientProbeRetriesWhenQueuedHostWasRecycledBeforeSampling() {
        // The posted callback can find an invalid owner after RecyclerView
        // rebind. That discarded attempt must not permanently spend the
        // foreground's only wrapped-row observation.
        val gate = AppleNativeGradientMaskProbeGate()
        val wrapped = AppleNativeGradientMaskProbeShape(
            hostWidth = 280, hostHeight = 230, childCount = 5,
            firstChildTop = 0, lastChildBottom = 230, readingLines = 3,
        )
        assertTrue(gate.shouldInspect(wrapped))
        gate.markQueued()
        assertFalse(gate.shouldInspect(wrapped.copy(hostHeight = 240)))
        gate.markAborted()
        assertTrue(gate.shouldInspect(wrapped))
        gate.markQueued()
        gate.markSubmitted()
        assertTrue(gate.isSubmitted)
        assertFalse(gate.shouldInspect(wrapped.copy(hostHeight = 260)))
    }

    @Test fun nativeMaskTraceSeparatesHostFlexRowsFromInnerTextLines() {
        val sample = AppleNativeGradientMaskMetrics(
            nativeCells = 4, injectedReadingRows = 3, hostFlexRows = 7,
            nativeOnlyFlexRows = 4, readingLines = 4, maxSourceLines = 2,
            nativeMaskEntries = 6, maskAvailable = true,
            maskRectCount = 6, maskEdgeInkCells = 2,
            maskMeasuredCells = 3, maskGeometryComplete = false,
            maskLineEdgeRows = 1, maskLineGeometryComplete = true,
        )
        assertEquals(
            "nativeCells=4 injectedReadingRows=3 hostFlexRows=7 " +
                "nativeOnlyFlexRows=4 readingLines=4 maxSourceLines=2 " +
                "nativeMaskEntries=6 maskAvailable=1 " +
                "maskRectCount=6 maskEdgeInkCells=2 " +
                "maskMeasuredCells=3 maskGeometryComplete=0 " +
                "maskLineEdgeRows=1 maskLineGeometryComplete=1",
            sample.details(),
        )
    }

    @Test fun nativeMaskCacheKeysMatchOnlyWhenBothCachesFollowCurrentFlexRows() {
        val snapshot = AppleNativeMaskCacheKeyPolicy.compare(
            currentRows = listOf(10, 20), topKeys = listOf(10, 20),
            bottomKeys = listOf(20, 10),
        )
        assertTrue(snapshot.cacheKeyComplete)
        assertEquals(0, snapshot.orphanTopKeys)
        assertEquals(0, snapshot.orphanBottomKeys)
        assertEquals(0, snapshot.unpairedMaskKeys)
        assertEquals(
            "flexLineKeys=2 topCacheKeys=2 bottomCacheKeys=2 " +
                "orphanTopKeys=0 orphanBottomKeys=0 unpairedMaskKeys=0 cacheKeyComplete=1",
            snapshot.details(),
        )
    }

    @Test fun nativeMaskCacheProbeCountsOrphanKeysAndDivergentTopBottomPairs() {
        val snapshot = AppleNativeMaskCacheKeyPolicy.compare(
            currentRows = listOf(10, 20), topKeys = listOf(10, 30),
            bottomKeys = listOf(10, 40),
        )
        assertTrue(snapshot.cacheKeyComplete)
        assertEquals(1, snapshot.orphanTopKeys)
        assertEquals(1, snapshot.orphanBottomKeys)
        assertEquals(2, snapshot.unpairedMaskKeys)
        // An absent per-row mask is not an orphan: Apple may not create it
        // until that row receives a top/bottom gradient.
        val ungenerated = AppleNativeMaskCacheKeyPolicy.compare(
            listOf(10, 20), emptyList(), emptyList(),
        )
        assertTrue(ungenerated.cacheKeyComplete)
        assertEquals(0, ungenerated.orphanTopKeys)
        assertEquals(0, ungenerated.unpairedMaskKeys)
    }

    @Test fun nativeMaskCacheUnknownOrTruncatedShapeCannotProveAgreement() {
        val unknown = AppleNativeMaskCacheKeyPolicy.compare(
            currentRows = null, topKeys = listOf(10), bottomKeys = listOf(10),
        )
        assertFalse(unknown.cacheKeyComplete)
        assertEquals(0, unknown.orphanTopKeys)
        assertEquals(0, unknown.unpairedMaskKeys)
        assertFalse(AppleNativeMaskCacheKeyPolicy.compare(
            listOf(10), null, listOf(10),
        ).cacheKeyComplete)
        assertFalse(AppleNativeMaskCacheKeyPolicy.compare(
            listOf(10, 10), listOf(10), listOf(10),
        ).cacheKeyComplete)
        assertFalse(AppleNativeMaskCacheKeyPolicy.compare(
            emptyList(), emptyList(), emptyList(),
        ).cacheKeyComplete)
        val overBudget = AppleNativeMaskCacheKeyPolicy.compare(
            (0..AppleNativeMaskGeometryCoverage.MAX_SAMPLED).toList(),
            listOf(0), listOf(0),
        )
        assertFalse(overBudget.cacheKeyComplete)
        assertEquals(AppleNativeMaskGeometryCoverage.MAX_SAMPLED + 1,
            overBudget.flexLineKeys)
        assertEquals(0, overBudget.orphanTopKeys)
    }

    @Test fun immutableNativeMaskEdgesMatchCurrentFlexLinesEvenWithDifferentGradientWidths() {
        val lines = listOf(
            AppleNativeMaskFlexLine(key = 100, advance = 30, span = 20),
            AppleNativeMaskFlexLine(key = 160, advance = 40, span = 25),
        )
        val top = listOf(
            AppleNativeCachedMask(100, a = 0, b = 15, c = 100, d = 119),
            AppleNativeCachedMask(160, a = 30, b = 50, c = 160, d = 184),
        )
        val bottom = listOf(
            AppleNativeCachedMask(100, a = 15, b = 30, c = 100, d = 120),
            AppleNativeCachedMask(160, a = 50, b = 70, c = 160, d = 185),
        )
        val result = AppleNativeMaskImmutableGeometryPolicy.compare(lines, top, bottom)
        assertTrue(result.immutableComplete)
        assertEquals(2, result.comparedTopMasks)
        assertEquals(2, result.comparedBottomMasks)
        assertEquals(0, result.topEdgeMismatch)
        assertEquals(0, result.bottomEdgeMismatch)
        assertEquals(
            "liveFlexLines=2 topStoredMasks=2 bottomStoredMasks=2 " +
                "comparedTopMasks=2 comparedBottomMasks=2 " +
                "topEdgeMismatch=0 bottomEdgeMismatch=0 " +
                "incomparableMasks=0 immutableComplete=1",
            result.details(),
        )
        // `w(Integer, predicate)` can change top.b/bottom.a. They are NOT
        // independently recoverable from current FlexLine(o,g,h) alone.
        val callerDependent = AppleNativeMaskImmutableGeometryPolicy.compare(
            lines, top.map { it.copy(b = -999) }, bottom.map { it.copy(a = 999) },
        )
        assertEquals(0, callerDependent.topEdgeMismatch)
        assertEquals(0, callerDependent.bottomEdgeMismatch)
    }

    @Test fun immutableNativeMaskProbeDetectsSameKeyStaleConstructorEdges() {
        val lines = listOf(
            AppleNativeMaskFlexLine(100, 30, 20),
            AppleNativeMaskFlexLine(160, 40, 25),
        )
        val top = listOf(
            AppleNativeCachedMask(100, 0, 15, 100, 119),
            // Same row key but old prefix sum and old height boundary.
            AppleNativeCachedMask(160, 0, 50, 160, 179),
        )
        val bottom = listOf(
            AppleNativeCachedMask(100, 15, 30, 100, 120),
            AppleNativeCachedMask(160, 50, 90, 160, 185),
        )
        val result = AppleNativeMaskImmutableGeometryPolicy.compare(lines, top, bottom)
        assertTrue(result.immutableComplete)
        assertEquals(1, result.topEdgeMismatch)
        assertEquals(1, result.bottomEdgeMismatch)
        assertEquals(0, result.incomparableMasks)
    }

    @Test fun topOnlyNativeMaskCacheIsValidWhenBottomMaskIsConditional() {
        // 6.5.3 w() only constructs bottom masks on the native v12 branch;
        // the top cache can legitimately contain entries with no bottom peer.
        val result = AppleNativeMaskImmutableGeometryPolicy.compare(
            lines = listOf(AppleNativeMaskFlexLine(100, 30, 20)),
            topMasks = listOf(AppleNativeCachedMask(100, 0, 15, 100, 119)),
            bottomMasks = emptyList(),
        )
        assertTrue(result.immutableComplete)
        assertEquals(1, result.comparedTopMasks)
        assertEquals(0, result.comparedBottomMasks)
        assertEquals(0, result.topEdgeMismatch)
        assertEquals(0, result.bottomEdgeMismatch)
        // E-7's key-only difference is informational, not a bug verdict.
        assertEquals(1, AppleNativeMaskCacheKeyPolicy.compare(
            listOf(100), listOf(100), emptyList(),
        ).unpairedMaskKeys)
    }

    @Test fun nativeMaskImmutableGeometryRejectsUnknownOverflowAndAmbiguousSnapshots() {
        val line = AppleNativeMaskFlexLine(100, 30, 20)
        val mask = AppleNativeCachedMask(100, 0, 15, 100, 119)
        assertFalse(AppleNativeMaskImmutableGeometryPolicy.compare(
            null, listOf(mask), emptyList(),
        ).immutableComplete)
        assertFalse(AppleNativeMaskImmutableGeometryPolicy.compare(
            listOf(line), null, emptyList(),
        ).immutableComplete)
        assertFalse(AppleNativeMaskImmutableGeometryPolicy.compare(
            listOf(line, line), listOf(mask), emptyList(),
        ).immutableComplete)
        assertFalse(AppleNativeMaskImmutableGeometryPolicy.compare(
            listOf(line.copy(key = Int.MAX_VALUE, span = 10)),
            listOf(mask), emptyList(),
        ).immutableComplete)
        assertFalse(AppleNativeMaskImmutableGeometryPolicy.compare(
            listOf(line.copy(advance = Int.MAX_VALUE),
                line.copy(key = 101, advance = Int.MAX_VALUE)),
            listOf(mask), emptyList(),
        ).immutableComplete)
        assertFalse(AppleNativeMaskImmutableGeometryPolicy.compare(
            listOf(line), listOf(mask, mask), emptyList(),
        ).immutableComplete)
        assertFalse(AppleNativeMaskImmutableGeometryPolicy.compare(
            (0..AppleNativeMaskGeometryCoverage.MAX_SAMPLED).map {
                AppleNativeMaskFlexLine(it, 1, 1)
            }, listOf(mask), emptyList(),
        ).immutableComplete)
        val unmatched = AppleNativeMaskImmutableGeometryPolicy.compare(
            listOf(line), listOf(mask.copy(key = 777)), emptyList(),
        )
        assertTrue(unmatched.immutableComplete)
        assertEquals(0, unmatched.comparedTopMasks)
        assertEquals(1, unmatched.incomparableMasks)
        assertEquals(0, unmatched.topEdgeMismatch)
    }

    @Test fun nativeMaskDrawRectMatchesDexTopClampAndBottomPaddingExpansion() {
        val result = AppleNativeMaskDrawRectPolicy.compare(
            topMasks = listOf(AppleNativeDrawMask(
                a = 0, b = 40, dirty = false,
                rect = AppleNativeGradientRect(0, 0, 200, 45),
            )),
            bottomMasks = listOf(AppleNativeDrawMask(
                a = 40, b = 105, dirty = false,
                rect = AppleNativeGradientRect(0, 45, 200, 120),
            )),
            width = 200, height = 120, paddingTop = 5, paddingBottom = 10,
            notGone = true,
        )
        assertTrue(result.maskLayerActive)
        assertTrue(result.maskRectComplete)
        assertEquals(2, result.maskRectCleanCompared)
        assertEquals(0, result.maskRectMismatch)
        assertEquals(0, result.maskRectEmpty)
        assertEquals(
            "maskRectTopEntries=1 maskRectBottomEntries=1 " +
                "maskRectCleanCompared=2 maskRectDirty=0 maskRectMismatch=0 " +
                "maskRectEmpty=0 maskRectUnresolved=0 " +
                "maskRectComplete=1 maskLayerActive=1",
            result.details(),
        )
        // 6.5.3 dispatchDraw does not clamp positive `a` to zero.
        assertEquals(
            AppleNativeGradientRect(0, 6, 200, 45),
            AppleNativeMaskDrawRectPolicy.expected(1, 40, 200, 120, 5, 10),
        )
    }

    @Test fun nativeMaskDrawRectSeparatesStaleCleanMaskFromDirtyMask() {
        val clean = AppleNativeDrawMask(0, 40, false,
            AppleNativeGradientRect(0, 0, 200, 42))
        val dirty = AppleNativeDrawMask(40, 105, true,
            AppleNativeGradientRect(0, 3, 200, 77))
        val result = AppleNativeMaskDrawRectPolicy.compare(
            listOf(clean), listOf(dirty), 200, 120, 5, 10, true,
        )
        assertTrue(result.maskLayerActive)
        assertFalse(result.maskRectComplete)
        assertEquals(1, result.maskRectCleanCompared)
        assertEquals(1, result.maskRectMismatch)
        assertEquals(1, result.maskRectDirty)
        assertEquals(0, result.maskRectUnresolved)
        val noDirty = AppleNativeMaskDrawRectPolicy.compare(
            listOf(clean), emptyList(), 200, 120, 5, 10, true,
        )
        assertTrue(noDirty.maskRectComplete)
        assertEquals(1, noDirty.maskRectMismatch)
    }

    @Test fun nativeMaskDrawRectReportsEmptyBoundsWithoutInventingPaint() {
        assertEquals(
            AppleNativeGradientRect(0, 0, 200, -2),
            AppleNativeMaskDrawRectPolicy.expected(-2, -7, 200, 120, 5, 10),
        )
        val result = AppleNativeMaskDrawRectPolicy.compare(
            listOf(AppleNativeDrawMask(-2, -7, false,
                AppleNativeGradientRect(0, 0, 200, -2))),
            emptyList(), 200, 120, 5, 10, true,
        )
        assertTrue(result.maskRectComplete)
        assertEquals(1, result.maskRectEmpty)
        assertEquals(0, result.maskRectMismatch)
    }

    @Test fun nativeMaskDrawRectRejectsOverflowUnknownAndInactiveLayer() {
        val top = AppleNativeDrawMask(0, 40, false,
            AppleNativeGradientRect(0, 0, 200, 45))
        val bottom = AppleNativeDrawMask(40, 105, false,
            AppleNativeGradientRect(0, 45, 200, 120))
        assertFalse(AppleNativeMaskDrawRectPolicy.compare(
            null, listOf(bottom), 200, 120, 5, 10, true,
        ).maskRectComplete)
        val bottomOnly = AppleNativeMaskDrawRectPolicy.compare(
            emptyList(), listOf(bottom), 200, 120, 5, 10, true,
        )
        assertFalse(bottomOnly.maskLayerActive)
        assertEquals(0, bottomOnly.maskRectCleanCompared)
        assertFalse(bottomOnly.maskRectComplete)
        assertFalse(AppleNativeMaskDrawRectPolicy.compare(
            listOf(top), emptyList(), 200, 120, 5, 10, false,
        ).maskLayerActive)
        val overflow = AppleNativeMaskDrawRectPolicy.compare(
            listOf(top.copy(a = Int.MAX_VALUE)), emptyList(),
            200, 120, 5, 10, true,
        )
        assertFalse(overflow.maskRectComplete)
        assertEquals(1, overflow.maskRectUnresolved)
        assertEquals(0, overflow.maskRectCleanCompared)
        assertFalse(AppleNativeMaskDrawRectPolicy.compare(
            List(AppleNativeMaskGeometryCoverage.MAX_SAMPLED + 1) { top },
            emptyList(), 200, 120, 5, 10, true,
        ).maskRectComplete)
        assertNull(AppleNativeMaskDrawRectPolicy.expected(
            0, Int.MAX_VALUE, 200, 120, 5, 10,
        ))
    }

    @Test fun compositionDistinguishesOpaqueOverlapFromTranslucentCandidate() {
        // A second DST_IN draw can geometrically overlap the first while
        // only one of the two shader arrays has non-opaque color stops.
        val opaque = AppleNativeMaskLayerSnapshot(
            rect = AppleNativeGradientRect(0, 0, 200, 80), dirty = false,
            colors = listOf(0xff000000.toInt(), 0xff000000.toInt()),
            stops = null, shaderPresent = true,
        )
        val partlyTransparent = AppleNativeMaskLayerSnapshot(
            rect = AppleNativeGradientRect(0, 40, 200, 100), dirty = false,
            colors = listOf(0xff000000.toInt(), 0x80000000.toInt()),
            stops = listOf(0f, 1f), shaderPresent = true,
        )
        val state = AppleNativeMaskLayerCompositionPolicy.compare(
            listOf(opaque), listOf(partlyTransparent), notGone = true,
            width = 200, height = 120,
        )
        assertTrue(state.compComplete)
        assertEquals(2, state.compDrawableRects)
        assertEquals(1, state.compOverlapPairs)
        assertEquals(1, state.compTranslucentRects)
        assertEquals(0, state.compTranslucentPairs)
        assertEquals(
            "compTopEntries=1 compBottomEntries=1 compDrawableRects=2 " +
                "compOverlapPairs=1 compTranslucentRects=1 compTranslucentPairs=0 " +
                "compDirtyEntries=0 compMissingShaders=0 compStopAnomalies=0 " +
                "compComplete=1",
            state.details(),
        )
    }

    @Test fun compositionCountsOnlyStrictlyOverlappingTransparentRectPairs() {
        val first = AppleNativeMaskLayerSnapshot(
            AppleNativeGradientRect(0, 0, 200, 80), false,
            listOf(0x00000000, 0xff000000.toInt()), null, true,
        )
        val overlapping = first.copy(rect = AppleNativeGradientRect(0, 40, 200, 100))
        val justTouching = first.copy(
            rect = AppleNativeGradientRect(200, 0, 250, 80),
            colors = listOf(0xff000000.toInt(), 0xff000000.toInt()),
        )
        val zeroWidth = first.copy(rect = AppleNativeGradientRect(15, 0, 15, 80))
        val result = AppleNativeMaskLayerCompositionPolicy.compare(
            topMasks = listOf(first, justTouching, zeroWidth),
            bottomMasks = listOf(overlapping), notGone = true,
            width = 250, height = 120,
        )
        assertTrue(result.compComplete) // skipping a zero-area Rect is known behavior
        assertEquals(3, result.compDrawableRects)
        assertEquals(1, result.compOverlapPairs)
        assertEquals(2, result.compTranslucentRects)
        assertEquals(1, result.compTranslucentPairs)
    }

    @Test fun compositionDoesNotMistakeDirtyOrMissingShaderForRenderedAlpha() {
        val mask = AppleNativeMaskLayerSnapshot(
            AppleNativeGradientRect(0, 0, 200, 80), false,
            listOf(0x00000000, 0xff000000.toInt()), listOf(0f, 1f), true,
        )
        val result = AppleNativeMaskLayerCompositionPolicy.compare(
            topMasks = listOf(mask.copy(dirty = true)),
            bottomMasks = listOf(mask.copy(shaderPresent = false)),
            notGone = true, width = 200, height = 120,
        )
        assertFalse(result.compComplete)
        assertEquals(1, result.compDirtyEntries)
        assertEquals(1, result.compMissingShaders)
        assertEquals(0, result.compDrawableRects)
        assertEquals(0, result.compOverlapPairs)
        assertEquals(0, result.compTranslucentRects)
    }

    @Test fun compositionRejectsStrictMaskOverlapWhenOnlyOutsideSaveLayerViewport() {
        val translucent = listOf(0x00000000, 0x80000000.toInt())
        fun mask(top: Int, bottom: Int) = AppleNativeMaskLayerSnapshot(
            AppleNativeGradientRect(0, top, 100, bottom), false,
            translucent, listOf(0f, 1f), true,
        )
        val outsidePair = AppleNativeMaskLayerCompositionPolicy.compare(
            topMasks = listOf(mask(70, 130)),
            bottomMasks = listOf(mask(105, 180)),
            notGone = true, width = 100, height = 100,
        )
        assertTrue(outsidePair.compComplete)
        assertEquals(1, outsidePair.compDrawableRects)
        assertEquals(0, outsidePair.compOverlapPairs)
        assertEquals(0, outsidePair.compTranslucentPairs)

        val visiblePair = AppleNativeMaskLayerCompositionPolicy.compare(
            topMasks = listOf(mask(80, 120)),
            bottomMasks = listOf(mask(90, 150), mask(100, 180)),
            notGone = true, width = 100, height = 100,
        )
        assertTrue(visiblePair.compComplete)
        assertEquals(2, visiblePair.compDrawableRects)
        assertEquals(1, visiblePair.compOverlapPairs)
        assertEquals(1, visiblePair.compTranslucentPairs)
    }

    @Test fun compositionFlagsInvalidOrUnknownGradientStopsWithoutRenderingClaims() {
        val base = AppleNativeMaskLayerSnapshot(
            AppleNativeGradientRect(0, 0, 200, 80), false,
            listOf(0xff000000.toInt(), 0x80000000.toInt()), null, true,
        )
        val result = AppleNativeMaskLayerCompositionPolicy.compare(
            listOf(
                base.copy(stops = listOf(0.8f, 0.2f)),
                base.copy(stops = listOf(Float.NaN, 1f)),
                base.copy(colors = listOf(0xff000000.toInt())),
                base.copy(stops = listOf(0f)),
            ), emptyList(), notGone = true, width = 200, height = 120,
        )
        assertFalse(result.compComplete)
        assertEquals(4, result.compStopAnomalies)
        assertEquals(0, result.compDrawableRects)
        assertEquals(0, result.compTranslucentRects)
        assertEquals(0, result.compOverlapPairs)
    }

    @Test fun compositionRejectsInactiveLayerMissingArraysAndOverBudgetPopulations() {
        val opaque = AppleNativeMaskLayerSnapshot(
            AppleNativeGradientRect(0, 0, 100, 40), false,
            listOf(0xff000000.toInt(), 0xff000000.toInt()), null, true,
        )
        val noTop = AppleNativeMaskLayerCompositionPolicy.compare(
            emptyList(), listOf(opaque), true, 100, 80,
        )
        assertFalse(noTop.compComplete)
        assertEquals(0, noTop.compDrawableRects)
        assertFalse(AppleNativeMaskLayerCompositionPolicy.compare(
            null, emptyList(), true, 100, 80,
        ).compComplete)
        assertFalse(AppleNativeMaskLayerCompositionPolicy.compare(
            listOf(opaque), null, true, 100, 80,
        ).compComplete)
        assertFalse(AppleNativeMaskLayerCompositionPolicy.compare(
            listOf(opaque), emptyList(), false, 100, 80,
        ).compComplete)
        assertFalse(AppleNativeMaskLayerCompositionPolicy.compare(
            List(AppleNativeMaskGeometryCoverage.MAX_SAMPLED + 1) { opaque },
            emptyList(), true, 100, 80,
        ).compComplete)
        assertFalse(AppleNativeMaskLayerCompositionPolicy.compare(
            listOf(opaque), emptyList(), true, 0, 80,
        ).compComplete)
    }

    @Test fun nativeDrawGateNeedsTopCacheEvenWhenBottomMasksExist() {
        // Native getAllMasks may return P-only cached entries, but the
        // actual dispatchDraw branch skips the layer when O.size == 0.
        assertFalse(AppleNativeMaskLayerDrawGatePolicy.eligible(
            notGone = true, width = 200, height = 100, topEntries = 0,
        ))
        assertFalse(AppleNativeMaskLayerDrawGatePolicy.eligible(
            notGone = true, width = 200, height = 100, topEntries = null,
        ))
        assertTrue(AppleNativeMaskLayerDrawGatePolicy.eligible(
            notGone = true, width = 200, height = 100, topEntries = 1,
        ))
        assertFalse(AppleNativeMaskLayerDrawGatePolicy.eligible(
            notGone = false, width = 200, height = 100, topEntries = 1,
        ))
        assertFalse(AppleNativeMaskLayerDrawGatePolicy.eligible(
            notGone = true, width = 0, height = 100, topEntries = 1,
        ))
        assertFalse(AppleNativeMaskLayerDrawGatePolicy.eligible(
            notGone = true, width = 200, height = 0, topEntries = 1,
        ))
    }

    @Test fun nativeMaskEdgeCandidatesExcludeBottomOnlyDirtyAndEmptyRectangles() {
        val drawable = AppleNativeMaskEdgeCandidate(
            AppleNativeGradientRect(0, 20, 200, 60), dirty = false,
        )
        val candidates = listOf(
            drawable,
            drawable.copy(rect = AppleNativeGradientRect(0, 50, 200, 90), dirty = true),
            drawable.copy(rect = AppleNativeGradientRect(0, 90, 200, 90)),
        )
        assertEquals(listOf(drawable.rect), AppleNativeMaskEdgeCandidatePolicy.drawableRects(
            drawLayerEligible = true, width = 200, height = 100,
            candidates = candidates,
        ))
        assertEquals(emptyList<AppleNativeGradientRect>(),
            AppleNativeMaskEdgeCandidatePolicy.drawableRects(
                drawLayerEligible = false, width = 200, height = 100,
                candidates = candidates,
            ))
        // A false-positive edge in P-only cache must not look like a real
        // drawn mask; incomplete coverage prevents a false zero verdict.
        assertFalse(AppleNativeMaskGeometryCoverage.isComplete(
            nativeSourceCells = 1, measuredSourceCells = 1,
            maskEntries = candidates.size, maskRectCount = 0,
        ))
    }

    @Test fun edgeCandidatesExcludeOutsideViewportWithoutInventingClampedEdges() {
        val partlyVisible = AppleNativeMaskEdgeCandidate(
            AppleNativeGradientRect(-20, -10, 120, 30), dirty = false,
        )
        val outside = listOf(
            AppleNativeMaskEdgeCandidate(AppleNativeGradientRect(0, 100, 80, 120), false),
            AppleNativeMaskEdgeCandidate(AppleNativeGradientRect(120, 0, 180, 80), false),
            AppleNativeMaskEdgeCandidate(AppleNativeGradientRect(-60, 5, 0, 80), false),
        )
        assertEquals(
            listOf(partlyVisible.rect),
            AppleNativeMaskEdgeCandidatePolicy.drawableRects(
                drawLayerEligible = true, width = 100, height = 100,
                candidates = listOf(partlyVisible) + outside,
            ),
        )
        assertEquals(
            AppleNativeGradientRect(0, 0, 100, 30),
            AppleNativeMaskViewportPolicy.visibleArea(partlyVisible.rect, 100, 100),
        )
        assertNull(AppleNativeMaskViewportPolicy.visibleArea(
            AppleNativeGradientRect(100, 0, 140, 40), 100, 100,
        ))
    }

    @Test fun nativeMaskRectEdgeCrossesOnlyGlyphInteriorWithHorizontalOverlap() {
        val mask = listOf(AppleNativeGradientRect(10, 42, 110, 130))
        val ink = listOf(
            AppleNativeGradientRect(20, 30, 90, 60), // top edge 42 cuts this glyph
            AppleNativeGradientRect(20, 100, 90, 140), // bottom edge 130 cuts this glyph
            AppleNativeGradientRect(110, 30, 140, 60), // x only touches at 110
            AppleNativeGradientRect(20, 42, 90, 80), // mask top equals ink top
            AppleNativeGradientRect(20, 135, 90, 160), // below whole mask
        )
        assertEquals(2, AppleNativeGradientMaskEdgePolicy.crossingInkCells(ink, mask))
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingInkCells(
            listOf(AppleNativeGradientRect(20, 45, 90, 100)), mask,
        )) // glyph wholly inside the mask rectangle is not an edge crossing
    }

    @Test fun visibleMaskEdgesDoNotCountOnlyOffscreenGlyphIntersections() {
        val hostWidth = 100
        val hostHeight = 100
        val partlyVisibleMask = listOf(AppleNativeGradientRect(-20, -10, 120, 50))
        val partlyVisibleInk = listOf(AppleNativeGradientRect(5, -30, 80, 10))
        // The cached top=-10 bisects the *unclipped* ink box, but y=-10
        // cannot bisect any native glyph pixels visible inside this host.
        assertEquals(1, AppleNativeGradientMaskEdgePolicy.crossingInkCells(
            partlyVisibleInk, partlyVisibleMask,
        ))
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells(
            partlyVisibleInk, partlyVisibleMask, hostWidth, hostHeight,
        ))

        val visibleInk = listOf(AppleNativeGradientRect(5, 20, 80, 70))
        assertEquals(1, AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells(
            visibleInk, partlyVisibleMask, hostWidth, hostHeight,
        )) // the real bottom=50 cuts visible ink
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells(
            visibleInk, partlyVisibleMask, hostWidth, 0,
        ))
    }

    @Test fun visibleMaskEdgeKeepsRealBoundaryAndRejectsViewportBorderTouch() {
        val ink = listOf(AppleNativeGradientRect(-10, -10, 60, 30))
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells(
            ink, listOf(AppleNativeGradientRect(-20, 0, 80, 60)), 100, 100,
        )) // top=0 is the viewport boundary, not an interior native-mask edge
        assertEquals(1, AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells(
            ink, listOf(AppleNativeGradientRect(-20, 15, 80, 60)), 100, 100,
        )) // actual top=15 cuts visible pixels
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells(
            ink, listOf(AppleNativeGradientRect(60, 15, 120, 60)), 100, 100,
        )) // mask only touches the ink's horizontal edge at x=60
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells(
            listOf(AppleNativeGradientRect(0, 80, 90, 120)),
            listOf(AppleNativeGradientRect(0, 100, 90, 140)), 100, 100,
        )) // real top=100 is not inside the visible host layer
    }

    @Test fun nativeMaskOverlapRejectsInvalidRectsAndCountsEachGlyphOnlyOnce() {
        val ink = listOf(
            AppleNativeGradientRect(0, 10, 100, 40),
            AppleNativeGradientRect(0, 40, 100, 40), // empty glyph
        )
        val masks = listOf(
            AppleNativeGradientRect(0, 20, 100, 50),
            AppleNativeGradientRect(0, 30, 100, 60), // same glyph, count once
            AppleNativeGradientRect(0, 25, 0, 45), // zero width
            AppleNativeGradientRect(0, 45, 100, 25), // inverted height
        )
        assertEquals(1, AppleNativeGradientMaskEdgePolicy.crossingInkCells(ink, masks))
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingInkCells(emptyList(), masks))
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingInkCells(ink, emptyList()))
    }

    @Test fun projectedNativeInkRoundsOutwardButRejectsUnrepresentableGeometry() {
        assertEquals(
            AppleNativeGradientRect(9, -4, 41, 25),
            AppleNativeGradientInkProjection.outward(9.75, -3.25, 40.2, 24.1),
        )
        assertNull(AppleNativeGradientInkProjection.outward(
            Double.NaN, 0.0, 10.0, 10.0))
        assertNull(AppleNativeGradientInkProjection.outward(
            0.0, 0.0, 1e30, 10.0))
        assertNull(AppleNativeGradientInkProjection.outward(
            10.0, 0.0, 0.0, 10.0))
        // A zero-area shaped box translated by a fraction must not round
        // outward into a phantom 1x1-pixel glyph.
        assertNull(AppleNativeGradientInkProjection.outward(
            12.25, 6.75, 12.25, 6.75))
    }

    @Test fun maskGeometryIsCompleteOnlyWithAllMeasuredSourceCellsAndMaskRects() {
        assertTrue(AppleNativeMaskGeometryCoverage.isComplete(
            nativeSourceCells = 3, measuredSourceCells = 3,
            maskEntries = 2, maskRectCount = 2,
        ))
        assertTrue(AppleNativeMaskGeometryCoverage.isComplete(
            nativeSourceCells = 1, measuredSourceCells = 1,
            maskEntries = 0, maskRectCount = 0,
        ))
        assertFalse(AppleNativeMaskGeometryCoverage.isComplete(
            nativeSourceCells = 3, measuredSourceCells = 2,
            maskEntries = 2, maskRectCount = 2,
        ))
        assertFalse(AppleNativeMaskGeometryCoverage.isComplete(
            nativeSourceCells = 3, measuredSourceCells = 3,
            maskEntries = 2, maskRectCount = 1,
        ))
        assertFalse(AppleNativeMaskGeometryCoverage.isComplete(
            nativeSourceCells = 25, measuredSourceCells = 24,
            maskEntries = 2, maskRectCount = 2,
        ))
        assertFalse(AppleNativeMaskGeometryCoverage.isComplete(
            nativeSourceCells = 1, measuredSourceCells = 1,
            maskEntries = null, maskRectCount = 0,
        ))
    }

    @Test fun onlyMeasuredSingleLineShapedInkCanSupportMaskEdgeEvidence() {
        assertTrue(AppleNativeMaskGeometryCoverage.canMeasureShapedInk(
            sdk = 36, lineCount = 1, width = 75, height = 32,
            layoutPending = false,
        ))
        assertFalse(AppleNativeMaskGeometryCoverage.canMeasureShapedInk(
            sdk = 34, lineCount = 1, width = 75, height = 32,
            layoutPending = false,
        ))
        assertFalse(AppleNativeMaskGeometryCoverage.canMeasureShapedInk(
            sdk = 36, lineCount = 2, width = 75, height = 64,
            layoutPending = false,
        ))
        assertFalse(AppleNativeMaskGeometryCoverage.canMeasureShapedInk(
            sdk = 36, lineCount = 1, width = 0, height = 32,
            layoutPending = false,
        ))
        assertFalse(AppleNativeMaskGeometryCoverage.canMeasureShapedInk(
            sdk = 36, lineCount = 1, width = 75, height = 32,
            layoutPending = true,
        ))
    }

    @Test fun projectedVisualLinesExposeInternalMaskBoundariesInWrappedSource() {
        // A native TextView may be two visual lines. Its whole-layout shaped
        // box would bridge the empty gap; per-line rectangles remain separate.
        val first = AppleNativeMaskLineEnvelopeProjection.outward(
            viewLeft = 17, viewTop = 31, paddingLeft = 3, paddingTop = 4,
            dx = 0.25f, dy = 0.5f,
            lineLeft = 2.1f, lineRight = 75.8f, lineTop = 0, lineBottom = 25,
        )
        val second = AppleNativeMaskLineEnvelopeProjection.outward(
            viewLeft = 17, viewTop = 31, paddingLeft = 3, paddingTop = 4,
            dx = 0.25f, dy = 0.5f,
            lineLeft = 2.1f, lineRight = 65.8f, lineTop = 45, lineBottom = 70,
        )
        assertEquals(AppleNativeGradientRect(22, 35, 97, 61), first)
        assertEquals(AppleNativeGradientRect(22, 80, 87, 106), second)
        val masks = listOf(AppleNativeGradientRect(10, 55, 120, 78))
        assertEquals(1, AppleNativeGradientMaskEdgePolicy.crossingInkCells(
            listOfNotNull(first, second), masks,
        ))
        // The gap is not itself a visual line and must not count as one.
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingInkCells(
            listOfNotNull(second), masks,
        ))
        // The actual gap is y=(61,80); a mask wholly inside it must not
        // become a false glyph crossing because the source has two lines.
        val gapMask = listOf(AppleNativeGradientRect(10, 65, 120, 75))
        assertEquals(0, AppleNativeGradientMaskEdgePolicy.crossingInkCells(
            listOfNotNull(first, second), gapMask,
        ))
        // By contrast, treating the two lines as one shaped union would
        // falsely flag this completely empty vertical interval.
        assertEquals(1, AppleNativeGradientMaskEdgePolicy.crossingInkCells(
            listOf(AppleNativeGradientRect(22, 35, 97, 106)), gapMask,
        ))
    }

    @Test fun perLineEnvelopeRejectsBlankAndUnrepresentableLineBounds() {
        val args = AppleNativeMaskLineEnvelopeProjection.outward(
            viewLeft = 0, viewTop = 0, paddingLeft = 0, paddingTop = 0,
            dx = 0f, dy = 0f, lineLeft = 4f, lineRight = 4f,
            lineTop = 0, lineBottom = 20,
        )
        assertNull(args)
        assertNull(AppleNativeMaskLineEnvelopeProjection.outward(
            viewLeft = 0, viewTop = 0, paddingLeft = 0, paddingTop = 0,
            dx = Float.POSITIVE_INFINITY, dy = 0f,
            lineLeft = 0f, lineRight = 10f, lineTop = 0, lineBottom = 20,
        ))
        assertNull(AppleNativeMaskLineEnvelopeProjection.outward(
            viewLeft = 0, viewTop = 0, paddingLeft = 0, paddingTop = 0,
            dx = 0f, dy = 0f,
            lineLeft = 0f, lineRight = 10f, lineTop = 20, lineBottom = 20,
        ))
    }

    @Test fun wrappedLineCoverageNeverClaimsSuccessForTruncatedOrUnknownSource() {
        fun complete(words: Int, known: Boolean, lines: Long, measured: Int,
                     masks: Int?, rects: Int): Boolean =
            AppleNativeMaskLineEnvelopeCoverage.isComplete(
                nativeSourceCells = words, allSourceLayoutsKnown = known,
                nativeVisualLines = lines, measuredVisualLines = measured,
                maskEntries = masks, maskRectCount = rects,
            )
        assertTrue(complete(2, true, 4, 4, 3, 3))
        assertFalse(complete(2, false, 4, 4, 3, 3))
        assertFalse(complete(2, true, 4, 3, 3, 3))
        assertFalse(complete(2, true, 25, 24, 3, 3))
        assertFalse(complete(25, true, 24, 24, 3, 3))
        assertFalse(complete(2, true, 0, 0, 0, 0))
        assertFalse(complete(2, true, 4, 4, null, 0))
        assertFalse(complete(2, true, 4, 4, 3, 2))
    }

    @Test fun wrappedMaskLineBudgetCapsAttemptsEvenWhenProjectionsFail() {
        val budget = AppleNativeMaskLineEnvelopeBudget()
        assertEquals(15, budget.reserve(15))
        // The first word could yield zero usable rectangles; it still
        // consumed 15 actual line reads, leaving only nine for later cells.
        assertEquals(9, budget.reserve(Int.MAX_VALUE))
        assertEquals(0, budget.reserve(100))
        assertEquals(0, budget.reserve(0))
    }
}
