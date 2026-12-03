package io.github.proify.lyricon.amprovider.xposed

import android.graphics.Color
import android.text.Spanned
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.BackgroundColorSpan
import android.text.style.CharacterStyle
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import com.juren233.hyperlyricsenhanced.BuildConfig
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import io.github.proify.lyricon.amprovider.xposed.internal.WeakIdentityMap

internal enum class AppleTranslationTone { ACTIVE, MUTED }

internal data class AppleTranslationPaintOwners(
    val nativeVisible: Boolean,
    val foregroundVisible: Boolean,
    val tone: AppleTranslationTone,
)

internal enum class AppleTranslationBindResult { REUSE, REPLACE, STOP }

internal enum class AppleTranslationLateLayoutDecision { IGNORE, REBIND, STOP }

/** Installing a window-global layout observer requires evidence of a real
 * meaning candidate. A blank native line must not accumulate observers just
 * because the Korean translation toggle is enabled for the whole song. */
internal object AppleTranslationLateWatchArmPolicy {
    fun shouldWatch(
        retry: Int,
        attached: Boolean,
        presentationKnown: Boolean,
        contextKnown: Boolean,
        namedMeaningPresent: Boolean,
        readableSource: Boolean,
        adapterKnown: Boolean,
        positionKnown: Boolean,
    ): Boolean = presentationKnown && adapterKnown && positionKnown &&
        (retry == 3 || retry == 0 && !attached) &&
        (contextKnown || namedMeaningPresent && readableSource)
}

/** A late native getter can wake only the previously bound holder occurrence.
 * The holder itself is matched by weak identity in the caller. Missing getter
 * adapter metadata is not a substitute for that identity: the normal binder
 * must still verify visible source text and the current song revision. */
internal object AppleTranslationGetterWakePolicy {
    fun shouldWake(
        pendingSongId: String, pendingRevision: Long,
        pendingPosition: Int, pendingAdapter: Any?,
        getterSongId: String?, getterRevision: Long,
        getterPosition: Int?, getterAdapter: Any?,
    ): Boolean = pendingSongId.isNotBlank() &&
        pendingSongId == getterSongId && pendingRevision == getterRevision &&
        pendingPosition >= 0 && pendingAdapter != null &&
        (getterPosition == null || getterPosition == pendingPosition) &&
        (getterAdapter == null || getterAdapter === pendingAdapter)
}

/** A native meaning getter can outlive its holder's binding stack or reenter
 * song metadata while reading the Apple clock/source. Never label an old
 * holder/adapter occurrence with the new song/revision merely because the
 * translated text and repeated original line happen to match. */
internal object AppleTranslationGetterProvenancePolicy {
    fun canRemember(
        context: AppleLyricsBindingDiagnosticContext?,
        observedSongId: String?, observedRevision: Long,
        currentSongId: String?, currentRevision: Long,
        restoredOwner: Boolean,
    ): Boolean {
        if (!AppleLyricsNativeWindowBindingPolicy.presentationUnchanged(
                observedSongId, observedRevision, currentSongId, currentRevision,
            )
        ) return false
        if (context == null) return restoredOwner
        return context.songId == observedSongId &&
            context.presentationRevision == observedRevision &&
            (context.holder != null || context.adapterInstance != null &&
                context.position?.let { it >= 0 } == true)
    }
}

/** Do not infer a late getter's holder from a matching chorus line. Only a
 * previously scoped native line object with the SAME source and native clock
 * may supply the missing provenance. The caller additionally verifies the
 * weak line-object identity, holder root and binding generation. */
internal data class AppleTranslationNativeLineStamp(
    val songId: String,
    val revision: Long,
    val sourceText: String,
    val beginMs: Long,
    val endMs: Long,
)

internal object AppleTranslationNativeLineProvenancePolicy {
    fun sameOccurrence(
        previousHolder: Any?, previousAdapter: Any?, previousPosition: Int,
        currentHolder: Any?, currentAdapter: Any?, currentPosition: Int,
    ): Boolean = previousHolder != null && previousHolder === currentHolder &&
        previousAdapter != null && previousAdapter === currentAdapter &&
        previousPosition >= 0 && previousPosition == currentPosition

    fun canRestore(
        recorded: AppleTranslationNativeLineStamp,
        actual: AppleTranslationNativeLineStamp,
        sameGeneration: Boolean,
        sameHolderRoot: Boolean,
        ambiguous: Boolean,
    ): Boolean = !ambiguous && sameGeneration && sameHolderRoot &&
        recorded.songId.isNotBlank() && recorded.sourceText.isNotBlank() &&
        recorded.beginMs >= 0 && recorded.endMs > recorded.beginMs &&
        recorded == actual
}

/** The scheduled native-holder retries can expire before a detached row is
 * attached or before Apple's translation Flexbox completes its text/layout.
 * Only genuine attach/layout changes can renew the attempt, with strict
 * per-binding limits; an absent translation never creates a polling loop. */
internal class AppleTranslationLateLayoutRetryGate(initialFingerprint: Int) {
    private companion object {
        const val MAX_LAYOUT_OBSERVATIONS = 48
        const val MAX_REBINDS = 4
    }
    private var lastFingerprint = initialFingerprint
    private var layoutObservations = 0
    private var rebinds = 0
    private var revoked = false

    val isExhausted: Boolean
        get() = revoked || layoutObservations >= MAX_LAYOUT_OBSERVATIONS ||
            rebinds >= MAX_REBINDS
    val rebindCount: Int get() = rebinds

    fun onAttach(
        owned: Boolean,
        rebindAlreadyQueued: Boolean = false,
    ): AppleTranslationLateLayoutDecision =
        if (rebindAlreadyQueued) AppleTranslationLateLayoutDecision.IGNORE else requestIf(owned)

    fun observe(fingerprint: Int, owned: Boolean): AppleTranslationLateLayoutDecision {
        if (isExhausted || !owned) {
            revoked = true
            return AppleTranslationLateLayoutDecision.STOP
        }
        layoutObservations++
        if (layoutObservations >= MAX_LAYOUT_OBSERVATIONS) {
            revoked = true
            return AppleTranslationLateLayoutDecision.STOP
        }
        if (lastFingerprint == fingerprint) return AppleTranslationLateLayoutDecision.IGNORE
        lastFingerprint = fingerprint
        return requestIf(true)
    }

    /** A detached view may skip its posted callback. That is not an actual
     * rebind and must never consume one of the four real attempts. */
    fun beginRebind(attached: Boolean, owned: Boolean): Boolean {
        if (!owned) {
            revoked = true
            return false
        }
        if (!attached || isExhausted) return false
        rebinds++
        return true
    }

    private fun requestIf(owned: Boolean): AppleTranslationLateLayoutDecision {
        if (isExhausted || !owned) {
            revoked = true
            return AppleTranslationLateLayoutDecision.STOP
        }
        return AppleTranslationLateLayoutDecision.REBIND
    }
}

internal data class AppleTranslationFocusCandidate(
    val adapterPosition: Int?,
    val beginMs: Long,
    val endMs: Long,
    val paintOwned: Boolean = true,
)

/** Visibility is relative to the bound holder, not window attachment or
 * alpha: the foreground itself intentionally sets native alpha to zero. */
internal data class AppleMeaningCellCandidate(
    val viewId: String?,
    val text: String,
    val visibleInHolder: Boolean,
)

/** NPatch loads Apple's AndroidX RecyclerView from the host classloader;
 * `view is RecyclerView` with the module class identity is always false. */
internal object AppleTranslationRecyclerOwnerPolicy {
    fun isRecyclerViewHierarchy(classNames: Iterable<String>): Boolean =
        classNames.any { it == "androidx.recyclerview.widget.RecyclerView" }

    fun isNativeRecyclerView(view: View): Boolean {
        val type: Class<*> = view.javaClass
        return isRecyclerViewHierarchy(
            generateSequence(type) { it.superclass }.map { it.name }.asIterable(),
        )
    }
}

/** One verified source-line interval owns the meaning's focus. Host active
 * positions corroborate overlapping intervals but may lag immediately after
 * a seek or be briefly empty during a RecyclerView update. */
internal object AppleTranslationFocusPolicy {
    fun select(
        rows: List<AppleTranslationFocusCandidate>,
        nativeActive: Set<Int>?,
        positionMs: Long?,
        verifiedNativeActiveRow: Int? = null,
    ): Int? {
        if (positionMs != null) {
            // A remembered native line clock is valid only for an actual
            // holder position, not a source-text guess or stale placeholder.
            val timed = rows.indices.filter { index ->
                rows[index].adapterPosition != null &&
                    AppleNativeTranslationHighlightPolicy.lineActive(
                        positionMs, rows[index].beginMs, rows[index].endMs,
                    )
            }
            if (timed.isEmpty()) return null
            // A genuine, clock-matched Apple row can lack Korean meaning.
            // It still owns the source lyric; an older overlapping painter
            // must not glow in its place. The caller supplies only an Apple
            // row independently validated against its own clock window.
            if (verifiedNativeActiveRow != null) {
                // The independently bound *Japanese source* clock outranks
                // translation candidates with a different/later start. A
                // singleton verified painter may light; duplicated painters
                // on that same adapter row remain ambiguous and stay dim.
                return timed.singleOrNull { index ->
                    rows[index].adapterPosition == verifiedNativeActiveRow
                }?.takeIf { rows[it].paintOwned }
            }
            // The native active set may contain a second bound source with
            // no Korean meaning painter. If no unique native clock focus is
            // proven, a lone meaning candidate is not evidence that the
            // untranslated sibling's Japanese line is not being sung.
            if (verifiedNativeActiveRow == null && nativeActive != null &&
                nativeActive.size > 1 &&
                nativeActive.any { activePosition ->
                    timed.any { rows[it].adapterPosition == activePosition }
                } && nativeActive.any { activePosition ->
                    // A *missing meaning candidate*, not merely a future
                    // (currently untimed) candidate, is the unsafe sibling.
                    // Seek/scroll can leave that future row in Apple's active
                    // set before its real word clock begins.
                    rows.none { it.adapterPosition == activePosition }
                }
            ) return null
            val corroborated = timed.filter { index ->
                rows[index].adapterPosition?.let { it in nativeActive.orEmpty() } == true
            }
            val choices = corroborated.ifEmpty { timed }
            val latestStart = choices.maxOf { rows[it].beginMs }
            // Two native occurrences can share an identical source clock.
            // Their adapter order is not evidence of which meaning is current.
            // A singleton native active row can break the tie; otherwise keep
            // both meanings dim instead of guessing the larger row number.
            // Ownership is a drawing gate, not evidence that the other
            // bound time windows never existed. Preserve their ambiguity
            // when choosing focus, then reject a revoked winning painter.
            return choices.singleOrNull { rows[it].beginMs == latestStart }
                ?.takeIf { rows[it].paintOwned }
        }
        // If the player clock is unavailable, an unambiguous host active row
        // is the only safe fallback. Never choose a future row from an
        // arbitrary multi-active set without knowing the playback position.
        val soleActiveNativeRow = nativeActive?.singleOrNull() ?: return null
        return rows.indices.filter { index ->
            rows[index].adapterPosition == soleActiveNativeRow
        }.singleOrNull()?.takeIf { rows[it].paintOwned }
    }
}

/** Diagnose an unlit Korean meaning without changing the fail-closed focus
 * decision. Codes are numeric in the rootless trace; neither text nor IDs
 * cross into the Enhanced app. */
internal enum class AppleTranslationFocusMissReason(val code: Int) {
    NO_PLAYER_CLOCK(1),
    NO_TIMED_ROW(2),
    UNKNOWN_POSITION(3),
    VERIFIED_OTHER_ROW(4),
    UNVERIFIED_NATIVE_SIBLING(5),
    AMBIGUOUS_TIMED_ROWS(6),
    PAINT_OWNER_REVOKED(7),
    OTHER(8),
}

internal object AppleTranslationFocusMissPolicy {
    fun classify(
        rows: List<AppleTranslationFocusCandidate>,
        positionMs: Long?,
        verifiedNativeActiveRow: Int?,
        nativeActive: Set<Int>? = null,
        selectedIndex: Int? = AppleTranslationFocusPolicy.select(
            rows, nativeActive, positionMs, verifiedNativeActiveRow,
        ),
    ): AppleTranslationFocusMissReason? {
        if (selectedIndex != null) return null
        if (positionMs == null) return AppleTranslationFocusMissReason.NO_PLAYER_CLOCK
        val allMatching = rows.filter { row ->
            AppleNativeTranslationHighlightPolicy.lineActive(
                positionMs, row.beginMs, row.endMs,
            )
        }
        if (allMatching.isEmpty()) return AppleTranslationFocusMissReason.NO_TIMED_ROW
        val timed = allMatching.filter { it.adapterPosition != null }
        if (timed.isEmpty()) return AppleTranslationFocusMissReason.UNKNOWN_POSITION
        if (verifiedNativeActiveRow != null) {
            val matched = timed.filter { it.adapterPosition == verifiedNativeActiveRow }
            return when {
                matched.isEmpty() -> AppleTranslationFocusMissReason.VERIFIED_OTHER_ROW
                matched.size > 1 -> AppleTranslationFocusMissReason.AMBIGUOUS_TIMED_ROWS
                !matched.single().paintOwned -> AppleTranslationFocusMissReason.PAINT_OWNER_REVOKED
                else -> AppleTranslationFocusMissReason.OTHER
            }
        }
        if (nativeActive != null && nativeActive.size > 1 &&
            timed.any { it.adapterPosition in nativeActive } &&
            nativeActive.any { active -> rows.none { it.adapterPosition == active } }
        ) return AppleTranslationFocusMissReason.UNVERIFIED_NATIVE_SIBLING
        // Match FocusPolicy.select: the native-active corroborated subset
        // outranks a later overlapping but uncorroborated meaning painter.
        val corroborated = timed.filter { row ->
            row.adapterPosition?.let { it in nativeActive.orEmpty() } == true
        }
        val choices = corroborated.ifEmpty { timed }
        val latestBegin = choices.maxOf { it.beginMs }
        val latest = choices.filter { it.beginMs == latestBegin }
        return when {
            latest.size > 1 -> AppleTranslationFocusMissReason.AMBIGUOUS_TIMED_ROWS
            !latest.single().paintOwned -> AppleTranslationFocusMissReason.PAINT_OWNER_REVOKED
            else -> AppleTranslationFocusMissReason.OTHER
        }
    }
}

/** The last native translation getter can still describe the OUTGOING song.
 * A retained holder must not borrow the new player's clock until both the
 * presentation and indexed line occurrence own that same song/revision. */
internal object AppleTranslationLivePresentationPolicy {
    fun canFocus(
        pulseSongId: String,
        pulseRevision: Long,
        presentedSongId: String?,
        presentedRevision: Long,
        indexedSongId: String?,
        indexedRevision: Long,
    ): Boolean = presentedSongId != null &&
        pulseSongId == presentedSongId && pulseRevision == presentedRevision &&
        pulseSongId == indexedSongId && pulseRevision == indexedRevision
}

/** A successful native seek can skip ahead of the meaning foreground's
 * ordinary 100-ms shared refresh. The seek only requests an earlier refresh:
 * the actual Exo getter and native timed row index still choose the focus. */
internal object AppleTranslationSeekWakePolicy {
    fun shouldWake(
        requestedSongId: String?, requestedRevision: Long,
        presentedSongId: String?, presentedRevision: Long,
        pulseSongId: String, pulseRevision: Long,
        attached: Boolean, running: Boolean,
    ): Boolean = !requestedSongId.isNullOrBlank() &&
        requestedSongId == presentedSongId && requestedRevision == presentedRevision &&
        requestedSongId == pulseSongId && requestedRevision == pulseRevision &&
        attached && running
}

/** Android can draw a holder overlay before our shared refresh runnable
 * retires it. Recycled holders must prove their current bind generation,
 * presentation and timed index even when their Korean text is identical. */
internal object AppleTranslationPaintOwnershipPolicy {
    fun canPaint(
        running: Boolean,
        controlledTextsIntact: Boolean,
        registered: Boolean,
        acceptedGeneration: Long,
        holderGeneration: Long?,
        context: AppleTranslationLineContext,
        presentedSongId: String?,
        presentedRevision: Long,
        indexedSongId: String?,
        indexedRevision: Long,
    ): Boolean = running && controlledTextsIntact && registered &&
        holderGeneration != null && acceptedGeneration == holderGeneration &&
        AppleTranslationLivePresentationPolicy.canFocus(
            context.songId, context.revision,
            presentedSongId, presentedRevision, indexedSongId, indexedRevision,
        )
}

/** A detached holder may be reattached without a second bind callback.
 * Its old painter may sleep only while it still owns the same text/source;
 * true retirement removes the listener and restores the native style. */
internal object AppleTranslationDetachedPulsePolicy {
    fun mayPark(running: Boolean, stillOwned: Boolean, textIntact: Boolean): Boolean =
        running && stillOwned && textIntact
}

/** A holder's bind entry invalidates cached source data, not its live painter. */
internal class AppleTranslationBindingLifecycle {
    private var generation = 0L
    private var installed: AppleTranslationLineContext? = null
    private var pending: AppleTranslationLineContext? = null

    fun painterInstalled(context: AppleTranslationLineContext) {
        installed = context
        pending = context
    }

    fun painterStopped() {
        installed = null
        pending = null
    }

    fun beginHolderBind(): Long {
        generation++
        pending = installed
        return generation
    }

    fun hasPendingPainter(): Boolean = pending != null

    fun completeHolderBind(
        bindingGeneration: Long,
        context: AppleTranslationLineContext?,
        sameViews: Boolean,
        controlledTextsIntact: Boolean,
    ): AppleTranslationBindResult {
        if (bindingGeneration != generation) return AppleTranslationBindResult.STOP
        val retained = pending
        val result = when {
            context == null -> AppleTranslationBindResult.STOP
            retained != null && AppleNativeTranslationHighlightPolicy.canReusePulse(
                retained, context, sameViews, controlledTextsIntact,
            ) -> AppleTranslationBindResult.REUSE
            else -> AppleTranslationBindResult.REPLACE
        }
        if (result != AppleTranslationBindResult.REUSE) painterStopped()
        return result
    }
}

/** Keep all wrapped Korean translation text on the SAME Apple source-line clock. */
internal object AppleNativeTranslationHighlightPolicy {
    /** Must match the Drawable's own draw gate. A measurable but detached,
     * invisible or layout-empty meaning fragment is not overlay-ready: if
     * native alpha were hidden the entire wrapped translation would have a
     * missing segment until Apple's next rebind or focus refresh. */
    fun canPaintMeaningFragment(
        attached: Boolean,
        shown: Boolean,
        width: Int,
        height: Int,
        lineCount: Int,
        transformSupported: Boolean = true,
        layoutPending: Boolean = false,
    ): Boolean = attached && shown && width > 0 && height > 0 && lineCount > 0 &&
        transformSupported && !layoutPending

    /** The native child and copied foreground must never be concurrent
     * paint owners. A host alpha reclaim can occur between shared pulses;
     * do not paint that fragment again until the pulse restores ownership. */
    fun nativeFragmentHidden(nativeAlpha: Float): Boolean =
        nativeAlpha.isFinite() && nativeAlpha <= 0f

    /** Removing an outgoing pulse can invoke native setters and another
     * holder bind synchronously. Only acknowledge its cleanup if the same
     * generation still owns the root and no replacement was registered. */
    fun mayCompletePulseCleanup(
        generationCurrent: Boolean, replacementRegistered: Boolean,
    ): Boolean = generationCurrent && !replacementRegistered

    /** Keep one foreground painter through active/inactive color changes. */
    fun paintOwners(lineActive: Boolean, foregroundReady: Boolean): AppleTranslationPaintOwners {
        return AppleTranslationPaintOwners(
            nativeVisible = !foregroundReady,
            foregroundVisible = foregroundReady,
            tone = if (lineActive) AppleTranslationTone.ACTIVE else AppleTranslationTone.MUTED,
        )
    }

    /** A raw line getter can disagree with a COMPLETE, ordered native
     * main-word vector. Use the same verified window as reading paint only
     * when the native words reproduce this exact source occurrence and the
     * two time ranges overlap. Never widen an unrelated clock or infer
     * a missing word's time. No correction is needed for a containing line. */
    fun correctedFocusWindow(
        source: String,
        rawBeginMs: Long,
        rawEndMs: Long,
        nativeWords: List<AppleTimedSourceWord>,
    ): AppleTimedReadingOccurrenceWindow? {
        if (rawBeginMs < 0 || rawEndMs <= rawBeginMs) return null
        val native = AppleTimedPronunciationHighlightPolicy.occurrenceWindow(
            source, nativeWords,
        ) ?: return null
        if (native.endMs <= rawBeginMs || native.beginMs >= rawEndMs) return null
        if (rawBeginMs <= native.beginMs && rawEndMs >= native.endMs) return null
        return native
    }

    /** Exact repeated binds must not briefly restore the old native painter. */
    fun canReusePulse(
        existingContext: AppleTranslationLineContext,
        requestedContext: AppleTranslationLineContext,
        sameViews: Boolean,
        controlledTextsIntact: Boolean,
    ): Boolean = existingContext.sameMeaningOccurrence(requestedContext) &&
        sameViews && controlledTextsIntact

    /** A pending translation has no new getter context yet. A recycled holder
     * must not keep its previous meaning merely because the song and cache
     * revision still match. A stable native adapter position is the minimum
     * proof of row identity; observed Japanese cells must also agree when
     * available. Unknown positions fail closed, including repeated choruses. */
    fun mayKeepPendingPainter(
        pending: AppleTranslationLineContext,
        boundAdapterPosition: Int?,
        currentSongId: String?,
        currentRevision: Long,
        currentAdapterPosition: Int?,
        observedSourceCells: List<String>,
        boundAdapterOwner: Any? = null,
        currentAdapterOwner: Any? = null,
        displayedSource: String = pending.sourceText,
    ): Boolean {
        if (pending.songId != currentSongId || pending.revision != currentRevision ||
            boundAdapterPosition == null || boundAdapterPosition < 0 ||
            currentAdapterPosition != boundAdapterPosition ||
            boundAdapterOwner == null || boundAdapterOwner !== currentAdapterOwner
        ) return false
        return !sourceCellsHaveReadableText(observedSourceCells) ||
            sourceCellsMatchExactly(pending.sourceText, observedSourceCells, displayedSource)
    }

    /** The native observer collects song_lyrics_word cells only. A matching
     * prefix (including a Japanese + Latin continuation) is not one source
     * line. Do not equate a string prefix with an occurrence identity. */
    fun sourceCellsHaveReadableText(sourceCells: List<String>): Boolean =
        AppleLineWidePronunciationRowPolicy.sourceKey(
            sourceCells.joinToString(separator = ""),
        ).isNotEmpty()

    fun sourceCellsMatchExactly(
        source: String,
        sourceCells: List<String>,
        displayedSource: String = source,
    ): Boolean {
        val expected = AppleLineWidePronunciationRowPolicy.sourceKey(displayedSource)
        val actual = AppleLineWidePronunciationRowPolicy.sourceKey(
            sourceCells.joinToString(separator = ""),
        )
        val raw = AppleLineWidePronunciationRowPolicy.sourceKey(source)
        return actual.isNotEmpty() && (actual == expected || actual == raw)
    }

    /** Host word getters transform each word individually. Whole-line
     * Traditional→Simplified phrase conversion is not equivalent when the
     * native karaoke model splits a dictionary phrase across word cells. */
    fun displayedNativeWordSource(
        originalLine: String,
        rawWords: List<String>,
        displayWord: (String) -> String,
    ): String? {
        if (rawWords.isEmpty()) return null
        val originalKey = AppleLineWidePronunciationRowPolicy.sourceKey(originalLine)
        val wordKey = AppleLineWidePronunciationRowPolicy.sourceKey(
            rawWords.joinToString(separator = ""),
        )
        if (originalKey.isEmpty() || wordKey != originalKey) return null
        return rawWords.joinToString(separator = "", transform = displayWord)
    }

    /** Missing per-holder getter: only an already timed occurrence at THIS
     * adapter position can supply a fallback context, never a global
     * same-source cache (which cannot distinguish repeated choruses). */
    fun verifiedFallbackContext(
        byPosition: Map<Int, AppleTranslationLineContext>,
        indexedSongId: String?,
        indexedRevision: Long,
        currentSongId: String?,
        currentRevision: Long,
        adapterPosition: Int?,
        observedSourceCells: List<String>,
        displaySource: (AppleTranslationLineContext) -> String = { it.sourceText },
    ): AppleTranslationLineContext? {
        if (adapterPosition == null || adapterPosition < 0 ||
            indexedSongId != currentSongId || indexedRevision != currentRevision
        ) return null
        return byPosition[adapterPosition]?.takeIf { candidate ->
            candidate.songId == currentSongId && candidate.revision == currentRevision &&
                sourceCellsMatchExactly(
                    candidate.sourceText, observedSourceCells,
                    displaySource(candidate),
                )
        }
    }

    /** When layout waits for native translation cells, a genuinely new lyric
     * must retire the previous painter immediately, including on retries. */
    fun mustStopPendingForContext(
        pending: AppleTranslationLineContext,
        requested: AppleTranslationLineContext,
        boundAdapterPosition: Int?,
        currentSongId: String?,
        currentRevision: Long,
        currentAdapterPosition: Int?,
        observedSourceCells: List<String>,
        boundAdapterOwner: Any? = null,
        currentAdapterOwner: Any? = null,
        displayedSource: String = pending.sourceText,
    ): Boolean = !pending.sameMeaningOccurrence(requested) || !mayKeepPendingPainter(
        pending, boundAdapterPosition, currentSongId, currentRevision,
        currentAdapterPosition, observedSourceCells,
        boundAdapterOwner, currentAdapterOwner, displayedSource,
    )

    fun eligibleKoreanMeaning(translationVisible: Boolean, koreanTargetSelected: Boolean): Boolean =
        translationVisible && koreanTargetSelected

    /** A delayed holder retry must not resurrect meaning after the listener
     * hides translations or selects a different target language. */
    fun mayRunQueuedMeaningBind(
        originallyEnabled: Boolean,
        translationVisibleNow: Boolean,
        koreanTargetSelectedNow: Boolean,
    ): Boolean = originallyEnabled && eligibleKoreanMeaning(
        translationVisibleNow, koreanTargetSelectedNow,
    )

    /** Already installed foregrounds also lose permission to draw as soon
     * as the user hides translation or switches away from Korean. */
    fun mayPaintInstalledMeaning(
        verifiedOwner: Boolean,
        meaningEligibleNow: Boolean,
    ): Boolean = verifiedOwner && meaningEligibleNow

    /** A malformed or temporarily inaccessible host preference cannot throw
     * out of the native UI's drawing/refresh callbacks. Fail closed. */
    fun safeCurrentMeaningEligibility(read: () -> Boolean): Boolean =
        runCatching(read).getOrDefault(false)

    /** The latest started native source window is the ONE highlighted meaning. */
    fun activeRowIndex(
        rows: List<AppleTranslationLineContext>,
        positionMs: Long?,
    ): Int? {
        if (positionMs == null) return null
        val active = rows.indices
            .filter { lineActive(positionMs, rows[it].beginMs, rows[it].endMs) }
        val latestStart = active.maxOfOrNull { rows[it].beginMs } ?: return null
        return active.singleOrNull { rows[it].beginMs == latestStart }
    }

    /** Never restore the old lyric into a TextView already rebound to another row. */
    fun isStillBound(
        controlledText: CharSequence,
        currentText: CharSequence,
        capturedCharacters: String,
    ): Boolean = controlledText === currentText &&
        // A native Spannable can be mutated in place while keeping its
        // identity. A saved immutable snapshot also protects the next row
        // from accidental style restoration on a reused text object.
        capturedCharacters.contentEquals(currentText)

    fun lineActive(positionMs: Long?, beginMs: Long, endMs: Long): Boolean =
        positionMs != null && beginMs >= 0 && endMs > beginMs &&
            positionMs >= beginMs && positionMs < endMs

    fun compact(text: String): String =
        text.filter(Char::isLetterOrDigit).lowercase(java.util.Locale.ROOT)

    /**
     * The original implementation scanned every TextView in the entire native
     * row, then recolored arbitrary matching fragments. That could affect a
     * reading or a future source lyric. Only the 6.5.3 translation TextView is
     * safe to modify; accept an exact-text match when its ID is unavailable.
     */
    fun shouldRenderTranslationCell(
        viewId: String?,
        translation: String,
        candidate: String,
    ): Boolean {
        val normalizedId = viewId.orEmpty()
        if (normalizedId == "lyrics_translation_line") {
            val expected = compact(translation)
            val actual = compact(candidate)
            // The native ID supplies the missing ownership proof. A real
            // one-syllable meaning (e.g. "나") must not lose its focus.
            return actual.isNotEmpty() && expected.contains(actual)
        }
        return normalizedId.isEmpty() &&
            compact(candidate).length >= 2 &&
            compact(candidate) == compact(translation)
    }

    /** Candidate fragments are only hints for locating the native meaning
     * cells. Before assigning the new source clock, their COMPLETE ordered
     * text must equal its expected meaning. Substring matches alone can
     * attach an old cell ("나") to a new line ("나는"). */
    fun verifiedCompleteMeaning(
        translation: String,
        orderedMeaningFragments: List<String>,
    ): Boolean {
        val expected = compact(translation)
        if (expected.isEmpty() || orderedMeaningFragments.isEmpty()) return false
        return compact(orderedMeaningFragments.joinToString(separator = "")) == expected
    }

    /** An explicit native meaning ID is more trustworthy than substring
     * filtering: include ALL visible ID-owned cells, including stale ones,
     * so incomplete or duplicated transitions cannot pass coverage. Only
     * when no named meaning exists may an exact anonymous cell stand in. */
    fun selectMeaningCellIndices(
        translation: String,
        candidates: List<AppleMeaningCellCandidate>,
    ): List<Int> {
        val shown = candidates.indices.filter { candidates[it].visibleInHolder }
        val named = shown.filter { candidates[it].viewId == "lyrics_translation_line" }
        if (named.isNotEmpty()) return named
        return shown.filter { index ->
            candidates[index].viewId.isNullOrEmpty() && shouldRenderTranslationCell(
                null, translation, candidates[index].text,
            )
        }
    }

    fun fragmentMatches(translation: String, candidate: String): Boolean {
        val expected = compact(translation)
        val actual = compact(candidate)
        // A one-letter candidate may be a Japanese source word or a rebinding
        // placeholder. Prefer actual translated fragments; never alter source.
        return actual.length >= 2 && expected.contains(actual)
    }
}

/** A native adapter's row number is meaningful only inside THAT adapter.
 * Keep adapter keys weak so a retired Apple lyrics presentation is collectible.
 * There is no timing fallback from a matching source in a different owner. */
internal class AppleTranslationOccurrenceIndex {
    private companion object { const val MAX_BOUND_OCCURRENCES_PER_ADAPTER = 512 }
    private val byAdapter = WeakIdentityMap<Any, MutableMap<Int, AppleTranslationLineContext>>()
    @Volatile var indexedSongId: String? = null
        private set
    @Volatile var indexedRevision: Long = -1L
        private set

    @Synchronized fun remember(
        ctx: AppleTranslationLineContext,
        adapterOwner: Any?,
        adapterPosition: Int?,
        directHolderBound: Boolean = false,
    ) {
        val hasAdapterRow = adapterOwner != null && adapterPosition != null &&
            adapterPosition >= 0
        // A holder-less, unowned probe must never evict live occurrences.
        // An actual native getter bound to one holder can still advance the
        // presentation even if its adapter position is temporarily missing.
        if (!hasAdapterRow && !directHolderBound) return
        if (indexedSongId != ctx.songId || indexedRevision != ctx.revision) {
            byAdapter.clear()
            indexedSongId = ctx.songId
            indexedRevision = ctx.revision
        }
        if (!hasAdapterRow) return
        val owner = adapterOwner ?: return
        val position = adapterPosition?.takeIf { it >= 0 } ?: return
        val rows = byAdapter[owner] ?: LinkedHashMap()
        // A long lyric must not lose all verified meaning occurrences at
        // once. Recent holder getters stay valid; older rows fail closed.
        rows.remove(position)
        while (rows.size >= MAX_BOUND_OCCURRENCES_PER_ADAPTER) {
            val entries = rows.keys.iterator()
            entries.next()
            entries.remove()
        }
        rows[position] = ctx
        byAdapter[owner] = rows
    }

    @Synchronized fun verifiedFallback(
        currentSongId: String?,
        currentRevision: Long,
        adapterOwner: Any?,
        adapterPosition: Int?,
        observedSourceCells: List<String>,
        displaySource: (AppleTranslationLineContext) -> String = { it.sourceText },
    ): AppleTranslationLineContext? {
        val rows = adapterOwner?.let { byAdapter[it] } ?: return null
        return AppleNativeTranslationHighlightPolicy.verifiedFallbackContext(
            rows, indexedSongId, indexedRevision, currentSongId, currentRevision,
            adapterPosition, observedSourceCells, displaySource,
        )
    }
}

/** Only native translation getter code may write byHolder. Fallback resolves
 * one current attempt, and must be reconsidered against freshly observed
 * source cells on EVERY delayed bind, never promoted into getter provenance. */
internal class AppleTranslationContextResolver(
    private val byHolder: AppleTranslationLineContextStore,
    private val occurrenceIndex: AppleTranslationOccurrenceIndex,
) {
    fun resolve(
        holder: Any?,
        currentSongId: String?,
        revision: Long,
        adapterOwner: Any?,
        adapterPosition: Int?,
        observedSourceCells: List<String>,
        displaySource: (AppleTranslationLineContext) -> String = { ctx ->
            ctx.displayedSourceText ?: ctx.sourceText
        },
    ): AppleTranslationLineContext? {
        val direct = byHolder.forHolder(holder, adapterOwner, adapterPosition)
            ?.takeIf { context ->
                // An outgoing getter can survive a missed holder-bind entry. It must
                // not mask a newer occurrence verified by this adapter, row and native
                // source. Genuine current holder getters retain their precedence.
                context.songId == currentSongId && context.revision == revision &&
                    // RecyclerView can rebind this SAME holder to a different row
                    // without changing the song or the translation revision. Once
                    // actual Japanese source cells are readable, a stale direct
                    // getter must not mask a different row's independently verified
                    // adapter-position/source occurrence. Empty/unready cells do
                    // not disprove the genuine holder getter.
                    (!AppleNativeTranslationHighlightPolicy.sourceCellsHaveReadableText(
                        observedSourceCells,
                    ) || AppleNativeTranslationHighlightPolicy.sourceCellsMatchExactly(
                        context.sourceText, observedSourceCells, displaySource(context),
                    ))
            }
        // A real getter is useful before its native row is measurable. But
        // an unscoped getter and a verified adapter row may contain identical
        // chorus text with different clocks. The source text alone cannot
        // promote that getter into ownership of the newly measured row.
        if (direct != null && byHolder.forHolder(
                holder, adapterOwner, adapterPosition, requireExactRow = true,
            ) === direct
        ) return direct
        val indexed = occurrenceIndex.verifiedFallback(
            currentSongId, revision, adapterOwner, adapterPosition,
            observedSourceCells, displaySource,
        )
        return if (direct != null && indexed != null &&
            (direct.beginMs != indexed.beginMs || direct.endMs != indexed.endMs)
        ) indexed else direct ?: indexed
    }
}

internal class AppleNativeTranslationHighlight(
    private val nativeActivePositions: (View) -> Set<Int>? = { null },
    private val verifiedNativeTimedPosition: (View, Set<Int>, Long) -> Int? = { _, _, _ -> null },
    private val presentedSongId: () -> String? = { null },
    private val presentedRevision: () -> Long = { -1L },
    private val currentMeaningEligible: () -> Boolean = { true },
) {
    private val byHolder = AppleTranslationLineContextStore()
    /** A blank initial getter must not install a global layout listener on
     * every untranslated native row. Instead retain one weak, holder-scoped
     * ticket; only a later real, nonblank getter may activate a watcher.
     * The value must NOT retain either its weak holder key or its View root. */
    private class PendingGetterWake(
        val root: WeakReference<View>,
        val generation: Long,
        val songId: String,
        val revision: Long,
        val adapterPosition: Int,
        val adapterOwner: WeakReference<Any>,
        val owned: () -> Boolean,
        val rebind: (View) -> Boolean,
    )
    private val pendingGetterWakes = WeakIdentityMap<Any, PendingGetterWake>()
    private class ScopedNativeLineOwner(
        val holder: WeakReference<Any>,
        val root: WeakReference<View>,
        val adapter: WeakReference<Any>,
        val position: Int,
        val generation: Long,
        val stamp: AppleTranslationNativeLineStamp,
        var ambiguous: Boolean = false,
    )
    internal data class ResolvedNativeLineOwner(
        val holder: Any,
        val adapter: Any,
        val position: Int,
    )
    // Both keys are weak identities and no value retains its key/root.
    // A JavaCPP wrapper replaced with a new object is NOT considered proof;
    // an unscoped getter without this exact provenance stays unfocused.
    private val rootsByHolder = WeakIdentityMap<Any, WeakReference<View>>()
    private val ownersByNativeLine = WeakIdentityMap<Any, ScopedNativeLineOwner>()
    // A strong Pulse value owns its root and child TextViews; that defeats a
    // WeakHashMap key and leaks native prefetched holders that never attach.
    // Attached roots keep their Pulse alive through the attach listener.
    private val pulses = WeakHashMap<View, WeakReference<Pulse>>()
    private fun pulseAt(root: View): Pulse? = pulses[root]?.get()
    private fun livePulses(): List<Pulse> = pulses.values.mapNotNull { it.get() }
    // Like Pulse, a watch is strongly held by the holder's attach listener,
    // not by the weak map. Prefetched, never-attached views stay collectible.
    private val lateWatches = WeakHashMap<View, WeakReference<LateTranslationWatch>>()
    private fun watchAt(root: View): LateTranslationWatch? = lateWatches[root]?.get()
    private fun stopWatching(root: View) {
        lateWatches.remove(root)?.get()?.stop()
    }
    private val bindingGenerations = WeakHashMap<View, Long>()
    private val bindingLifecycle = WeakHashMap<View, AppleTranslationBindingLifecycle>()
    private val occurrenceIndex = AppleTranslationOccurrenceIndex()
    private val lastFocusMissByOwner = WeakHashMap<View, Pair<AppleTranslationFocusMissReason, Int?>>()
    private var lastFocusSongId: String? = null
    private var lastFocusRevision = -1L
    private val contextResolver = AppleTranslationContextResolver(byHolder, occurrenceIndex)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var refreshScheduled = false
    private var refreshDeadlineMs = Long.MAX_VALUE
    private val sharedRefresh = object : Runnable {
        override fun run() {
            refreshScheduled = false
            refreshDeadlineMs = Long.MAX_VALUE
            val visible = refreshVisibleGroups()
            scheduleRefresh(if (visible) 100L else 400L)
        }
    }

    private fun scheduleRefresh(delayMs: Long = 0L) {
        // A RecyclerView can bind an offscreen holder that never attaches.
        // Such a pending bind must not keep a 400-ms UI timer alive forever.
        if (livePulses().none { it.isRunning && it.root.isAttachedToWindow }) return
        val deadline = SystemClock.uptimeMillis() + delayMs
        if (refreshScheduled && deadline >= refreshDeadlineMs) return
        if (refreshScheduled) mainHandler.removeCallbacks(sharedRefresh)
        refreshScheduled = true
        refreshDeadlineMs = deadline
        mainHandler.postDelayed(sharedRefresh, delayMs)
    }

    private fun stopRefreshIfIdle() {
        if (livePulses().any { it.isRunning && it.root.isAttachedToWindow }) return
        mainHandler.removeCallbacks(sharedRefresh)
        refreshScheduled = false
        refreshDeadlineMs = Long.MAX_VALUE
    }

    /** Reuse the existing one-per-presentation repaint; no extra seek timer,
     * cached seek target or unverified translation clock is introduced.
     * Seek callbacks may arrive off the UI thread, so only touch weak holder
     * maps and Android Views from the posted main-thread task. */
    fun refreshForAcceptedSeek(songId: String?, revision: Long) {
        if (songId.isNullOrBlank()) return
        mainHandler.post {
            val currentSong = runCatching(presentedSongId).getOrNull()
            val currentRevision = runCatching(presentedRevision).getOrNull() ?: return@post
            if (livePulses().any { pulse ->
                    AppleTranslationSeekWakePolicy.shouldWake(
                        requestedSongId = songId,
                        requestedRevision = revision,
                        presentedSongId = currentSong,
                        presentedRevision = currentRevision,
                        pulseSongId = pulse.ctx.songId,
                        pulseRevision = pulse.ctx.revision,
                        attached = pulse.root.isAttachedToWindow,
                        running = pulse.isRunning,
                    )
                }
            ) scheduleRefresh(0L)
        }
    }

    fun remember(
        holder: Any?,
        songId: String?,
        sourceText: String?,
        beginMs: Long,
        endMs: Long,
        translation: String,
        revision: Long,
        adapterPosition: Int? = null,
        adapterOwner: Any? = null,
        displayedSourceText: String? = null,
        nativeFocusWindow: AppleTimedReadingOccurrenceWindow? = null,
    ) {
        if (songId.isNullOrBlank() || sourceText.isNullOrBlank() ||
            beginMs < 0L || endMs <= beginMs || translation.isBlank()
        ) return
        val ctx = AppleTranslationLineContext(
            songId, sourceText, beginMs, endMs, translation, revision,
            displayedSourceText, nativeFocusWindow,
        )
        byHolder.remember(holder, ctx, adapterOwner, adapterPosition)
        occurrenceIndex.remember(
            ctx, adapterOwner, adapterPosition, directHolderBound = holder != null,
        )
        // A getter may run after all three initial timed binds have expired.
        // Wake only its SAME native holder occurrence; never scan/observe all
        // ordinary blank translation rows. View work stays on the UI thread.
        holder?.let { nativeHolder ->
            val pending = pendingGetterWakes[nativeHolder] ?: return@let
            val pendingAdapter = pending.adapterOwner.get()
            if (pendingAdapter == null) {
                pendingGetterWakes.remove(nativeHolder)
                return@let
            }
            if (!AppleTranslationGetterWakePolicy.shouldWake(
                    pending.songId, pending.revision,
                    pending.adapterPosition, pendingAdapter,
                    songId, revision, adapterPosition, adapterOwner,
                )
            ) return@let
            pendingGetterWakes.remove(nativeHolder)
            mainHandler.post {
                val currentRoot = pending.root.get() ?: return@post
                if (bindingGenerations[currentRoot] != pending.generation ||
                    presentedSongId() != pending.songId ||
                    presentedRevision() != pending.revision || !pending.owned()
                ) return@post
                AppleLyricUiRuntimeProbe.record(
                    "meaning_getter_wake", "knownAdapterRows=1", currentRoot,
                )
                // The existing bounded listener survives a detached holder
                // and will retry on its next genuine attach, not on a timer.
                watchLateTranslation(
                    currentRoot, pending.generation, pending.owned, pending.rebind,
                    wakeImmediately = true,
                )
            }
        }
    }

    /** Called even for initially blank native meaning, while the host's
     * adapter onBind still exposes the true holder/position. A reused line
     * wrapper observed in two occurrences is permanently ambiguous for this
     * presentation and may not restore an unscoped late getter. */
    fun noteScopedNativeLine(
        nativeLine: Any?, holder: Any?, adapterOwner: Any?, adapterPosition: Int?,
        stamp: AppleTranslationNativeLineStamp,
    ) {
        // Root generations and View probes are UI-thread owned; a native
        // background getter may not take a shortcut around that ownership.
        if (Looper.myLooper() != Looper.getMainLooper()) return
        if (nativeLine == null || holder == null || adapterOwner == null ||
            adapterPosition == null || adapterPosition < 0 ||
            stamp.songId.isBlank() || stamp.sourceText.isBlank() ||
            stamp.beginMs < 0 || stamp.endMs <= stamp.beginMs
        ) return
        val root = rootsByHolder[holder]?.get() ?: return
        val generation = bindingGenerations[root] ?: return
        val old = ownersByNativeLine[nativeLine]
        if (old != null && old.stamp.songId == stamp.songId &&
            old.stamp.revision == stamp.revision
        ) {
            if (old.ambiguous) return
            if (!AppleTranslationNativeLineProvenancePolicy.sameOccurrence(
                    old.holder.get(), old.adapter.get(), old.position,
                    holder, adapterOwner, adapterPosition,
                ) || old.root.get() !== root
            ) {
                old.ambiguous = true
                return
            }
        }
        ownersByNativeLine[nativeLine] = ScopedNativeLineOwner(
            holder = WeakReference(holder), root = WeakReference(root),
            adapter = WeakReference(adapterOwner), position = adapterPosition,
            generation = generation, stamp = stamp,
        )
    }

    /** Restore only provenance that was witnessed on this exact native line
     * instance during a scoped holder bind, without guessing by source text. */
    fun resolveUnscopedNativeLine(
        nativeLine: Any?, stamp: AppleTranslationNativeLineStamp,
    ): ResolvedNativeLineOwner? {
        if (Looper.myLooper() != Looper.getMainLooper()) return null
        val old = nativeLine?.let { ownersByNativeLine[it] } ?: return null
        val holder = old.holder.get() ?: return null
        val root = old.root.get() ?: return null
        val adapter = old.adapter.get() ?: return null
        if (!AppleTranslationNativeLineProvenancePolicy.canRestore(
                old.stamp, stamp,
                sameGeneration = bindingGenerations[root] == old.generation,
                sameHolderRoot = rootsByHolder[holder]?.get() === root,
                ambiguous = old.ambiguous,
            ) || presentedSongId() != stamp.songId ||
            presentedRevision() != stamp.revision
        ) return null
        AppleLyricUiRuntimeProbe.record(
            "meaning_unscoped_owner_restored", "knownAdapterRows=1", root,
        )
        return ResolvedNativeLineOwner(holder, adapter, old.position)
    }

    fun beginHolderBinding(holder: Any?, root: View?) {
        byHolder.clear(holder)
        holder?.let(pendingGetterWakes::remove)
        if (root == null) holder?.let(rootsByHolder::remove)
        root?.let { view ->
            holder?.let { rootsByHolder[it] = WeakReference(view) }
            stopWatching(view)
            // The native row may be rebound without changing any of its
            // content. Keep the overlay until completed bind can verify it.
            bindingLifecycle.getOrPut(view) { AppleTranslationBindingLifecycle() }
                .beginHolderBind()
            bindingGenerations[view] = (bindingGenerations[view] ?: 0L) + 1L
        }
    }

    /** Watch native translation content AND its Japanese source proof, not
     * animated karaoke alpha or injected ReadingView layout. The fingerprint
     * never leaves the Apple process. */
    private fun meaningLayoutFingerprint(root: View): Int {
        var fingerprint = 31 * root.width + root.height
        fun visit(view: View, depth: Int) {
            if (depth > 12) return
            when (view) {
                is TextView -> {
                    if (view.javaClass.simpleName == "ReadingView") return
                    val name = runCatching {
                        view.resources.getResourceEntryName(view.id)
                    }.getOrNull()
                    if (name == "lyrics_translation_line" ||
                        name == "song_lyrics_word" || name.isNullOrEmpty()
                    ) {
                        fingerprint = 31 * fingerprint + view.text.toString().hashCode()
                        fingerprint = 31 * fingerprint + view.visibility
                        fingerprint = 31 * fingerprint + view.width
                        fingerprint = 31 * fingerprint + view.height
                    }
                }
                is ViewGroup -> {
                    val entry = runCatching {
                        view.resources.getResourceEntryName(view.id)
                    }.getOrNull()
                    if (entry?.contains("translation", ignoreCase = true) == true) {
                        fingerprint = 31 * fingerprint + view.childCount
                        fingerprint = 31 * fingerprint + view.width
                        fingerprint = 31 * fingerprint + view.height
                        fingerprint = 31 * fingerprint + view.visibility
                    }
                    for (index in 0 until view.childCount) visit(view.getChildAt(index), depth + 1)
                }
            }
        }
        visit(root, 0)
        return fingerprint
    }

    /** For a missing getter context, an actual visible host translation cell
     * plus readable source and exact adapter position is positive evidence to
     * await an upcoming native getter. An empty or unknown cell is not. */
    private fun hasVisibleNamedNativeMeaning(root: View): Boolean {
        fun visit(view: View, depth: Int): Boolean {
            if (depth > 12 || view.visibility != View.VISIBLE) return false
            if (view is TextView) return view.text.isNotBlank() && runCatching {
                view.resources.getResourceEntryName(view.id)
            }.getOrNull() == "lyrics_translation_line"
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    if (visit(view.getChildAt(index), depth + 1)) return true
                }
            }
            return false
        }
        return visit(root, 0)
    }

    private inner class LateTranslationWatch(
        private val root: View,
        private val generation: Long,
        private val owned: () -> Boolean,
        private val rebind: (View) -> Boolean,
    ) : View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalLayoutListener {
        private val gate = AppleTranslationLateLayoutRetryGate(meaningLayoutFingerprint(root))
        private var observer: ViewTreeObserver? = null
        private var scheduled = false
        private var stopped = false

        fun start() {
            root.addOnAttachStateChangeListener(this)
            if (root.isAttachedToWindow) observeLayout() // Not an attach event.
        }

        /** A verified translation getter is itself new evidence: do not
         * require an unrelated global layout event to try its holder. */
        fun wakeAfterGetter() {
            request(gate.onAttach(stillOwned(), rebindAlreadyQueued = scheduled))
        }

        private fun observeLayout() {
            val current = root.viewTreeObserver
            if (!current.isAlive || observer === current) return
            observer?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(this)
            current.addOnGlobalLayoutListener(this)
            observer = current
        }

        private fun stillOwned(): Boolean = !stopped &&
            watchAt(root) === this && bindingGenerations[root] == generation &&
            owned()

        /** A queued callback from an OLD holder generation must not remove
         * the new generation's watcher from the same recycled root. */
        private fun removeSelf() {
            if (watchAt(root) === this) stopWatching(root) else stop()
        }

        private fun request(decision: AppleTranslationLateLayoutDecision) {
            when (decision) {
                AppleTranslationLateLayoutDecision.IGNORE -> Unit
                AppleTranslationLateLayoutDecision.STOP -> removeSelf()
                AppleTranslationLateLayoutDecision.REBIND -> {
                    if (scheduled) return
                    scheduled = true
                    root.post {
                        scheduled = false
                        val ownedNow = stillOwned()
                        val attachedNow = root.isAttachedToWindow
                        if (!gate.beginRebind(
                                attached = attachedNow,
                                owned = ownedNow,
                            )
                        ) {
                            if (ownedNow && !attachedNow) AppleLyricUiRuntimeProbe.record(
                                "meaning_late_rebind_skipped",
                                "attempt=${gate.rebindCount} rowBound=0", root,
                            )
                            if (gate.isExhausted) removeSelf()
                            return@post
                        }
                        val bound = runCatching { rebind(root) }.getOrDefault(false)
                        AppleLyricUiRuntimeProbe.record(
                            if (bound) "meaning_late_rebind_bound" else "meaning_late_rebind_pending",
                            "attempt=${gate.rebindCount} rowBound=${if (bound) 1 else 0}",
                            root,
                        )
                        if (bound || gate.isExhausted) removeSelf()
                    }
                }
            }
        }

        override fun onGlobalLayout() {
            if (scheduled) return
            request(gate.observe(meaningLayoutFingerprint(root), stillOwned()))
        }

        override fun onViewAttachedToWindow(view: View) {
            observeLayout()
            request(gate.onAttach(stillOwned(), rebindAlreadyQueued = scheduled))
        }

        override fun onViewDetachedFromWindow(view: View) {
            observer?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(this)
            observer = null
            // RecyclerView may park a prefetched holder before its first real
            // attach. The listener sleeps here; a new native bind cancels it.
        }

        fun stop() {
            if (stopped) return
            stopped = true
            root.removeOnAttachStateChangeListener(this)
            observer?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(this)
            observer = null
        }
    }

    private fun watchLateTranslation(
        root: View,
        generation: Long,
        owned: () -> Boolean,
        rebind: (View) -> Boolean,
        wakeImmediately: Boolean = false,
    ) {
        watchAt(root)?.let { existing ->
            if (wakeImmediately) existing.wakeAfterGetter()
            return
        }
        val watch = LateTranslationWatch(root, generation, owned, rebind)
        lateWatches[root] = WeakReference(watch)
        watch.start()
        if (wakeImmediately) watch.wakeAfterGetter()
    }

    fun bind(
        holder: Any?,
        root: View?,
        currentSongId: String?,
        revision: Long,
        enabled: Boolean,
        playbackPositionMs: () -> Long?,
        observedSourceCells: List<String> = emptyList(),
        observeSourceCells: (View) -> List<String> = { observedSourceCells },
        holderAdapterPosition: Int? = null,
        adapterOwner: Any? = null,
        retry: Int = 0,
        isCurrent: () -> Boolean = { true },
        liveMeaningEligible: () -> Boolean = { true },
    ): Boolean {
        root ?: return false
        if (!isCurrent()) return false
        if (!enabled) stopWatching(root)
        // A direct native getter may reach bind before the holder-start hook.
        // Register even that initial generation so its first valid painter
        // has an observable owner rather than failing the draw gate forever.
        val generation = bindingGenerations.getOrPut(root) { 0L }
        fun ownsBind(): Boolean = bindingGenerations[root] == generation &&
            runCatching { isCurrent() }.getOrDefault(false)
        // Keep an identical live row's foreground across repeated native
        // onBind callbacks. An outgoing cleanup must not clear an incoming
        // pulse's lifecycle or its late-layout observer.
        fun stopOldPulse(force: Boolean = false) {
            if ((retry == 0 || force) && ownsBind()) {
                pulses.remove(root)?.get()?.stop()
                if (AppleNativeTranslationHighlightPolicy.mayCompletePulseCleanup(
                        ownsBind(), pulseAt(root) != null,
                    )
                ) bindingLifecycle[root]?.painterStopped()
            }
        }
        // No callback stored under a weak holder key may close over the root
        // or holder. The getter wake and layout watcher can share this safe
        // rebound path while using different (initial/late) retry levels.
        fun weakRebind(retryLevel: Int): (View) -> Boolean {
            val hadHolder = holder != null
            val weakHolder = holder?.let { WeakReference(it) }
            val hadAdapter = adapterOwner != null
            val weakAdapter = adapterOwner?.let { WeakReference(it) }
            return { currentRoot ->
                val reboundHolder = weakHolder?.get()
                val reboundAdapter = weakAdapter?.get()
                if ((hadHolder && reboundHolder == null) ||
                    (hadAdapter && reboundAdapter == null)
                ) false else bind(
                    reboundHolder, currentRoot, currentSongId, revision, enabled,
                    playbackPositionMs,
                    observedSourceCells = observeSourceCells(currentRoot),
                    observeSourceCells = observeSourceCells,
                    holderAdapterPosition = holderAdapterPosition,
                    adapterOwner = reboundAdapter,
                    retry = retryLevel, isCurrent = isCurrent,
                    liveMeaningEligible = liveMeaningEligible,
                )
            }
        }
        fun retryAfterLayout(knownContext: Boolean = false) {
            if (!enabled || !ownsBind()) return
            val attached = root.isAttachedToWindow
            val watchWindow = retry == 3 || retry == 0 && !attached
            if (watchWindow && AppleTranslationLateWatchArmPolicy.shouldWatch(
                    retry = retry,
                    attached = attached,
                    presentationKnown = !currentSongId.isNullOrBlank(),
                    contextKnown = knownContext,
                    namedMeaningPresent = !knownContext && hasVisibleNamedNativeMeaning(root),
                    readableSource = AppleNativeTranslationHighlightPolicy
                        .sourceCellsHaveReadableText(observedSourceCells),
                    adapterKnown = adapterOwner != null,
                    positionKnown = holderAdapterPosition != null && holderAdapterPosition >= 0,
                )
            ) {
                // A prefetched detached holder can miss all timed callbacks.
                // A visible holder can also finish its native translation
                // layout AFTER the final timed retry. Observe real changes
                // with four additional bounded, generation-safe chances.
                watchLateTranslation(
                    root = root,
                    generation = generation,
                    owned = {
                        runCatching { isCurrent() && liveMeaningEligible() }
                            .getOrDefault(false)
                    },
                    rebind = weakRebind(retryLevel = 4),
                )
            }
            if (retry >= 3) return
            root.postDelayed({
                if (bindingGenerations[root] == generation &&
                    root.isAttachedToWindow && isCurrent() && liveMeaningEligible()
                ) bind(
                    holder, root, currentSongId, revision, enabled,
                    playbackPositionMs, observedSourceCells = observeSourceCells(root),
                    observeSourceCells = observeSourceCells,
                    holderAdapterPosition = holderAdapterPosition,
                    adapterOwner = adapterOwner,
                    retry = retry + 1, isCurrent = isCurrent,
                    liveMeaningEligible = liveMeaningEligible,
                )
            }, when (retry) {
                0 -> 24L
                1 -> 96L
                else -> 220L
            })
        }
        // A holder may be bound repeatedly while its lyric line is visible;
        // consuming this context on the first pass made subsequent calls lose
        // their source clock and log translation_context_missing.
        val ctx = contextResolver.resolve(
            holder, currentSongId, revision, adapterOwner, holderAdapterPosition,
            observedSourceCells,
            displaySource = { candidate ->
                candidate.displayedSourceText ?:
                    (AppleLyricTextTransform.transform(candidate.sourceText)
                        ?: candidate.sourceText)
            },
        )
        if (!ownsBind()) return false
        if (ctx == null) {
            // Apple may invoke a redundant bind before its translation getter.
            // Keep the existing painter only while the same host text is intact.
            val pending = pulseAt(root)
            val keepPending = enabled &&
                pending?.isSafeFor(
                    currentSongId, revision, holderAdapterPosition, adapterOwner,
                    observedSourceCells,
                ) == true
            if (keepPending) pending?.authorizeVerifiedBinding(generation)
            if (!keepPending) {
                // A later retry can first observe the recycled native source
                // after the initial pass saw no cells. Never preserve the
                // previous row's foreground just because retry > 0.
                if (pending != null) AppleLyricUiRuntimeProbe.record(
                    "translation_pending_rebind_rejected",
                    "oldAdapterKnown=${if (pending.adapterPosition != null) 1 else 0} " +
                        "newAdapterKnown=${if (holderAdapterPosition != null) 1 else 0} " +
                        "samePosition=${if (pending.adapterPosition == holderAdapterPosition) 1 else 0} " +
                        "sourceCells=${observedSourceCells.size} retry=$retry",
                    root,
                )
                stopOldPulse(force = true)
                if (!ownsBind()) return false
                if (enabled && holder != null && !currentSongId.isNullOrBlank() &&
                    adapterOwner != null && holderAdapterPosition != null &&
                    holderAdapterPosition >= 0
                ) {
                    pendingGetterWakes[holder] = PendingGetterWake(
                        root = WeakReference(root), generation = generation,
                        songId = currentSongId, revision = revision,
                        adapterPosition = holderAdapterPosition,
                        adapterOwner = WeakReference(adapterOwner),
                        owned = {
                            runCatching { isCurrent() && liveMeaningEligible() }
                                .getOrDefault(false)
                        },
                        rebind = weakRebind(retryLevel = 0),
                    )
                }
            }
            AppleLyricUiRuntimeProbe.record(
                "translation_context_missing",
                "holderPresent=${if (holder != null) 1 else 0} " +
                    "sourceCells=${observedSourceCells.size} attempt=${retry + 1} " +
                    "knownAdapterRows=${if (holderAdapterPosition != null) 1 else 0}",
                root,
            )
            retryAfterLayout()
            return keepPending
        }
        holder?.let { nativeHolder ->
            val pending = pendingGetterWakes[nativeHolder]
            if (pending?.root?.get() === root && pending.generation == generation)
                pendingGetterWakes.remove(nativeHolder)
        }
        if (!enabled || ctx.songId != currentSongId || ctx.revision != revision) {
            stopOldPulse(force = true)
            if (ownsBind()) stopWatching(root)
            return false
        }
        val old = pulseAt(root)
        if (old != null && (!old.isSafeFor(
                currentSongId, revision, holderAdapterPosition, adapterOwner,
                observedSourceCells,
            ) || AppleNativeTranslationHighlightPolicy.mustStopPendingForContext(
                old.ctx, ctx, old.adapterPosition, currentSongId, revision,
                holderAdapterPosition, observedSourceCells, old.adapterOwner,
                adapterOwner, old.ctx.displayedSourceText ?:
                    (AppleLyricTextTransform.transform(old.ctx.sourceText)
                        ?: old.ctx.sourceText),
            ))
        ) stopOldPulse(force = true)
        if (!ownsBind()) return false

        // Opaque/empty word views are not contradictory proof. However, when
        // actual readable Japanese cells disagree with a context (even a
        // fresh getter while native views are still from the previous bind),
        // never install a painter on the old cells. Displayed source respects
        // the exact word split under optional Traditional→Simplified mode.
        if (AppleNativeTranslationHighlightPolicy.sourceCellsHaveReadableText(
                observedSourceCells,
            ) &&
            !AppleNativeTranslationHighlightPolicy.sourceCellsMatchExactly(
                ctx.sourceText, observedSourceCells,
                ctx.displayedSourceText ?:
                    (AppleLyricTextTransform.transform(ctx.sourceText) ?: ctx.sourceText),
            )
        ) {
            AppleLyricUiRuntimeProbe.record(
                "translation_source_mismatch",
                "sourceCells=${observedSourceCells.size} attempt=${retry + 1}",
                root,
            )
            retryAfterLayout(knownContext = true)
            return false
        }
        fun idName(view: View): String? = runCatching {
            view.resources.getResourceEntryName(view.id)
        }.getOrNull()
        fun visibleMeaningPath(cell: View): Boolean {
            var parent: View? = cell
            while (parent != null) {
                // Ignore alpha and window attachment: a prefetched row may
                // be detached, and our own pulse sets native alpha to 0.
                if (parent.visibility != View.VISIBLE) return false
                if (parent !== cell && idName(parent).orEmpty()
                        .contains("pronunciation", ignoreCase = true)
                ) return false
                if (parent === root) return true
                parent = parent.parent as? View
            }
            return false
        }
        val texts = mutableListOf<TextView>()
        val meaningCandidates = mutableListOf<AppleMeaningCellCandidate>()
        fun scan(view: View, depth: Int) {
            if (depth > 12) return
            if (view is TextView) {
                // The injected Hangul ReadingView is not a Korean meaning
                // line, even if its text happens to occur in the translation.
                if (view.javaClass.simpleName == "ReadingView") return
                val entry = idName(view)
                val content = view.text.toString()
                if (entry == "lyrics_translation_line" ||
                    (entry.isNullOrEmpty() &&
                        AppleNativeTranslationHighlightPolicy.shouldRenderTranslationCell(
                            null, ctx.translation, content,
                        ))
                ) {
                    texts.add(view)
                    meaningCandidates.add(AppleMeaningCellCandidate(
                        entry, content, visibleMeaningPath(view),
                    ))
                }
            } else if (view is ViewGroup) {
                for (i in 0 until view.childCount) scan(view.getChildAt(i), depth + 1)
            }
        }
        scan(root, 0)
        if (texts.isEmpty()) {
            stopOldPulse()
            AppleLyricUiRuntimeProbe.record(
                "translation_cell_missing",
                "candidateTextLen=${ctx.translation.length} attempt=${retry + 1}",
                root,
            )
            retryAfterLayout(knownContext = true)
            return false
        }

        // Named native meaning cells take precedence. Inspect *all* named
        // visible fragments, including old ones whose text differs, so no
        // partial selection can be mistaken for complete new translation.
        val translationView = AppleNativeTranslationHighlightPolicy.selectMeaningCellIndices(
            ctx.translation, meaningCandidates,
        ).map(texts::get)
        if (translationView.isEmpty()) {
            stopOldPulse()
            retryAfterLayout(knownContext = true)
            return false
        }
        if (!AppleNativeTranslationHighlightPolicy.verifiedCompleteMeaning(
                ctx.translation, translationView.map { it.text.toString() },
            )
        ) {
            // A newly arriving translated line can share a prefix with the
            // previous one. Do not paint an incomplete/duplicated native
            // meaning using the new Japanese lyric's time window.
            stopOldPulse(force = true)
            AppleLyricUiRuntimeProbe.record(
                "translation_cells_incomplete",
                "meaningCells=${translationView.size} attempt=${retry + 1}",
                root,
            )
            retryAfterLayout(knownContext = true)
            return false
        }
        if (!ownsBind()) return false
        val existing = pulseAt(root)
        val lifecycle = bindingLifecycle.getOrPut(root) { AppleTranslationBindingLifecycle() }
        val canReuse = existing?.matches(
            ctx, translationView, holderAdapterPosition, adapterOwner,
        ) == true
        if (!ownsBind()) return false
        val lifecycleResult = lifecycle.completeHolderBind(
            generation, ctx,
            sameViews = canReuse,
            controlledTextsIntact = canReuse,
        )
        if (canReuse && lifecycleResult == AppleTranslationBindResult.REUSE) {
            existing?.updatePlaybackPosition(playbackPositionMs)
            existing?.updateVerifiedContext(ctx)
            existing?.authorizeVerifiedBinding(generation)
            lifecycle.painterInstalled(ctx)
            stopWatching(root)
            scheduleRefresh()
            return true
        }
        pulses.remove(root)?.get()?.stop()
        if (!AppleNativeTranslationHighlightPolicy.mayCompletePulseCleanup(
                ownsBind(), pulseAt(root) != null,
            )
        ) return false
        lifecycle.painterStopped()
        AppleLyricUiRuntimeProbe.record(
            "translation_cells_bound",
            "meaningCells=${translationView.size} " +
                "lineDurationMs=${ctx.endMs - ctx.beginMs} attempt=${retry + 1}",
            root,
        )
        if (!ownsBind()) return false
        val pulse = Pulse(
            root, ctx, holderAdapterPosition, adapterOwner,
            translationView, playbackPositionMs,
            acceptedGeneration = generation,
            isLivePaintOwner = { candidate, acceptedGeneration ->
                AppleNativeTranslationHighlightPolicy.mayPaintInstalledMeaning(
                    verifiedOwner = AppleTranslationPaintOwnershipPolicy.canPaint(
                        running = candidate.isRunning,
                        controlledTextsIntact = candidate.textsIntact(),
                        registered = pulseAt(root) === candidate,
                        acceptedGeneration = acceptedGeneration,
                        holderGeneration = bindingGenerations[root],
                        context = candidate.ctx,
                        presentedSongId = presentedSongId(),
                        presentedRevision = presentedRevision(),
                        indexedSongId = occurrenceIndex.indexedSongId,
                        indexedRevision = occurrenceIndex.indexedRevision,
                    ),
                    meaningEligibleNow = AppleNativeTranslationHighlightPolicy
                        .safeCurrentMeaningEligibility(currentMeaningEligible),
                )
            },
            onScheduleRefresh = { scheduleRefresh() },
            onDetach = { old, detached ->
                if (pulseAt(detached) === old) {
                    pulses.remove(detached)
                    bindingLifecycle[detached]?.painterStopped()
                }
                stopRefreshIfIdle()
            },
            onPark = { stopRefreshIfIdle() },
        )
        pulses[root] = WeakReference(pulse)
        lifecycle.painterInstalled(ctx)
        stopWatching(root)
        pulse.start()
        scheduleRefresh()
        return true
    }

    private fun groupOwner(root: View): View {
        var ancestor: View? = root
        while (ancestor != null) {
            if (AppleTranslationRecyclerOwnerPolicy.isNativeRecyclerView(ancestor)) return ancestor
            ancestor = ancestor.parent as? View
        }
        return root.rootView
    }

    /** One runnable per entire presentation, not one runnable per bound row.
     * The old per-holder timers each walked all pulses, making the amount of
     * UI work grow quadratically with visible lyric row count. */
    private fun refreshVisibleGroups(): Boolean {
        val snapshot = livePulses()
        fun retire(pulse: Pulse) {
            pulse.stop()
            if (pulseAt(pulse.root) === pulse) {
                pulses.remove(pulse.root)
                bindingLifecycle[pulse.root]?.painterStopped()
            }
        }
        // A menu toggle usually causes a native full rebind, but the host can
        // defer and abandon it while computing layout. A previously installed
        // painter must still be retired by our shared refresh owner.
        if (!AppleNativeTranslationHighlightPolicy.safeCurrentMeaningEligibility(
                currentMeaningEligible,
            )
        ) {
            snapshot.forEach { retire(it) }
            return false
        }
        val currentSong = presentedSongId()
        val currentRevision = presentedRevision()
        if (lastFocusSongId != currentSong || lastFocusRevision != currentRevision) {
            lastFocusMissByOwner.clear()
            lastFocusSongId = currentSong
            lastFocusRevision = currentRevision
        }
        snapshot.filter { stale ->
            !stale.textsIntact() || stale.ctx.songId != currentSong ||
                stale.ctx.revision != currentRevision
        }.forEach { stale ->
            // The native holder may still be attached during a track swap.
            // Remove its old foreground before the new playback clock can
            // accidentally focus the outgoing song's meaning.
            retire(stale)
        }
        val attached = snapshot.filter { pulse ->
            pulse.isRunning && pulse.root.isAttachedToWindow && pulse.textsIntact()
        }
        if (attached.isEmpty()) {
            lastFocusMissByOwner.clear()
            return false
        }
        val attachedGroups = attached.groupBy(::groupOwnerOfPulse)
        // A RecyclerView can detach every painter and later reattach a new
        // binding episode with the same source row and cause. Report that new
        // episode instead of inheriting the old unresolved reason silently.
        lastFocusMissByOwner.keys.retainAll(attachedGroups.keys)
        attachedGroups.forEach { (owner, rows) ->
            // A recycled native holder can temporarily coexist with its
            // previous revision. There must be just one focused meaning for
            // this entire RecyclerView, never one per revision group.
            val songRows = rows.filter { pulse ->
                AppleTranslationLivePresentationPolicy.canFocus(
                    pulseSongId = pulse.ctx.songId,
                    pulseRevision = pulse.ctx.revision,
                    presentedSongId = currentSong,
                    presentedRevision = currentRevision,
                    indexedSongId = occurrenceIndex.indexedSongId,
                    indexedRevision = occurrenceIndex.indexedRevision,
                )
            }
            val nativeActive = if (AppleTranslationRecyclerOwnerPolicy.isNativeRecyclerView(owner))
                nativeActivePositions(owner) else null
            // Revoked painters remain useful as negative ownership evidence,
            // but should not supply the shared player's position.
            val positionMs = songRows.firstOrNull { it.hasVerifiedPaintOwnership() }
                ?.let { runCatching { it.currentPlaybackPosition() }.getOrNull() }
            val candidateRows = songRows.map { pulse ->
                AppleTranslationFocusCandidate(
                    pulse.adapterPosition, pulse.ctx.focusBeginMs, pulse.ctx.focusEndMs,
                    paintOwned = pulse.hasVerifiedPaintOwnership(),
                )
            }
            val verifiedNativeRow = if (positionMs != null && nativeActive != null &&
                AppleTranslationRecyclerOwnerPolicy.isNativeRecyclerView(owner)
            ) verifiedNativeTimedPosition(owner, nativeActive, positionMs) else null
            val selected = AppleTranslationFocusPolicy.select(
                rows = candidateRows,
                nativeActive = nativeActive,
                positionMs = positionMs,
                verifiedNativeActiveRow = verifiedNativeRow,
            )
            // Record only a *change* in unresolved cause/adapter row. The
            // same 100-ms repaint must not generate high-frequency traces.
            val unresolved = if (selected == null && candidateRows.isNotEmpty())
                AppleTranslationFocusMissPolicy.classify(
                    candidateRows, positionMs, verifiedNativeRow, nativeActive, selected,
                ) else null
            val focusRow = candidateRows.firstOrNull { row ->
                row.adapterPosition != null &&
                    AppleNativeTranslationHighlightPolicy.lineActive(
                        positionMs, row.beginMs, row.endMs,
                    )
            }?.adapterPosition
            val missSnapshot = unresolved?.let { it to focusRow }
            if (missSnapshot != lastFocusMissByOwner[owner]) {
                if (unresolved == null) lastFocusMissByOwner.remove(owner)
                else {
                    lastFocusMissByOwner[owner] = unresolved to focusRow
                    AppleLyricUiRuntimeProbe.record(
                        "meaning_focus_unresolved",
                        "ownerDecision=${unresolved.code} attachedRows=${candidateRows.size} " +
                            "activeCount=${nativeActive?.size ?: 0} " +
                            "timedCandidates=${candidateRows.count { candidate ->
                                AppleNativeTranslationHighlightPolicy.lineActive(
                                    positionMs, candidate.beginMs, candidate.endMs,
                                )
                            }} " +
                            "paintOwnedCandidates=${candidateRows.count { it.paintOwned }} " +
                            "verifiedRowKnown=${if (verifiedNativeRow != null) 1 else 0} " +
                            "knownAdapterRows=${candidateRows.count { it.adapterPosition != null }} " +
                            (focusRow?.let { "position=$it" } ?: ""),
                        owner,
                    )
                }
            }
            // Retire the previously lit meaning before lighting its
            // successor; all updates still share the same sampled clock.
            val winner = selected?.let(songRows::getOrNull)
            rows.forEach { pulse -> if (pulse !== winner) pulse.render(false) }
            winner?.render(true)
        }
        return attached.any { it.root.isShown }
    }

    private fun groupOwnerOfPulse(pulse: Pulse): View = groupOwner(pulse.root)

    private class Pulse(
        val root: View,
        context: AppleTranslationLineContext,
        val adapterPosition: Int?,
        val adapterOwner: Any?,
        views: List<TextView>,
        private var playbackPositionMs: () -> Long?,
        private var acceptedGeneration: Long,
        private val isLivePaintOwner: (Pulse, Long) -> Boolean,
        private val onScheduleRefresh: () -> Unit,
        private val onDetach: (Pulse, View) -> Unit,
        private val onPark: () -> Unit,
    ) : View.OnAttachStateChangeListener {
        var ctx: AppleTranslationLineContext = context
            private set

        fun updateVerifiedContext(candidate: AppleTranslationLineContext) {
            if (ctx.sameMeaningOccurrence(candidate)) ctx = candidate
        }

        private data class SavedStyle(
            val view: TextView,
            val colors: android.content.res.ColorStateList,
            val opacity: Float,
            val originalText: CharSequence,
            var controlledText: CharSequence,
            var capturedCharacters: String,
            var hiddenByPulse: Boolean = false,
        )
        private val originals = views.map { view ->
            val text = view.text
            SavedStyle(view, view.textColors, view.alpha, text, text, text.toString())
        }
        private val inactiveColor = Color.rgb(145, 145, 145)

        /**
         * Apple draws Korean meaning through a colored Spanned CharSequence.
         * TextView.setTextColor() cannot override spans, so the upper half of
         * wrapped lyrics kept the native gradient even when the line was
         * active. Strip only color spans once on bind; preserve typeface,
         * layout, size and all non-color spans.
         */
        private fun removeConflictingColorSpans(view: TextView) {
            val source = view.text as? Spanned ?: return
            val copy = SpannableStringBuilder(source)
            val conflicting = copy.getSpans(
                0, copy.length, CharacterStyle::class.java,
            ).filter { span ->
                span is ForegroundColorSpan || span is BackgroundColorSpan ||
                    span.javaClass.simpleName.contains("gradient", ignoreCase = true) ||
                    span.javaClass.simpleName.contains("karaoke", ignoreCase = true)
            }
            if (conflicting.isEmpty()) return
            conflicting.forEach(copy::removeSpan)
            view.setText(copy, TextView.BufferType.SPANNABLE)
        }
        private var running = false
        val isRunning: Boolean get() = running
        private var lastActive: Boolean? = null
        private var lastForegroundReady: Boolean? = null
        private val bounds = Rect()
        private val foregroundTransform = AppleOverlayTranslationOffset()
        private var aboveNativeGradient: AppleKoreanTranslationForeground? = null

        private fun stillControls(saved: SavedStyle): Boolean =
            AppleNativeTranslationHighlightPolicy.isStillBound(
                saved.controlledText, saved.view.text, saved.capturedCharacters,
            )

        fun matches(
            candidate: AppleTranslationLineContext,
            cells: List<TextView>,
            candidateAdapterPosition: Int?,
            candidateAdapterOwner: Any?,
        ): Boolean {
            val sameViews = originals.size == cells.size &&
                originals.indices.all { index -> originals[index].view === cells[index] }
            val intact = originals.all { stillControls(it) }
            return running && adapterPosition == candidateAdapterPosition &&
                adapterOwner != null && adapterOwner === candidateAdapterOwner &&
                AppleNativeTranslationHighlightPolicy.canReusePulse(
                ctx, candidate, sameViews, intact,
            )
        }

        fun updatePlaybackPosition(next: () -> Long?) {
            playbackPositionMs = next
        }

        /** Only the caller's same-row source/adapter verification may renew
         * an old foreground after beginHolderBinding revoked its generation. */
        fun authorizeVerifiedBinding(generation: Long) {
            acceptedGeneration = generation
        }

        private fun ownsCurrentPaint(): Boolean = running &&
            isLivePaintOwner(this, acceptedGeneration)

        /** A recycled holder can remain attached between its bind-start and
         * its next verified bind, but must not compete for another row's focus. */
        fun hasVerifiedPaintOwnership(): Boolean = ownsCurrentPaint()

        fun currentPlaybackPosition(): Long? = playbackPositionMs()

        fun textsIntact(): Boolean = originals.all { stillControls(it) }

        fun isSafeFor(
            songId: String?,
            revision: Long,
            currentAdapterPosition: Int?,
            currentAdapterOwner: Any?,
            observedSourceCells: List<String>,
        ): Boolean = running && textsIntact() &&
            AppleNativeTranslationHighlightPolicy.mayKeepPendingPainter(
                pending = ctx,
                boundAdapterPosition = adapterPosition,
                currentSongId = songId,
                currentRevision = revision,
                currentAdapterPosition = currentAdapterPosition,
                observedSourceCells = observedSourceCells,
                boundAdapterOwner = adapterOwner,
                currentAdapterOwner = currentAdapterOwner,
                displayedSource = ctx.displayedSourceText ?:
                    (AppleLyricTextTransform.transform(ctx.sourceText)
                        ?: ctx.sourceText),
            )

        private fun attachForeground(color: Int): Boolean {
            // If any wrapped cell has no measurable layout yet, keep Apple's
            // original meaning fully visible until the overlay can draw all
            // cells. Never hide the native fallback on a partial bind.
            if (root !is ViewGroup || root.width <= 0 || root.height <= 0 ||
                root.isLayoutRequested || originals.any { saved ->
                    !AppleNativeTranslationHighlightPolicy.canPaintMeaningFragment(
                        attached = saved.view.isAttachedToWindow,
                        shown = saved.view.isShown,
                        width = saved.view.width,
                        height = saved.view.height,
                        lineCount = saved.view.layout?.lineCount ?: 0,
                        transformSupported = foregroundTransform.capture(saved.view, root),
                        layoutPending = saved.view.isLayoutRequested,
                    )
                }
            ) {
                detachForeground()
                return false
            }
            if (aboveNativeGradient == null) {
                // FullWidthAlphaGradientFlexboxLayout masks the child even
                // after TextView.setTextColor(WHITE). A ViewOverlay on the
                // *outer lyric holder* draws this one Korean meaning on top
                // of that nested native gradient without changing Japanese
                // source words, the pronunciation vector or their clocks.
                val drawable = AppleKoreanTranslationForeground(
                    root, originals.map { it.view }, color,
                    onTransformUnsupported = {
                        // A native transformation can start after our last
                        // 100-ms owner sample. Ask the existing coalesced
                        // presentation refresh to restore the native owner
                        // immediately, scoped to this exact live generation.
                        if (ownsCurrentPaint() && textsIntact()) onScheduleRefresh()
                    },
                    onNativePaintReclaimed = {
                        if (ownsCurrentPaint() && textsIntact()) onScheduleRefresh()
                    },
                )
                drawable.bindOwner { ownsCurrentPaint() }
                drawable.syncBounds()
                if (runCatching { root.overlay.add(drawable) }.isFailure) return false
                aboveNativeGradient = drawable
            }
            aboveNativeGradient?.let { drawable ->
                drawable.syncBounds()
                drawable.setForegroundColor(color)
            }
            return aboveNativeGradient != null
        }

        private fun detachForeground() {
            aboveNativeGradient?.let { drawable ->
                drawable.stopMotionTracking()
                root.overlay.remove(drawable)
            }
            aboveNativeGradient = null
        }

        fun start() {
            if (running) return
            running = true
            root.addOnAttachStateChangeListener(this)
            originals.forEach { saved ->
                removeConflictingColorSpans(saved.view)
                saved.controlledText = saved.view.text
                saved.capturedCharacters = saved.controlledText.toString()
            }
        }

        fun stop() {
            if (!running) return
            running = false
            root.removeOnAttachStateChangeListener(this)
            detachForeground()
            originals.forEach { saved ->
                if (!stillControls(saved)) {
                    // RecyclerView may replace the text before this pulse is
                    // stopped. Never restore its old text/colors, but do undo
                    // our zero-alpha override so the next lyric isn't hidden.
                    if (saved.hiddenByPulse && saved.view.alpha <= 0.01f)
                        saved.view.alpha = 1f
                    return@forEach
                }
                saved.view.setText(saved.originalText)
                saved.view.setTextColor(saved.colors)
                saved.view.alpha = saved.opacity
            }
        }

        override fun onViewAttachedToWindow(v: View) {
            if (running) onScheduleRefresh()
        }

        override fun onViewDetachedFromWindow(v: View) {
            if (!AppleTranslationDetachedPulsePolicy.mayPark(
                    running = running,
                    stillOwned = ownsCurrentPaint(),
                    textIntact = textsIntact(),
                )
            ) {
                stop()
                onDetach(this, v)
                return
            }
            // RecyclerView can detach/reattach the *same* holder without
            // rebinding it. Keep the weak-registered, listener-owned pulse
            // dormant so onViewAttachedToWindow can rearm the shared refresh.
            // Remove our overlay and zero alpha while the holder is dormant.
            detachForeground()
            originals.forEach { saved ->
                if (saved.hiddenByPulse && stillControls(saved) &&
                    saved.view.alpha <= 0.01f
                ) saved.view.alpha = saved.opacity
                saved.hiddenByPulse = false
            }
            onPark()
        }

        fun render(active: Boolean) {
            if (!ownsCurrentPaint()) return
            val visible = root.isShown && root.getGlobalVisibleRect(bounds)
            if (visible) {
                // Both states keep the same drawable, changing its color
                // only. Switching between native and overlay at the line
                // boundary previously caused a visible one-frame flash.
                val nativeColor = if (active) Color.WHITE else inactiveColor
                val foregroundReady = attachForeground(nativeColor)
                if (!ownsCurrentPaint()) return
                val owners = AppleNativeTranslationHighlightPolicy.paintOwners(
                    lineActive = active, foregroundReady = foregroundReady,
                )
                var nativeAlphaReclaims = 0
                // Avoid a fresh filtered list on every 100-ms shared pulse.
                originals.forEach { saved ->
                    if (!ownsCurrentPaint() || !stillControls(saved)) return@forEach
                    val view = saved.view
                    // The native host can repaint its word gradient after we
                    // set the text color. Keep it hidden while the stable
                    // outer foreground paints white (active) or grey (other).
                    if (view.currentTextColor != nativeColor)
                        view.setTextColor(nativeColor)
                    if (!ownsCurrentPaint() || !stillControls(saved)) return@forEach
                    val nativeAlpha = if (owners.nativeVisible) 1f else 0f
                    if (saved.hiddenByPulse && owners.foregroundVisible &&
                        view.alpha > 0.01f
                    ) {
                        // First native→overlay handoff is intentional. Only
                        // a later host reappearance while this SAME overlay
                        // already owns paint can explain a double-layer gap.
                        nativeAlphaReclaims++
                    }
                    // Exact zero is the transfer boundary, not a tolerance.
                    // A partially visible native glyph must not coexist with
                    // the copied foreground even at very low alpha.
                    if (view.alpha != nativeAlpha) view.alpha = nativeAlpha
                    saved.hiddenByPulse = !owners.nativeVisible
                }
                if (nativeAlphaReclaims > 0 && BuildConfig.DEBUG) {
                    AppleLyricUiRuntimeProbe.recordLazy(
                        "meaning_native_alpha_takeover", root,
                    ) {
                        "nativeAlphaReclaims=$nativeAlphaReclaims " +
                            "meaningCells=${originals.size} foregroundReady=1"
                    }
                }
                if (lastActive != active || lastForegroundReady != foregroundReady) {
                    AppleLyricUiRuntimeProbe.record(
                        if (active) "translation_painter_active" else "translation_painter_inactive",
                        "foregroundReady=${if (foregroundReady) 1 else 0} " +
                            "nativeVisible=${if (owners.nativeVisible) 1 else 0} " +
                            "foregroundVisible=${if (owners.foregroundVisible) 1 else 0} " +
                            "tone=${owners.tone} " +
                            "meaningCells=${originals.size}",
                        root = root,
                    )
                }
                lastActive = active
                lastForegroundReady = foregroundReady
            }
        }
    }
}
