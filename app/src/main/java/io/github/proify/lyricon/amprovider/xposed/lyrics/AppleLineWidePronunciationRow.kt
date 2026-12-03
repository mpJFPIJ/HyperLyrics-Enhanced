package io.github.proify.lyricon.amprovider.xposed

import android.os.Build
import android.os.SystemClock
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.graphics.text.LineBreaker
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.util.TypedValue
import com.juren233.hyperlyricsenhanced.BuildConfig

/** Immutable song/revision-scoped request. The Japanese native timestamps are never edited. */
internal data class AppleLineWidePronunciationPayload(
    val songId: String,
    val lineKey: String,
    val sourceText: String,
    val pronunciation: String,
    val revision: Long,
    val sourcePriority: Int = 0,
    val lineBeginMs: Long? = null,
    val lineEndMs: Long? = null,
    val timedWords: List<AppleTimedSourceWord> = emptyList(),
    val phoneticSpans: List<ApplePronunciationSourceToken> = emptyList(),
    val repeatTimings: List<List<AppleTimedSourceWord>> = emptyList(),
    val nativeDisplay: AppleNativeReadingSourceDisplay? = null,
) {
    val rawSourceKey = AppleLineWidePronunciationRowPolicy.sourceKey(sourceText)
    val displayedSourceText: String get() = nativeDisplay?.text ?: sourceText
}

/** Each entry is one real source word and its host display form, excluding
 * unspoken separators. Only whole verified words can cross into a raw span map. */
@ConsistentCopyVisibility
internal data class AppleNativeReadingSourceDisplay private constructor(
    private val words: List<Pair<String, String>>,
) {
    val text = words.joinToString("") { it.second }

    fun rawCellTexts(cells: List<String>): List<String>? {
        var word = 0
        val rawCells = cells.map { cell ->
            val display = AppleLineWidePronunciationRowPolicy.sourceKey(cell)
            var offset = 0
            val raw = StringBuilder()
            while (offset < display.length) {
                val (source, shown) = words.getOrNull(word) ?: return null
                if (!display.startsWith(shown, offset)) return null
                raw.append(source)
                offset += shown.length
                word++
            }
            raw.toString()
        }
        return rawCells.takeIf { word == words.size }
    }

    companion object {
        fun fromWords(
            source: String, rawWords: List<String>, transform: (String) -> String,
        ): AppleNativeReadingSourceDisplay? {
            val sourceKey = AppleLineWidePronunciationRowPolicy::sourceKey
            if (sourceKey(source).isEmpty() ||
                sourceKey(rawWords.joinToString("")) != sourceKey(source)
            ) return null
            val words = rawWords.mapNotNull { word ->
                val raw = sourceKey(word)
                val shown = sourceKey(transform(word))
                if (raw.isEmpty() != shown.isEmpty()) return null
                if (raw.isEmpty()) null else raw to shown
            }
            return if (words.any { it.first != it.second }) AppleNativeReadingSourceDisplay(words)
                else null
        }
    }
}

/** Only native Japanese source measurements; injected readings are excluded. */
internal data class AppleNativeSourceMeasureKey(
    val flexWidth: Int,
    val contentWidth: Int,
    val sourceCellWidths: List<Int>,
    val sourceTextSizes: List<Float>,
    /** Native row membership, not absolute Y: inserted Hangul rows may shift
     * every later source cell without changing which source words share a row. */
    val sourceCellVisualRows: List<Int>? = null,
    /** Typeface can change at a fixed text size/width; stale reading layouts
     * must not inherit the preceding native font after a source font switch. */
    val sourceTypefaceIdentities: List<Int> = emptyList(),
    /** UTF-16 line topology and horizontal text metrics can change at a
     * fixed cell width, font size, and physical Flex row membership. Null
     * means the native layout is not yet settled, never an empty layout. */
    val sourceWordLineEnds: List<List<Int>>? = null,
    val sourceWordHorizontalMetrics: List<List<Int>> = emptyList(),
)

/** One content-free diagnosis of why a grouped Hangul row remained after the
 * verified visual-row attempt. Values are stable for rootless trace decoding;
 * none is proof that the user actually saw this fallback on an older build. */
internal enum class AppleLineWideFallbackGate(val code: Int) {
    MEASUREMENT_PENDING(1),
    RAW_CELL_UNKNOWN(2),
    NATIVE_INTERNAL_WRAP(3),
    ROW_GEOMETRY_UNKNOWN(4),
    ONE_FLEX_ROW(5),
    SOURCE_IDENTITY_MISMATCH(6),
    MISSING_SOURCE_ANCHORS(7),
    ROW_PROJECTION_REJECTED(8),
}

internal object AppleLineWideFallbackGatePolicy {
    fun classify(
        geometryPending: Boolean,
        rawCellsValid: Boolean,
        nativeWordsSingleLine: Boolean,
        flexRows: Int?,
        sourceLettersMatch: Boolean,
        verifiedProjection: Boolean,
    ): AppleLineWideFallbackGate = when {
        geometryPending -> AppleLineWideFallbackGate.MEASUREMENT_PENDING
        !rawCellsValid -> AppleLineWideFallbackGate.RAW_CELL_UNKNOWN
        !nativeWordsSingleLine -> AppleLineWideFallbackGate.NATIVE_INTERNAL_WRAP
        flexRows == null -> AppleLineWideFallbackGate.ROW_GEOMETRY_UNKNOWN
        flexRows < 2 -> AppleLineWideFallbackGate.ONE_FLEX_ROW
        !sourceLettersMatch -> AppleLineWideFallbackGate.SOURCE_IDENTITY_MISMATCH
        !verifiedProjection -> AppleLineWideFallbackGate.MISSING_SOURCE_ANCHORS
        else -> AppleLineWideFallbackGate.ROW_PROJECTION_REJECTED
    }
}

/** A native TextView can acquire extra inner Layout lines without changing
 * its width or the containing Flex row. That is diagnostic evidence for D,
 * separate from the key used to invalidate actual interleaved UI geometry. */
internal data class AppleLineWideFallbackProbeSignature(
    val sourceMeasure: AppleNativeSourceMeasureKey,
    /** Layout request state can settle without ANY rectangle dimension changing. */
    val geometryPending: Boolean,
    val sourceCellHeights: List<Int>,
    val nativeWordLayoutLines: List<Int>,
    val nativeWordWidths: List<Int> = emptyList(),
    /** First/middle/last line boundaries for at most 64 native words. */
    val nativeWordLineEnds: List<List<Int>> = emptyList(),
    val lineEndSamplingTruncated: Boolean = false,
)

/** The same full-reading view can survive a provisional bind and receive its
 * first settled native Flex measurements on a later compatible rebind. That
 * rebind must not hide the *actual* fallback geometry from bounded D traces.
 * Only a changed source-only/inner-Layout shape warrants a new attempt. */
internal object AppleLineWideFallbackProbePolicy {
    /** A 4,000-line host TextView must not allocate 4,000 boxed offsets
     * every time a RecyclerView holder is bound. Keep the sample bounded. */
    fun sampledLineIndices(lineCount: Int): List<Int> = when {
        lineCount <= 0 -> emptyList()
        lineCount <= 3 -> (0 until lineCount).toList()
        else -> listOf(0, (lineCount - 1) / 2, lineCount - 1)
    }

    fun shouldSampleCommittedFallback(
        lastReported: AppleLineWideFallbackProbeSignature?,
        current: AppleLineWideFallbackProbeSignature,
        flexInterleaved: Boolean,
        inlineSoftWrapVisible: Boolean,
    ): Boolean = !flexInterleaved && !inlineSoftWrapVisible && lastReported != current
}

internal object AppleLineWidePronunciationRowPolicy {
    /** Japanese font-source discovery must inspect whole Unicode code points.
     * A supplementary Han glyph is not two ignorable surrogate characters. */
    fun containsJapaneseSourceScript(text: CharSequence): Boolean {
        var offset = 0
        while (offset < text.length) {
            val cp = Character.codePointAt(text, offset)
            val script = Character.UnicodeScript.of(cp)
            if (cp in 0x3040..0x30FF || script == Character.UnicodeScript.HAN ||
                script == Character.UnicodeScript.HIRAGANA ||
                script == Character.UnicodeScript.KATAKANA || cp == '々'.code ||
                cp in 0xFF66..0xFF9F
            ) return true
            offset += Character.charCount(cp)
        }
        return false
    }

    /** A source key alone cannot identify which repeated chorus row owns a
     * timing window; only the native holder-bound plan may render that case. */
    fun safeSourceFallback(payload: AppleLineWidePronunciationPayload): Boolean =
        payload.repeatTimings.isEmpty()

    /** The holder's line clock belongs only to its first occurrence. Repeated
     * chorus variants have distinct native word clocks, not this line clock. */
    fun lineWindowForVariant(
        payload: AppleLineWidePronunciationPayload,
        variantIndex: Int,
    ): Pair<Long?, Long?> = if (variantIndex == 0)
        payload.lineBeginMs to payload.lineEndMs else null to null

    fun canReuseReading(
        boundPayload: AppleLineWidePronunciationPayload?,
        requestedPayload: AppleLineWidePronunciationPayload,
        oldWords: List<*>,
        newWords: List<*>,
        currentIndex: Int,
        insertionIndex: Int,
    ): Boolean = boundPayload == requestedPayload && currentIndex == insertionIndex &&
        oldWords.size == newWords.size &&
        oldWords.indices.all { oldWords[it] === newWords[it] }

    /** Native karaoke words sometimes include a line break between source characters. */
    fun sourceKey(text: String): String = appleLyricSourceKey(text)

    fun readableText(value: String?): String? = value?.trim()
        ?.replace(Regex("\\s+"), " ")?.takeIf(String::isNotEmpty)

    /** Match the actual Japanese source prefix, never the subsequent translation cells. */
    fun insertionIndex(sourceText: String, directChildSourceTexts: List<String>): Int? {
        val source = sourceKey(sourceText)
        if (source.isEmpty()) return null
        val observed = StringBuilder(source.length)
        directChildSourceTexts.forEachIndexed { index, text ->
            val letters = sourceKey(text)
            if (letters.isEmpty()) return@forEachIndexed
            observed.append(letters)
            if (!source.startsWith(observed.toString())) return null
            if (observed.toString() == source) {
                var next = index + 1
                // A Japanese punctuation-only cell belongs above the reading.
                while (next < directChildSourceTexts.size &&
                    directChildSourceTexts[next].isNotEmpty() &&
                    sourceKey(directChildSourceTexts[next]).isEmpty()
                ) next++
                return next
            }
        }
        return null
    }

    /** A matching prefix is not enough: the next cell might continue the Japanese lyric. */
    fun verifiedInsertionIndex(sourceText: String, directChildSourceTexts: List<String>): Int? {
        val index = insertionIndex(sourceText, directChildSourceTexts) ?: return null
        // The remaining cells may be translations in any language. Japanese
        // continuation makes the candidate ambiguous, so never attach a short
        // cached reading inside another line. Fail closed for Japanese-language
        // translations rather than displaying a mismatched pronunciation.
        if (directChildSourceTexts.drop(index).any(::containsJapaneseSourceLetters)
        ) return null
        return index
    }

    private fun containsJapaneseSourceLetters(text: String): Boolean {
        var offset = 0
        while (offset < text.length) {
            val point = Character.codePointAt(text, offset)
            val script = Character.UnicodeScript.of(point)
            if (script == Character.UnicodeScript.HAN ||
                script == Character.UnicodeScript.HIRAGANA ||
                script == Character.UnicodeScript.KATAKANA || point in 0xFF66..0xFF9F ||
                appleIsJapaneseVoicingMark(point)
            ) return true
            offset += Character.charCount(point)
        }
        return false
    }

    fun shouldDisplay(
        payload: AppleLineWidePronunciationPayload?,
        currentSongId: String?,
        currentRevision: Long,
        visible: Boolean,
        currentSourcePriority: Int,
    ): Boolean = visible && payload != null && payload.songId == currentSongId &&
        payload.revision == currentRevision && payload.sourcePriority == currentSourcePriority &&
        readableText(payload.pronunciation) != null &&
        !ApplePronunciationPolicy.hasOrphanHangulJamo(payload.pronunciation)

    /** Native Apple pronunciation is scaled proportionally to its own source. */
    fun readingTextPx(sourcePx: Float): Float = sourcePx * 0.90f

    /** Negative width uses MATCH_PARENT until the flexbox has been laid out. */
    fun fullWidth(measuredWidth: Int): Int = measuredWidth.takeIf { it > 0 } ?: -1

    /** A sole terminal wrapped *source* cell is not enough: translation or
     * another native sibling after the Japanese prefix could still share the
     * same physical Flex row. Require all later measured native children to
     * be below it before allowing the guarded partial interleave. */
    fun terminalWrapHasNoFollowingPeer(
        terminalSourceBounds: Pair<Int, Int>,
        followingNativeBounds: List<Pair<Int, Int>>,
    ): Boolean {
        val (top, bottom) = terminalSourceBounds
        return bottom > top && followingNativeBounds.all { (nextTop, nextBottom) ->
            nextBottom > nextTop && nextTop >= bottom
        }
    }

    /** The Japanese source prefix need not contain every native Flex child.
     * A later translation/host child could overlap an EARLIER wrapped source
     * row even when the terminal Japanese source cell is single-line. When
     * a wrapped word SHARES its row, the last peer may extend lower than the
     * wrapped TextView. Protect the entire measured Flex row's bottom, not
     * just the wrapped member's bottom, before inserting a ReadingView. */
    fun wrappedSourceCellsHaveNoFollowingNativePeers(
        sourceBounds: List<Pair<Int, Int>>,
        nativeLineCounts: List<Int>,
        followingNativeBounds: List<Pair<Int, Int>>,
    ): Boolean {
        if (sourceBounds.isEmpty() || sourceBounds.size != nativeLineCounts.size ||
            nativeLineCounts.any { it < 1 }
        ) return false
        val visualRows = AppleMeasuredFlexRowPolicy.rows(sourceBounds) ?: return false
        val rowBottoms = IntArray(visualRows.last() + 1) { Int.MIN_VALUE }
        for (index in sourceBounds.indices) {
            val row = visualRows[index]
            rowBottoms[row] = maxOf(rowBottoms[row], sourceBounds[index].second)
        }
        return sourceBounds.indices.all { index ->
            nativeLineCounts[index] == 1 || followingNativeBounds.all { (top, bottom) ->
                bottom > top && top >= rowBottoms[visualRows[index]]
            }
        }
    }

    /** A provisional whole block is especially disruptive when it occupies
     * several rows and is immediately replaced by interleaved children. */
    fun deferUntilMeasured(
        verifiedSourceSpans: Boolean,
        geometryPending: Boolean,
        hasCompatibleExistingRows: Boolean,
    ): Boolean = verifiedSourceSpans && geometryPending && !hasCompatibleExistingRows

    /** Injected full-width reading rows themselves force flex wrapping. A
     * viewport width change must remove those artificial break boundaries
     * before measuring the Japanese-only layout for a new projection. */
    fun needsSourceOnlyRemeasure(
        observedWidths: List<Int>,
        currentWidth: Int,
        hasVerifiedProjection: Boolean,
    ): Boolean = hasVerifiedProjection && currentWidth > 0 &&
        observedWidths.any { it != currentWidth }

    enum class BindAdmission { STALE, CLEAR, BIND }

    /** Visibility and ownership are distinct: an outgoing callback must
     * not clear the incoming owner's rows, even if its visibility is false. */
    fun bindAdmission(ownerCurrent: Boolean, paintCurrent: Boolean): BindAdmission =
        when {
            !ownerCurrent -> BindAdmission.STALE
            !paintCurrent -> BindAdmission.CLEAR
            else -> BindAdmission.BIND
        }

    /** A readable degraded block is not a successfully installed inline
     * overlay. Return false to the existing bounded layout retry mechanism
     * while preserving that block until a valid replacement can be installed. */
    fun completedReadingInstall(
        inlineRowsPlanned: Boolean, inlineOverlayInstalled: Boolean,
    ): Boolean = !inlineRowsPlanned || inlineOverlayInstalled

    /** A verified split needs native row measurements, but even an unsplit
     * displayed fallback must observe later source font/size changes. */
    fun shouldObserveSourceLayout(readingShown: Boolean, canInterleave: Boolean): Boolean =
        readingShown || canInterleave

    fun measurementChanged(
        previous: List<AppleNativeSourceMeasureKey?>,
        current: AppleNativeSourceMeasureKey,
        hasVerifiedProjection: Boolean,
    ): Boolean = hasVerifiedProjection && current.flexWidth > 0 &&
        previous.any { saved ->
            // While Apple is laying out, its rows may have zero height. Do
            // not invalidate a valid insertion on an unknown row signature;
            // the layout listener will retry after native measurement.
            val comparable = saved?.copy(
                sourceCellVisualRows = if (current.sourceCellVisualRows == null) null
                    else saved.sourceCellVisualRows,
                sourceWordLineEnds = if (current.sourceWordLineEnds == null) null
                    else saved.sourceWordLineEnds,
            )
            comparable != current
        }

    /** Correct a small line overflow so one stray Hangul syllable does not
     * wrap under its own Japanese source row. Large overflows still wrap at
     * Android's natural breakpoints instead of becoming illegibly tiny. */
    fun fitReadingTextPx(
        targetPx: Float,
        currentPx: Float,
        availablePx: Float,
        measuredTextPx: Float,
    ): Float? {
        if (targetPx <= 0f || currentPx <= 0f || availablePx <= 0f ||
            measuredTextPx <= availablePx || measuredTextPx <= 0f
        ) return null
        val fitted = currentPx * (availablePx * 0.975f / measuredTextPx)
        return fitted.takeIf { it >= targetPx * 0.78f && it < currentPx - 0.5f }
    }

    /** A holder-only layout can settle without calling a child's onLayout.
     * Keep a previously discovered small-overflow fit eligible for the next
     * existing playback pulse, never spin a pending-layout post loop. */
    fun canRetryDeferredReadingFit(
        candidatePending: Boolean,
        attached: Boolean,
        ownerCurrent: Boolean,
        layoutPending: Boolean,
    ): Boolean = candidatePending && attached && ownerCurrent && !layoutPending
}

/** Pre-wake only the visible upcoming lyric, keeping unrelated rows at low rate. */
internal object AppleReadingPulsePolicy {
    /** The next *word* may begin after a real gap within an already-started
     * line. Looking only at each variant's first timestamp misses that wake,
     * leaving the Korean reading behind the native Japanese karaoke paint.
     * This scans only verified native unit starts; no time is interpolated. */
    fun nextUpcomingBeginMs(
        positionMs: Long,
        variants: List<List<AppleTimedReadingUnit>>,
    ): Long? {
        var nearest: Long? = null
        for (variant in variants) for (unit in variant) {
            val start = unit.beginMs
            if (start >= positionMs && (nearest == null || start < nearest)) {
                nearest = start
            }
        }
        return nearest
    }

    fun nextDelayMs(
        onScreen: Boolean,
        positionMs: Long?,
        nextBeginMs: Long?,
        active: Boolean,
        timelineAdvancing: Boolean = true,
    ): Long = when {
        !onScreen -> 400L
        // During PAUSED/BUFFERING, even a position inside a real unit is
        // frozen; 16-ms repaints would redraw an identical gradient 62x/s.
        // Check at 120ms to keep eventual resume responsive.
        !timelineAdvancing -> 120L
        // Native word clocks and the bright-left/dim-right mask must advance
        // at roughly one display frame, not one 60-ms jump per whole glyph.
        active -> 16L
        positionMs != null && nextBeginMs != null &&
            nextBeginMs - positionMs in 0L..450L -> 60L
        else -> 400L
    }

    /** Off-screen holders must not query Exo's playback clock. The caller
     * reuses this one sample for its paint and next scheduler wake. */
    fun playbackSample(onScreen: Boolean, clock: (() -> Long?)?): Long? =
        if (onScreen) clock?.invoke() else null

    /** A synchronous setText()/onLayout paint is also a clock consumer. Host
     * prefetch may bind and lay out many detached readings before any pulse
     * runs; only the attached visible lyric (including an earlier inline
     * soft-wrap source) may synchronously inspect the native Exo clock. */
    fun immediateLayoutSample(
        attached: Boolean,
        readingOnScreen: Boolean,
        softWrapSourceOnScreen: Boolean,
        clock: (() -> Long?)?,
    ): Long? = playbackSample(
        attached && (readingOnScreen || softWrapSourceOnScreen), clock,
    )

    /** The same player position drives both highlight and scheduler wake. */
    fun nextDelayForReading(
        onScreen: Boolean,
        positionMs: Long?,
        variants: List<List<AppleTimedReadingUnit>>,
        timelineAdvancing: Boolean = true,
        occurrenceWindows: List<AppleTimedReadingOccurrenceWindow?> = emptyList(),
        ownershipVariants: List<List<AppleTimedReadingUnit>> = variants,
    ): Long {
        if (!onScreen) return 400L
        val position = positionMs ?: return 400L
        // A completed word remains painted through a rest, but no clock
        // sampling is needed at animation speed until the next word begins.
        val active = variants.any { units ->
            AppleTimedPronunciationHighlightPolicy.hasSpeakingUnit(position, units)
        }
        val upcoming = if (active) null else nextUpcomingBeginMs(position, variants)
        val ordinary = nextDelayMs(onScreen, position, upcoming, active, timelineAdvancing)
        if (!timelineAdvancing || active) return ordinary
        // Ownership can change at another visual row's line boundary, or
        // at the start/end of a verified occurrence without timed glyphs.
        // Observe the same lifetime as the painter, not just this fragment.
        val nextBoundary = AppleTimedPronunciationHighlightPolicy.nextPaintOwnershipBoundaryMs(
            position, ownershipVariants, occurrenceWindows,
        )
        val untilBoundary = nextBoundary?.minus(position)
        return if (untilBoundary != null && untilBoundary in 1L..450L) {
            minOf(ordinary, maxOf(16L, minOf(60L, untilBoundary)))
        } else ordinary
    }

    /** A successful seek can precede the Exo getter's updated raw sample.
     * Re-sample briefly without substituting the requested seek target for
     * Apple's actual (possibly clamped) playback clock. */
    fun seekRecoveryDelayMs(
        ordinaryDelayMs: Long,
        onScreen: Boolean,
        nowElapsedMs: Long,
        recoveryUntilElapsedMs: Long,
    ): Long = if (onScreen && nowElapsedMs < recoveryUntilElapsedMs)
        minOf(ordinaryDelayMs, 60L) else ordinaryDelayMs
}

/** A holder can revoke its old binding while still attached. Its running
 * pulse then exits without a successor; a later compatible holder reuse must
 * be allowed to post one new pulse without restarting every normal rebind. */
internal class AppleReadingPulseQueueGate {
    private var queued = false

    fun request(attached: Boolean): Boolean {
        if (!attached || queued) return false
        queued = true
        return true
    }

    fun delivered() {
        queued = false
    }

    fun cancel() {
        queued = false
    }
}

/** Internal native TextView wrapping may replace its Japanese text inside
 * the same holder generation. The final full-width reading must reject the
 * same stale source as the earlier inline reading fragments. */
internal object AppleReadingTerminalPaintPolicy {
    fun mayPaint(
        holderCurrent: Boolean, nativeSourceCurrent: Boolean,
        softWrapPresent: Boolean, softWrapSourceCurrent: Boolean,
    ): Boolean = holderCurrent && nativeSourceCurrent &&
        (!softWrapPresent || softWrapSourceCurrent)
}

/** Host word TextViews can change their characters without changing identity,
 * their holder generation, or their measured bounds. The terminal reading
 * must follow the same live-source ownership discipline as inline soft wraps.
 * Compare CharSequence characters, not its spans, equals() or object identity. */
internal object AppleReadingSourceWordPaintPolicy {
    fun matchesBoundWords(
        boundWordTexts: List<String>,
        wordCount: Int,
        currentTextAt: (Int) -> CharSequence?,
    ): Boolean {
        if (boundWordTexts.isEmpty() || boundWordTexts.size != wordCount) return false
        for (word in boundWordTexts.indices) {
            val expected = boundWordTexts[word]
            val actual = currentTextAt(word) ?: return false
            if (expected.length != actual.length) return false
            for (character in expected.indices) {
                if (expected[character] != actual[character]) return false
            }
        }
        return true
    }
}

/** Characters alone cannot prove ownership when Apple's native source cell
 * or a nested word view is replaced with an equal-text View in this holder.
 * Check actual sibling *identity/order*, immediate row pairing and every
 * bound word's live ancestry. No hierarchy snapshots are allocated on draw. */
internal object AppleReadingSourceStructurePaintPolicy {
    /** Enumerate actual current host word Views in source-cell order, with
     * no temporary list on a hot pre-draw. A retained *old* word plus an
     * inserted active replacement must not satisfy the old owner snapshot. */
    fun <T : Any> matchesNativeWordOrder(
        sourceCells: List<T>, boundWords: List<T>,
        childCountOf: (T) -> Int, childAt: (T, Int) -> T?,
        isNativeWord: (T) -> Boolean,
    ): Boolean {
        if (sourceCells.isEmpty() || boundWords.isEmpty()) return false
        var next = 0
        for (cell in sourceCells) {
            next = scanWordTree(
                cell, depth = 0, expected = boundWords, next = next,
                childCountOf = childCountOf, childAt = childAt,
                isNativeWord = isNativeWord,
            )
            if (next < 0) return false
        }
        return next == boundWords.size
    }

    private fun <T : Any> scanWordTree(
        node: T, depth: Int, expected: List<T>, next: Int,
        childCountOf: (T) -> Int, childAt: (T, Int) -> T?,
        isNativeWord: (T) -> Boolean,
    ): Int {
        // Mirror nativeWordTexts()'s eight-level host traversal bound.
        if (depth > 8) return next
        if (isNativeWord(node)) {
            return if (next < expected.size && node === expected[next]) next + 1 else -1
        }
        var cursor = next
        val count = childCountOf(node)
        if (count < 0) return -1
        for (index in 0 until count) {
            val child = childAt(node, index) ?: return -1
            cursor = scanWordTree(child, depth + 1, expected, cursor,
                childCountOf, childAt, isNativeWord)
            if (cursor < 0) return -1
        }
        return cursor
    }

    fun <T : Any> matches(
        holder: T?, boundAnchor: T?, anchor: T?, reading: T,
        precedingSourceCell: T?,
        boundSourceCells: List<T>, boundSourceWords: List<T>,
        boundWordSourceCells: List<T>, anchorChildCount: Int,
        childAt: (Int) -> T?, isInjectedReading: (T) -> Boolean,
        parentOf: (T) -> T?,
    ): Boolean {
        if (holder == null || boundAnchor == null || anchor !== boundAnchor ||
            parentOf(boundAnchor) !== holder ||
            parentOf(reading) !== anchor || precedingSourceCell == null ||
            boundSourceCells.isEmpty() || boundSourceWords.isEmpty() ||
            boundSourceWords.size != boundWordSourceCells.size || anchorChildCount <= 0 ||
            boundSourceCells.none { it === precedingSourceCell }
        ) return false

        var nativeIndex = 0
        var readingIndex = -1
        var precedingIndex = -1
        for (index in 0 until anchorChildCount) {
            val child = childAt(index) ?: return false
            if (child === reading) readingIndex = index
            if (child === precedingSourceCell) precedingIndex = index
            if (isInjectedReading(child)) continue
            if (nativeIndex < boundSourceCells.size &&
                child !== boundSourceCells[nativeIndex]
            ) return false
            nativeIndex++
        }
        if (nativeIndex < boundSourceCells.size || precedingIndex < 0 ||
            readingIndex != precedingIndex + 1
        ) return false

        // Source words were flattened in native-cell order at bind time.
        // Advance once through their owner cells instead of performing a
        // cells × words identity scan on every 16-ms redraw.
        var ownerCellIndex = 0
        for (wordIndex in boundSourceWords.indices) {
            val word = boundSourceWords[wordIndex]
            val sourceCell = boundWordSourceCells[wordIndex]
            while (ownerCellIndex < boundSourceCells.size &&
                boundSourceCells[ownerCellIndex] !== sourceCell
            ) ownerCellIndex++
            if (ownerCellIndex == boundSourceCells.size) return false
            var parent: T? = word
            var depth = 0
            while (parent != null && parent !== sourceCell && depth < 12) {
                parent = parentOf(parent)
                depth++
            }
            if (parent !== sourceCell) return false
        }
        return true
    }
}

/** One live gate shared by the native ReadingView and its holder foreground.
 * The same bound snapshots must govern both paint paths; a test can exercise
 * this exact gate with changing TextView-like CharSequences without a UI. */
internal class AppleReadingTerminalPaintGate(
    private val holderCurrent: () -> Boolean,
    private val sourceStructureCurrent: () -> Boolean,
    private val boundWordTexts: () -> List<String>,
    private val currentWordCount: () -> Int,
    private val currentWordText: (Int) -> CharSequence?,
    // null: no internal soft wrap; false: obsolete source; true: current.
    private val softWrapState: () -> Boolean?,
) {
    /** Core holder/source identity shared by terminal and internal-soft-wrap
     * owners. Do not call the soft-wrap source's own geometry check here:
     * that check invokes the inline owner's callback and would recurse. */
    fun sourceOwnerCurrent(): Boolean {
        if (!runCatching { holderCurrent() }.getOrDefault(false)) return false
        if (!runCatching { sourceStructureCurrent() }.getOrDefault(false)) return false
        return runCatching {
            AppleReadingSourceWordPaintPolicy.matchesBoundWords(
                boundWordTexts(), currentWordCount(), currentWordText,
            )
        }.getOrDefault(false)
    }

    fun isCurrent(): Boolean {
        if (!sourceOwnerCurrent()) return false
        val wrap = runCatching { softWrapState() }.getOrElse { false }
        return AppleReadingTerminalPaintPolicy.mayPaint(
            holderCurrent = true, nativeSourceCurrent = true,
            softWrapPresent = wrap != null, softWrapSourceCurrent = wrap == true,
        )
    }
}

/** In native-only fallback mode there is no foreground Drawable watcher.
 * Track its previously recorded TextView only while those pixels are visible. */
internal object AppleReadingNativeFallbackWatchPolicy {
    fun shouldTrack(nativeAlpha: Float, foregroundAttached: Boolean): Boolean =
        nativeAlpha.isFinite() && nativeAlpha > 0.01f && !foregroundAttached

    fun mustReRecordOnTakeover(
        previousAlpha: Float, currentAlpha: Float, foregroundAttached: Boolean,
    ): Boolean = previousAlpha.isFinite() && previousAlpha <= 0.01f &&
        shouldTrack(currentAlpha, foregroundAttached)
}

/** An accepted native Exo seek may jump past the slow off-interval poll.
 * Wake only the same song/revision's attached, visible fallback reading. */
internal object AppleReadingSeekWakePolicy {
    fun shouldWake(
        boundSongId: String?, seekSongId: String?,
        boundRevision: Long, currentRevision: Long,
        attached: Boolean, onScreen: Boolean,
    ): Boolean = !seekSongId.isNullOrBlank() && boundSongId == seekSongId &&
        boundRevision == currentRevision && attached && onScreen
}

internal data class AppleScopedReadingSeekRecovery(
    val songId: String,
    val revision: Long,
    val untilElapsedMs: Long,
)

internal object AppleReadingSeekRecoveryPolicy {
    fun deadlineFor(
        event: AppleScopedReadingSeekRecovery?,
        songId: String,
        revision: Long,
        nowElapsedMs: Long,
    ): Long = event?.untilElapsedMs?.takeIf { until ->
        event.songId == songId && event.revision == revision && until > nowElapsedMs
    } ?: 0L
}

/** View.post callbacks may outlive a RecyclerView holder's detach/rebind.
 * A generation ticket prevents a stale async rebind from executing against
 * the next attached owner, and prevents its finally from clearing newer work. */
internal class AppleReadingRebindRequestGate {
    private var nextTicket = 0L
    private var pendingTicket: Long? = null

    fun request(): Long? {
        if (pendingTicket != null) return null
        return (++nextTicket).also { pendingTicket = it }
    }

    fun isPending(ticket: Long): Boolean = pendingTicket == ticket

    fun finish(ticket: Long) {
        if (pendingTicket == ticket) pendingTicket = null
    }

    fun cancel() {
        nextTicket++
        pendingTicket = null
    }
}

/** Different chorus variants can associate a timing with different-sized
 * pronunciation groups. Paint each *actual syllable* rather than keeping only
 * the first variant's token start (which silently leaves trailing syllables
 * without their own style). */
internal object AppleReadingGlyphCoveragePolicy {
    data class GlyphOwner(
        val unit: AppleTimedReadingUnit,
        val ordinal: Int,
        val count: Int,
    )

    fun offsets(
        value: String,
        variants: List<List<AppleTimedReadingUnit>>,
    ): List<Int> = variants.asSequence().flatten().flatMap { unit ->
        (unit.start until unit.end).asSequence()
    }.filter { it in value.indices && value[it].isLetterOrDigit() }
        .distinct().sorted().toList()

    fun owners(units: List<AppleTimedReadingUnit>): Map<Int, AppleTimedReadingUnit> {
        val mapped = mutableMapOf<Int, AppleTimedReadingUnit>()
        val conflicts = mutableSetOf<Int>()
        units.forEach { unit ->
            for (offset in unit.start until unit.end) {
                if (offset in conflicts) continue
                if (mapped.put(offset, unit) != null) {
                    mapped.remove(offset)
                    conflicts += offset
                }
            }
        }
        return mapped
    }

    /** Precompute each syllable's word position once at bind time. */
    fun glyphOwners(
        value: String,
        units: List<AppleTimedReadingUnit>,
    ): Map<Int, GlyphOwner> {
        val mapped = mutableMapOf<Int, GlyphOwner>()
        val conflicts = mutableSetOf<Int>()
        units.forEach { unit ->
            val glyphs = (unit.start until unit.end).filter {
                it in value.indices && value[it].isLetterOrDigit()
            }
            glyphs.forEachIndexed { ordinal, offset ->
                if (offset in conflicts) return@forEachIndexed
                if (mapped.put(offset, GlyphOwner(unit, ordinal, glyphs.size)) != null) {
                    mapped.remove(offset)
                    conflicts += offset
                }
            }
        }
        return mapped
    }

    /** Only a verified *word* gets a left-to-right karaoke sweep. A native
     * whole-line fallback has no syllable timing, so keep its uniform clock. */
    fun glyphProgress(owner: GlyphOwner, positionMs: Long): Float {
        val progress = AppleTimedPronunciationHighlightPolicy.progress(positionMs, owner.unit)
        if (owner.unit.isWholeLine) return progress
        return (progress * owner.count - owner.ordinal).coerceIn(0f, 1f)
    }

    fun progressAtGlyph(
        value: String, unit: AppleTimedReadingUnit, glyphOffset: Int, positionMs: Long,
    ): Float = glyphOwners(value, listOf(unit))[glyphOffset]?.let {
        glyphProgress(it, positionMs)
    } ?: 0f
}

/** The visible reading's 16-ms pulse must preserve native word indexes even
 * when a Japanese TextView temporarily detaches. Reuse a small primitive
 * buffer instead of allocating a nullable List and another filtered List on
 * every sample. Reset also removes stale fades when holders are recycled. */
internal class AppleNativeWordOpacityBuffer {
    private var values = FloatArray(0)
    private var size = 0
    private var observedMax = Float.NEGATIVE_INFINITY

    fun reset(wordCount: Int) {
        require(wordCount >= 0)
        if (values.size < wordCount) values = FloatArray(wordCount)
        size = wordCount
        values.fill(Float.NaN, 0, size)
        observedMax = Float.NEGATIVE_INFINITY
    }

    fun setKnown(index: Int, opacity: Float) {
        if (index !in 0 until size) return
        values[index] = opacity
        observedMax = maxOf(observedMax, opacity)
    }

    fun markUnknown(index: Int) {
        if (index in 0 until size) values[index] = Float.NaN
    }

    fun maxOrDefault(): Float = if (observedMax == Float.NEGATIVE_INFINITY)
        1f else observedMax

    fun atOrDefault(index: Int): Float = if (index in 0 until size &&
        !values[index].isNaN()
    ) values[index] else maxOrDefault()
}

/** Native word timing indexes and flattened TextView indexes are distinct
 * until their actual word contents agree one by one. Joined line text alone
 * cannot prove the correspondence (愛/の/花/見 vs 愛の/花見). */
internal object AppleNativeWordOpacityOwnershipPolicy {
    fun hasExactWordOrder(
        nativeWords: List<AppleTimedSourceWord>,
        visibleWords: List<String>,
        displayTransformed: Boolean,
    ): Boolean = !displayTransformed && nativeWords.isNotEmpty() &&
        nativeWords.size == visibleWords.size &&
        nativeWords.any { appleLyricSourceKey(it.text).isNotEmpty() } &&
        nativeWords.indices.all { index ->
            val expected = appleLyricSourceKey(nativeWords[index].text)
            if (expected.isEmpty()) {
                // Native punctuation still occupies a timing slot. Matching
                // that slot verbatim preserves each real word's alpha index.
                nativeWords[index].text.isNotBlank() &&
                    nativeWords[index].text == visibleWords[index] &&
                    appleLyricSourceKey(visibleWords[index]).isEmpty()
            } else expected == appleLyricSourceKey(visibleWords[index])
        }
}

/**
 * Attached to Apple's measured karaoke_line_flexbox, not to any timed native word.
 * The flexbox wraps this full-width child below the intact native Japanese line.
 * Only observed Apple Music 6.5.3 view anchors are accepted; unfamiliar hosts fail closed.
 */
internal class AppleLineWidePronunciationRow {
    /** Weak keys: an old RecyclerView holder must not stay alive via the hook. */
    private val readingViews = java.util.Collections.newSetFromMap(
        java.util.WeakHashMap<ReadingView, Boolean>(),
    )
    /** A seek can cause a holder to be replaced before the next clock read.
     * Keep only the recent song/revision event, never a recycled View owner. */
    private var acceptedSeekRecovery: AppleScopedReadingSeekRecovery? = null

    private fun seekRecoveryDeadline(songId: String, revision: Long): Long =
        AppleReadingSeekRecoveryPolicy.deadlineFor(
            acceptedSeekRecovery, songId, revision, SystemClock.elapsedRealtime(),
        )

    // This view is injected into Apple Music's classloader and must depend only
    // on platform Android widgets; requiring AppCompat could break NPatch Local.
    @SuppressLint("AppCompatCustomView")
    private class ReadingView(context: android.content.Context) : TextView(context) {
        var playbackPositionMs: (() -> Long?)? = null
        var timelineAdvancing: () -> Boolean = { true }
        var sourceWords: List<TextView> = emptyList()
        var boundSourceWordTexts: List<String> = emptyList()
        var boundSourceAnchor: ViewGroup? = null
        var boundSourceCells: List<View> = emptyList()
        var boundWordSourceCells: List<View> = emptyList()
        var boundSourceWordIds: IntArray = intArrayOf()
        var nativeWordOpacityAligned = false
        var boundPayload: AppleLineWidePronunciationPayload? = null
        var sourceCellAbove: View? = null
        var readingStart = 0
        var readingEnd = 0
        var measuredSourceWidth = 0
        var sourceMeasureKey: AppleNativeSourceMeasureKey? = null
        /** Bounded D diagnostic owner, separate from geometry used to decide
         * whether the host must remove previously inserted reading rows. */
        var lastReportedFallbackGeometry: AppleLineWideFallbackProbeSignature? = null
        var targetReadingTextPx = 0f
        var inlineWrapOverlay: AppleNativeSoftWrapReadingOverlay? = null
        var inlineVisualRows: List<AppleInterleavedReadingRow>? = null
        var staleWrapSnapshot = false
        var isCurrentBinding: () -> Boolean = { true }
        var seekRecoveryProvider: () -> Long = { 0L }
        var onNeedsRebind: (() -> Unit)? = null
        private val rebindRequests = AppleReadingRebindRequestGate()
        private val pulseQueue = AppleReadingPulseQueueGate()
        private var paintRoot: ViewGroup? = null
        private var outerForeground: AppleHangulReadingForeground? = null
        private val foregroundTransform = AppleOverlayTranslationOffset()
        private var nativeFallbackWatcher: AppleOverlayMotionFrameWatcher? = null
        private val parentOfSourceNode: (View) -> View? = { it.parent as? View }
        private val readingNodeCheck: (View) -> Boolean = { it is ReadingView }
        private val sourceAnchorChildAt: (Int) -> View? = {
            (parent as? ViewGroup)?.getChildAt(it)
        }
        private val sourceNodeChildCount: (View) -> Int = {
            (it as? ViewGroup)?.childCount ?: 0
        }
        private val sourceNodeChildAt: (View, Int) -> View? = { node, index ->
            (node as? ViewGroup)?.getChildAt(index)
        }
        private val sourceNativeWordCheck: (View) -> Boolean = { node ->
            node is TextView && boundSourceWordIds.any { id -> id == node.id }
        }
        private val terminalPaintGate = AppleReadingTerminalPaintGate(
            holderCurrent = { bindingCurrent() },
            sourceStructureCurrent = { sourceStructureCurrent() },
            boundWordTexts = { boundSourceWordTexts },
            currentWordCount = { sourceWords.size },
            currentWordText = { index -> sourceWords[index].text },
            softWrapState = { inlineWrapOverlay?.sourceGeometryCurrentForPaint() },
        )
        private val updatePaintLayer = Runnable { syncPaintLayer() }
        private var pendingFitCheck = false
        private val fitReadingAfterLayout = Runnable {
            // TextView.setTextSize() inside onLayout may have its layout
            // request swallowed by View.layout() at the traversal boundary.
            // Recompute the candidate against the *current* attached Layout
            // after that traversal, with no extra host-requestLayout call.
            if (!isAttachedToWindow || paintRoot?.isAttachedToWindow != true ||
                isLayoutRequested || paintRoot?.isLayoutRequested != false ||
                !bindingCurrent()
            ) return@Runnable
            pendingFitCheck = false
            val native = layout ?: return@Runnable
            if (native.lineCount <= 1 || width <= 0) return@Runnable
            val available = (width - compoundPaddingLeft - compoundPaddingRight).toFloat()
            val fitted = AppleLineWidePronunciationRowPolicy.fitReadingTextPx(
                targetPx = targetReadingTextPx,
                currentPx = textSize,
                availablePx = available,
                measuredTextPx = paint.measureText(plainReading),
            ) ?: return@Runnable
            setTextSize(TypedValue.COMPLEX_UNIT_PX, fitted)
            // The old measured rectangle and attached foreground are now
            // stale. Switch to the native fallback until Android has really
            // remeasured the new text size.
            syncPaintLayer()
            removeCallbacks(updatePaintLayer)
            post(updatePaintLayer)
        }
        private var timedStyles: List<Pair<Int, AppleReadingKaraokeStyle>> = emptyList()
        private var plainReading = ""
        private var timedVariants: List<List<AppleTimedReadingUnit>> = emptyList()
        private var cadenceVariants: List<List<AppleTimedReadingUnit>> = emptyList()
        private var ownershipVariants: List<List<AppleTimedReadingUnit>> = emptyList()
        private var occurrenceWindows: List<AppleTimedReadingOccurrenceWindow?> = emptyList()
        private val nativeWordOpacity = AppleNativeWordOpacityBuffer()
        private val sweepMeasureTracker = AppleReadingSweepMeasureTracker()
        private var timedVariantLookups: List<Map<Int, AppleReadingGlyphCoveragePolicy.GlyphOwner>> =
            emptyList()
        private var timedVariantGeometry: List<Map<Int, AppleMeasuredReadingGlyph>> = emptyList()
        private val visibleBounds = Rect()
        private var seekRecoveryUntilElapsedMs = 0L
        private val highlightPulse = object : Runnable {
            override fun run() {
                pulseQueue.delivered()
                if (!isAttachedToWindow) return
                if (!bindingCurrent()) {
                    syncPaintLayer()
                    return
                }
                syncPaintLayer()
                if (AppleLineWidePronunciationRowPolicy.canRetryDeferredReadingFit(
                        candidatePending = pendingFitCheck,
                        attached = isAttachedToWindow && paintRoot?.isAttachedToWindow == true,
                        ownerCurrent = true,
                        layoutPending = isLayoutRequested ||
                            paintRoot?.isLayoutRequested != false,
                    )
                ) {
                    removeCallbacks(fitReadingAfterLayout)
                    post(fitReadingAfterLayout)
                }
                val onScreen = (isShown && getGlobalVisibleRect(visibleBounds)) ||
                    inlineWrapOverlay?.isSourceVisibleOnScreen() == true
                val position = AppleReadingPulsePolicy.playbackSample(
                    onScreen, playbackPositionMs,
                )
                if (onScreen) syncTimedHighlight(position)
                // Apple's karaoke line may animate from its own RenderNode.
                // Refresh the per-syllable paint from the actual playback clock.
                // Never poll unrelated/off-screen lines at animation rate.
                // Native word cells own fast karaoke animation; this fallback
                // is only a last-resort line-wide display.
                val ordinaryDelay = AppleReadingPulsePolicy.nextDelayForReading(
                    onScreen = onScreen,
                    positionMs = position,
                    // This pulse also repaints earlier native soft-wrap rows
                    // owned by the inline overlay, not just the last row.
                    variants = cadenceVariants,
                    timelineAdvancing = timelineAdvancing(),
                    occurrenceWindows = occurrenceWindows,
                    ownershipVariants = ownershipVariants,
                )
                schedulePulse(AppleReadingPulsePolicy.seekRecoveryDelayMs(
                    ordinaryDelayMs = ordinaryDelay,
                    onScreen = onScreen,
                    nowElapsedMs = SystemClock.elapsedRealtime(),
                    recoveryUntilElapsedMs = seekRecoveryUntilElapsedMs,
                ))
            }
        }

        private fun schedulePulse(delayMs: Long = 0L) {
            if (pulseQueue.request(isAttachedToWindow) &&
                !postDelayed(highlightPulse, delayMs)
            ) pulseQueue.cancel()
        }

        private fun cancelPulse() {
            removeCallbacks(highlightPulse)
            pulseQueue.cancel()
        }

        /** Re-arm only if an old generation terminated the attached pulse.
         * Normal holder binds keep the already scheduled 16/60/400-ms tick. */
        fun resumePulseAfterRebind() = schedulePulse()

        fun refreshForAcceptedSeek(
            songId: String?, currentRevision: Long, recoveryUntilElapsedMs: Long,
        ): Boolean {
            val onScreen = (isAttachedToWindow && isShown &&
                getGlobalVisibleRect(visibleBounds)) ||
                inlineWrapOverlay?.isSourceVisibleOnScreen() == true
            if (!AppleReadingSeekWakePolicy.shouldWake(
                    boundSongId = boundPayload?.songId,
                    seekSongId = songId,
                    boundRevision = boundPayload?.revision ?: -1L,
                    currentRevision = currentRevision,
                    attached = isAttachedToWindow,
                    onScreen = onScreen,
            )) return false
            // Coalesce consecutive seeks and cancel a stale idle pulse. The
            // pulse samples the accepted player clock rather than inventing
            // a position from the clicked row's timestamps.
            inheritSeekRecovery(recoveryUntilElapsedMs)
            cancelPulse()
            schedulePulse()
            return true
        }

        fun inheritSeekRecovery(untilElapsedMs: Long) {
            seekRecoveryUntilElapsedMs = maxOf(seekRecoveryUntilElapsedMs, untilElapsedMs)
        }

        fun setTimedText(
            value: String,
            variants: List<List<AppleTimedReadingUnit>>,
            lineWindows: List<AppleTimedReadingOccurrenceWindow?> = emptyList(),
            pulseVariants: List<List<AppleTimedReadingUnit>>? = null,
            fullOwnershipVariants: List<List<AppleTimedReadingUnit>>? = null,
        ) {
            seekRecoveryUntilElapsedMs = 0L
            plainReading = value
            occurrenceWindows = lineWindows
            val styled = SpannableString(value)
            timedVariants = variants.map { units ->
                units.filter { it.start >= 0 && it.end <= value.length && it.start < it.end }
            }
            cadenceVariants = pulseVariants ?: timedVariants
            ownershipVariants = fullOwnershipVariants ?: cadenceVariants
            timedVariantLookups = timedVariants.map { units ->
                AppleReadingGlyphCoveragePolicy.glyphOwners(value, units)
            }
            timedVariantGeometry = emptyList()
            sweepMeasureTracker.invalidate()
            timedStyles = AppleReadingGlyphCoveragePolicy.offsets(value, timedVariants)
                .map { offset ->
                    val style = AppleReadingKaraokeStyle()
                    styled.setSpan(style, offset, offset + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    offset to style
                }
            setText(styled, BufferType.SPANNABLE)
            syncTimedHighlight()
        }

        fun bindPaintRoot(root: View?) {
            val next = root as? ViewGroup
            if (paintRoot !== next) {
                rebindRequests.cancel()
                removeCallbacks(fitReadingAfterLayout)
                stopNativeFallbackWatcher()
                detachOuterForeground()
                paintRoot = next
            }
            removeCallbacks(updatePaintLayer)
            removeCallbacks(fitReadingAfterLayout)
            pendingFitCheck = next != null
            if (next != null) post(fitReadingAfterLayout)
            post(updatePaintLayer)
        }

        private fun bindingCurrent(): Boolean = runCatching {
            isCurrentBinding()
        }.getOrDefault(false)

        private fun sourceStructureCurrent(): Boolean {
            val flex = parent as? ViewGroup ?: return false
            if (!AppleReadingSourceStructurePaintPolicy.matches(
                holder = paintRoot, boundAnchor = boundSourceAnchor,
                anchor = flex, reading = this,
                precedingSourceCell = sourceCellAbove,
                boundSourceCells = boundSourceCells,
                boundSourceWords = sourceWords,
                boundWordSourceCells = boundWordSourceCells,
                anchorChildCount = flex.childCount,
                childAt = sourceAnchorChildAt,
                isInjectedReading = readingNodeCheck,
                parentOf = parentOfSourceNode,
            )) return false
            return AppleReadingSourceStructurePaintPolicy.matchesNativeWordOrder(
                sourceCells = boundSourceCells, boundWords = sourceWords,
                childCountOf = sourceNodeChildCount,
                childAt = sourceNodeChildAt,
                isNativeWord = sourceNativeWordCheck,
            )
        }

        private fun terminalPaintCurrent(): Boolean = terminalPaintGate.isCurrent()

        fun nativeSourcePaintCurrent(): Boolean = terminalPaintGate.sourceOwnerCurrent()

        override fun onDraw(canvas: Canvas) {
            // An outdated native terminal ReadingView must not resurrect the
            // previous lyric if its outer foreground has already failed the
            // source-wrap ownership check during holder reflow/reuse.
            if (!terminalPaintCurrent()) return
            super.onDraw(canvas)
            // A cached native TextView RenderNode may survive a source-node
            // swap even though its next onDraw would fail the owner check.
            // Reuse the existing one-shot owner transition watcher, without
            // tracking motion already handled by native View properties.
            if (AppleReadingNativeFallbackWatchPolicy.shouldTrack(
                    nativeAlpha = alpha, foregroundAttached = outerForeground != null,
                )
            ) {
                val root = paintRoot ?: return
                fallbackOwnerWatcher(root).afterPaint(0f, 0f)
            }
        }

        private fun fallbackOwnerWatcher(root: ViewGroup): AppleOverlayMotionFrameWatcher =
            nativeFallbackWatcher ?: AppleOverlayMotionFrameWatcher(
                root, this, paintOwnerCurrent = terminalPaintGate::isCurrent,
                trackMotion = false,
            ) { invalidate() }.also { nativeFallbackWatcher = it }

        private fun stopNativeFallbackWatcher() {
            nativeFallbackWatcher?.stop()
            nativeFallbackWatcher = null
        }

        private fun detachOuterForeground() {
            outerForeground?.let { foreground ->
                foreground.stopMotionTracking()
                paintRoot?.overlay?.remove(foreground)
            }
            outerForeground = null
            val previousAlpha = alpha
            if (kotlin.math.abs(alpha - 1f) > 0.01f) alpha = 1f
            // Restoring a previously alpha-zero native ReadingView can expose
            // a cached RenderNode *before* its first new onDraw has installed
            // the fallback watcher. Force one content re-record at takeover.
            if (AppleReadingNativeFallbackWatchPolicy.mustReRecordOnTakeover(
                    previousAlpha, alpha, foregroundAttached = false,
                )
            ) invalidate()
        }

        private fun syncPaintLayer() {
            val root = paintRoot ?: return
            if (!bindingCurrent()) {
                rebindRequests.cancel()
                inlineWrapOverlay?.clear()
                detachOuterForeground()
                alpha = 0f
                return
            }
            // The outer ViewOverlay and the extra Japanese line spacing were
            // removed on detach. A normal viewport reattach does not
            // necessarily trigger another holder bind, so recover the same
            // measured overlay here without guessing new phonetic boundaries.
            val resume = if (staleWrapSnapshot) AppleSoftWrapResumeDecision.REBIND
                else inlineWrapOverlay?.resumeIfCompatible(
                    root, readingAttached = isAttachedToWindow, ownerCurrent = true,
                )
            if (resume == AppleSoftWrapResumeDecision.REBIND) {
                // Do not allow a pending-layout early reuse to silently
                // cancel this invalidation after the source changes spacing.
                staleWrapSnapshot = true
                detachOuterForeground()
                alpha = 0f
                rebindRequests.request()?.let { ticket ->
                    post {
                        try {
                            if (rebindRequests.isPending(ticket) &&
                                paintRoot === root && isAttachedToWindow &&
                                root.isAttachedToWindow && bindingCurrent()
                            ) onNeedsRebind?.invoke()
                        } finally {
                            rebindRequests.finish(ticket)
                        }
                    }
                }
                return
            }
            // An old nonzero rectangle survives TextView.setTextSize() even
            // though AOSP nullLayouts() has discarded its measured text.
            // Keep native glyphs visible until the holder and reading settle.
            val layoutReady = !isLayoutRequested && !root.isLayoutRequested && layout != null
            val measured = isAttachedToWindow && isShown && root.isAttachedToWindow &&
                layoutReady && width > 0 && height > 0 &&
                root.width > 0 && root.height > 0
            val transformSupported = measured && foregroundTransform.capture(this, root)
            // Unlike the native child, a Drawable on the holder overlay
            // cannot inherit nested Flexbox scaling/rotation. Let the real
            // ReadingView own paint whenever its path is non-additive.
            if (!transformSupported && outerForeground != null) detachOuterForeground()
            var newForeground = false
            if (transformSupported && outerForeground == null) {
                val foreground = AppleHangulReadingForeground(
                    root, this, sourceWords,
                    onTransformUnsupported = {
                        if (paintRoot === root && isAttachedToWindow && bindingCurrent()) {
                            // Reuse the already owned paint-layer update;
                            // do not mutate the overlay tree inside pre-draw.
                            removeCallbacks(updatePaintLayer)
                            post(updatePaintLayer)
                        }
                    },
                )
                foreground.bindOwner(terminalPaintGate::isCurrent)
                foreground.syncBounds()
                if (runCatching { root.overlay.add(foreground) }.isSuccess) {
                    outerForeground = foreground
                    newForeground = true
                }
            }
            outerForeground?.syncBounds()
            val owners = AppleHangulReadingPaintPolicy.owners(
                rootAttached = isAttachedToWindow && root.isAttachedToWindow,
                rootWidth = root.width,
                rootHeight = root.height,
                readingWidth = width,
                readingHeight = height,
                overlayAttached = outerForeground != null,
                layoutReady = layoutReady,
                nativeFallbackAllowed = terminalPaintCurrent(),
                transformSupported = transformSupported,
            )
            val targetAlpha = if (owners.nativeVisible) 1f else 0f
            val previousAlpha = alpha
            if (kotlin.math.abs(alpha - targetAlpha) > 0.01f) alpha = targetAlpha
            if (AppleReadingNativeFallbackWatchPolicy.mustReRecordOnTakeover(
                    previousAlpha, alpha, foregroundAttached = outerForeground != null,
                )
            ) invalidate()
            if (!AppleReadingNativeFallbackWatchPolicy.shouldTrack(
                    nativeAlpha = targetAlpha, foregroundAttached = outerForeground != null,
                )
            ) stopNativeFallbackWatcher()
            else fallbackOwnerWatcher(root).watchOwnerWithoutPaint()
            // Only timing-style changes and an initial attach require paint.
            // Invalidating the same overlay on every idle poll causes jank.
            if (newForeground) {
                // A bounded, text-free sample of the *actual measured host*
                // geometry. #234 shows Japanese visual wraps followed by a
                // block of readings, but a silent video cannot distinguish
                // one wrapped holder from several independently bound rows.
                // These positions and font metrics allow a future NPatch log
                // to discriminate that without guessing Japanese↔Hangul cuts.
                AppleLyricUiRuntimeProbe.recordLazy("linewide_measured_geometry", root) {
                    val readingRect = Rect(0, 0, width, height)
                    val positioned = runCatching {
                        root.offsetDescendantRectToMyCoords(this, readingRect)
                    }.isSuccess
                    val sourceTops = sourceWords.mapNotNull { word ->
                        if (!word.isAttachedToWindow || word.width <= 0 || word.height <= 0)
                            return@mapNotNull null
                        val rect = Rect(0, 0, word.width, word.height)
                        if (runCatching {
                                root.offsetDescendantRectToMyCoords(word, rect)
                            }.isSuccess
                        ) rect.top else null
                    }
                    val lines = layout?.lineCount ?: 0
                    val actualInk = layout?.takeIf { it.lineCount > 0 }?.let { native ->
                        runCatching { AppleOverlayTextInkBounds.diagnosticBounds(
                            native, paint.fontMetricsInt,
                        ) }.getOrNull()
                    }
                    val firstInkTop = if (positioned && actualInk != null)
                        readingRect.top + totalPaddingTop + actualInk.first else null
                    val lastInkBottom = if (positioned && actualInk != null)
                        readingRect.top + totalPaddingTop + actualInk.second else null
                    val sourceTopSpan = if (sourceTops.isNotEmpty())
                        sourceTops.max() - sourceTops.min() else -1
                    val sourceLineCounts = sourceWords.map { it.layout?.lineCount ?: 0 }
                    val wrappedSourceViews = sourceLineCounts.count { it > 1 }
                    val maxSourceLineCount = sourceLineCounts.maxOrNull() ?: 0
                    "hostW=${root.width} hostH=${root.height} " +
                        "flexW=${(parent as? View)?.width ?: -1} " +
                        "readingW=$width readingH=$height readingTop=${if (positioned) readingRect.top else -1} " +
                        "readingLines=$lines firstInkTop=${firstInkTop ?: -1} " +
                        "lastInkBottom=${lastInkBottom ?: -1} " +
                        "sourceWords=${sourceWords.size} sourceTopSpan=$sourceTopSpan " +
                        "wrappedSourceViews=$wrappedSourceViews maxSourceLines=$maxSourceLineCount"
                }
                // The Japanese native glyphs can appear half-white/half-dim
                // even when the Hangul foreground is fully visible. Capture
                // their *own* measured ink extents, without any lyric text,
                // to distinguish font overflow from Apple's gradient masking.
                AppleLyricUiRuntimeProbe.recordLazy("linewide_source_ink_geometry", root) {
                    val ink = sourceWords.mapNotNull { word ->
                        val native = word.layout ?: return@mapNotNull null
                        if (native.lineCount == 0 || word.width <= 0 || word.height <= 0)
                            return@mapNotNull null
                        val rect = Rect(0, 0, word.width, word.height)
                        if (runCatching {
                                root.offsetDescendantRectToMyCoords(word, rect)
                            }.isFailure
                        ) return@mapNotNull null
                        val nativeInk = runCatching {
                            AppleOverlayTextInkBounds.diagnosticBounds(
                                native, word.paint.fontMetricsInt,
                            )
                        }.getOrNull() ?: return@mapNotNull null
                        val top = rect.top + word.totalPaddingTop + nativeInk.first
                        val bottom = rect.top + word.totalPaddingTop + nativeInk.second
                        intArrayOf(
                            (rect.top - top).coerceAtLeast(0),
                            (bottom - rect.bottom).coerceAtLeast(0),
                            (-top).coerceAtLeast(0),
                            (bottom - root.height).coerceAtLeast(0),
                        )
                    }
                    "hostH=${root.height} nativeSourceWordCount=${ink.size} " +
                        "nativeInkOverTop=${ink.maxOfOrNull { it[0] } ?: -1} " +
                        "nativeInkOverBottom=${ink.maxOfOrNull { it[1] } ?: -1} " +
                        "nativeHolderOverTop=${ink.maxOfOrNull { it[2] } ?: -1} " +
                        "nativeHolderOverBottom=${ink.maxOfOrNull { it[3] } ?: -1} " +
                        "nativeTopClippedCount=${ink.count { it[0] > 0 }} " +
                        "nativeBottomClippedCount=${ink.count { it[1] > 0 }} " +
                        "nativeShaderCells=${sourceWords.count { it.paint.shader != null }}"
                }
                outerForeground?.invalidateSelf()
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            inheritSeekRecovery(seekRecoveryProvider())
            cancelPulse()
            schedulePulse()
            // A detached ReadingView may be reattached without onLayout()
            // when its bounds are unchanged. Recover any canceled fit.
            pendingFitCheck = true
            removeCallbacks(fitReadingAfterLayout)
            post(fitReadingAfterLayout)
            removeCallbacks(updatePaintLayer)
            post(updatePaintLayer)
        }

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            super.onLayout(changed, left, top, right, bottom)
            if (changed || outerForeground == null) {
                removeCallbacks(updatePaintLayer)
                post(updatePaintLayer)
            }
            removeCallbacks(fitReadingAfterLayout)
            if ((layout?.lineCount ?: 0) > 1 && width > 0) {
                val available = (width - compoundPaddingLeft - compoundPaddingRight).toFloat()
                val measured = paint.measureText(plainReading)
                val fitted = AppleLineWidePronunciationRowPolicy.fitReadingTextPx(
                    targetPx = targetReadingTextPx,
                    currentPx = textSize,
                    availablePx = available,
                    measuredTextPx = measured,
                )
                pendingFitCheck = fitted != null
                if (fitted != null) {
                    // Resize only after View.layout() has returned so
                    // TextView's own requestLayout cannot be swallowed.
                    // Revalidate every input in fitReadingAfterLayout.
                    post(fitReadingAfterLayout)
                }
            } else pendingFitCheck = false
            // Never measure against a stale Layout during setText(); the host
            // has now chosen the actual font size, line breaks and advances.
            val currentLayout = layout
            if (sweepMeasureTracker.markIfChanged(
                    layoutIdentity = currentLayout,
                    layoutWidth = currentLayout?.width ?: 0,
                    lineCount = currentLayout?.lineCount ?: 0,
                    textSizePx = textSize, typefaceIdentity = typeface,
                    letterSpacing = letterSpacing, textScaleX = textScaleX,
                )
            ) {
                timedVariantGeometry = timedVariants.map { units ->
                    AppleReadingSweepLayout.measure(plainReading, currentLayout, units)
                }
            }
            syncTimedHighlight()
        }

        override fun onDetachedFromWindow() {
            seekRecoveryUntilElapsedMs = 0L
            cancelPulse()
            stopNativeFallbackWatcher()
            removeCallbacks(updatePaintLayer)
            removeCallbacks(fitReadingAfterLayout)
            pendingFitCheck = false
            detachOuterForeground()
            inlineWrapOverlay?.clear()
            rebindRequests.cancel()
            // Keep the immutable source/row snapshot for a temporary viewport
            // detach. An actual holder rebind calls clear(root), which still
            // disposes the old overlay before inserting a different reading.
            super.onDetachedFromWindow()
        }

        private fun syncTimedHighlight(
            positionMs: Long? = AppleReadingPulsePolicy.immediateLayoutSample(
                attached = isAttachedToWindow,
                readingOnScreen = isShown && getGlobalVisibleRect(visibleBounds),
                softWrapSourceOnScreen = inlineWrapOverlay?.isSourceVisibleOnScreen() == true,
                clock = playbackPositionMs,
            ),
        ) {
            // The source line's view opacity also fades as Apple Music scrolls.
            // Share that line-level fade without copying any word's *single*
            // highlight color onto the entire Korean sentence.
            val parentAnchor = parent as? View
            nativeWordOpacity.reset(sourceWords.size)
            sourceWords.forEachIndexed { index, source ->
                // Preserve source word indexes even if one TextView is
                // temporarily detached during a RecyclerView animation.
                if (!source.isAttachedToWindow || parentAnchor == null) {
                    nativeWordOpacity.markUnknown(index)
                    return@forEachIndexed
                }
                var opacity = 1f
                var view: View? = source
                while (view != null && view !== parentAnchor) {
                    opacity *= view.alpha
                    view = view.parent as? View
                }
                if (view !== parentAnchor) {
                    nativeWordOpacity.markUnknown(index)
                    return@forEachIndexed
                }
                // Apple's visible karaoke gradient may be painted by a
                // RenderNode/parent mask rather than TextView.currentTextColor.
                // Multiplying by the stale base color left the Korean syllable
                // grey while the matching Japanese word was fully lit.
                nativeWordOpacity.setKnown(index, opacity)
            }
            val defaultNativeOpacity = nativeWordOpacity.maxOrDefault()
            val root = paintRoot
            // Only word-to-Flex opacity belongs in timed CharacterStyles.
            // The holder foreground applies shared Flex-to-holder alpha to
            // the entire Layout (including unspanned glyphs) while the native
            // fallback already inherits that alpha from its Flex parent.
            if (outerForeground != null && root != null && parentAnchor != null) {
                AppleLyricUiRuntimeProbe.recordLazy("linewide_alpha_path", root) {
                    val nativePaths = sourceWords.map { source ->
                        val path = mutableListOf<Float>()
                        var current: View? = source
                        while (current != null && current !== parentAnchor) {
                            path += current.alpha
                            current = current.parent as? View
                        }
                        if (current !== parentAnchor) emptyList() else path
                    }
                    val sharedPath = mutableListOf<Float>()
                    var current: View? = parentAnchor
                    while (current != null && current !== root) {
                        sharedPath += current.alpha
                        current = current.parent as? View
                    }
                    val evidence = if (current === root) {
                        AppleReadingOpacityPathPolicy.summarize(nativePaths, sharedPath)
                    } else null
                    if (evidence == null) "sourceWords=${sourceWords.size} alphaPathValid=0"
                    else "sourceWords=${evidence.sourceWords} " +
                        "nativeWordMinPm=${evidence.nativeWordMinPm} " +
                        "nativeWordMaxPm=${evidence.nativeWordMaxPm} " +
                        "flexToHolderPm=${evidence.flexToHolderPm} " +
                        "overlayWordMinPm=${evidence.overlayWordMinPm} " +
                        "overlayWordMaxPm=${evidence.overlayWordMaxPm} " +
                        "sharedAlphaLayers=${evidence.sharedAlphaLayers} alphaPathValid=1"
                }
            }
            // The native flexbox measures this view but an outer holder
            // foreground paints its Layout outside the host's alpha mask.
            val activeVariantIndex = positionMs?.let {
                AppleTimedPronunciationHighlightPolicy.activePaintVariant(
                    it, ownershipVariants, occurrenceWindows,
                )
            }
            val activeVariant = activeVariantIndex?.let(timedVariantLookups::get)
            val activeGeometry = activeVariantIndex?.let(timedVariantGeometry::getOrNull)
            var changed = false
            timedStyles.forEach { (offset, style) ->
                val glyphOwner = activeVariant?.get(offset)
                val nativeWord = glyphOwner?.unit
                val geometry = activeGeometry?.get(offset)
                val next = positionMs?.let { now ->
                    glyphOwner?.let { owner ->
                        val nativeProgress = AppleTimedPronunciationHighlightPolicy.progress(
                            now, owner.unit,
                        )
                        if (owner.unit.isWholeLine) nativeProgress else
                            AppleReadingUnmeasuredSweepPolicy.wordCoverage(nativeProgress, geometry)
                    }
                } ?: 0f
                val geometryChanged = style.measured != geometry ||
                    style.coarseLineClock != (nativeWord?.isWholeLine == true)
                if (geometryChanged) {
                    style.measured = geometry
                    style.coarseLineClock = nativeWord?.isWholeLine == true
                    changed = true
                }
                if (AppleReadingUnmeasuredSweepPolicy.shouldUpdateProgress(
                        style.progress, next, geometryChanged,
                    )
                ) {
                    style.progress = next
                    changed = true
                }
                // Do not borrow white/bright source text from a non-playing
                // line (the parent native view may still be fully opaque).
                val ownsTimedGlyph = activeVariantIndex != null && glyphOwner != null
                val nativeOpacity = if (ownsTimedGlyph) {
                    val sourceWordIndex = nativeWord?.sourceWordIndex
                    if (sourceWordIndex != null && nativeWordOpacityAligned)
                        nativeWordOpacity.atOrDefault(sourceWordIndex)
                    else defaultNativeOpacity
                } else 1f
                val nativeBrightness = AppleHangulReadingPaintPolicy.timedGlyphBrightness(
                    activeVariant = activeVariantIndex != null,
                    glyphHasTimingOwner = glyphOwner != null,
                )
                if (kotlin.math.abs(style.brightness - nativeBrightness) > 0.01f ||
                    kotlin.math.abs(style.opacity - nativeOpacity) > 0.01f
                ) {
                    style.brightness = nativeBrightness
                    style.opacity = nativeOpacity
                    changed = true
                }
            }
            if (changed) {
                invalidate()
                outerForeground?.invalidateSelf()
            }
            inlineWrapOverlay?.refresh(positionMs)
        }
    }

    /** Size only Apple-native Hangul readings; never resize Japanese source or
     * translated meaning. The pronunciation container belongs to Apple's own
     * word-level karaoke hierarchy, preserving its highlight animation. */
    fun fitNativeHangulSize(root: View?): Int {
        val parent = anchor(root) ?: return 0
        val views = mutableListOf<TextView>()
        fun collect(view: View?, depth: Int) {
            if (view == null || depth > 8 || view is ReadingView) return
            if (view is TextView) views += view
            else if (view is ViewGroup) {
                for (i in 0 until view.childCount) collect(view.getChildAt(i), depth + 1)
            }
        }
        collect(parent, 0)
        fun isUnder(view: View, hint: String): Boolean {
            var current = view.parent as? View
            while (current != null && current !== parent) {
                if (idName(current)?.contains(hint, ignoreCase = true) == true) return true
                current = current.parent as? View
            }
            return false
        }
        val japaneseSource = views.filter { view ->
            !isUnder(view, "translation") &&
                AppleLineWidePronunciationRowPolicy.containsJapaneseSourceScript(view.text)
        }
        val sourceSize = japaneseSource.maxOfOrNull { it.textSize } ?: return 0
        val targetSize = AppleLineWidePronunciationRowPolicy.readingTextPx(sourceSize)
        if (targetSize <= 0f) return 0
        var adjusted = 0
        var nativeHangulCount = 0
        var nativeFontPaddingAdded = 0
        var nativeShaderCells = 0
        var nativeUnmeasuredCells = 0
        for (view in views) {
            if (!isUnder(view, "pronunciation") || isUnder(view, "translation") ||
                !view.text.any { it in '가'..'힣' }
            ) continue
            nativeHangulCount++
            if (view.paint.shader != null) nativeShaderCells++
            if (view.layout == null || view.height <= 0) nativeUnmeasuredCells++
            if (!view.includeFontPadding) {
                // The verified native word renderer stays in charge of
                // per-word karaoke timing; only reserve its full glyph ascent
                // and descent, without adding or recoloring another word.
                view.includeFontPadding = true
                nativeFontPaddingAdded++
            }
            if (kotlin.math.abs(view.textSize - targetSize) > 0.8f) {
                view.setTextSize(TypedValue.COMPLEX_UNIT_PX, targetSize)
                adjusted++
            }
        }
        if (nativeHangulCount > 0) AppleLyricUiRuntimeProbe.record(
            "native_reading_paint_path",
            "nativeCells=$nativeHangulCount fontPaddingAdded=$nativeFontPaddingAdded " +
                "shaders=$nativeShaderCells unmeasured=$nativeUnmeasuredCells " +
                "lineWide=${if ((0 until parent.childCount).any {
                    parent.getChildAt(it) is ReadingView
                }) 1 else 0}",
            root,
        )
        // Only Apple's own native word cells paint the verified Hangul path.
        // A second foreground pass bypassed the parent karaoke gradient,
        // caused focused/inactive colors to diverge, and polled each row.
        // Font padding remains measured by Apple; the uncertain line-wide
        // path still uses its exclusive ReadingView paint owner.
        // setTextSize() already requests measurement from the native parent.
        // Forcing an additional parent.requestLayout() and a second
        // root.postOnAnimation(requestLayout) after bind created a two-frame
        // native karaoke gradient reflow: the lower reading glyphs could
        // catch up only when the next lyric RecyclerView item appeared.
        // Keep the 90% source-relative text size; let Apple complete its own
        // single layout pass without any forced follow-up reflow.
        return adjusted
    }

    fun clear(root: View?) {
        val anchor = anchor(root) ?: return
        for (index in anchor.childCount - 1 downTo 0) {
            val reading = anchor.getChildAt(index) as? ReadingView
            if (reading != null) {
                reading.inlineWrapOverlay?.clear()
                reading.inlineWrapOverlay = null
                reading.inlineVisualRows = null
                readingViews.remove(reading)
                anchor.removeViewAt(index)
            }
        }
    }

    /** Called on the UI thread after Exo accepts a song-scoped seek. */
    fun refreshVisibleForAcceptedSeek(songId: String?, currentRevision: Long): Int {
        if (songId.isNullOrBlank()) return 0
        val deadline = SystemClock.elapsedRealtime() + 600L
        acceptedSeekRecovery = AppleScopedReadingSeekRecovery(
            songId, currentRevision, deadline,
        )
        val count = readingViews.size
        val woken = readingViews.count {
            it.refreshForAcceptedSeek(songId, currentRevision, deadline)
        }
        if (BuildConfig.DEBUG) {
            // The seek is delivered without a RecyclerView parameter. Use an
            // attached, weakly tracked reading solely as the authenticated
            // rootless IPC sender; never retain that row or pretend an
            // absent row was woken. With no attached row, local DEBUG logging
            // still works but cross-process delivery is unavailable.
            val traceRoot = readingViews.firstOrNull { it.isAttachedToWindow }
            AppleLyricUiRuntimeProbe.recordLazy("linewide_seek_wake", traceRoot) {
                "tracked=$count woken=$woken"
            }
        }
        return woken
    }

    /** Observe only the native source geometry, excluding our injected rows.
     * Include nested source TextViews: their internal wrapping can change even
     * when their parent flexbox retains the same outer dimensions. */
    fun nativeSourceLayoutViews(root: View?): List<View> {
        val flex = anchor(root) ?: return emptyList()
        val source = (0 until flex.childCount).map(flex::getChildAt)
            .filterNot { it is ReadingView }
        return (listOf(flex) + source + source.flatMap(::nativeWordTexts)).distinct()
    }

    /** Source-only fingerprint; a freshly added ReadingView must not itself
     * be mistaken for a changed Japanese line break. */
    fun nativeSourceGeometry(root: View?): List<Int>? {
        val flex = anchor(root) ?: return null
        val source = (0 until flex.childCount).map(flex::getChildAt)
            .filterNot { it is ReadingView }
        return buildList {
            add(flex.width)
            add(flex.paddingLeft)
            add(flex.paddingRight)
            source.forEach { cell ->
                add(System.identityHashCode(cell))
                add(cell.left)
                add(cell.top)
                add(cell.right)
                add(cell.bottom)
                nativeWordTexts(cell).forEach { word ->
                    add(System.identityHashCode(word))
                    add(word.text.toString().hashCode())
                    add(word.textSize.toBits())
                    add(word.width)
                    add(word.height)
                    add(word.compoundPaddingLeft)
                    add(word.compoundPaddingRight)
                    add(word.letterSpacing.toBits())
                    add(word.textScaleX.toBits())
                    add(System.identityHashCode(word.typeface))
                    val lines = word.layout
                    add(lines?.lineCount ?: -1)
                    if (lines != null) for (index in 0 until lines.lineCount) {
                        add(lines.getLineStart(index))
                        add(lines.getLineEnd(index))
                    }
                }
            }
        }
    }

    fun bind(
        root: View?,
        payload: AppleLineWidePronunciationPayload?,
        currentSongId: String?,
        currentRevision: Long,
        visible: Boolean,
        currentSourcePriority: Int,
        trustedHolder: Boolean = false,
        playbackPositionMs: () -> Long? = { null },
        timelineAdvancing: () -> Boolean = { true },
        isCurrentBinding: () -> Boolean = { true },
        onNeedsRebind: () -> Unit = {},
        isBindingOwnerCurrent: () -> Boolean = { true },
    ): Boolean {
        val anchor = anchor(root) ?: return false
        // An adapter bind advances the holder generation even when this is
        // still exactly the same lyric row. The incoming bind owns the new
        // generation; the existing ReadingView's OLD callback must not veto
        // safe row reuse before we replace it with the new callback below.
        fun ownerCurrent(): Boolean =
            runCatching { isBindingOwnerCurrent() }.getOrDefault(false)
        val paintCurrent = runCatching { isCurrentBinding() }.getOrDefault(false)
        when (AppleLineWidePronunciationRowPolicy.bindAdmission(ownerCurrent(), paintCurrent)) {
            AppleLineWidePronunciationRowPolicy.BindAdmission.STALE -> return false
            AppleLineWidePronunciationRowPolicy.BindAdmission.CLEAR -> {
                clear(root)
                return false
            }
            AppleLineWidePronunciationRowPolicy.BindAdmission.BIND -> Unit
        }
        if (!AppleLineWidePronunciationRowPolicy.shouldDisplay(
                payload, currentSongId, currentRevision, visible, currentSourcePriority,
        )) {
            clear(root)
            return false
        }

        // Rebinding may happen after we have already interleaved one or more
        // reading children. They must not count as Apple-native source cells.
        val nativeChildren = (0 until anchor.childCount)
            .map(anchor::getChildAt).filterNot { it is ReadingView }
        val childWords = nativeChildren.map(::nativeWordTexts)
        val childText = childWords.map { words -> words.joinToString("") { it.text.toString() } }
        if (!ownerCurrent()) return false
        val insertionIndex = (if (trustedHolder)
            AppleLineWidePronunciationRowPolicy.insertionIndex(
                payload?.displayedSourceText.orEmpty(), childText,
            ) else AppleLineWidePronunciationRowPolicy.verifiedInsertionIndex(
                payload?.displayedSourceText.orEmpty(), childText,
        )) ?: run {
            clear(root)
            return false
        }
        val sourceChildren = nativeChildren.take(insertionIndex)
        val sourceWords = childWords.take(insertionIndex).flatten()
        val sourceStyle = sourceWords.firstOrNull() ?: run {
            clear(root)
            return false
        }
        val text = AppleLineWidePronunciationRowPolicy.readableText(payload?.pronunciation)
            ?: run {
                clear(root)
                return false
            }
        val bound = requireNotNull(payload)
        // Only the real visible host word vector can authorize per-word alpha
        // indexing. Merged/resegmented TextViews retain a safe line-level
        // fallback; a correctly timed Korean word must not copy another
        // Japanese word's opacity merely because their indexes are equal.
        val observedWordTexts = sourceWords.map { it.text.toString() }
        val sourceWordIds = sourceWords.map { it.id }.distinct().toIntArray()
        val sourceWordOwnerCells = sourceChildren.indices.flatMap { index ->
            List(childWords[index].size) { sourceChildren[index] }
        }
        val nativeWordOpacityAligned =
            (listOf(bound.timedWords) + bound.repeatTimings).all { native ->
                AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
                    native, observedWordTexts,
                    displayTransformed = bound.nativeDisplay != null,
                )
            }
        val seekProvider: () -> Long = {
            seekRecoveryDeadline(bound.songId, bound.revision)
        }
        val seekDeadline = seekProvider()
        val hasVerifiedProjection = AppleInterleavedReadingPolicy.hasPotentialRowProjection(
            payload!!.sourceText, text, payload.phoneticSpans,
        )
        val nativeMeasureKey = AppleNativeSourceMeasureKey(
            flexWidth = anchor.width,
            contentWidth = (anchor.width - anchor.paddingLeft - anchor.paddingRight)
                .coerceAtLeast(0),
            sourceCellWidths = sourceChildren.map { it.width },
            sourceTextSizes = sourceWords.map { it.textSize },
            sourceCellVisualRows = AppleMeasuredFlexRowPolicy.rows(
                sourceChildren.map { it.top to it.bottom },
            )?.toList(),
            sourceTypefaceIdentities = sourceWords.map {
                System.identityHashCode(it.typeface)
            },
            sourceWordLineEnds = if (anchor.isLayoutRequested ||
                root?.isLayoutRequested == true ||
                sourceChildren.any { it.isLayoutRequested } ||
                sourceWords.any { it.isLayoutRequested || it.layout == null ||
                    (it.layout?.lineCount ?: 0) <= 0 }
            ) null else sourceWords.map { word ->
                val layout = requireNotNull(word.layout)
                (0 until layout.lineCount).map(layout::getLineEnd)
            },
            sourceWordHorizontalMetrics = sourceWords.map { word ->
                listOf(word.width, word.compoundPaddingLeft, word.compoundPaddingRight,
                    word.letterSpacing.toBits(), word.textScaleX.toBits())
            },
        )
        val existing = (0 until anchor.childCount)
            .map(anchor::getChildAt).filterIsInstance<ReadingView>()
        if (!ownerCurrent()) return false
        if (AppleLineWidePronunciationRowPolicy.needsSourceOnlyRemeasure(
                observedWidths = existing.map(ReadingView::measuredSourceWidth),
                currentWidth = anchor.width,
                hasVerifiedProjection = hasVerifiedProjection,
            ) || AppleLineWidePronunciationRowPolicy.measurementChanged(
                previous = existing.map(ReadingView::sourceMeasureKey),
                current = nativeMeasureKey,
                hasVerifiedProjection = hasVerifiedProjection,
            )
        ) {
            clear(root)
            // The next measured flex layout must contain Japanese cells only.
            // In particular, the prior Hangul full-width children must not
            // keep narrow-screen row boundaries alive on a wider screen.
            anchor.requestLayout()
            return false
        }
        // Use the host's measured flex rows, never a guessed character count.
        // A native TextView that wraps internally cannot be safely divided
        // without replacing Apple's own word/shader renderer.
        val geometryPending = anchor.width <= 0 || sourceChildren.isEmpty() ||
            anchor.isLayoutRequested || root?.isLayoutRequested == true ||
            sourceChildren.any {
                it.isLayoutRequested || it.width <= 0 || it.height <= 0
            } || sourceWords.any { it.isLayoutRequested || it.layout == null }
        // During a pending holder remeasure, old coordinates are stale. Keep
        // the already-bound reading rows temporarily, rather than collapsing
        // them back to one block and triggering another unnecessary reflow.
        val hasCompatibleExistingRows = existing.isNotEmpty() && existing.all { reading ->
                reading.boundPayload == payload &&
                    !reading.staleWrapSnapshot &&
                    reading.sourceCellAbove in sourceChildren &&
                    reading.sourceMeasureKey?.sourceTypefaceIdentities ==
                        nativeMeasureKey.sourceTypefaceIdentities &&
                    reading.sourceWords.size == sourceWords.size &&
                    sourceWords.indices.all { reading.sourceWords[it] === sourceWords[it] }
            }
        if (geometryPending && hasCompatibleExistingRows) {
            existing.forEach { reading ->
                reading.boundSourceWordTexts = observedWordTexts
                reading.boundSourceAnchor = anchor
                reading.boundSourceCells = sourceChildren
                reading.boundWordSourceCells = sourceWordOwnerCells
                reading.boundSourceWordIds = sourceWordIds
                reading.nativeWordOpacityAligned = nativeWordOpacityAligned
                reading.playbackPositionMs = playbackPositionMs
                reading.timelineAdvancing = timelineAdvancing
                reading.isCurrentBinding = isCurrentBinding
                reading.onNeedsRebind = onNeedsRebind
                reading.seekRecoveryProvider = seekProvider
                reading.inheritSeekRecovery(seekDeadline)
                reading.bindPaintRoot(root)
                reading.resumePulseAfterRebind()
                readingViews.add(reading)
            }
            return true
        }
        if (AppleLineWidePronunciationRowPolicy.deferUntilMeasured(
                verifiedSourceSpans = hasVerifiedProjection,
                geometryPending = geometryPending,
                hasCompatibleExistingRows = hasCompatibleExistingRows,
            )
        ) {
            clear(root)
            return false
        }
        val displayedCells = childText.take(insertionIndex)
        val nativeDisplay = payload.nativeDisplay
        val rawCells = if (nativeDisplay == null) displayedCells
            else nativeDisplay.rawCellTexts(displayedCells)
        val sourceNativeLineCounts = childWords.take(insertionIndex).map { words ->
            words.maxOfOrNull { it.layout?.lineCount ?: 0 } ?: 0
        }
        val terminalWrappedCell = childWords[insertionIndex - 1].any {
            (it.layout?.lineCount ?: 0) > 1
        }
        val wrappedSourceCellsIsolated =
            AppleLineWidePronunciationRowPolicy.wrappedSourceCellsHaveNoFollowingNativePeers(
                sourceChildren.map { it.top to it.bottom },
                sourceNativeLineCounts,
                nativeChildren.drop(insertionIndex).map { it.top to it.bottom },
            )
        val rows = if (!geometryPending && rawCells != null && wrappedSourceCellsIsolated) {
            AppleInterleavedReadingPolicy.plan(
                sourceText = payload!!.sourceText,
                pronunciation = text,
                cells = sourceChildren.mapIndexed { index, child ->
                    AppleVisualSourceCell(
                        text = rawCells[index],
                        top = child.top,
                        bottom = child.bottom,
                        nativeLineCount = sourceNativeLineCounts[index],
                    )
                },
                spans = payload.phoneticSpans,
            )
        } else null
        val targetTextSize = AppleLineWidePronunciationRowPolicy.readingTextPx(sourceStyle.textSize)
        // Expand measured internal lines only for isolated single-word
        // Flex cells. Keep Apple-owned native source views and their clocks.
        // One plan covers every physical row so no per-cell phonetic guess
        // or duplicate reading range is introduced across cell boundaries.
        val mixedWrap = if (!geometryPending && root is ViewGroup &&
            rawCells != null && nativeDisplay == null && wrappedSourceCellsIsolated &&
            sourceNativeLineCounts.any { it > 1 }
        ) run {
            val lineRanges = linkedMapOf<Int, List<IntRange>>()
            for (index in sourceChildren.indices) {
                if (sourceNativeLineCounts[index] <= 1) continue
                val word = childWords[index].singleOrNull() ?: return@run null
                val layout = word.layout ?: return@run null
                if (word.text.toString() != rawCells[index] ||
                    layout.text.toString() != rawCells[index]
                ) return@run null
                lineRanges[index] = (0 until layout.lineCount).map { line ->
                    layout.getLineStart(line) until layout.getLineEnd(line)
                }
            }
            AppleMixedNativeWrapPolicy.plan(
                payload.sourceText, text,
                sourceChildren.mapIndexed { index, child ->
                    AppleVisualSourceCell(
                        rawCells[index], child.top, child.bottom, sourceNativeLineCounts[index],
                    )
                }, lineRanges, payload.phoneticSpans,
            )
        } else null
        val softWrapRows = mixedWrap?.allRows
        // Compute native TextView.Layout topology only inside the bounded
        // DEBUG recordLazy lambdas below. A successful Flex interleave can
        // still contain one internally wrapped source TextView with peers;
        // the failed-only probe would otherwise never observe that case.
        fun observedMultiwrapGeometry(): AppleNativeMultiWrapEvidence? =
            AppleNativeMultiWrapGeometryPolicy.summarize(
                sourceChildren.mapIndexed { index, child ->
                    AppleNativeWrapCellShape(
                        top = child.top,
                        bottom = child.bottom,
                        nativeWordLines = childWords[index].map { word ->
                            val layout = word.layout
                            val hardBreaks = if (layout == null) 0 else
                                (0 until (layout.lineCount - 1).coerceAtLeast(0)).count { line ->
                                    AppleNativeMultiWrapGeometryPolicy.isHardBreakAtLineEnd(
                                        layout.text, layout.getLineEnd(line),
                                    )
                                }
                            AppleNativeWrapWordLineShape(layout?.lineCount ?: 0, hardBreaks)
                        },
                    )
                },
            )
        // Sample BEFORE the ReadingView reuse return. A provisional full
        // reading can be created before native geometry settles, then reused
        // after its TextViews receive real internal line breaks.
        // Do not scan native word Layouts for the normal single-child or
        // already-interleaved rebind: this is the hot holder-reuse path.
        if (sourceChildren.size > 1 && !geometryPending && rows == null &&
            softWrapRows == null && AppleNativeMultiWrapGeometryPolicy.shouldTrace(
                sourceCells = sourceChildren.size,
                hasMultilineNativeWord = childWords.any { words ->
                    words.any { (it.layout?.lineCount ?: 0) > 1 }
                },
                geometryPending = geometryPending,
                interleavedRowsReady = rows != null,
                inlineSoftWrapReady = softWrapRows != null,
            )
        ) AppleLyricUiRuntimeProbe.recordLazy("linewide_multiwrap_geometry", root) {
            val evidence = observedMultiwrapGeometry()
                ?: return@recordLazy "sourceCells=${sourceChildren.size} geometryPending=0"
            "sourceCells=${evidence.sourceCells} sourceWords=${evidence.sourceWords} " +
                "flexRows=${evidence.flexRows} " +
                "nativeWrappedCells=${evidence.nativeWrappedCells} " +
                "wrappedSourceChildren=${evidence.wrappedSourceChildren} " +
                "wrappedWithPeers=${evidence.wrappedWithPeers} " +
                "wrappedMultiWordChildren=${evidence.wrappedMultiWordChildren} " +
                "additionalNativeSoftLines=${evidence.additionalNativeSoftLines} " +
                "nativeHardBreakLines=${evidence.nativeHardBreakLines} " +
                "sourcePhoneticSpans=${payload.phoneticSpans.size}"
        }
        val timedVariants by lazy {
            (listOf(payload.timedWords) + payload.repeatTimings)
                .mapIndexed { index, native ->
                    val (begin, end) = AppleLineWidePronunciationRowPolicy.lineWindowForVariant(
                        payload, index,
                    )
                    AppleTimedPronunciationHighlightPolicy.units(
                        sourceText = payload.sourceText,
                        pronunciation = text,
                        timedWords = native,
                        phoneticSpans = payload.phoneticSpans,
                        lineBeginMs = begin,
                        lineEndMs = end,
                    )
                }
        }
        val occurrenceWindows by lazy {
            (listOf(payload.timedWords) + payload.repeatTimings)
                .mapIndexed { index, native ->
                    val (begin, end) = AppleLineWidePronunciationRowPolicy.lineWindowForVariant(
                        payload, index,
                    )
                    AppleTimedPronunciationHighlightPolicy.occurrenceWindow(
                        payload.sourceText, native, begin, end,
                    )
                }
        }
        val desiredRows = when {
            mixedWrap != null -> mixedWrap.terminalRows
            rows != null -> rows
            else -> listOf(AppleInterleavedReadingRow(
                insertAfterSourceCell = insertionIndex - 1,
                text = text,
                readingStart = 0,
                readingEnd = text.length,
            ))
        }
        // Report both settled reuse and fresh insertion, but only AFTER one
        // succeeds. A rejected host addView must never claim a rendered row
        // or a usable timing map.
        fun recordCommittedInterleaving(inlineCommitted: Boolean = false) {
            if (BuildConfig.DEBUG) AppleLyricUiRuntimeProbe.recordLazy(
                "linewide_timing_coverage", root,
            ) {
                // The selected provider can supply a complete Hangul sentence
                // without its individual source/word-clock boundaries. Report
                // that missing proof separately from successful row placement.
                // One reading occurrence can have a different trusted map from
                // a repeated chorus, so summarize every retained variant.
                val coverage = timedVariants.map { variant ->
                    AppleTimedReadingCoveragePolicy.summarize(text, variant)
                }
                "sourceCells=${sourceChildren.size} " +
                    "visualRows=${(0 until anchor.childCount).count { anchor.getChildAt(it) is ReadingView }} " +
                    "timingVariants=${coverage.size} " +
                    "timingSyllables=${coverage.firstOrNull()?.syllables ?: 0} " +
                    "timingWordMin=${coverage.minOfOrNull { it.nativeWordSyllables } ?: 0} " +
                    "timingGroupMax=${coverage.maxOfOrNull { it.groupedClockSyllables } ?: 0} " +
                    "timingCoarseVariants=${coverage.count { it.coarseClockSyllables > 0 }} " +
                    "timingMissingMax=${coverage.maxOfOrNull { it.unownedSyllables } ?: 0}"
            }
            if (inlineCommitted) return // mixed-wrap evidence is reported separately
            val verifiedRows = rows ?: return
            AppleLyricUiRuntimeProbe.recordLazy("linewide_visual_rows_interleaved", root) {
                // Native Flex row placement can succeed while one host word
                // TextView still has multiple internal soft lines. This is
                // aggregate-only evidence for a later device-verified
                // inner-line overlay, NOT permission to infer its offsets.
                val multiwrap = if (sourceChildren.size > 1 &&
                    sourceNativeLineCounts.any { it > 1 }
                ) observedMultiwrapGeometry() else null
                val sweptFragments = verifiedRows.sumOf { row ->
                    timedVariants.sumOf { units ->
                        units.count { unit ->
                            !unit.isWholeLine && unit.start < row.readingEnd &&
                                unit.end > row.readingStart &&
                                (unit.start < row.readingStart || unit.end > row.readingEnd)
                        }
                    }
                }
                "sourceCells=${sourceChildren.size} visualRows=${verifiedRows.size} " +
                    "readingChars=${text.length} nativeTimedWords=${payload.timedWords.size} " +
                    "crossRowSweepFragments=$sweptFragments " +
                    "terminalWrappedCell=${if (terminalWrappedCell) 1 else 0} " +
                    "nativeWrappedCells=${multiwrap?.nativeWrappedCells ?: 0} " +
                    "wrappedWithPeers=${multiwrap?.wrappedWithPeers ?: 0} " +
                    "additionalNativeSoftLines=${multiwrap?.additionalNativeSoftLines ?: 0}"
            }
            // Ordinary successful rows can exhaust the stage sample budget
            // before a rare internally wrapped source row appears. This
            // separate bounded, content-free stage observes accepted peer
            // geometry without ever assuming source UTF-16 inner-line splits.
            if (sourceChildren.size > 1 && sourceNativeLineCounts.any { it > 1 }) {
                AppleLyricUiRuntimeProbe.recordLazy("linewide_verified_native_wrap", root) {
                    val multiwrap = observedMultiwrapGeometry()
                    "sourceCells=${sourceChildren.size} visualRows=${verifiedRows.size} " +
                        "nativeWrappedCells=${multiwrap?.nativeWrappedCells ?: 0} " +
                        "wrappedWithPeers=${multiwrap?.wrappedWithPeers ?: 0} " +
                        "additionalNativeSoftLines=${multiwrap?.additionalNativeSoftLines ?: 0}"
                }
            }
            // Give the rare partial branch its own bounded sample budget;
            // ordinary successful flex rows may exhaust the generic stage.
            if (terminalWrappedCell) AppleLyricUiRuntimeProbe.record(
                "linewide_terminal_wrap_partial",
                "sourceCells=${sourceChildren.size} visualRows=${verifiedRows.size} " +
                    "terminalWrappedCell=1",
                root,
            )
        }
        /** An already bound full-reading block may be reused after Apple's
         * source Flexbox settles into different measured rows. Capture that
         * real geometry just as we capture freshly inserted fallbacks. The
         * view's source-only signature deduplicates identical holder rebinds
         * without letting an early zero-width sample hide the settled one. */
        fun recordCommittedFallbackGeometry(
            committed: List<ReadingView>, inlineSoftWrapVisible: Boolean,
        ) {
            // Every payload/geometry snapshot below exists only for a DEBUG
            // diagnostic. RELEASE must not scan native Layout lines or retain
            // probe signatures during each ordinary holder rebind.
            if (!BuildConfig.DEBUG || committed.isEmpty() || rows != null ||
                inlineSoftWrapVisible
            ) return
            val fallbackProbeShape = AppleLineWideFallbackProbeSignature(
                sourceMeasure = nativeMeasureKey,
                geometryPending = geometryPending,
                sourceCellHeights = sourceChildren.map { it.height },
                nativeWordLayoutLines = sourceWords.map { it.layout?.lineCount ?: 0 },
                nativeWordWidths = sourceWords.map { it.width },
                nativeWordLineEnds = sourceWords.take(64).map { word ->
                    val native = word.layout
                    if (native == null) {
                        emptyList()
                    } else {
                        AppleLineWideFallbackProbePolicy.sampledLineIndices(
                            native.lineCount,
                        ).map { lineIndex -> native.getLineEnd(lineIndex) }
                    }
                },
                lineEndSamplingTruncated = sourceWords.size > 64 || sourceWords.any { word ->
                    (word.layout?.lineCount ?: 0) > 3
                },
            )
            val newlyObserved = committed.filter { reading ->
                AppleLineWideFallbackProbePolicy.shouldSampleCommittedFallback(
                    lastReported = reading.lastReportedFallbackGeometry,
                    current = fallbackProbeShape,
                    flexInterleaved = rows != null,
                    inlineSoftWrapVisible = inlineSoftWrapVisible,
                )
            }
            if (newlyObserved.isEmpty()) return
            AppleLyricUiRuntimeProbe.recordLazy("linewide_fallback_geometry", root) {
                val flexRows = nativeMeasureKey.sourceCellVisualRows?.lastOrNull()?.plus(1)
                val fallbackGate = AppleLineWideFallbackGatePolicy.classify(
                    geometryPending = geometryPending,
                    rawCellsValid = rawCells != null,
                    nativeWordsSingleLine = sourceWords.all { it.layout?.lineCount == 1 },
                    flexRows = flexRows,
                    sourceLettersMatch = rawCells?.joinToString("") {
                        AppleLineWidePronunciationRowPolicy.sourceKey(it)
                    } == AppleLineWidePronunciationRowPolicy.sourceKey(bound.sourceText),
                    verifiedProjection = hasVerifiedProjection,
                )
                "sourceCells=${sourceChildren.size} " +
                    "flexRows=${flexRows ?: 0} " +
                    "nativeSingleLineWords=${sourceWords.count { (it.layout?.lineCount ?: 0) == 1 }} " +
                    "nativeWrappedCells=${sourceWords.count { (it.layout?.lineCount ?: 0) > 1 }} " +
                    "multiWordCells=${childWords.take(insertionIndex).count { it.size > 1 }} " +
                    "sourcePhoneticSpans=${bound.phoneticSpans.size} " +
                    "verifiedProjection=${if (hasVerifiedProjection) 1 else 0} " +
                    "rawCellValid=${if (rawCells != null) 1 else 0} " +
                    "geometryPending=${if (geometryPending) 1 else 0} " +
                    "fallbackGate=${fallbackGate.code} " +
                    "readingChars=${text.length}"
            }
            val maxSourceLines = sourceWords.maxOfOrNull { it.layout?.lineCount ?: 0 } ?: 0
            if (maxSourceLines > 1) AppleLyricUiRuntimeProbe.record(
                "linewide_internal_wrap_fallback",
                "maxSourceLines=$maxSourceLines sourceCells=${sourceChildren.size} customPaint=true",
                root,
            )
            newlyObserved.forEach { it.lastReportedFallbackGeometry = fallbackProbeShape }
        }
        val canReuse = existing.size == desiredRows.size &&
            existing.zip(desiredRows).all { (view, row) ->
                val previous = sourceChildren[row.insertAfterSourceCell]
                val inlineRows = mixedWrap?.inlineRowsByCell?.get(row.insertAfterSourceCell)
                view.boundPayload == payload && view.sourceCellAbove === previous &&
                    !view.staleWrapSnapshot &&
                    view.readingStart == row.readingStart &&
                    view.readingEnd == row.readingEnd && view.text.toString() == row.text &&
                    view.sourceWords.size == sourceWords.size &&
                    sourceWords.indices.all { view.sourceWords[it] === sourceWords[it] } &&
                    anchor.indexOfChild(view) == anchor.indexOfChild(previous) + 1 &&
                    view.layoutParams?.width ==
                        AppleLineWidePronunciationRowPolicy.fullWidth(nativeMeasureKey.contentWidth) &&
                    view.inlineVisualRows == inlineRows &&
                    (inlineRows == null || view.inlineWrapOverlay != null) &&
                    view.sourceMeasureKey?.sourceTypefaceIdentities ==
                        nativeMeasureKey.sourceTypefaceIdentities &&
                    view.sourceMeasureKey?.sourceWordLineEnds == nativeMeasureKey.sourceWordLineEnds &&
                    view.sourceMeasureKey?.sourceWordHorizontalMetrics ==
                        nativeMeasureKey.sourceWordHorizontalMetrics &&
                    kotlin.math.abs(view.targetReadingTextPx - targetTextSize) < 0.8f &&
                    (inlineRows == null || view.inlineWrapOverlay?.resumeIfCompatible(
                        currentHolder = root as? ViewGroup,
                        readingAttached = view.isAttachedToWindow,
                        ownerCurrent = true,
                        installWhenReady = false,
                    ) != AppleSoftWrapResumeDecision.REBIND)
            }
        if (!ownerCurrent()) return false
        if (canReuse) {
            existing.forEach { reading ->
                reading.boundSourceWordTexts = observedWordTexts
                reading.boundSourceAnchor = anchor
                reading.boundSourceCells = sourceChildren
                reading.boundWordSourceCells = sourceWordOwnerCells
                reading.boundSourceWordIds = sourceWordIds
                reading.nativeWordOpacityAligned = nativeWordOpacityAligned
                reading.playbackPositionMs = playbackPositionMs
                reading.timelineAdvancing = timelineAdvancing
                reading.isCurrentBinding = isCurrentBinding
                reading.onNeedsRebind = onNeedsRebind
                reading.seekRecoveryProvider = seekProvider
                reading.inheritSeekRecovery(seekDeadline)
                reading.bindPaintRoot(root)
                reading.resumePulseAfterRebind()
                readingViews.add(reading)
            }
            recordCommittedInterleaving(inlineCommitted = softWrapRows != null)
            recordCommittedFallbackGeometry(
                committed = existing, inlineSoftWrapVisible = softWrapRows != null,
            )
            return true
        }
        // Never construct a replacement overlay while a preceding overlay's
        // extra TextView line spacing is still installed. Its constructor
        // captures the *current* spacing; doing this first would double the
        // spacing on every rebind and leave the first gap after recycling.
        // Removing the old reading also changes source geometry, so allow one
        // host remeasure before trusting its next internal line offsets.
        if (existing.any { it.inlineWrapOverlay != null }) {
            clear(root)
            anchor.requestLayout()
            return false
        }
        clear(root)
        if (!ownerCurrent()) return false
        val inlineOverlays = linkedMapOf<Int, AppleNativeSoftWrapReadingOverlay>()
        val inlineInstalled = mixedWrap != null && runCatching {
            for ((cell, verified) in mixedWrap.inlineRowsByCell) {
                val overlay = AppleNativeSoftWrapReadingOverlay(
                    root as ViewGroup, childWords[cell].single(), targetTextSize,
                    text, verified, timedVariants, occurrenceWindows,
                )
                // Register before install so rollback also covers a failed
                // current install, not just earlier successful groups.
                inlineOverlays[cell] = overlay
                check(ownerCurrent() && overlay.install())
            }
            check(ownerCurrent())
        }.isSuccess
        if (!inlineInstalled) {
            inlineOverlays.values.forEach { it.clear() }
            inlineOverlays.clear()
        }
        if (!ownerCurrent()) return false
        // All inline groups are committed together, or none are. On failure
        // prefer an already verified coarse Flex plan over a whole block.
        val visibleSoftRows = softWrapRows.takeIf { inlineInstalled }
        val committedRows = if (mixedWrap != null && !inlineInstalled) rows ?: listOf(
            AppleInterleavedReadingRow(
                insertAfterSourceCell = insertionIndex - 1,
                text = text,
                readingStart = 0,
                readingEnd = text.length,
            ),
        ) else desiredRows
        val insertedReadings = mutableListOf<ReadingView>()
        val insertionResult = runCatching {
            committedRows.forEach { row ->
                check(ownerCurrent())
                val precedingNativeCell = sourceChildren[row.insertAfterSourceCell]
                val inlineOverlay = inlineOverlays[row.insertAfterSourceCell]
                val inlineRows = mixedWrap?.inlineRowsByCell?.get(row.insertAfterSourceCell)
                    .takeIf { inlineOverlay != null }
                val reading = ReadingView(anchor.context).apply {
                    this.playbackPositionMs = playbackPositionMs
                    this.timelineAdvancing = timelineAdvancing
                    this.isCurrentBinding = isCurrentBinding
                    this.onNeedsRebind = onNeedsRebind
                    this.seekRecoveryProvider = seekProvider
                    this.sourceWords = sourceWords
                    this.boundSourceWordTexts = observedWordTexts
                    this.boundSourceAnchor = anchor
                    this.boundSourceCells = sourceChildren
                    this.boundWordSourceCells = sourceWordOwnerCells
                    this.boundSourceWordIds = sourceWordIds
                    this.nativeWordOpacityAligned = nativeWordOpacityAligned
                    this.boundPayload = payload
                    this.sourceCellAbove = precedingNativeCell
                    this.readingStart = row.readingStart
                    this.readingEnd = row.readingEnd
                    this.measuredSourceWidth = anchor.width
                    this.sourceMeasureKey = nativeMeasureKey
                    this.targetReadingTextPx = targetTextSize
                    this.inlineVisualRows = inlineRows
                    bindPaintRoot(root)
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, targetTextSize)
                    // Any syllable with no verified native timing stays visibly dim.
                    setTextColor(Color.rgb(110, 110, 110))
                    typeface = sourceStyle.typeface
                    gravity = Gravity.START
                    // The native flexbox measures the layout; the holder overlay
                    // repaints the same glyphs without its horizontal gradient mask.
                    includeFontPadding = true
                    // ReadingView uses a Japanese source typeface for Hangul.
                    // Force fallback-glyph ascent/descent into measured line
                    // spacing regardless of the host application's target SDK.
                    setFallbackLineSpacing(true)
                    setSingleLine(false)
                    maxLines = Int.MAX_VALUE
                    ellipsize = null
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        breakStrategy = LineBreaker.BREAK_STRATEGY_HIGH_QUALITY
                        hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
                    }
                    if (Build.VERSION.SDK_INT >= 33) {
                        setLineBreakWordStyle(
                            android.graphics.text.LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE,
                        )
                    }
                    setTimedText(row.text, AppleInterleavedReadingTimingPolicy.project(
                        variants = timedVariants,
                        fullPronunciation = text,
                        rows = visibleSoftRows ?: committedRows,
                        row = row,
                        verifiedCrossRow = visibleSoftRows != null || rows != null,
                    ), occurrenceWindows,
                        pulseVariants = if (inlineOverlay != null) timedVariants else null,
                        fullOwnershipVariants = timedVariants)
                    inheritSeekRecovery(seekDeadline)
                }
                // Register before addView: host attachment callbacks may run
                // synchronously, fail, or replace the current holder generation.
                insertedReadings += reading
                if (inlineOverlay != null) {
                    reading.inlineWrapOverlay = inlineOverlay
                    inlineOverlay.bindOwner { reading.nativeSourcePaintCurrent() }
                }
                check(ownerCurrent())
                // Source rows remain unmodified and in their original order.
                // Inserting after each native row means the next native row now
                // naturally follows its preceding Korean reading.
                anchor.addView(
                    reading,
                    anchor.indexOfChild(precedingNativeCell) + 1,
                    ViewGroup.LayoutParams(
                        AppleLineWidePronunciationRowPolicy.fullWidth(nativeMeasureKey.contentWidth),
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ),
                )
                check(ownerCurrent())
                readingViews.add(reading)
            }
            check(ownerCurrent())
        }
        if (insertionResult.isFailure || !ownerCurrent()) {
            // A partially inserted reading must not leave an outer drawable
            // or modified native TextView spacing behind on an unknown host.
            if (ownerCurrent()) {
                inlineOverlays.values.forEach { it.clear() }
                runCatching { clear(root) }
            } else {
                // A reentrant bind can legitimately reuse an already
                // inserted child and replace its live binding callback.
                // Do not destroy the child or overlay it has adopted.
                val transferred = insertedReadings.filter {
                    it.parent === anchor && it.isCurrentBinding !== isCurrentBinding
                }
                inlineOverlays.values.forEach { overlay ->
                    if (transferred.none { it.inlineWrapOverlay === overlay }) overlay.clear()
                }
                insertedReadings.filter { it.isCurrentBinding === isCurrentBinding }
                    .forEach { reading ->
                        if (reading.parent === anchor) runCatching { anchor.removeView(reading) }
                        readingViews.remove(reading)
                    }
            }
            AppleLyricUiRuntimeProbe.record(
                "linewide_bind_rollback",
                "error=${insertionResult.exceptionOrNull()?.javaClass?.simpleName ?: "unknown"}",
                root,
            )
            return false
        }
        if (visibleSoftRows != null) AppleLyricUiRuntimeProbe.record(
            "linewide_internal_wrap_interleaved",
            "sourceCells=${sourceChildren.size} visualRows=${visibleSoftRows.size} " +
                "readingChars=${text.length} nativeTimedWords=${payload.timedWords.size}",
            root,
        )
        recordCommittedFallbackGeometry(
            committed = insertedReadings, inlineSoftWrapVisible = visibleSoftRows != null,
        )
        recordCommittedInterleaving(inlineCommitted = visibleSoftRows != null)
        if (softWrapRows != null && visibleSoftRows == null) {
            AppleLyricUiRuntimeProbe.record(
                "linewide_inline_install_degraded",
                "sourceCells=${sourceChildren.size} plannedRows=${softWrapRows.size}",
                root,
            )
        }
        return AppleLineWidePronunciationRowPolicy.completedReadingInstall(
            inlineRowsPlanned = softWrapRows != null,
            inlineOverlayInstalled = visibleSoftRows != null,
        )
    }

    /** Used only as an ambiguity-checked fallback when native getters run before bind. */
    /** Cell boundaries are needed to distinguish the source from any translation script. */
    fun visibleNativeCellTexts(root: View?): List<String>? {
        val group = anchor(root) ?: return null
        return (0 until group.childCount).map(group::getChildAt)
            .filterNot { it is ReadingView }
            .map { child ->
                nativeWordTexts(child).joinToString("") { it.text.toString() }
            }
    }

    private fun anchor(root: View?): ViewGroup? {
        if (root !is ViewGroup || idName(root) != "karaoke_lyrics_line_container") return null
        for (index in 0 until root.childCount) {
            val child = root.getChildAt(index)
            if (child is ViewGroup && idName(child) == "karaoke_line_flexbox" &&
                child.javaClass.simpleName == "FullWidthAlphaGradientFlexboxLayout"
            ) return child
        }
        return null
    }

    private fun nativeWordTexts(root: View?): List<TextView> {
        val words = mutableListOf<TextView>()
        fun visit(view: View?, depth: Int) {
            if (view == null || view is ReadingView || depth > 8) return
            if (view is TextView && idName(view) == "song_lyrics_word") {
                words += view
            } else if (view is ViewGroup) {
                for (index in 0 until view.childCount) visit(view.getChildAt(index), depth + 1)
            }
        }
        visit(root, 0)
        return words
    }

    private fun idName(view: View): String? = runCatching {
        view.resources.getResourceEntryName(view.id)
    }.getOrNull()
}
