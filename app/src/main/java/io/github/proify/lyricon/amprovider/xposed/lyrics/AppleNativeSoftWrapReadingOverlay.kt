package io.github.proify.lyricon.amprovider.xposed

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.widget.TextView
import android.view.ViewGroup
import com.juren233.hyperlyricsenhanced.BuildConfig
import io.github.proify.lyricon.amprovider.xposed.internal.WeakIdentityMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Immutable native text geometry from before the soft-wrap painter reserves gaps.
 * Matching only lineCount is unsafe: a recycled word can keep two visual lines
 * but wrap at different UTF-16 offsets. */
internal data class AppleSoftWrapResumeGeometry(
    val text: String,
    val width: Int,
    val textSizePx: Float,
    val lineBounds: List<Pair<Int, Int>>,
    val lineSpacingExtra: Float,
    val lineSpacingMultiplier: Float,
    val typefaceIdentity: Any? = null,
    val contentWidth: Int = width,
    val compoundPaddingLeft: Int = 0,
    val compoundPaddingRight: Int = 0,
    val letterSpacing: Float = 0f,
    val textScaleX: Float = 1f,
)

internal enum class AppleSoftWrapResumeDecision { RESUME, WAIT, REBIND }

/** Per-line metrics measured by Android's Layout after font fallback. */
internal data class AppleSoftWrapMeasuredLine(
    val baseline: Int,
    val ascent: Int,
    val descent: Int,
)

internal object AppleSoftWrapResumePolicy {
    /** Resolve non-measured states before constructing an expensive current
     * source snapshot. A stale owner wins over even a pending layout. */
    fun preflight(
        readingAttached: Boolean,
        sourceAttached: Boolean,
        holderAttached: Boolean,
        layoutPending: Boolean,
        ownerCurrent: Boolean,
    ): AppleSoftWrapResumeDecision? = when {
        !ownerCurrent -> AppleSoftWrapResumeDecision.REBIND
        !readingAttached || !sourceAttached || !holderAttached || layoutPending ->
            AppleSoftWrapResumeDecision.WAIT
        else -> null
    }

    /** The active karaoke pulse may run every 16 ms. A settled, installed
     * overlay can compare its live source without allocating a String and
     * List<Pair> geometry snapshot on every frame. Detach, pending layout or
     * revoked holder ownership must use the full WAIT/REBIND state machine. */
    inline fun fastInstalled(
        installed: Boolean,
        readingAttached: Boolean,
        sourceAttached: Boolean,
        holderAttached: Boolean,
        layoutPending: Boolean,
        ownerCurrent: Boolean,
        unchangedSource: () -> Boolean,
    ): Boolean = installed && readingAttached && sourceAttached && holderAttached &&
        !layoutPending && ownerCurrent && unchangedSource()

    /** A ViewOverlay can be drawn synchronously by the host after TextView
     * content changes, before our next scheduled ownership/layout pulse.
     * Check the live UTF-16 content and line offsets with no per-frame String,
     * Pair or List allocations before drawing old Hangul beneath new text. */
    inline fun sameSourceAndLines(
        savedText: String,
        currentText: CharSequence,
        savedLineBounds: List<Pair<Int, Int>>,
        currentLineCount: Int,
        getLineStart: (Int) -> Int,
        getLineEnd: (Int) -> Int,
    ): Boolean {
        if (savedText.length != currentText.length ||
            savedText.indices.any { savedText[it] != currentText[it] } ||
            savedLineBounds.size != currentLineCount
        ) return false
        for (index in savedLineBounds.indices) {
            if (savedLineBounds[index].first != getLineStart(index) ||
                savedLineBounds[index].second != getLineEnd(index)
            ) return false
        }
        return true
    }

    /** Source text and line breaks can survive a font-span/fallback reflow.
     * Require identical spacing-free source ascent/descent before drawing a
     * cached reading or reusing its original native line-spacing budget. */
    inline fun sameSourceLineMetrics(
        saved: List<Pair<Int, Int>>,
        currentLineCount: Int,
        getLineAscent: (Int) -> Int,
        getSpacingFreeDescent: (Int) -> Int,
    ): Boolean {
        if (saved.size != currentLineCount) return false
        for (index in saved.indices) {
            if (saved[index].first != getLineAscent(index) ||
                saved[index].second != getSpacingFreeDescent(index)
            ) return false
        }
        return true
    }

    /** WAIT is a transient detach/layout; REBIND is a settled stale owner or geometry. */
    fun decision(
        saved: AppleSoftWrapResumeGeometry,
        current: AppleSoftWrapResumeGeometry?,
        readingAttached: Boolean,
        sourceAttached: Boolean,
        holderAttached: Boolean,
        layoutPending: Boolean,
        ownerCurrent: Boolean,
    ): AppleSoftWrapResumeDecision {
        preflight(readingAttached, sourceAttached, holderAttached, layoutPending, ownerCurrent)
            ?.let { return it }
        if (current == null) return AppleSoftWrapResumeDecision.WAIT
        return if (saved.text == current.text && saved.width > 0 &&
            saved.width == current.width && saved.contentWidth > 0 &&
            saved.contentWidth == current.contentWidth &&
            saved.compoundPaddingLeft == current.compoundPaddingLeft &&
            saved.compoundPaddingRight == current.compoundPaddingRight &&
            saved.typefaceIdentity == current.typefaceIdentity &&
            saved.lineBounds.size > 1 && saved.lineBounds == current.lineBounds &&
            abs(saved.textSizePx - current.textSizePx) < 0.5f &&
            abs(saved.lineSpacingExtra - current.lineSpacingExtra) < 0.5f &&
            abs(saved.lineSpacingMultiplier - current.lineSpacingMultiplier) < 0.01f &&
            abs(saved.letterSpacing - current.letterSpacing) < 0.001f &&
            abs(saved.textScaleX - current.textScaleX) < 0.001f
        ) AppleSoftWrapResumeDecision.RESUME else AppleSoftWrapResumeDecision.REBIND
    }

    fun canResume(
        saved: AppleSoftWrapResumeGeometry,
        current: AppleSoftWrapResumeGeometry,
        sourceAttached: Boolean,
        holderAttached: Boolean,
        layoutPending: Boolean,
    ): Boolean = decision(
        saved, current, readingAttached = true, sourceAttached = sourceAttached,
        holderAttached = holderAttached, layoutPending = layoutPending,
        ownerCurrent = true,
    ) == AppleSoftWrapResumeDecision.RESUME
}

/** Keep the reading's nominal font envelope clear of adjacent Japanese lines.
 * StaticLayout(includePad=false).height is not an ink bound: a font's top
 * overhang may begin above the Layout origin. FontMetrics is conservative
 * typography geometry, not a raster guarantee for fallback glyphs. Keep this
 * policy pure to pin unusual Android font metrics without a UI. */
internal object AppleSoftWrapInkPlacementPolicy {
    /** Return a conservative top relative to the first baseline and bottom
     * relative to the last baseline. A middle line with a taller fallback may
     * extend beyond *both* boundary lines; include every visual line. */
    fun measuredFontEnvelope(
        baseFontTop: Int,
        baseFontBottom: Int,
        lines: List<AppleSoftWrapMeasuredLine>,
    ): Pair<Int, Int> {
        require(lines.isNotEmpty() && baseFontBottom >= baseFontTop)
        require(lines.zipWithNext().all { (first, next) ->
            next.baseline >= first.baseline
        })
        val firstBaseline = lines.first().baseline.toLong()
        val lastBaseline = lines.last().baseline.toLong()
        var top = baseFontTop.toLong()
        var bottom = baseFontBottom.toLong()
        for (line in lines) {
            top = minOf(top, line.baseline.toLong() - firstBaseline +
                minOf(baseFontTop, line.ascent).toLong())
            bottom = maxOf(bottom, line.baseline.toLong() - lastBaseline +
                maxOf(baseFontBottom, line.descent).toLong())
        }
        require(top in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() &&
            bottom in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
        return top.toInt() to bottom.toInt()
    }

    /** Keep the source's pre-install descent. Re-reading its Layout after
     * inserting our extra line spacing would include that space as descent
     * and recursively push the Hangul too far down. */
    fun nativeSourceBottomPx(sourceFontBottom: Float, currentLineDescent: Int): Float {
        require(sourceFontBottom.isFinite())
        return maxOf(sourceFontBottom, currentLineDescent.toFloat())
    }

    /** API 34+ exposes the bottom before per-line spacing. On API 33, a
     * nonnegative native extra/multiplier makes the reported descent an
     * upper bound; only our integer-inserted gap may be subtracted from it.
     * Signed/compact host leading on API 33 cannot be proved: fail closed. */
    fun spacingFreeSourceDescent(
        reportedDescent: Int,
        baseline: Int,
        bottomWithoutLineSpacing: Int?,
        originalExtra: Float,
        originalMultiplier: Float,
        installedGapPx: Int,
    ): Int {
        require(originalExtra.isFinite() && originalMultiplier.isFinite() &&
            originalMultiplier > 0f && installedGapPx >= 0)
        val descent = if (bottomWithoutLineSpacing != null) {
            bottomWithoutLineSpacing.toLong() - baseline.toLong()
        } else {
            require(originalExtra >= 0f && originalMultiplier >= 1f)
            reportedDescent.toLong() - installedGapPx.toLong()
        }
        require(descent in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
        return descent.toInt()
    }

    /** Whole-Layout glyph bounds are relative to the Layout origin, not to
     * the first/last baseline. Union their outward-rounded pixels with the
     * typographic envelope rather than letting either shrink the other. */
    fun includeDrawingBounds(
        firstBaseline: Int,
        lastBaseline: Int,
        fontTop: Int,
        fontBottom: Int,
        drawingTop: Float,
        drawingBottom: Float,
    ): Pair<Int, Int> {
        require(lastBaseline >= firstBaseline && fontBottom >= fontTop &&
            drawingTop.isFinite() && drawingBottom.isFinite() &&
            drawingBottom >= drawingTop)
        val glyphTop = floor(drawingTop.toDouble()) - firstBaseline.toLong()
        val glyphBottom = ceil(drawingBottom.toDouble()) - lastBaseline.toLong()
        val top = minOf(fontTop.toDouble(), glyphTop)
        val bottom = maxOf(fontBottom.toDouble(), glyphBottom)
        require(top >= Int.MIN_VALUE && bottom <= Int.MAX_VALUE)
        return top.toInt() to bottom.toInt()
    }

    /** The source's *original* visual-line distance before we reserve space.
     * Negative means the native font envelopes already overlap vertically. */
    fun nativeInkClearancePx(
        currentBaseline: Int,
        nextBaseline: Int,
        sourceFontTop: Float,
        sourceFontBottom: Float,
        nextLineAscent: Int? = null,
        currentLineDescent: Int? = null,
    ): Float {
        require(nextBaseline > currentBaseline)
        require(sourceFontTop.isFinite() && sourceFontBottom.isFinite())
        require(sourceFontBottom >= sourceFontTop)
        val effectiveTop = nextLineAscent?.let { minOf(sourceFontTop, it.toFloat()) }
            ?: sourceFontTop
        val effectiveBottom = currentLineDescent?.let {
            nativeSourceBottomPx(sourceFontBottom, it)
        } ?: sourceFontBottom
        return (nextBaseline.toLong() - currentBaseline.toLong()).toFloat() +
            effectiveTop - effectiveBottom
    }

    /** Setting lineSpacingExtra is not proof that the rebuilt native
     * Layout actually reserved the slot. Test the final baseline advance
     * against the same ink envelope and separation used by originY. */
    fun hasMeasuredInkRoom(
        currentBaseline: Int,
        nextBaseline: Int,
        currentSourceBottom: Float,
        nextSourceTop: Float,
        readingFirstBaseline: Int,
        readingLastBaseline: Int,
        readingFontTop: Int,
        readingFontBottom: Int,
        readingTextPx: Float,
    ): Boolean {
        if (nextBaseline <= currentBaseline ||
            !currentSourceBottom.isFinite() || !nextSourceTop.isFinite() ||
            readingLastBaseline < readingFirstBaseline ||
            readingFontBottom < readingFontTop ||
            !readingTextPx.isFinite() || readingTextPx <= 0f
        ) return false
        val clearance = (nextBaseline.toLong() - currentBaseline.toLong()).toDouble() +
            nextSourceTop.toDouble() - currentSourceBottom.toDouble()
        val inkHeight = readingLastBaseline.toLong() - readingFirstBaseline.toLong() +
            readingFontBottom.toLong() - readingFontTop.toLong()
        val separation = ceil(readingTextPx.toDouble() * 0.12)
        return clearance >= inkHeight.toDouble() + separation
    }

    fun originY(
        sourceBaseline: Float,
        sourceFontBottom: Float,
        firstBaseline: Int,
        fontTop: Int,
        readingTextPx: Float,
    ): Float {
        require(sourceBaseline.isFinite() && sourceFontBottom.isFinite())
        require(readingTextPx.isFinite() && readingTextPx > 0f)
        val separationPx = ceil(readingTextPx.toDouble() * 0.12).toFloat()
        val origin = sourceBaseline + sourceFontBottom + separationPx -
            (firstBaseline.toLong() + fontTop).toFloat()
        require(origin.isFinite())
        return origin
    }

    fun reserveGapPx(
        layoutHeight: Int,
        firstBaseline: Int,
        lastBaseline: Int,
        fontTop: Int,
        fontBottom: Int,
        nativeInkClearancePx: Float,
        readingTextPx: Float,
    ): Int {
        require(layoutHeight > 0 && lastBaseline >= firstBaseline && fontBottom >= fontTop)
        require(nativeInkClearancePx.isFinite() && readingTextPx.isFinite() &&
            readingTextPx > 0f)
        val inkHeight = lastBaseline.toLong() - firstBaseline.toLong() +
            fontBottom.toLong() - fontTop
        val separationPx = ceil(readingTextPx.toDouble() * 0.12)
        // Preserve the pre-existing Float multiplication exactly: changing
        // it to Double can shrink the reserved gap by 1px at sizes like 50f.
        val guardDouble = ceil((readingTextPx * 0.3f).toDouble())
        require(guardDouble <= Int.MAX_VALUE.toDouble())
        val guardPx = guardDouble.toLong().coerceAtLeast(2L)
        val nominal = maxOf(layoutHeight.toLong(), inkHeight) + guardPx
        // The next Japanese line's original top is not necessarily below
        // this one's bottom. Include its measured envelope overlap as well;
        // the spare pixel absorbs a line-spacing roundoff after remeasure.
        val requiredDouble = ceil(inkHeight.toDouble() + separationPx + 1.0 -
            nativeInkClearancePx.toDouble())
        require(requiredDouble.isFinite() && requiredDouble <= Int.MAX_VALUE.toDouble())
        val required = requiredDouble.coerceAtLeast(0.0).toLong()
        val total = maxOf(nominal, required)
        require(total in 1L..Int.MAX_VALUE.toLong())
        return total.toInt()
    }
}

/** One source View may have only one owner of its temporary extra leading.
 * Weak identity keys and opaque tokens never retain a host View or Drawable.
 * Hold the claim during restoration so a reentrant install cannot capture
 * the temporarily modified spacing as its original value. */
internal class AppleSoftWrapSpacingOwners {
    private val tokens = WeakIdentityMap<Any, Any>()

    fun claim(source: Any, token: Any): Boolean = synchronized(tokens) {
        tokens.putIfAbsent(source, token)
    }

    fun restoreAndRelease(source: Any, token: Any, restore: () -> Unit): Boolean =
        synchronized(tokens) {
            if (tokens[source] !== token) return@synchronized false
            try {
                restore()
            } finally {
                tokens.remove(source)
            }
            true
        }
}

/** Paint the readings of all but the last *measured* line of one native
 * internally wrapped TextView. Android still draws the original Japanese
 * TextView, including its own word shader and click target; extra line spacing
 * reserves a real non-overlapping slot immediately under each visual source
 * line. The last reading remains a regular full-width ReadingView after this
 * native source cell, before the translation.
 *
 * This drawable never rewrites source text, inserts synthetic source words or
 * divides a phonetic token according to its Japanese character count. */
internal class AppleNativeSoftWrapReadingOverlay(
    private val holderRoot: ViewGroup,
    private val source: TextView,
    private val readingTextPx: Float,
    private val pronunciation: String,
    private val rows: List<AppleInterleavedReadingRow>,
    private val timedVariants: List<List<AppleTimedReadingUnit>>,
    private val occurrenceWindows: List<AppleTimedReadingOccurrenceWindow?> = emptyList(),
) : Drawable() {
    private data class PaintedRow(
        val visualLine: Int,
        val layout: StaticLayout,
        val firstBaseline: Int,
        val lastBaseline: Int,
        val fontTop: Int,
        val fontBottom: Int,
        val sourceFontBottom: Float,
        val nextSourceFontTop: Float,
        val styles: List<Pair<Int, AppleReadingKaraokeStyle>>,
        val variantOwners: List<Map<Int, AppleReadingGlyphCoveragePolicy.GlyphOwner>>,
        val variantGeometry: List<Map<Int, AppleMeasuredReadingGlyph>>,
    )

    private companion object {
        val spacingOwners = AppleSoftWrapSpacingOwners()
    }
    private val spacingToken = Any()
    private val originalLineSpacingExtra = source.lineSpacingExtra
    private val originalLineSpacingMultiplier = source.lineSpacingMultiplier
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = readingTextPx
        typeface = source.typeface
        color = android.graphics.Color.rgb(110, 110, 110)
    }
    private val measuredWidth = (source.width - source.compoundPaddingLeft -
        source.compoundPaddingRight).coerceAtLeast(0)
    private fun currentGeometry(): AppleSoftWrapResumeGeometry? {
        val native = source.layout ?: return null
        return AppleSoftWrapResumeGeometry(
            text = source.text.toString(),
            width = source.width,
            textSizePx = source.textSize,
            lineBounds = (0 until native.lineCount).map { index ->
                native.getLineStart(index) to native.getLineEnd(index)
            },
            lineSpacingExtra = source.lineSpacingExtra,
            lineSpacingMultiplier = source.lineSpacingMultiplier,
            typefaceIdentity = source.typeface,
            contentWidth = (source.width - source.compoundPaddingLeft -
                source.compoundPaddingRight).coerceAtLeast(0),
            compoundPaddingLeft = source.compoundPaddingLeft,
            compoundPaddingRight = source.compoundPaddingRight,
            letterSpacing = source.letterSpacing,
            textScaleX = source.textScaleX,
        )
    }

    private val originalGeometry = requireNotNull(currentGeometry()) {
        "Native soft-wrap reading requires a measured source layout"
    }
    private val originalSourceLineMetrics: List<Pair<Int, Int>>
    private fun sourceLineDescentWithoutAddedSpacing(
        native: Layout,
        index: Int,
        addedGapPx: Int,
    ): Int = AppleSoftWrapInkPlacementPolicy.spacingFreeSourceDescent(
        reportedDescent = native.getLineDescent(index),
        baseline = native.getLineBaseline(index),
        bottomWithoutLineSpacing = if (Build.VERSION.SDK_INT >= 34)
            native.getLineBottom(index, false) else null,
        originalExtra = originalLineSpacingExtra,
        originalMultiplier = originalLineSpacingMultiplier,
        installedGapPx = addedGapPx,
    )

    private fun matchesOriginalSourceLineMetrics(native: Layout): Boolean = runCatching {
        AppleSoftWrapResumePolicy.sameSourceLineMetrics(
            saved = originalSourceLineMetrics,
            currentLineCount = native.lineCount,
            getLineAscent = { native.getLineAscent(it) },
            getSpacingFreeDescent = { index ->
                sourceLineDescentWithoutAddedSpacing(
                    native, index,
                    // Android's legacy StaticLayout excludes `spacingAdd`
                    // from its final visual line. On API 33 the last line
                    // has no overlay-added gap to subtract; API 34+ reads
                    // spacing-free bottom directly and ignores this value.
                    if (installed && index < native.lineCount - 1)
                        reservedGapPx else 0,
                )
            },
        )
    }.getOrDefault(false)

    /** Same source + exact UTF-16 Layout boundaries as the slow snapshot
     * comparison, but reads current properties directly without allocating. */
    private fun matchesInstalledGeometry(native: Layout): Boolean =
        native.lineCount == rows.size &&
            source.width == originalGeometry.width &&
            (source.width - source.compoundPaddingLeft - source.compoundPaddingRight)
                .coerceAtLeast(0) == originalGeometry.contentWidth &&
            source.compoundPaddingLeft == originalGeometry.compoundPaddingLeft &&
            source.compoundPaddingRight == originalGeometry.compoundPaddingRight &&
            source.typeface == originalGeometry.typefaceIdentity &&
            abs(source.textSize - originalGeometry.textSizePx) < 0.5f &&
            abs(source.letterSpacing - originalGeometry.letterSpacing) < 0.001f &&
            abs(source.textScaleX - originalGeometry.textScaleX) < 0.001f &&
            abs(source.lineSpacingExtra -
                (originalLineSpacingExtra + reservedGapPx)) < 0.5f &&
            abs(source.lineSpacingMultiplier - originalLineSpacingMultiplier) < 0.01f &&
            AppleSoftWrapResumePolicy.sameSourceAndLines(
                savedText = originalGeometry.text,
                currentText = source.text,
                savedLineBounds = originalGeometry.lineBounds,
                currentLineCount = native.lineCount,
                getLineStart = { native.getLineStart(it) },
                getLineEnd = { native.getLineEnd(it) },
            ) && matchesOriginalSourceLineMetrics(native) &&
            hasInstalledInkRoom(native)

    private fun hasInstalledInkRoom(native: Layout): Boolean {
        if (native.lineCount != rows.size) return false
        return paintedRows.all { row ->
            AppleSoftWrapInkPlacementPolicy.hasMeasuredInkRoom(
                currentBaseline = native.getLineBaseline(row.visualLine),
                nextBaseline = native.getLineBaseline(row.visualLine + 1),
                currentSourceBottom = row.sourceFontBottom,
                nextSourceTop = row.nextSourceFontTop,
                readingFirstBaseline = row.firstBaseline,
                readingLastBaseline = row.lastBaseline,
                readingFontTop = row.fontTop,
                readingFontBottom = row.fontBottom,
                readingTextPx = readingTextPx,
            )
        }
    }

    private val paintedRows: List<PaintedRow>
    private val reservedGapPx: Int
    private val ownership = AppleOverlayPaintOwnership()
    private val sourceRect = Rect()
    private val visibleSourceRect = Rect()
    private val inheritedClip = Rect()
    private val appliedClip = Rect()
    private val viewport = AppleOverlayHolderViewport()
    private val translationOffset = AppleOverlayTranslationOffset()
    private val motionWatcher = AppleOverlayMotionFrameWatcher(
        holderRoot, source,
        paintOwnerCurrent = {
            source.isAttachedToWindow && source.isShown && sourceGeometryCurrentForPaint()
        },
        trackSharedOpacity = true,
    ) {
        invalidateSelf()
    }
    private var sampledClip = false
    private var installed = false
    private var spacingWriteAttempted = false

    fun bindOwner(check: () -> Boolean) {
        ownership.bind(check)
        if (installed) invalidateSelf()
    }

    init {
        require(rows.size > 1 && rows.indices.all { rows[it].insertAfterSourceCell == it })
        val originalNativeLayout = requireNotNull(source.layout)
        require(originalNativeLayout.lineCount == rows.size)
        require(measuredWidth > 0 && readingTextPx > 0f)
        originalSourceLineMetrics = (0 until originalNativeLayout.lineCount).map { index ->
            originalNativeLayout.getLineAscent(index) to
                sourceLineDescentWithoutAddedSpacing(originalNativeLayout, index, 0)
        }
        val sourceMetrics = source.paint.fontMetrics
        paintedRows = rows.dropLast(1).map { row ->
            val variants = AppleInterleavedReadingTimingPolicy.project(
                timedVariants, pronunciation, rows, row, verifiedCrossRow = true,
            )
            val text = SpannableString(row.text)
            val styles = AppleReadingGlyphCoveragePolicy.offsets(row.text, variants).map { offset ->
                val style = AppleReadingKaraokeStyle()
                style.brightness = 0.52f
                text.setSpan(style, offset, offset + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                offset to style
            }
            val layout = StaticLayout.Builder.obtain(
                text, 0, text.length, TextPaint(paint), measuredWidth,
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                // The paint inherits the native Japanese typeface, whereas
                // the reading is Hangul and may use taller fallback fonts.
                .setUseLineSpacingFromFallbacks(true)
                .build()
            require(layout.lineCount > 0)
            // Layout line metrics include the measured fallback font when
            // enabled. The base paint's top/bottom alone do not; even a
            // middle wrapped line may exceed the outer lines' envelopes.
            val metrics = layout.paint.fontMetricsInt
            val envelope = AppleSoftWrapInkPlacementPolicy.measuredFontEnvelope(
                baseFontTop = metrics.top,
                baseFontBottom = metrics.bottom,
                lines = (0 until layout.lineCount).map { index ->
                    AppleSoftWrapMeasuredLine(
                        baseline = layout.getLineBaseline(index),
                        ascent = layout.getLineAscent(index),
                        descent = layout.getLineDescent(index),
                    )
                },
            )
            val firstBaseline = layout.getLineBaseline(0)
            val lastBaseline = layout.getLineBaseline(layout.lineCount - 1)
            val glyphBounds = AppleOverlayTextInkBounds.glyphBounds(layout)
            val fullEnvelope = if (glyphBounds == null) envelope else
                AppleSoftWrapInkPlacementPolicy.includeDrawingBounds(
                    firstBaseline = firstBaseline,
                    lastBaseline = lastBaseline,
                    fontTop = envelope.first,
                    fontBottom = envelope.second,
                    drawingTop = glyphBounds.first.toFloat(),
                    drawingBottom = glyphBounds.second.toFloat(),
                )
            PaintedRow(
                visualLine = row.insertAfterSourceCell,
                layout = layout,
                firstBaseline = firstBaseline,
                lastBaseline = lastBaseline,
                fontTop = fullEnvelope.first,
                fontBottom = fullEnvelope.second,
                sourceFontBottom = AppleSoftWrapInkPlacementPolicy.nativeSourceBottomPx(
                    sourceMetrics.bottom,
                    originalSourceLineMetrics[row.insertAfterSourceCell].second,
                ),
                nextSourceFontTop = minOf(
                    sourceMetrics.top,
                    originalSourceLineMetrics[row.insertAfterSourceCell + 1].first.toFloat(),
                ),
                styles = styles,
                variantOwners = variants.map { units ->
                    AppleReadingGlyphCoveragePolicy.glyphOwners(row.text, units)
                },
                variantGeometry = variants.map { units ->
                    AppleReadingSweepLayout.measure(row.text, layout, units)
                },
            )
        }
        reservedGapPx = paintedRows.maxOf { row ->
            AppleSoftWrapInkPlacementPolicy.reserveGapPx(
                layoutHeight = row.layout.height,
                firstBaseline = row.firstBaseline,
                lastBaseline = row.lastBaseline,
                fontTop = row.fontTop,
                fontBottom = row.fontBottom,
                nativeInkClearancePx = AppleSoftWrapInkPlacementPolicy.nativeInkClearancePx(
                    currentBaseline = originalNativeLayout.getLineBaseline(row.visualLine),
                    nextBaseline = originalNativeLayout.getLineBaseline(row.visualLine + 1),
                    sourceFontTop = sourceMetrics.top,
                    sourceFontBottom = sourceMetrics.bottom,
                    nextLineAscent = originalSourceLineMetrics[row.visualLine + 1].first,
                    currentLineDescent = originalSourceLineMetrics[row.visualLine].second,
                ),
                readingTextPx = readingTextPx,
            )
        }
    }

    fun install(): Boolean {
        if (installed) return true
        // Installation must be atomic. If the holder rejects its drawable,
        // keeping the extra line spacing would permanently displace Japanese
        // rows even though no Hangul is being painted in the reserved slots.
        if (!spacingOwners.claim(source, spacingToken)) return false
        return runCatching {
            check(abs(source.lineSpacingExtra - originalLineSpacingExtra) < 0.5f &&
                abs(source.lineSpacingMultiplier - originalLineSpacingMultiplier) < 0.01f)
            syncViewportBounds()
            spacingWriteAttempted = true
            source.setLineSpacing(originalLineSpacingExtra + reservedGapPx,
                originalLineSpacingMultiplier)
            // The nested native flexbox masks lower halves of added text.
            // Paint once on its outer holder without cloning native words.
            holderRoot.overlay.add(this)
            installed = true
        }.onFailure {
            motionWatcher.stop()
            runCatching { holderRoot.overlay.remove(this) }
            restoreOriginalSpacingIfOwned()
        }.isSuccess
    }

    /** A holder can leave and re-enter the viewport without another native
     * adapter bind. Restore its painter only after the SAME source and exact
     * soft-line offsets are measured again. A recycled holder must fail closed. */
    fun resumeIfCompatible(
        currentHolder: ViewGroup?,
        readingAttached: Boolean,
        ownerCurrent: Boolean,
        installWhenReady: Boolean = true,
    ): AppleSoftWrapResumeDecision {
        if (currentHolder !== holderRoot) {
            clear()
            return AppleSoftWrapResumeDecision.REBIND
        }
        var parent: View? = source
        while (parent != null && parent !== holderRoot) parent = parent.parent as? View
        if (source.isAttachedToWindow && holderRoot.isAttachedToWindow &&
            parent !== holderRoot
        ) {
            clear()
            return AppleSoftWrapResumeDecision.REBIND
        }
        // No snapshot comparison is possible during a host layout pass.
        // The previous path allocated a String and line-bound Pair list on
        // every active 16-ms pulse just to return WAIT from decision().
        val preflight = AppleSoftWrapResumePolicy.preflight(
            readingAttached = readingAttached,
            sourceAttached = source.isAttachedToWindow,
            holderAttached = holderRoot.isAttachedToWindow &&
                holderRoot.width > 0 && holderRoot.height > 0,
            layoutPending = source.isLayoutRequested || holderRoot.isLayoutRequested,
            ownerCurrent = ownerCurrent,
        )
        if (preflight != null) {
            if (preflight == AppleSoftWrapResumeDecision.REBIND ||
                !readingAttached || !source.isAttachedToWindow ||
                !holderRoot.isAttachedToWindow
            ) clear()
            return preflight
        }
        if (AppleSoftWrapResumePolicy.fastInstalled(
                installed = installed,
                readingAttached = readingAttached,
                sourceAttached = source.isAttachedToWindow,
                holderAttached = holderRoot.isAttachedToWindow &&
                    holderRoot.width > 0 && holderRoot.height > 0,
                layoutPending = source.isLayoutRequested || holderRoot.isLayoutRequested,
                ownerCurrent = ownerCurrent,
        ) {
                source.layout?.let { matchesInstalledGeometry(it) } == true
        }) return AppleSoftWrapResumeDecision.RESUME
        // An installed overlay owns an extra line-spacing slot. Compare with
        // that expected spacing, not the pre-install value from the snapshot.
        val expected = if (installed) originalGeometry.copy(
            lineSpacingExtra = originalLineSpacingExtra + reservedGapPx,
        ) else originalGeometry
        val decision = AppleSoftWrapResumePolicy.decision(
            saved = expected,
            current = currentGeometry(),
            readingAttached = readingAttached,
            sourceAttached = source.isAttachedToWindow,
            holderAttached = holderRoot.isAttachedToWindow &&
                holderRoot.width > 0 && holderRoot.height > 0,
            layoutPending = source.isLayoutRequested || holderRoot.isLayoutRequested,
            ownerCurrent = ownerCurrent,
        )
        if (decision == AppleSoftWrapResumeDecision.REBIND) {
            clear()
            return decision
        }
        if (decision == AppleSoftWrapResumeDecision.WAIT) {
            if (!readingAttached || !source.isAttachedToWindow ||
                !holderRoot.isAttachedToWindow
            ) clear()
            return decision
        }
        // Same text and UTF-16 wrap offsets can still be rebuilt with a
        // taller fallback or MetricAffectingSpan. Never reinstall the old
        // gap after such a source-line metric change.
        if (source.layout?.let { native ->
                matchesOriginalSourceLineMetrics(native) &&
                    (!installed || hasInstalledInkRoom(native))
            } != true
        ) {
            clear()
            return AppleSoftWrapResumeDecision.REBIND
        }
        if (installed || !installWhenReady) return AppleSoftWrapResumeDecision.RESUME
        if (parent !== holderRoot || !install()) {
            clear()
            return AppleSoftWrapResumeDecision.REBIND
        }
        return AppleSoftWrapResumeDecision.RESUME
    }

    /** A recycled holder must never retain modified source line spacing. */
    fun clear() {
        motionWatcher.stop()
        if (!installed) return
        installed = false
        runCatching { holderRoot.overlay.remove(this) }
        restoreOriginalSpacingIfOwned()
    }

    private fun syncViewportBounds() {
        viewport.capture(
            holderRoot.scrollX, holderRoot.scrollY,
            holderRoot.width, holderRoot.height,
        )
        if (!viewport.matches(bounds.left, bounds.top, bounds.right, bounds.bottom)) {
            setBounds(viewport.left, viewport.top, viewport.right, viewport.bottom)
            invalidateSelf() // Drawable.setBounds damages only the old viewport.
        }
    }

    private fun restoreOriginalSpacingIfOwned() {
        spacingOwners.restoreAndRelease(source, spacingToken) {
            // A host-authored change is not our spacing to undo.
            if (spacingWriteAttempted &&
                abs(source.lineSpacingExtra - (originalLineSpacingExtra + reservedGapPx)) < 0.5f &&
                abs(source.lineSpacingMultiplier - originalLineSpacingMultiplier) < 0.01f
            ) runCatching {
                source.setLineSpacing(originalLineSpacingExtra, originalLineSpacingMultiplier)
            }
            spacingWriteAttempted = false
        }
    }

    /** The last inserted reading child may be below the viewport even while
     * an earlier, internally wrapped Japanese visual row is on screen. */
    fun isSourceVisibleOnScreen(): Boolean = installed && source.isAttachedToWindow &&
        ownership.isCurrent() && source.isShown &&
        source.getGlobalVisibleRect(visibleSourceRect)

    /** Shared final-fragment draw gate. The earlier inline fragments already
     * check these exact live raw UTF-16 characters and native Layout lines;
     * the last Hangul foreground must not keep drawing an older lyric while
     * the same holder awaits its posted replacement bind. No snapshots. */
    fun sourceGeometryCurrentForPaint(): Boolean = installed && ownership.isCurrent() &&
        !source.isLayoutRequested &&
        source.layout?.let(::matchesInstalledGeometry) == true

    fun refresh(positionMs: Long?) {
        if (!installed || !ownership.isCurrent()) return
        val variant = positionMs?.let {
            AppleTimedPronunciationHighlightPolicy.activePaintVariant(
                it, timedVariants, occurrenceWindows,
            )
        }
        // Only the native word's own alpha belongs to the timed glyph ink.
        // Flex/ancestor fading affects every character, including punctuation
        // without a timing span, and must be applied ONCE to the whole row
        // in draw(). Multiplying it here would fade timed glyphs twice.
        val nativeWordOpacity = source.alpha.coerceIn(0f, 1f)
        var changed = false
        for (row in paintedRows) for ((offset, style) in row.styles) {
            val owner = variant?.let { row.variantOwners.getOrNull(it)?.get(offset) }
            val geometry = variant?.let { row.variantGeometry.getOrNull(it)?.get(offset) }
            val progress = positionMs?.let {
                owner?.let { glyph ->
                    val wordProgress = AppleTimedPronunciationHighlightPolicy.progress(it, glyph.unit)
                    if (glyph.unit.isWholeLine) wordProgress else
                        AppleReadingUnmeasuredSweepPolicy.wordCoverage(wordProgress, geometry)
                }
            } ?: 0f
            val brightness = AppleHangulReadingPaintPolicy.timedGlyphBrightness(
                activeVariant = variant != null,
                glyphHasTimingOwner = owner != null,
            )
            val geometryChanged = style.measured != geometry ||
                style.coarseLineClock != (owner?.unit?.isWholeLine == true)
            if (geometryChanged) {
                style.measured = geometry
                style.coarseLineClock = owner?.unit?.isWholeLine == true
                changed = true
            }
            if (AppleReadingUnmeasuredSweepPolicy.shouldUpdateProgress(
                    style.progress, progress, geometryChanged,
                ) ||
                abs(style.brightness - brightness) > 0.01f ||
                abs(style.opacity - nativeWordOpacity) > 0.01f
            ) {
                style.progress = progress
                style.brightness = brightness
                style.opacity = nativeWordOpacity
                changed = true
            }
        }
        if (changed) invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        if (!installed || !ownership.isCurrent() || source.isLayoutRequested ||
            !source.isAttachedToWindow || !source.isShown ||
            !holderRoot.isAttachedToWindow || holderRoot.width <= 0 || holderRoot.height <= 0
        ) return
        val native = source.layout ?: return
        if (!matchesInstalledGeometry(native)) return
        val rect = sourceRect.apply { set(0, 0, source.width, source.height) }
        if (runCatching { holderRoot.offsetDescendantRectToMyCoords(source, rect) }.isFailure)
            return
        val additiveTranslation = runCatching {
            translationOffset.capture(source, holderRoot)
        }.getOrDefault(false)
        // The synthetic per-visual-line Hangul rows sit outside the native
        // source's RenderNode. A scaled/rotated source cannot be mirrored by
        // a raw holder-space origin; that would leave full-size phonetics
        // floating next to a transformed or even zero-scaled Japanese row.
        // Keep observing the same owner so normal painting resumes promptly
        // when the native transform returns to additive translation only.
        if (!additiveTranslation) {
            motionWatcher.watchOwnerWithoutPaint()
            return
        }
        val translateX = translationOffset.dx
        val translateY = translationOffset.dy
        syncViewportBounds()
        val sharedOpacity = AppleReadingSharedFadePath.sample(source.parent as? View, holderRoot)
        val sharedAlpha = AppleReadingOpacityPathPolicy.overlayLayerAlpha(sharedOpacity)
        val inheritedClipVisible = AppleOverlayClipSamplePolicy.shouldSample(
            BuildConfig.DEBUG, sampledClip,
        ) && canvas.getClipBounds(inheritedClip)
        val clipped = canvas.save()
        try {
        canvas.clipRect(viewport.left, viewport.top, viewport.right, viewport.bottom)
        val sampleAll = inheritedClipVisible && canvas.getClipBounds(appliedClip)
        var firstInkTop = Int.MAX_VALUE
        var lastInkBottom = Int.MIN_VALUE
        // Holder-overlay ink does not inherit native Flex alpha. One layer
        // fades both spanned syllables and untimed punctuation together; an
        // alpha-zero draw still records the fade watcher below so a paused
        // lyric can wake on its parent's fade-in without a clock tick.
        if (sharedAlpha in 1..254) canvas.saveLayerAlpha(
            viewport.left.toFloat(), viewport.top.toFloat(),
            viewport.right.toFloat(), viewport.bottom.toFloat(), sharedAlpha,
        )
        if (sharedAlpha != 0) for (row in paintedRows) {
            val sourceBaseline = native.getLineBaseline(row.visualLine).toFloat() +
                AppleOverlayMappedTextOrigin.top(rect.top, source.totalPaddingTop) +
                translateY
            val x = AppleOverlayMappedTextOrigin.left(rect.left, source.compoundPaddingLeft) +
                native.getLineLeft(row.visualLine) + translateX
            val y = AppleSoftWrapInkPlacementPolicy.originY(
                sourceBaseline = sourceBaseline,
                sourceFontBottom = row.sourceFontBottom,
                firstBaseline = row.firstBaseline,
                fontTop = row.fontTop,
                readingTextPx = readingTextPx,
            )
            if (sampleAll) {
                firstInkTop = minOf(firstInkTop, floor(
                    y + row.firstBaseline + row.fontTop,
                ).toInt())
                lastInkBottom = maxOf(lastInkBottom, ceil(
                    y + row.lastBaseline + row.fontBottom,
                ).toInt())
            }
            val saved = canvas.save()
            canvas.translate(x, y)
            row.layout.draw(canvas)
            canvas.restoreToCount(saved)
        }
        if (sharedAlpha != 0 && sampleAll && firstInkTop != Int.MAX_VALUE &&
            lastInkBottom != Int.MIN_VALUE
        ) {
            sampledClip = true
            val added = AppleOverlayClipPolicy.addedInkLoss(
                firstInkTop, lastInkBottom,
                inheritedClip.top, inheritedClip.bottom,
                appliedClip.top, appliedClip.bottom,
            )
            var transformedAncestors = 0
            var ancestor: View? = source
            while (ancestor != null && ancestor !== holderRoot) {
                if (abs(ancestor.translationX) > 0.01f ||
                    abs(ancestor.translationY) > 0.01f ||
                    abs(ancestor.scaleX - 1f) > 0.01f ||
                    abs(ancestor.scaleY - 1f) > 0.01f ||
                    abs(ancestor.rotation) > 0.01f
                ) transformedAncestors++
                ancestor = ancestor.parent as? View
            }
            val summary = "hostH=${holderRoot.height} " +
                "canvasBeforeTop=${inheritedClip.top} " +
                "canvasBeforeBottom=${inheritedClip.bottom} " +
                "canvasAfterTop=${appliedClip.top} " +
                "canvasAfterBottom=${appliedClip.bottom} " +
                "inkTop=$firstInkTop inkBottom=$lastInkBottom " +
                "manualLostTop=${added.topPx} manualLostBottom=${added.bottomPx} " +
                "transformedAncestors=$transformedAncestors"
            holderRoot.post {
                if (AppleOverlayPostedClipPolicy.shouldRecord(
                        runCatching {
                            sourceGeometryCurrentForPaint()
                        }.getOrDefault(false),
                        holderRoot.isAttachedToWindow,
                        source.isAttachedToWindow && source.isShown,
                    )
                ) {
                    AppleLyricUiRuntimeProbe.record("softwrap_paint_clip", summary, holderRoot)
                }
            }
        }
        } finally {
            // Fractional group fades add a nested layer. Restore both that
            // layer and the viewport clip even if a native Layout draw fails.
            canvas.restoreToCount(clipped)
        }
        // The native source can move through ordinary Flex relayout without
        // any translation property change. Sample the same base text origin
        // used above for row positions, not the additive translation alone.
        motionWatcher.afterPaint(
            AppleOverlayMappedTextOrigin.paintedLeft(
                rect.left, source.compoundPaddingLeft, translateX,
            ),
            AppleOverlayMappedTextOrigin.paintedTop(
                rect.top, source.totalPaddingTop, translateY,
            ),
            sharedOpacity,
        )
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
