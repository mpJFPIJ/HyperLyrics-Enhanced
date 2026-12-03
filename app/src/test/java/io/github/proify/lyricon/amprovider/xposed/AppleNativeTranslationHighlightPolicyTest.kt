package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertNull
import org.junit.Test

class AppleNativeTranslationHighlightPolicyTest {
    @Test fun outgoingPulseCleanupCannotRetireAReplacement() {
        val policy = AppleNativeTranslationHighlightPolicy
        assertTrue(policy.mayCompletePulseCleanup(true, false))
        assertFalse(policy.mayCompletePulseCleanup(true, true))
        assertFalse(policy.mayCompletePulseCleanup(false, false))
        assertFalse(policy.mayCompletePulseCleanup(false, true))
    }

    @Test fun completeOverlappingNativeWordClockCanCorrectMeaningFocusWithoutChangingIdentity() {
        val policy = AppleNativeTranslationHighlightPolicy
        val words = listOf(
            AppleTimedSourceWord("君", 1_000L, 1_400L),
            AppleTimedSourceWord("へ", 1_500L, 2_000L),
        )
        val corrected = policy.correctedFocusWindow("君へ", 1_100L, 1_800L, words)
        assertEquals(AppleTimedReadingOccurrenceWindow(1_000L, 2_000L), corrected)
        assertNull(policy.correctedFocusWindow("君へ", 900L, 2_100L, words))
        assertNull(policy.correctedFocusWindow("君へ", 2_100L, 3_000L, words))
        assertNull(policy.correctedFocusWindow("君へ", 1_100L, 1_800L, words.take(1)))
        assertNull(policy.correctedFocusWindow("君へ", 1_100L, 1_800L,
            words.mapIndexed { index, word -> if (index == 1) word.copy(endMs = -1L) else word }))
        assertNull(policy.correctedFocusWindow("君を", 1_100L, 1_800L, words))
        val raw = AppleTranslationLineContext("song", "君へ", 1_100L, 1_800L, "너에게", 9L)
        val adjusted = raw.copy(nativeFocusWindow = corrected)
        assertTrue(raw.sameMeaningOccurrence(adjusted))
        assertTrue(policy.canReusePulse(raw, adjusted, true, true))
        assertFalse(raw.sameMeaningOccurrence(adjusted.copy(beginMs = 900L)))
        assertFalse(policy.lineActive(1_900L, raw.focusBeginMs, raw.focusEndMs))
        assertTrue(policy.lineActive(1_900L, adjusted.focusBeginMs, adjusted.focusEndMs))
        assertFalse(policy.lineActive(2_000L, adjusted.focusBeginMs, adjusted.focusEndMs))
        val candidates = listOf(AppleTranslationFocusCandidate(
            12, adjusted.focusBeginMs, adjusted.focusEndMs,
        ))
        assertEquals(0, AppleTranslationFocusPolicy.select(candidates, setOf(12), 1_900L))
        assertNull(AppleTranslationFocusPolicy.select(candidates, setOf(13), 1_900L, 13))
    }

    @Test fun foregroundCannotPaintAReclaimedNativeFragment() {
        val policy = AppleNativeTranslationHighlightPolicy
        assertTrue(policy.nativeFragmentHidden(0f))
        assertFalse(policy.nativeFragmentHidden(0.001f))
        assertFalse(policy.nativeFragmentHidden(0.5f))
        assertFalse(policy.nativeFragmentHidden(1f))
        assertFalse(policy.nativeFragmentHidden(Float.NaN))
        assertFalse(policy.canPaintMeaningFragment(
            attached = true, shown = true, width = 200, height = 50,
            lineCount = 1, layoutPending = true,
        ))
        assertTrue(policy.canPaintMeaningFragment(
            attached = true, shown = true, width = 200, height = 50,
            lineCount = 1, layoutPending = false,
        ))
    }

    @Test fun lateNativeTranslationLayoutRebindsOnlyWhenTheMeaningTreeChanges() {
        // A real holder can finish binding before its native translation
        // TextView settles. The old 24/96/220-ms retries are already spent.
        val gate = AppleTranslationLateLayoutRetryGate(initialFingerprint = 11)
        assertEquals(AppleTranslationLateLayoutDecision.IGNORE, gate.observe(11, true))
        assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.observe(12, true))
        assertEquals(0, gate.rebindCount) // A queued operation is not an attempted bind.
        assertTrue(gate.beginRebind(attached = true, owned = true))
        assertEquals(AppleTranslationLateLayoutDecision.IGNORE, gate.observe(12, true))
        assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.observe(13, true))
        assertTrue(gate.beginRebind(attached = true, owned = true))
        assertEquals(2, gate.rebindCount)
        assertFalse(gate.isExhausted)
    }

    @Test fun lateNativeTranslationRecoveryIsFiniteAndRevokedOwnershipStopsIt() {
        val gate = AppleTranslationLateLayoutRetryGate(initialFingerprint = 1)
        assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.observe(2, true))
        assertTrue(gate.beginRebind(attached = true, owned = true))
        assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.observe(3, true))
        assertTrue(gate.beginRebind(attached = true, owned = true))
        assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.observe(4, true))
        assertTrue(gate.beginRebind(attached = true, owned = true))
        assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.observe(5, true))
        assertTrue(gate.beginRebind(attached = true, owned = true))
        assertTrue(gate.isExhausted)
        assertEquals(AppleTranslationLateLayoutDecision.STOP, gate.observe(6, true))

        val stale = AppleTranslationLateLayoutRetryGate(initialFingerprint = 9)
        assertEquals(AppleTranslationLateLayoutDecision.STOP, stale.observe(10, false))
        assertEquals(AppleTranslationLateLayoutDecision.STOP, stale.observe(11, true))
    }

    @Test fun prefetchedHolderGetsOneRealBindWhenItFinallyAttaches() {
        val gate = AppleTranslationLateLayoutRetryGate(initialFingerprint = 9)
        assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.onAttach(true))
        assertTrue(gate.beginRebind(attached = true, owned = true))
        assertEquals(1, gate.rebindCount)
        assertEquals(AppleTranslationLateLayoutDecision.IGNORE, gate.observe(9, true))
        assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.observe(10, true))
        assertEquals(AppleTranslationLateLayoutDecision.STOP,
            AppleTranslationLateLayoutRetryGate(9).onAttach(false))
    }

    @Test fun queuedLateRebindDoesNotConsumeAnotherAttachAttempt() {
        val gate = AppleTranslationLateLayoutRetryGate(initialFingerprint = 9)
        assertEquals(AppleTranslationLateLayoutDecision.IGNORE,
            gate.onAttach(owned = true, rebindAlreadyQueued = true))
        assertEquals(0, gate.rebindCount)
        assertEquals(AppleTranslationLateLayoutDecision.REBIND,
            gate.onAttach(owned = true, rebindAlreadyQueued = false))
        assertEquals(0, gate.rebindCount)
        assertTrue(gate.beginRebind(attached = true, owned = true))
        assertEquals(1, gate.rebindCount)
        assertFalse(gate.isExhausted)
    }

    @Test fun detachedBeforePostedCallbackPreservesEveryActualRebindAttempt() {
        val gate = AppleTranslationLateLayoutRetryGate(initialFingerprint = 21)
        repeat(4) {
            assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.onAttach(true))
            assertFalse(gate.beginRebind(attached = false, owned = true))
            assertEquals(0, gate.rebindCount)
            assertFalse(gate.isExhausted)
        }
        repeat(4) { index ->
            assertEquals(AppleTranslationLateLayoutDecision.REBIND, gate.onAttach(true))
            assertTrue(gate.beginRebind(attached = true, owned = true))
            assertEquals(index + 1, gate.rebindCount)
        }
        assertTrue(gate.isExhausted)
        assertEquals(AppleTranslationLateLayoutDecision.STOP, gate.onAttach(true))
        assertFalse(gate.beginRebind(attached = true, owned = true))

        val revoked = AppleTranslationLateLayoutRetryGate(initialFingerprint = 3)
        assertEquals(AppleTranslationLateLayoutDecision.REBIND, revoked.onAttach(true))
        assertFalse(revoked.beginRebind(attached = true, owned = false))
        assertTrue(revoked.isExhausted)
        assertEquals(0, revoked.rebindCount)
    }

    @Test fun blankRowWakesOnlyOnSameOccurrenceVerifiedNonblankGetter() {
        val adapter = Any()
        val recycledAdapter = Any()
        fun eligible(
            pendingSongId: String = "song-a", pendingRevision: Long = 12L,
            pendingPosition: Int = 5, pendingAdapter: Any? = adapter,
            getterSongId: String? = "song-a", getterRevision: Long = 12L,
            getterPosition: Int? = 5, getterAdapter: Any? = adapter,
        ) = AppleTranslationGetterWakePolicy.shouldWake(
            pendingSongId, pendingRevision, pendingPosition, pendingAdapter,
            getterSongId, getterRevision, getterPosition, getterAdapter,
        )
        assertTrue(eligible())
        // The holder identity and the later source check still apply when
        // Apple's late getter omitted optional adapter metadata.
        assertTrue(eligible(getterPosition = null, getterAdapter = null))
        assertFalse(eligible(getterSongId = null))
        assertFalse(eligible(getterSongId = "song-b"))
        assertFalse(eligible(getterRevision = 13L))
        assertFalse(eligible(getterPosition = 6))
        assertFalse(eligible(getterAdapter = recycledAdapter))
        assertFalse(eligible(pendingAdapter = null))
        assertFalse(eligible(pendingPosition = -1))
        assertFalse(eligible(pendingSongId = ""))
    }

    @Test fun staleNativeGetterBindingCannotClaimAnotherSongsMeaningOccurrence() {
        val staleHolder = Any()
        val oldAdapter = Any()
        val staleBind = AppleLyricsBindingDiagnosticContext(
            songId = "song-a", adapterClass = "LyricsAdapter", adapterIdentity = 17,
            methodName = "onBind", holder = staleHolder, position = 5,
            translationEnabled = true, pronunciationEnabled = true,
            adapterInstance = oldAdapter, presentationRevision = 8L,
        )
        // The getter's presentation is B/9, but its thread-local adapter
        // binding still belongs to A/8. Equal chorus text is not provenance.
        assertFalse(AppleTranslationGetterProvenancePolicy.canRemember(
            staleBind, "song-b", 9L, "song-b", 9L, restoredOwner = false,
        ))
        assertFalse(AppleTranslationGetterProvenancePolicy.canRemember(
            staleBind, "song-a", 9L, "song-a", 9L, restoredOwner = false,
        ))
        assertFalse(AppleTranslationGetterProvenancePolicy.canRemember(
            staleBind, "song-a", 8L, "song-b", 8L, restoredOwner = false,
        ))
        assertFalse(AppleTranslationGetterProvenancePolicy.canRemember(
            staleBind, "song-a", 8L, "song-a", 9L, restoredOwner = false,
        ))
    }

    @Test fun nativeGetterMeaningNeedsMatchingHolderOrExactRestoredNativeOwner() {
        fun binding(holder: Any?, adapter: Any?, position: Int?) =
            AppleLyricsBindingDiagnosticContext(
                songId = "song-a", adapterClass = "LyricsAdapter", adapterIdentity = 17,
                methodName = "onBind", holder = holder, position = position,
                translationEnabled = true, pronunciationEnabled = true,
                adapterInstance = adapter, presentationRevision = 8L,
            )
        fun allowed(context: AppleLyricsBindingDiagnosticContext?, restored: Boolean = false) =
            AppleTranslationGetterProvenancePolicy.canRemember(
                context, "song-a", 8L, "song-a", 8L, restored,
            )
        // A holder-only late bind still has independently scoped ownership.
        assertTrue(allowed(binding(holder = Any(), adapter = null, position = null)))
        assertTrue(allowed(binding(holder = null, adapter = Any(), position = 5)))
        assertFalse(allowed(binding(holder = null, adapter = Any(), position = -1)))
        assertFalse(allowed(binding(holder = null, adapter = null, position = 5)))
        assertFalse(allowed(null))
        assertTrue(allowed(null, restored = true))
        assertFalse(AppleTranslationGetterProvenancePolicy.canRemember(
            null, "song-a", 8L, "song-b", 8L, restoredOwner = true,
        ))
        assertFalse(AppleTranslationGetterProvenancePolicy.canRemember(
            null, "song-a", 8L, "song-a", 9L, restoredOwner = true,
        ))
        assertFalse(AppleTranslationGetterProvenancePolicy.canRemember(
            binding(holder = Any(), adapter = null, position = null),
            "song-a", 8L, "song-b", 8L, restoredOwner = true,
        ))
    }

    @Test fun unscopedNativeGetterNeedsExactPreviouslyBoundLineAndLiveGeneration() {
        val recorded = AppleTranslationNativeLineStamp(
            songId = "song-a", revision = 12L, sourceText = "言葉",
            beginMs = 1_000L, endMs = 2_500L,
        )
        fun eligible(
            actual: AppleTranslationNativeLineStamp = recorded,
            sameGeneration: Boolean = true, sameHolderRoot: Boolean = true,
            ambiguous: Boolean = false,
        ) = AppleTranslationNativeLineProvenancePolicy.canRestore(
            recorded, actual, sameGeneration, sameHolderRoot, ambiguous,
        )
        assertTrue(eligible())
        assertFalse(eligible(actual = recorded.copy(songId = "song-b")))
        assertFalse(eligible(actual = recorded.copy(revision = 13L)))
        assertFalse(eligible(actual = recorded.copy(sourceText = "言葉!")))
        assertFalse(eligible(actual = recorded.copy(beginMs = 1_001L)))
        assertFalse(eligible(actual = recorded.copy(endMs = 2_501L)))
        assertFalse(eligible(sameGeneration = false))
        assertFalse(eligible(sameHolderRoot = false))
        assertFalse(eligible(ambiguous = true))
        assertFalse(eligible(actual = recorded.copy(sourceText = "")))
    }

    @Test fun sharedNativeLineInstanceNeverBorrowsAnotherHolderOccurrence() {
        val holder = Any()
        val recycledHolder = Any()
        val adapter = Any()
        assertTrue(AppleTranslationNativeLineProvenancePolicy.sameOccurrence(
            holder, adapter, 4, holder, adapter, 4,
        ))
        assertFalse(AppleTranslationNativeLineProvenancePolicy.sameOccurrence(
            holder, adapter, 4, recycledHolder, adapter, 4,
        ))
        assertFalse(AppleTranslationNativeLineProvenancePolicy.sameOccurrence(
            holder, adapter, 4, holder, Any(), 4,
        ))
        assertFalse(AppleTranslationNativeLineProvenancePolicy.sameOccurrence(
            holder, adapter, 4, holder, adapter, 5,
        ))
    }

    @Test fun plainUntranslatedSourceNeverArmsLateKoreanMeaningLayoutObserver() {
        assertFalse(AppleTranslationLateWatchArmPolicy.shouldWatch(
            retry = 3, attached = true, presentationKnown = true,
            contextKnown = false, namedMeaningPresent = false,
            readableSource = true, adapterKnown = true, positionKnown = true,
        ))
        assertFalse(AppleTranslationLateWatchArmPolicy.shouldWatch(
            retry = 0, attached = false, presentationKnown = true,
            contextKnown = false, namedMeaningPresent = false,
            readableSource = false, adapterKnown = true, positionKnown = true,
        ))
    }

    @Test fun lateObserverRequiresAGetterContextOrVisibleNativeMeaningAndSourceOwnership() {
        fun allowed(
            retry: Int = 3, attached: Boolean = true,
            presentationKnown: Boolean = true, contextKnown: Boolean = false,
            namedMeaningPresent: Boolean = true, readableSource: Boolean = true,
            adapterKnown: Boolean = true, positionKnown: Boolean = true,
        ) = AppleTranslationLateWatchArmPolicy.shouldWatch(
            retry, attached, presentationKnown, contextKnown,
            namedMeaningPresent, readableSource, adapterKnown, positionKnown,
        )
        assertTrue(allowed(contextKnown = true, namedMeaningPresent = false,
            readableSource = false))
        assertTrue(allowed())
        assertTrue(allowed(retry = 0, attached = false))
        assertFalse(allowed(presentationKnown = false))
        assertFalse(allowed(namedMeaningPresent = false))
        assertFalse(allowed(readableSource = false))
        assertFalse(allowed(adapterKnown = false))
        assertFalse(allowed(positionKnown = false))
        assertFalse(allowed(contextKnown = true, adapterKnown = false))
        assertFalse(allowed(retry = 0, attached = true))
        assertFalse(allowed(retry = 4))
    }

    @Test fun unchangedNativeMeaningLayoutCannotKeepAWatchAliveIndefinitely() {
        val gate = AppleTranslationLateLayoutRetryGate(initialFingerprint = 7)
        repeat(47) {
            assertEquals(AppleTranslationLateLayoutDecision.IGNORE, gate.observe(7, true))
        }
        assertEquals(AppleTranslationLateLayoutDecision.STOP, gate.observe(7, true))
        assertTrue(gate.isExhausted)
    }

    @Test fun missingMeaningFocusDistinguishesNoBoundRowFromVerifiedUntranslatedSibling() {
        val meaning = listOf(AppleTranslationFocusCandidate(4, 1_000L, 2_400L))
        assertEquals(AppleTranslationFocusMissReason.VERIFIED_OTHER_ROW,
            AppleTranslationFocusMissPolicy.classify(meaning, 1_900L, 5))
        assertEquals(AppleTranslationFocusMissReason.UNVERIFIED_NATIVE_SIBLING,
            AppleTranslationFocusMissPolicy.classify(meaning, 1_900L, null, setOf(4, 5)))
        assertEquals(AppleTranslationFocusMissReason.NO_TIMED_ROW,
            AppleTranslationFocusMissPolicy.classify(meaning, 2_400L, null))
        assertEquals(AppleTranslationFocusMissReason.UNKNOWN_POSITION,
            AppleTranslationFocusMissPolicy.classify(
                listOf(AppleTranslationFocusCandidate(null, 1_000L, 2_400L)), 1_900L, null,
            ))
        assertEquals(AppleTranslationFocusMissReason.PAINT_OWNER_REVOKED,
            AppleTranslationFocusMissPolicy.classify(
                listOf(AppleTranslationFocusCandidate(4, 1_000L, 2_400L, false)),
                1_900L, 4,
            ))
        assertEquals(AppleTranslationFocusMissReason.AMBIGUOUS_TIMED_ROWS,
            AppleTranslationFocusMissPolicy.classify(
                listOf(meaning[0], meaning[0].copy(adapterPosition = 5)),
                1_900L, null,
            ))
        assertNull(AppleTranslationFocusMissPolicy.classify(meaning, 1_900L, 4))
        // A stale unrelated native-active row is not a veto; the verified
        // source clock can still pick the meaning, so this is not a miss.
        assertNull(AppleTranslationFocusMissPolicy.classify(meaning, 1_900L, null, setOf(9)))
    }

    @Test fun focusMissReportsRevokedNativeActivePainterNotLaterUncorroboratedRow() {
        val rows = listOf(
            AppleTranslationFocusCandidate(4, 1_000L, 2_500L, paintOwned = false),
            AppleTranslationFocusCandidate(5, 1_500L, 2_500L, paintOwned = true),
        )
        assertNull(AppleTranslationFocusPolicy.select(rows, setOf(4), 1_800L))
        assertEquals(AppleTranslationFocusMissReason.PAINT_OWNER_REVOKED,
            AppleTranslationFocusMissPolicy.classify(rows, 1_800L, null, setOf(4)))
        // The later row is a valid focus if Apple's active set instead
        // confirms it. The diagnostic must not invent a missing focus.
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, setOf(5), 1_800L))
        assertNull(AppleTranslationFocusMissPolicy.classify(rows, 1_800L, null, setOf(5)))
    }

    @Test fun detachedMeaningPainterParksForSameHolderReattachButRetiresWhenRevoked() {
        assertTrue(AppleTranslationDetachedPulsePolicy.mayPark(
            running = true, stillOwned = true, textIntact = true,
        ))
        assertFalse(AppleTranslationDetachedPulsePolicy.mayPark(
            running = false, stillOwned = true, textIntact = true,
        ))
        assertFalse(AppleTranslationDetachedPulsePolicy.mayPark(
            running = true, stillOwned = false, textIntact = true,
        ))
        assertFalse(AppleTranslationDetachedPulsePolicy.mayPark(
            running = true, stillOwned = true, textIntact = false,
        ))
        // Detachment does not renew the owner. A song/revision change is
        // checked again on reattach through the normal paint owner guard.
        assertFalse(AppleTranslationPaintOwnershipPolicy.canPaint(
            running = true, controlledTextsIntact = true, registered = true,
            acceptedGeneration = 4L, holderGeneration = 4L,
            context = AppleTranslationLineContext("old", "あ", 100L, 200L, "나", 7L),
            presentedSongId = "new", presentedRevision = 8L,
            indexedSongId = "new", indexedRevision = 8L,
        ))
    }

    @Test fun acceptedSeekWakesOnlyAnAttachedMeaningFromTheLiveSongAndRevision() {
        fun eligible(
            requestedSong: String? = "song-a",
            requestedRevision: Long = 7L,
            presentedSong: String? = "song-a",
            presentedRevision: Long = 7L,
            pulseSong: String = "song-a",
            pulseRevision: Long = 7L,
            attached: Boolean = true,
            running: Boolean = true,
        ) = AppleTranslationSeekWakePolicy.shouldWake(
            requestedSong, requestedRevision, presentedSong, presentedRevision,
            pulseSong, pulseRevision, attached, running,
        )

        assertTrue(eligible())
        assertFalse(eligible(requestedSong = null))
        assertFalse(eligible(requestedSong = ""))
        assertFalse(eligible(requestedSong = "song-b"))
        assertFalse(eligible(requestedRevision = 8L))
        assertFalse(eligible(presentedSong = "song-b"))
        assertFalse(eligible(presentedRevision = 8L))
        assertFalse(eligible(pulseSong = "song-b"))
        assertFalse(eligible(pulseRevision = 8L))
        assertFalse(eligible(attached = false))
        assertFalse(eligible(running = false))
    }

    @Test fun recyclerOwnerRecognizedAcrossHostModuleClassLoaders() {
        assertTrue(AppleTranslationRecyclerOwnerPolicy.isRecyclerViewHierarchy(
            listOf("com.apple.music.lyrics.NativeRecycler", "androidx.recyclerview.widget.RecyclerView",
                "android.view.ViewGroup"),
        ))
        assertFalse(AppleTranslationRecyclerOwnerPolicy.isRecyclerViewHierarchy(
            listOf("com.apple.music.lyrics.LineHolder", "android.widget.FrameLayout"),
        ))
    }

    @Test fun actualPlaybackClockRejectsStaleOrFutureNativeActiveRows() {
        val rows = listOf(
            AppleTranslationFocusCandidate(4, 1_000L, 2_100L),
            AppleTranslationFocusCandidate(5, 2_000L, 2_800L),
            AppleTranslationFocusCandidate(7, 3_000L, 3_900L),
        )
        assertEquals(0, AppleTranslationFocusPolicy.select(rows, setOf(5), 1_600L))
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, setOf(5), null))
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, setOf(9), 2_300L))
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, emptySet(), 2_300L))
        assertNull(AppleTranslationFocusPolicy.select(rows, setOf(5), 2_900L))
    }

    @Test fun verifiedNativeRowWithoutMeaningMustDimAnOverlappingOlderMeaning() {
        val meaningRows = listOf(
            AppleTranslationFocusCandidate(4, 1_000L, 2_400L),
        )
        // Apple also timed row 5 [1800,2300), but its translation is blank,
        // so it deliberately has NO foreground painter in meaningRows.
        assertEquals(0, AppleTranslationFocusPolicy.select(meaningRows, setOf(5), 2_000L))
        assertNull(AppleTranslationFocusPolicy.select(
            meaningRows, setOf(5), 2_000L, verifiedNativeActiveRow = 5,
        ))
        assertEquals(0, AppleTranslationFocusPolicy.select(
            meaningRows, setOf(4), 1_600L, verifiedNativeActiveRow = 4,
        ))

        // A lagging native active-position set after an accepted seek is not
        // allowed to veto a later timed meaning. Its expired row 4 window
        // cannot independently confirm a verified native-active row.
        val seekRows = meaningRows + AppleTranslationFocusCandidate(6, 2_500L, 3_300L)
        assertEquals(1, AppleTranslationFocusPolicy.select(
            seekRows, setOf(4), 2_700L, verifiedNativeActiveRow = null,
        ))
        // The native row 5 expires: it is no longer evidence against an
        // overlapping valid meaning in a reverse-seek recovery.
        assertEquals(0, AppleTranslationFocusPolicy.select(
            meaningRows, setOf(5), 2_350L, verifiedNativeActiveRow = null,
        ))
    }

    @Test fun blankMeaningRowVetoRequiresSameAdapterSongRevisionAndNativeClock() {
        val windows = AppleLyricsTimedAdapterWindowIndex()
        val adapter = Any()
        val nextAdapter = Any()
        windows.remember("song", 7L, adapter, 4, 1_000L, 2_400L)
        // Getter records the *source* clock even when its meaning is blank.
        windows.remember("song", 7L, adapter, 5, 1_800L, 2_300L)
        val onlyMeaning = listOf(AppleTranslationFocusCandidate(4, 1_000L, 2_400L))
        val verified = windows.focus("song", 7L, adapter, setOf(4, 5), 2_000L)
        assertEquals(5, verified)
        assertNull(AppleTranslationFocusPolicy.select(
            onlyMeaning, setOf(4, 5), 2_000L, verifiedNativeActiveRow = verified,
        ))
        // No unknown adapter or outgoing revision may be allowed to dim an
        // otherwise correctly timed meaning.
        assertNull(windows.focus("song", 7L, nextAdapter, setOf(5), 2_000L))
        assertNull(windows.focus("song", 8L, adapter, setOf(5), 2_000L))
        assertEquals(0, AppleTranslationFocusPolicy.select(
            onlyMeaning, setOf(4), 2_000L, verifiedNativeActiveRow = null,
        ))
        assertNull(windows.focus("song", 7L, adapter, setOf(5), 2_350L))
    }

    @Test fun unknownSecondNativeActiveRowMustNotPromoteOnlyMeaningOnEqualClock() {
        val windows = AppleLyricsTimedAdapterWindowIndex()
        val adapter = Any()
        windows.remember("song", 2L, adapter, 10, 1_000L, 3_000L)
        windows.remember("song", 2L, adapter, 11, 1_000L, 2_500L)
        val onlyMeaning = listOf(AppleTranslationFocusCandidate(10, 1_000L, 3_000L))
        val overlap = setOf(10, 11)
        val ambiguous = windows.focus("song", 2L, adapter, overlap, 1_500L)
        assertNull(ambiguous)
        assertNull(AppleTranslationFocusPolicy.select(
            onlyMeaning, overlap, 1_500L, verifiedNativeActiveRow = ambiguous,
        ))
        // A seek can leave *every* host active position stale. Neither is a
        // corroborating current painter, so do not suppress a newer verified
        // meaning whose own timed source interval already matches playback.
        assertEquals(0, AppleTranslationFocusPolicy.select(
            onlyMeaning, setOf(3, 4), 1_500L,
        ))
        // Host's sole active native row is enough to corroborate that painter.
        assertEquals(0, AppleTranslationFocusPolicy.select(
            onlyMeaning, setOf(10), 1_500L,
        ))
        // After 11's genuine window ends, the clock itself uniquely resolves 10.
        assertEquals(10, windows.focus("song", 2L, adapter, overlap, 2_700L))
        assertEquals(0, AppleTranslationFocusPolicy.select(
            onlyMeaning, overlap, 2_700L, verifiedNativeActiveRow = 10,
        ))
    }

    @Test fun verifiedNativeSourceClockOutranksCompetingMeaningBeginTime() {
        val meanings = listOf(
            AppleTranslationFocusCandidate(10, 1_000L, 3_000L),
            AppleTranslationFocusCandidate(11, 1_900L, 2_700L),
        )
        // If the actual source holder clock proves row 10, a different
        // translated candidate's later begin cannot steal its highlight.
        assertEquals(0, AppleTranslationFocusPolicy.select(
            meanings, setOf(10, 11), 2_000L, verifiedNativeActiveRow = 10,
        ))
        assertEquals(1, AppleTranslationFocusPolicy.select(
            meanings, setOf(10, 11), 2_000L, verifiedNativeActiveRow = 11,
        ))
        assertEquals(1, AppleTranslationFocusPolicy.select(
            meanings, setOf(10, 11), 2_000L, verifiedNativeActiveRow = null,
        ))
        // Distinct painter instances claiming one native row stay ambiguous.
        assertNull(AppleTranslationFocusPolicy.select(
            meanings + AppleTranslationFocusCandidate(10, 1_000L, 3_000L),
            setOf(10, 11), 2_000L, verifiedNativeActiveRow = 10,
        ))
    }

    @Test fun legacyMeaningActiveRowHelperMustAlsoRejectEqualStartTies() {
        val tied = listOf(
            AppleTranslationLineContext("song", "A", 1_000L, 3_000L, "meaning A", 1L),
            AppleTranslationLineContext("song", "B", 1_000L, 2_500L, "meaning B", 1L),
        )
        assertNull(AppleNativeTranslationHighlightPolicy.activeRowIndex(tied, 1_500L))
        assertEquals(0, AppleNativeTranslationHighlightPolicy.activeRowIndex(tied, 2_700L))
    }

    @Test fun twoNativeActiveRowsHaveOnlyOneMeaningMatchedToSourceClock() {
        val rows = listOf(
            AppleTranslationFocusCandidate(4, 1_000L, 2_100L),
            AppleTranslationFocusCandidate(5, 2_000L, 2_800L),
        )
        assertEquals(0, AppleTranslationFocusPolicy.select(rows, setOf(4, 5), 1_950L))
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, setOf(4, 5), 2_250L))
        // A truly untranslated native sibling is different from a future
        // candidate that already has a valid, separately timed meaning.
        assertNull(AppleTranslationFocusPolicy.select(rows.take(1), setOf(4, 5), 1_950L))
        assertNull(AppleTranslationFocusPolicy.select(rows, setOf(4, 5), null))
        assertEquals(0, AppleTranslationFocusPolicy.select(rows, null, 1_950L))
        assertNull(AppleTranslationFocusPolicy.select(rows, null, null))
    }

    @Test fun noClockCannotChooseSoleMeaningWhenOtherNativeSourceIsActive() {
        val onlyMeaning = listOf(AppleTranslationFocusCandidate(4, 1_000L, 2_100L))
        // Both source holders are active, but only 4 has a Korean painter.
        // Without a player clock that is not proof that 4 is being sung.
        assertNull(AppleTranslationFocusPolicy.select(onlyMeaning, setOf(4, 5), null))
        assertEquals(0, AppleTranslationFocusPolicy.select(onlyMeaning, setOf(4), null))
        assertNull(AppleTranslationFocusPolicy.select(onlyMeaning, emptySet(), null))
        // The clock proves that row 4's translation is timed, but cannot
        // rule out the second native source row whose meaning is absent.
        assertNull(AppleTranslationFocusPolicy.select(onlyMeaning, setOf(4, 5), 1_500L))
        // Independently verified source-row ownership resolves that ambiguity.
        assertEquals(0, AppleTranslationFocusPolicy.select(
            onlyMeaning, setOf(4, 5), 1_500L, verifiedNativeActiveRow = 4,
        ))
    }

    @Test fun seekImmediatelyMovesMeaningEvenBeforeHostActiveSetRefreshes() {
        val rows = listOf(
            AppleTranslationFocusCandidate(11, 1_000L, 1_800L),
            AppleTranslationFocusCandidate(12, 2_000L, 2_800L),
        )
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, setOf(11), 2_100L))
        assertEquals(0, AppleTranslationFocusPolicy.select(rows, setOf(12), 1_100L))
        assertEquals(0, AppleTranslationFocusPolicy.select(rows, emptySet(), 1_100L))
        assertEquals(0, AppleTranslationFocusPolicy.select(rows, setOf(11), 1_100L))
    }

    @Test fun nativeFocusBreaksTieOnlyForTrulyOverlappingTimedRows() {
        val rows = listOf(
            AppleTranslationFocusCandidate(11, 1_000L, 2_200L),
            AppleTranslationFocusCandidate(12, 2_000L, 2_800L),
        )
        assertEquals(0, AppleTranslationFocusPolicy.select(rows, setOf(11), 2_100L))
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, setOf(12), 2_100L))
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, emptySet(), 2_100L))
        assertNull(AppleTranslationFocusPolicy.select(rows, emptySet(), null))
    }

    @Test fun identicalTimedMeaningStartsNeedUniqueNativeCorroboration() {
        val tied = listOf(
            AppleTranslationFocusCandidate(4, 1_000L, 2_500L),
            AppleTranslationFocusCandidate(5, 1_000L, 2_500L),
        )
        // Neither the clock nor a multi-active host set identifies which
        // duplicate row owns the currently spoken Korean meaning.
        assertNull(AppleTranslationFocusPolicy.select(tied, null, 1_500L))
        assertNull(AppleTranslationFocusPolicy.select(tied, setOf(4, 5), 1_500L))
        assertNull(AppleTranslationFocusPolicy.select(tied, emptySet(), 1_500L))
        // A single corroborating native row is evidence, not an ordinal guess.
        assertEquals(0, AppleTranslationFocusPolicy.select(tied, setOf(4), 1_500L))
        assertEquals(1, AppleTranslationFocusPolicy.select(tied, setOf(5), 1_500L))
        // A genuinely later interval still wins over the unresolved earlier tie.
        assertEquals(2, AppleTranslationFocusPolicy.select(
            tied + AppleTranslationFocusCandidate(6, 1_200L, 2_500L),
            null, 1_500L,
        ))
    }

    @Test fun revokedHolderPaintGenerationCannotStealAnotherMeaningFocus() {
        val rows = listOf(
            // This holder is still attached with the old text but its native
            // rebind incremented the generation: its foreground cannot draw.
            AppleTranslationFocusCandidate(4, 1_000L, 2_500L, paintOwned = false),
            AppleTranslationFocusCandidate(5, 1_000L, 2_500L, paintOwned = true),
        )
        // The revoked row cannot paint, but its identical clock still makes
        // the current lyric ambiguous unless native focus proves row 5.
        assertNull(AppleTranslationFocusPolicy.select(rows, setOf(4), 1_500L))
        assertNull(AppleTranslationFocusPolicy.select(rows, null, 1_500L))
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, setOf(5), 1_500L))
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, setOf(5), null))
        assertNull(AppleTranslationFocusPolicy.select(
            rows.map { it.copy(paintOwned = false) }, setOf(4), 1_500L,
        ))
        // With a genuinely later, non-overlapping native clock, a stale
        // active-position set must not veto the verified new owner.
        val distinct = listOf(
            rows[0].copy(endMs = 1_800L),
            rows[1].copy(beginMs = 2_000L),
        )
        assertEquals(1, AppleTranslationFocusPolicy.select(distinct, setOf(4), 2_200L))
        // A later revoked candidate must not cause an older owned meaning
        // to light up as if it were the newest native source line.
        assertNull(AppleTranslationFocusPolicy.select(
            listOf(
                rows[1].copy(beginMs = 1_000L),
                rows[0].copy(beginMs = 1_200L),
            ), null, 1_500L,
        ))
    }

    @Test fun clockExactEndAndPrestartCannotBorrowAHostStaleFocus() {
        val rows = listOf(AppleTranslationFocusCandidate(4, 0L, 500L))
        assertEquals(0, AppleTranslationFocusPolicy.select(rows, setOf(4), 0L))
        assertEquals(0, AppleTranslationFocusPolicy.select(rows, setOf(4), 499L))
        assertNull(AppleTranslationFocusPolicy.select(rows, setOf(4), 500L))
        assertNull(AppleTranslationFocusPolicy.select(rows, setOf(4), -1L))
    }

    @Test fun unknownHolderPositionCannotBorrowOtherNativeLineHighlight() {
        val rows = listOf(
            AppleTranslationFocusCandidate(null, 1_000L, 2_100L),
            AppleTranslationFocusCandidate(5, 2_000L, 2_800L),
        )
        assertEquals(1, AppleTranslationFocusPolicy.select(rows, setOf(5), 2_200L))
        assertNull(AppleTranslationFocusPolicy.select(rows, setOf(4), 1_300L))
    }

    @Test fun activeKoreanTranslationHasExactlyOneVisiblePaintOwner() {
        val owners = AppleNativeTranslationHighlightPolicy.paintOwners(
            lineActive = true,
            foregroundReady = true,
        )
        assertFalse(owners.nativeVisible)
        assertTrue(owners.foregroundVisible)
        assertEquals(AppleTranslationTone.ACTIVE, owners.tone)
    }

    @Test fun unavailableForegroundNeverHidesNativeMeaning() {
        val owners = AppleNativeTranslationHighlightPolicy.paintOwners(
            lineActive = true,
            foregroundReady = false,
        )
        assertTrue(owners.nativeVisible)
        assertFalse(owners.foregroundVisible)
    }

    @Test fun `every wrapped meaning fragment must be drawable before native alpha is hidden`() {
        fun ready(
            attached: Boolean = true,
            shown: Boolean = true,
            width: Int = 100,
            height: Int = 24,
            lineCount: Int = 1,
            transformSupported: Boolean = true,
        ) = AppleNativeTranslationHighlightPolicy.canPaintMeaningFragment(
            attached, shown, width, height, lineCount, transformSupported,
        )

        assertTrue(ready())
        assertTrue(ready(lineCount = 3)) // legitimate wrapped meaning
        assertFalse(ready(attached = false)) // recycled/temporarily detached
        assertFalse(ready(shown = false)) // a hidden native Flex sibling
        assertFalse(ready(width = 0))
        assertFalse(ready(height = 0))
        assertFalse(ready(lineCount = 0)) // not laid out despite nonzero size
        assertFalse(ready(transformSupported = false)) // scaled/rotated native Flex

        val fragments = listOf(ready(), ready(shown = false), ready())
        assertFalse(fragments.all { it })
        val owners = AppleNativeTranslationHighlightPolicy.paintOwners(
            lineActive = true, foregroundReady = fragments.all { it },
        )
        assertTrue(owners.nativeVisible)
        assertFalse(owners.foregroundVisible)
    }

    @Test fun inactiveKoreanTranslationKeepsOneMutedOverlayWithoutPainterFlash() {
        val owners = AppleNativeTranslationHighlightPolicy.paintOwners(
            lineActive = false,
            foregroundReady = true,
        )
        assertFalse(owners.nativeVisible)
        assertTrue(owners.foregroundVisible)
        assertEquals(AppleTranslationTone.MUTED, owners.tone)
    }

    @Test fun inactiveMeaningFallsBackToNativeWhenOverlayIsUnavailable() {
        val owners = AppleNativeTranslationHighlightPolicy.paintOwners(
            lineActive = false,
            foregroundReady = false,
        )
        assertTrue(owners.nativeVisible)
        assertFalse(owners.foregroundVisible)
        assertEquals(AppleTranslationTone.MUTED, owners.tone)
    }

    @Test fun unchangedRebindKeepsPulseButNewSourceOrRecycledTextDoesNot() {
        val existing = AppleTranslationLineContext("song", "駄目", 1000L, 1900L, "안 돼", 2L)
        assertTrue(AppleNativeTranslationHighlightPolicy.canReusePulse(
            existing, existing.copy(), sameViews = true, controlledTextsIntact = true,
        ))
        assertFalse(AppleNativeTranslationHighlightPolicy.canReusePulse(
            existing, existing.copy(beginMs = 2000L),
            sameViews = true, controlledTextsIntact = true,
        ))
        assertFalse(AppleNativeTranslationHighlightPolicy.canReusePulse(
            existing, existing.copy(revision = 3L),
            sameViews = true, controlledTextsIntact = true,
        ))
        assertFalse(AppleNativeTranslationHighlightPolicy.canReusePulse(
            existing, existing.copy(), sameViews = false, controlledTextsIntact = true,
        ))
        assertFalse(AppleNativeTranslationHighlightPolicy.canReusePulse(
            existing, existing.copy(), sameViews = true, controlledTextsIntact = false,
        ))
    }

    @Test fun pendingMeaningCannotSurviveARebindToAnotherLyricInTheSameSong() {
        val first = AppleTranslationLineContext(
            "song", "君の名は", 1_000L, 2_000L, "너의 이름은", 7L,
        )
        val unchangedCells = listOf("君", "の", "名は")
        val adapter = Any()
        val policy = AppleNativeTranslationHighlightPolicy

        // A redundant bind of the same source/adapter row may retain the
        // painter while Apple's native translation getter catches up.
        assertTrue(policy.mayKeepPendingPainter(
            first, 12, "song", 7L, 12, unchangedCells, adapter, adapter,
        ))
        assertTrue(policy.mayKeepPendingPainter(
            first, 12, "song", 7L, 12, emptyList(), adapter, adapter,
        ))
        assertTrue(policy.mayKeepPendingPainter(
            first, 12, "song", 7L, 12, listOf("", ""), adapter, adapter,
        ))

        // A recycled holder can still display the *old* TextView text for a
        // moment. Equal song/revision and intact text are not enough: the
        // native adapter row is a different lyric, even in a repeated chorus.
        assertFalse(policy.mayKeepPendingPainter(
            first, 12, "song", 7L, 13, unchangedCells, adapter, adapter,
        ))
        assertFalse(policy.mayKeepPendingPainter(
            first, 12, "song", 7L, 12, listOf("別", "の", "歌", "다른 노래"),
            adapter, adapter,
        ))
        // The native observer supplies only song_lyrics_word cells. A Latin
        // continuation is still original text, not proof of a Korean meaning.
        assertFalse(policy.mayKeepPendingPainter(
            first, 12, "song", 7L, 12, unchangedCells + "LOVE", adapter, adapter,
        ))
        assertFalse(policy.mayKeepPendingPainter(
            first, 12, "song", 7L, null, unchangedCells, adapter, adapter,
        ))
        assertFalse(policy.mayKeepPendingPainter(
            first, -1, "song", 7L, -1, unchangedCells, adapter, adapter,
        ))
        assertFalse(policy.mayKeepPendingPainter(
            first, 12, "other song", 7L, 12, unchangedCells, adapter, adapter,
        ))
        assertFalse(policy.mayKeepPendingPainter(
            first, 12, "song", 8L, 12, unchangedCells, adapter, adapter,
        ))
        assertFalse(policy.mayKeepPendingPainter(
            first, 12, "song", 7L, 12, unchangedCells, adapter, Any(),
        ))
    }

    @Test fun adapterOwnedFallbackCannotCrossAnotherNativePresentation() {
        // A host adapter may override equals/hashCode; row ownership must
        // use object identity, not equals or a shared adapter row integer.
        class EqualAdapter {
            override fun equals(other: Any?): Boolean = other is EqualAdapter
            override fun hashCode(): Int = 1
        }
        val firstAdapter = EqualAdapter()
        val secondAdapter = EqualAdapter()
        val first = AppleTranslationLineContext(
            "song", "同じ歌詞", 1_000L, 2_000L, "같은 가사", 7L,
        )
        val repeated = first.copy(beginMs = 10_000L, endMs = 11_000L)
        val index = AppleTranslationOccurrenceIndex()
        val cells = listOf("同じ", "歌詞")
        index.remember(first, firstAdapter, 12)

        assertEquals(first, index.verifiedFallback("song", 7L, firstAdapter, 12, cells))
        assertNull(index.verifiedFallback("song", 7L, secondAdapter, 12, cells))
        assertNull(index.verifiedFallback("song", 7L, null, 12, cells))
        index.remember(repeated, secondAdapter, 12)
        assertEquals(repeated, index.verifiedFallback("song", 7L, secondAdapter, 12, cells))
        assertEquals(first, index.verifiedFallback("song", 7L, firstAdapter, 12, cells))
        index.remember(first.copy(revision = 8L), firstAdapter, 12)
        assertNull(index.verifiedFallback("song", 8L, secondAdapter, 12, cells))
    }

    @Test fun unboundMeaningProbeCannotReplaceTheLiveTranslationOccurrenceIndex() {
        val index = AppleTranslationOccurrenceIndex()
        val adapter = Any()
        val first = AppleTranslationLineContext(
            "song", "同じ歌詞", 1_000L, 2_000L, "같은 가사", 7L,
        )
        val next = first.copy(songId = "next", revision = 8L)
        index.remember(first, adapter, 12)
        index.remember(next, null, 12)
        index.remember(next, adapter, null)
        index.remember(next, adapter, -1)
        assertEquals("song", index.indexedSongId)
        assertEquals(7L, index.indexedRevision)
        assertEquals(first, index.verifiedFallback(
            "song", 7L, adapter, 12, listOf("同じ", "歌詞"),
        ))

        index.remember(next, adapter, 12)
        assertEquals("next", index.indexedSongId)
        assertEquals(8L, index.indexedRevision)
        assertNull(index.verifiedFallback(
            "song", 7L, adapter, 12, listOf("同じ", "歌詞"),
        ))
    }

    @Test fun directlyBoundMeaningHolderStillAdvancesPresentationWithoutAdapterRow() {
        val index = AppleTranslationOccurrenceIndex()
        val adapter = Any()
        val first = AppleTranslationLineContext(
            "song", "君の名は", 1_000L, 2_000L, "너의 이름은", 7L,
        )
        val next = first.copy(songId = "next", revision = 8L)
        index.remember(first, adapter, 12)
        // A genuine holder's native getter may lack an adapter-row context.
        // Its exact meaning binding still owns the current presentation,
        // although it must never create an unverified adapter-row mapping.
        index.remember(next, null, null, directHolderBound = true)
        assertEquals("next", index.indexedSongId)
        assertEquals(8L, index.indexedRevision)
        assertNull(index.verifiedFallback(
            "song", 7L, adapter, 12, listOf("君", "の", "名は"),
        ))
        assertNull(index.verifiedFallback(
            "next", 8L, adapter, 12, listOf("君", "の", "名は"),
        ))
    }

    @Test fun sourceComparisonUsesDisplayedGlyphsAndIgnoresOpaqueChildren() {
        val policy = AppleNativeTranslationHighlightPolicy
        val adapter = Any()
        val raw = AppleTranslationLineContext(
            "song", "愛", 1_000L, 2_000L, "사랑", 7L,
        )
        // Native raw line text is traditional, while supported Simplified
        // view-getter conversion displays the dictionary-proven glyph 爱.
        assertFalse(policy.sourceCellsMatchExactly("愛", listOf("爱")))
        assertTrue(policy.sourceCellsMatchExactly("愛", listOf("爱"), "爱"))
        assertTrue(policy.mayKeepPendingPainter(
            raw, 2, "song", 7L, 2, listOf("爱"), adapter, adapter, "爱",
        ))
        val index = AppleTranslationOccurrenceIndex()
        index.remember(raw, adapter, 2)
        assertNull(index.verifiedFallback("song", 7L, adapter, 2, listOf("爱")))
        assertEquals(raw, index.verifiedFallback(
            "song", 7L, adapter, 2, listOf("爱"),
            displaySource = { if (it.sourceText == "愛") "爱" else it.sourceText },
        ))
        assertFalse(policy.sourceCellsMatchExactly("愛", listOf(""), "爱"))
        assertFalse(policy.sourceCellsMatchExactly("君", listOf("君", "LOVE")))
        assertFalse(policy.sourceCellsHaveReadableText(listOf("", "", "")))
        assertTrue(policy.sourceCellsHaveReadableText(listOf("", "君", "")))
    }

    @Test fun displayedSourceRespectsNativeWordSplitsNotWholeLinePhraseConversion() {
        val policy = AppleNativeTranslationHighlightPolicy
        val nativeWords = listOf("反", "覆", "愛")
        val displayed = policy.displayedNativeWordSource(
            originalLine = "反覆愛",
            rawWords = nativeWords,
            displayWord = { if (it == "愛") "爱" else it },
        )
        // Dictionary converts the whole phrase 反覆 -> 反复, but separate
        // word getters do not; the expected TextView cells are 反, 覆, 爱.
        assertEquals("反覆爱", displayed)
        assertTrue(policy.sourceCellsMatchExactly(
            "反覆愛", listOf("反", "覆", "爱"), displayed!!,
        ))
        assertFalse(policy.sourceCellsMatchExactly(
            "反覆愛", listOf("反", "覆", "爱"), "反复爱",
        ))
        assertNull(policy.displayedNativeWordSource(
            originalLine = "反覆愛", rawWords = listOf("反", "愛"),
            displayWord = { it },
        ))
    }

    @Test fun fallbackIsNeverPromotedIntoActualHolderGetterAcrossSourceRetry() {
        val holder = Any()
        val adapter = Any()
        val contexts = AppleTranslationLineContextStore()
        val index = AppleTranslationOccurrenceIndex()
        val resolver = AppleTranslationContextResolver(contexts, index)
        val first = AppleTranslationLineContext("song", "最初", 1_000, 2_000, "나", 7)
        val second = AppleTranslationLineContext("song", "次", 3_000, 4_000, "나는", 7)
        index.remember(first, adapter, 12)

        // Bind #1 sees old native cells A: source-cache fallback is allowed,
        // but it MUST NOT mutate holder getter provenance as layout retries.
        assertEquals(first, resolver.resolve(
            holder, "song", 7L, adapter, 12, listOf("最初"),
        ))
        assertNull(contexts.forHolder(holder))
        // Native source changes to B before translation cells are ready.
        assertNull(resolver.resolve(holder, "song", 7L, adapter, 12, listOf("次")))
        index.remember(second, adapter, 12)
        assertEquals(second, resolver.resolve(
            holder, "song", 7L, adapter, 12, listOf("次"),
        ))
        assertNull(contexts.forHolder(holder))
        // The actual native getter is the only actor permitted to remember.
        contexts.remember(holder, second)
        assertEquals(second, resolver.resolve(holder, "song", 7L, adapter, 12, emptyList()))
    }

    @Test fun staleHolderGetterCannotMaskVerifiedCurrentRevisionOccurrence() {
        val holder = Any()
        val adapter = Any()
        val contexts = AppleTranslationLineContextStore()
        val index = AppleTranslationOccurrenceIndex()
        val resolver = AppleTranslationContextResolver(contexts, index)
        val old = AppleTranslationLineContext(
            "song", "古い", 1_000L, 2_000L, "옛 가사", 4L,
        )
        val current = AppleTranslationLineContext(
            "song", "新しい", 3_000L, 4_000L, "새 가사", 5L,
        )
        contexts.remember(holder, old)
        index.remember(current, adapter, 8)

        // A missed holder-start callback may leave the outgoing getter cache
        // in place. It must not preempt a current scoped occurrence whose
        // native row and source have both been independently corroborated.
        assertSame(current, resolver.resolve(
            holder, "song", 5L, adapter, 8, listOf("新しい"),
        ))
        // Without source proof or the correct adapter row, fail closed.
        assertNull(resolver.resolve(
            holder, "song", 5L, adapter, 8, listOf("別の"),
        ))
        assertNull(resolver.resolve(
            holder, "song", 5L, adapter, 9, listOf("新しい"),
        ))
        // A genuine current holder getter remains the authoritative owner.
        contexts.remember(holder, current)
        assertSame(current, resolver.resolve(
            holder, "song", 5L, adapter, 8, emptyList(),
        ))
    }

    @Test fun staleHolderGetterWithinSameRevisionCannotMaskDifferentNativeSourceRow() {
        val holder = Any()
        val adapter = Any()
        val contexts = AppleTranslationLineContextStore()
        val index = AppleTranslationOccurrenceIndex()
        val resolver = AppleTranslationContextResolver(contexts, index)
        val old = AppleTranslationLineContext(
            "song", "前", 1_000L, 2_000L, "앞", 8L,
        )
        val current = AppleTranslationLineContext(
            "song", "後", 2_000L, 3_000L, "뒤", 8L,
        )
        contexts.remember(holder, old)
        index.remember(current, adapter, 14)
        assertSame(current, resolver.resolve(
            holder, "song", 8L, adapter, 14, listOf("後"),
        ))
        // Neither matching song/revision alone nor a different adapter row
        // proves the old getter still owns the newly rebound source cell.
        assertNull(resolver.resolve(
            holder, "song", 8L, adapter, 15, listOf("後"),
        ))
        assertSame(old, resolver.resolve(
            holder, "song", 8L, adapter, 14, listOf("前"),
        ))
        // Before native source words appear, a real direct getter remains the
        // only available evidence and is still safe to *consider* at bind.
        assertSame(old, resolver.resolve(
            holder, "song", 8L, adapter, 14, emptyList(),
        ))
    }

    @Test fun unscopedMeaningGetterCannotOverrideVerifiedRepeatedChorusClock() {
        val holder = Any()
        val adapter = Any()
        val contexts = AppleTranslationLineContextStore()
        val index = AppleTranslationOccurrenceIndex()
        val resolver = AppleTranslationContextResolver(contexts, index)
        val first = AppleTranslationLineContext(
            "song", "君の名は", 1_000L, 2_000L, "너의 이름은", 9L,
        )
        val later = first.copy(beginMs = 20_000L, endMs = 21_000L)
        contexts.remember(holder, first)
        index.remember(later, adapter, 13)
        assertSame(later, resolver.resolve(
            holder, "song", 9L, adapter, 13, listOf("君の名は"),
        ))
        // Before readable cells arrive, do not manufacture adapter proof.
        assertSame(first, resolver.resolve(
            holder, "song", 9L, adapter, 13, emptyList(),
        ))
        // A current getter explicitly tied to this exact row retains priority.
        contexts.remember(holder, first, adapter, 13)
        assertSame(first, resolver.resolve(
            holder, "song", 9L, adapter, 13, listOf("君の名は"),
        ))
    }

    @Test fun reusedHolderWithIdenticalChorusTextMustNotBorrowOlderRowClock() {
        val holder = Any()
        val adapter = Any()
        val otherAdapter = Any()
        val contexts = AppleTranslationLineContextStore()
        val index = AppleTranslationOccurrenceIndex()
        val resolver = AppleTranslationContextResolver(contexts, index)
        val repeatedText = "君の名は"
        val first = AppleTranslationLineContext(
            "song", repeatedText, 1_000L, 2_000L, "너의 이름은", 9L,
        )
        val chorus = first.copy(beginMs = 20_000L, endMs = 21_000L)
        contexts.remember(holder, first, adapterOwner = adapter, adapterPosition = 12)
        index.remember(first, adapter, 12)
        index.remember(chorus, adapter, 13)

        assertSame(first, resolver.resolve(
            holder, "song", 9L, adapter, 12, listOf(repeatedText),
        ))
        assertSame(chorus, resolver.resolve(
            holder, "song", 9L, adapter, 13, listOf(repeatedText),
        ))
        assertNull(resolver.resolve(
            holder, "song", 9L, otherAdapter, 13, listOf(repeatedText),
        ))
        assertNull(resolver.resolve(
            holder, "song", 9L, adapter, 14, listOf(repeatedText),
        ))
    }

    @Test fun longLyricsKeepRecentBoundMeaningOccurrencesInsteadOfClearingWholeIndex() {
        val adapter = Any()
        val index = AppleTranslationOccurrenceIndex()
        for (position in 0..513) {
            index.remember(AppleTranslationLineContext(
                "long", "line$position", position * 1_000L,
                position * 1_000L + 900L, "meaning$position", 3L,
            ), adapter, position)
        }
        assertNull(index.verifiedFallback("long", 3L, adapter, 0, listOf("line0")))
        assertNull(index.verifiedFallback("long", 3L, adapter, 1, listOf("line1")))
        assertEquals("meaning2", index.verifiedFallback(
            "long", 3L, adapter, 2, listOf("line2"),
        )?.translation)
        assertEquals("meaning512", index.verifiedFallback(
            "long", 3L, adapter, 512, listOf("line512"),
        )?.translation)
        assertEquals("meaning513", index.verifiedFallback(
            "long", 3L, adapter, 513, listOf("line513"),
        )?.translation)
    }

    @Test fun cachedSourceWithoutTheSameVerifiedAdapterRowNeverOwnsAnotherMeaning() {
        val first = AppleTranslationLineContext(
            "song", "君の名は", 1_000L, 2_000L, "너의 이름은", 7L,
        )
        val repeated = first.copy(beginMs = 20_000L, endMs = 21_000L)
        val byPosition = mapOf(12 to first, 13 to repeated)
        val cells = listOf("君", "の", "名は")
        val policy = AppleNativeTranslationHighlightPolicy

        assertEquals(first, policy.verifiedFallbackContext(
            byPosition, "song", 7L, "song", 7L, 12, cells,
        ))
        assertEquals(repeated, policy.verifiedFallbackContext(
            byPosition, "song", 7L, "song", 7L, 13, cells,
        ))
        // If 13 has never supplied its timed native getter, a cached 12
        // cannot be reused merely because its Japanese cells are identical.
        assertNull(policy.verifiedFallbackContext(
            mapOf(12 to first), "song", 7L, "song", 7L, 13, cells,
        ))
        assertNull(policy.verifiedFallbackContext(
            byPosition, "song", 7L, "song", 7L, null, cells,
        ))
        assertNull(policy.verifiedFallbackContext(
            byPosition, "song", 7L, "song", 7L, -1, cells,
        ))
        assertNull(policy.verifiedFallbackContext(
            byPosition, "song", 7L, "song", 7L, 12, cells + "LOVE",
        ))
        assertNull(policy.verifiedFallbackContext(
            byPosition, "song", 7L, "song", 8L, 12, cells,
        ))
        assertNull(policy.verifiedFallbackContext(
            byPosition, "song", 7L, "other", 7L, 12, cells,
        ))
    }

    @Test fun changedTranslationContextMustDropPendingPainterEvenOnLayoutRetry() {
        val first = AppleTranslationLineContext(
            "song", "最初", 1_000L, 2_000L, "처음", 7L,
        )
        val second = first.copy(sourceText = "次", beginMs = 2_000L,
            endMs = 3_000L, translation = "다음")
        val adapter = Any()
        val policy = AppleNativeTranslationHighlightPolicy

        assertTrue(policy.mustStopPendingForContext(
            first, second, 12, "song", 7L, 12, listOf("最初"), adapter, adapter,
        ))
        assertFalse(policy.mustStopPendingForContext(
            first, first.copy(), 12, "song", 7L, 12, listOf("最初"), adapter, adapter,
        ))
        assertTrue(policy.mustStopPendingForContext(
            first, first, 12, "song", 7L, 13, listOf("最初"), adapter, adapter,
        ))
        assertTrue(policy.mustStopPendingForContext(
            first, first, 12, "song", 7L, 12, listOf("次"), adapter, adapter,
        ))
    }

    @Test fun holderBindStartDefersPainterDisposalUntilNewContextIsKnown() {
        val lifecycle = AppleTranslationBindingLifecycle()
        val existing = AppleTranslationLineContext("song", "最初", 1000, 2000, "처음", 4)
        lifecycle.painterInstalled(existing)
        val first = lifecycle.beginHolderBind()
        assertTrue(lifecycle.hasPendingPainter())
        assertEquals(AppleTranslationBindResult.REUSE, lifecycle.completeHolderBind(
            first, existing.copy(), sameViews = true, controlledTextsIntact = true,
        ))
        val second = lifecycle.beginHolderBind()
        assertTrue(lifecycle.hasPendingPainter())
        assertEquals(AppleTranslationBindResult.REUSE, lifecycle.completeHolderBind(
            second, existing.copy(), sameViews = true, controlledTextsIntact = true,
        ))
        val third = lifecycle.beginHolderBind()
        assertEquals(AppleTranslationBindResult.REPLACE, lifecycle.completeHolderBind(
            third, existing.copy(sourceText = "次", beginMs = 2000, endMs = 3000),
            sameViews = true, controlledTextsIntact = true,
        ))
        assertFalse(lifecycle.hasPendingPainter())
    }

    @Test fun oneSelectedKoreanMeaningAtBoundaryOverlapGapAndSeek() {
        val first = AppleTranslationLineContext("song", "one", 1000, 2100, "첫째", 1)
        val next = AppleTranslationLineContext("song", "two", 2000, 2800, "둘째", 1)
        val third = AppleTranslationLineContext("song", "three", 3000, 3900, "셋째", 1)
        val rows = listOf(first, next, third)
        assertEquals(0, AppleNativeTranslationHighlightPolicy.activeRowIndex(rows, 1999L))
        assertEquals(1, AppleNativeTranslationHighlightPolicy.activeRowIndex(rows, 2000L))
        assertEquals(1, AppleNativeTranslationHighlightPolicy.activeRowIndex(rows, 2099L))
        assertNull(AppleNativeTranslationHighlightPolicy.activeRowIndex(rows, 2900L))
        assertEquals(2, AppleNativeTranslationHighlightPolicy.activeRowIndex(rows, 3100L))
        assertEquals(0, AppleNativeTranslationHighlightPolicy.activeRowIndex(rows, 1200L))
        assertNull(AppleNativeTranslationHighlightPolicy.activeRowIndex(rows, null))
    }

    @Test fun painterOnlyOverridesEligibleKoreanMeaningTarget() {
        assertTrue(AppleNativeTranslationHighlightPolicy.eligibleKoreanMeaning(
            translationVisible = true, koreanTargetSelected = true,
        ))
        assertFalse(AppleNativeTranslationHighlightPolicy.eligibleKoreanMeaning(
            translationVisible = true, koreanTargetSelected = false,
        ))
        assertFalse(AppleNativeTranslationHighlightPolicy.eligibleKoreanMeaning(
            translationVisible = false, koreanTargetSelected = true,
        ))
    }

    @Test fun delayedMeaningBindMustRecheckLiveToggleAndTargetLanguage() {
        val policy = AppleNativeTranslationHighlightPolicy
        assertTrue(policy.mayRunQueuedMeaningBind(
            originallyEnabled = true, translationVisibleNow = true,
            koreanTargetSelectedNow = true,
        ))
        assertFalse(policy.mayRunQueuedMeaningBind(
            originallyEnabled = true, translationVisibleNow = false,
            koreanTargetSelectedNow = true,
        ))
        assertFalse(policy.mayRunQueuedMeaningBind(
            originallyEnabled = true, translationVisibleNow = true,
            koreanTargetSelectedNow = false,
        ))
        // A request made while hidden may not later self-enable without a
        // fresh, current bind even if the listener toggles it on meanwhile.
        assertFalse(policy.mayRunQueuedMeaningBind(
            originallyEnabled = false, translationVisibleNow = true,
            koreanTargetSelectedNow = true,
        ))
    }

    @Test fun installedMeaningPaintMustObserveCurrentToggleAfterBind() {
        val policy = AppleNativeTranslationHighlightPolicy
        assertTrue(policy.mayPaintInstalledMeaning(
            verifiedOwner = true, meaningEligibleNow = true,
        ))
        // A previously installed Pulse may still be attached when the host
        // refuses a full RecyclerView rebind while computing its layout.
        assertFalse(policy.mayPaintInstalledMeaning(
            verifiedOwner = true, meaningEligibleNow = false,
        ))
        assertFalse(policy.mayPaintInstalledMeaning(
            verifiedOwner = false, meaningEligibleNow = true,
        ))
    }

    @Test fun brokenPreferenceObservationFailsClosedWithoutCrashingForegroundDraw() {
        val policy = AppleNativeTranslationHighlightPolicy
        assertTrue(policy.safeCurrentMeaningEligibility { true })
        assertFalse(policy.safeCurrentMeaningEligibility { false })
        assertFalse(policy.safeCurrentMeaningEligibility {
            error("Malformed preference state")
        })
    }

    @Test fun repeatedViewBindingRetainsTheSameTranslationClockUntilHolderRecycles() {
        val holder = Any()
        val context = AppleTranslationLineContext("song", "駄目", 1000, 1900, "안 돼", 2)
        val store = AppleTranslationLineContextStore()
        store.remember(holder, context)
        assertSame(context, store.forHolder(holder))
        assertSame(context, store.forHolder(holder))
        store.clear(holder)
        assertNull(store.forHolder(holder))
    }

    @Test fun recycledTranslationViewCannotRestoreOrRecolorAnUnrelatedLyric() {
        val controlledText: CharSequence = StringBuilder("안 돼")
        assertTrue(AppleNativeTranslationHighlightPolicy.isStillBound(
            controlledText, controlledText, controlledText.toString(),
        ))
        assertFalse(AppleNativeTranslationHighlightPolicy.isStillBound(
            controlledText, StringBuilder("다음 가사"), controlledText.toString(),
        ))
    }

    @Test fun inPlaceNativeMeaningTextMutationCannotBorrowOldPaintOwner() {
        // A Spanned/Spannable text object can change its characters without
        // TextView.setText assigning a different CharSequence identity.
        // The old strict-object-identity check would incorrectly accept it.
        val mutableText = StringBuilder("나의 노래")
        val controlledSnapshot = mutableText.toString()
        assertTrue(AppleNativeTranslationHighlightPolicy.isStillBound(
            mutableText, mutableText, controlledSnapshot,
        ))
        mutableText.replace(0, mutableText.length, "다른 가사")
        assertTrue(mutableText === mutableText) // identity alone still matches
        assertFalse(AppleNativeTranslationHighlightPolicy.isStillBound(
            mutableText, mutableText, controlledSnapshot,
        ))
        assertFalse(AppleNativeTranslationHighlightPolicy.isStillBound(
            mutableText, StringBuilder("나의 노래"), controlledSnapshot,
        ))
    }
    @Test fun noSourceWordOrReadingViewMayBeMistakenForTranslatedMeaning() {
        val meaning = "머릿속에서 그만둬 라고 외치는 도덕성이"
        assertTrue(AppleNativeTranslationHighlightPolicy.shouldRenderTranslationCell(
            "lyrics_translation_line", meaning, meaning))
        assertFalse(AppleNativeTranslationHighlightPolicy.shouldRenderTranslationCell(
            "song_lyrics_word", meaning, meaning))
        assertFalse(AppleNativeTranslationHighlightPolicy.shouldRenderTranslationCell(
            "lyrics_pronunciation_vertical_container", meaning, meaning))
        assertTrue(AppleNativeTranslationHighlightPolicy.shouldRenderTranslationCell(
            null, meaning, meaning))
    }

    @Test fun aSingleHangulGlyphInTheVerifiedNativeMeaningCellStillReceivesFocus() {
        assertTrue(AppleNativeTranslationHighlightPolicy.shouldRenderTranslationCell(
            "lyrics_translation_line", "나", "나",
        ))
        // Unknown-ID one-glyph fragments remain unsafe to identify by text.
        assertFalse(AppleNativeTranslationHighlightPolicy.shouldRenderTranslationCell(
            null, "나", "나",
        ))
    }

    @Test fun delayedOrDuplicatedMeaningFragmentsCannotBorrowNewSourceClock() {
        val policy = AppleNativeTranslationHighlightPolicy
        // New Japanese source and timestamp are already correct, but the
        // native Korean TextView can still contain the previous line's 나.
        assertFalse(policy.verifiedCompleteMeaning("나는", listOf("나")))
        assertTrue(policy.verifiedCompleteMeaning("나는", listOf("나는")))
        assertTrue(policy.verifiedCompleteMeaning("나는", listOf("나", "는")))
        assertTrue(policy.verifiedCompleteMeaning("나", listOf("나")))
        assertFalse(policy.verifiedCompleteMeaning("나는", listOf("나는", "나는")))
        assertFalse(policy.verifiedCompleteMeaning("나는", emptyList()))
        assertTrue(policy.verifiedCompleteMeaning(
            "아무리 말해도, 널 사랑해!", listOf("아무리 말해도,", " 널 사랑해!"),
        ))
        assertFalse(policy.verifiedCompleteMeaning(
            "아무리 말해도, 널 사랑해!", listOf("널 사랑해!"),
        ))
    }

    @Test fun meaningCoverageUsesOnlyVisibleCellsAndAllVisibleNativeMeaningIds() {
        val policy = AppleNativeTranslationHighlightPolicy
        fun named(text: String, shown: Boolean = true) =
            AppleMeaningCellCandidate("lyrics_translation_line", text, shown)
        fun chosen(translation: String, rows: List<AppleMeaningCellCandidate>): List<String> =
            policy.selectMeaningCellIndices(translation, rows).map { rows[it].text }

        val completeWithHiddenDuplicate = listOf(named("나는"), named("나는", false))
        assertEquals(listOf("나는"), chosen("나는", completeWithHiddenDuplicate))
        assertTrue(policy.verifiedCompleteMeaning(
            "나는", chosen("나는", completeWithHiddenDuplicate),
        ))

        val missingVisibleSuffix = listOf(named("나"), named("는", false))
        assertEquals(listOf("나"), chosen("나는", missingVisibleSuffix))
        assertFalse(policy.verifiedCompleteMeaning(
            "나는", chosen("나는", missingVisibleSuffix),
        ))

        val staleVisibleNativeCell = listOf(named("너"), named("나는"))
        assertEquals(listOf("너", "나는"), chosen("나는", staleVisibleNativeCell))
        assertFalse(policy.verifiedCompleteMeaning(
            "나는", chosen("나는", staleVisibleNativeCell),
        ))

        val hiddenNamedWithVisibleAnonymous = listOf(
            named("예전", false), AppleMeaningCellCandidate(null, "나는", true),
        )
        assertEquals(listOf("나는"), chosen("나는", hiddenNamedWithVisibleAnonymous))
        val nativeIdWinsOverAnonymous = listOf(
            AppleMeaningCellCandidate(null, "나는", true), named("나는"),
        )
        assertEquals(listOf("나는"), chosen("나는", nativeIdWinsOverAnonymous))
        assertEquals(listOf(1), policy.selectMeaningCellIndices("나는", nativeIdWinsOverAnonymous))
    }

    @Test fun wrappedKoreanTranslationMustHaveOneNativeLineActiveWindow() {
        assertFalse(AppleNativeTranslationHighlightPolicy.lineActive(999L, 1000L, 2000L))
        assertTrue(AppleNativeTranslationHighlightPolicy.lineActive(1000L, 1000L, 2000L))
        assertTrue(AppleNativeTranslationHighlightPolicy.lineActive(1999L, 1000L, 2000L))
        assertFalse(AppleNativeTranslationHighlightPolicy.lineActive(2000L, 1000L, 2000L))
        assertFalse(AppleNativeTranslationHighlightPolicy.lineActive(null, 1000L, 2000L))
    }

    @Test fun eachPhysicalLineOfLongTranslationMatchesSameLogicalLine() {
        val full = "안 돼, 안 돼, 안 돼. 머릿속에서 그만둬, 바보야 라고 외치는 도덕성이"
        assertTrue(AppleNativeTranslationHighlightPolicy.fragmentMatches(full, "안 돼, 안 돼, 안 돼"))
        assertTrue(AppleNativeTranslationHighlightPolicy.fragmentMatches(full, "머릿속에서"))
        assertTrue(AppleNativeTranslationHighlightPolicy.fragmentMatches(full, "외치는 도덕성이"))
        assertFalse(AppleNativeTranslationHighlightPolicy.fragmentMatches(full, "미소노 나카카라"))
        assertFalse(AppleNativeTranslationHighlightPolicy.fragmentMatches(full, "の"))
    }

    @Test fun previousSongIndexedTranslationCannotHighlightOnNewPlaybackClock() {
        // The new song can start before its native meaning getter refreshes
        // the occurrence cache. Old cache identity alone must never focus it.
        assertFalse(AppleTranslationLivePresentationPolicy.canFocus(
            pulseSongId = "old-song", pulseRevision = 4L,
            presentedSongId = "new-song", presentedRevision = 4L,
            indexedSongId = "old-song", indexedRevision = 4L,
        ))
    }

    @Test fun previousTranslationRevisionCannotFocusEvenBeforeFreshGetterArrives() {
        assertFalse(AppleTranslationLivePresentationPolicy.canFocus(
            pulseSongId = "song", pulseRevision = 4L,
            presentedSongId = "song", presentedRevision = 5L,
            indexedSongId = "song", indexedRevision = 4L,
        ))
    }

    @Test fun currentIndexedTranslationKeepsItsNativeWordClock() {
        assertTrue(AppleTranslationLivePresentationPolicy.canFocus(
            pulseSongId = "song", pulseRevision = 5L,
            presentedSongId = "song", presentedRevision = 5L,
            indexedSongId = "song", indexedRevision = 5L,
        ))
        assertFalse(AppleTranslationLivePresentationPolicy.canFocus(
            pulseSongId = "song", pulseRevision = 5L,
            presentedSongId = null, presentedRevision = 5L,
            indexedSongId = "song", indexedRevision = 5L,
        ))
    }
}
