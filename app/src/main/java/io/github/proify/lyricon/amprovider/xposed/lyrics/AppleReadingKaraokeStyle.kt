package io.github.proify.lyricon.amprovider.xposed

import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.text.Layout
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.UpdateAppearance
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Pixel positions of a verified reading glyph within its one timed native unit. */
internal data class AppleMeasuredReadingGlyph(
    val glyphX: Float,
    val glyphWidthPx: Float,
    val unitStartPx: Float,
    val unitWidthPx: Float,
    /** Clock-space width must share the same scale as unitStart/total.
     * The real Layout glyph width above is used only to paint its pixels. */
    val unitGlyphWidthPx: Float = glyphWidthPx,
)

/** A single native timed word continues across verified Japanese wrap rows.
 * Calculate cumulative Hangul advance using the actual TextPaint rather than
 * splitting its clock according to Japanese characters or syllable counts. */
internal object AppleVerifiedReadingSweepPolicy {
    data class Bounds(val glyphStartPx: Float, val wordWidthPx: Float, val glyphWidthPx: Float)
    class MeasuredWord internal constructor(
        private val starts: Map<Int, Pair<Float, Float>>,
        private val total: Float,
    ) {
        fun bounds(glyphOffset: Int): Bounds? = starts[glyphOffset]?.let {
            Bounds(it.first, total, it.second)
        }
    }

    fun measure(word: String, glyphAdvance: (Int) -> Float): MeasuredWord? {
        val starts = mutableMapOf<Int, Pair<Float, Float>>()
        var total = 0f
        for (index in word.indices) {
            if (!word[index].isLetterOrDigit()) continue
            val width = glyphAdvance(index)
            if (!width.isFinite() || width <= 0f) return null
            starts[index] = total to width
            total += width
        }
        return if (total.isFinite() && total > 0f) MeasuredWord(starts, total) else null
    }

    fun bounds(word: String, glyphOffset: Int, glyphAdvance: (Int) -> Float): Bounds? =
        measure(word, glyphAdvance)?.bounds(glyphOffset)
}

/** Measure after TextView/StaticLayout chose the actual font, kerning and wraps. */
internal object AppleReadingSweepLayout {
    fun measure(
        value: String,
        layout: Layout?,
        units: List<AppleTimedReadingUnit>,
    ): Map<Int, AppleMeasuredReadingGlyph> {
        if (layout == null || value.isEmpty()) return emptyMap()
        val unambiguous = AppleReadingGlyphCoveragePolicy.owners(units)
        val result = mutableMapOf<Int, AppleMeasuredReadingGlyph>()
        for (unit in units) {
            if (unit.isWholeLine) continue
            val offsets = (unit.start until unit.end).filter { offset ->
                offset in value.indices && value[offset].isLetterOrDigit() &&
                    unambiguous[offset] == unit
            }
            if (offsets.isEmpty()) continue
            val widths = offsets.map { offset ->
                val first = runCatching { layout.getPrimaryHorizontal(offset) }
                    .getOrDefault(Float.NaN)
                val end = runCatching { layout.getPrimaryHorizontal(offset + 1) }
                    .getOrDefault(Float.NaN)
                val advance = if (runCatching {
                        layout.getLineForOffset(offset) == layout.getLineForOffset(offset + 1)
                    }.getOrDefault(false)) abs(end - first) else 0f
                val fallback = layout.paint.measureText(value, offset, offset + 1)
                val width = advance.takeIf { it.isFinite() && it > 0f }
                    ?: fallback.takeIf { it.isFinite() && it > 0f } ?: 0f
                first to width
            }
            val total = widths.sumOf { it.second.toDouble() }.toFloat()
            if (!total.isFinite() || total <= 0f) continue
            // Measure each verified word once, not again for every glyph.
            // Each visual row has its own real TextPaint; no Japanese-source
            // character ratio or artificial per-row timestamp is introduced.
            val crossRowWord = unit.sweepFullReading?.let { word ->
                AppleVerifiedReadingSweepPolicy.measure(word) { glyph ->
                    layout.paint.measureText(word, glyph, glyph + 1)
                }
            }
            var wordOffset = 0f
            offsets.forEachIndexed { index, offset ->
                val (left, width) = widths[index]
                if (left.isFinite() && width > 0f) {
                    val originalOffset = unit.sweepStartOffset + offset - unit.start
                    val crossRow = crossRowWord?.bounds(originalOffset)
                    // A missing/invalid full-word measurement must not make
                    // two wrapped row fragments light simultaneously.
                    if (unit.sweepFullReading != null && crossRow == null)
                        return@forEachIndexed
                    result[offset] = AppleMeasuredReadingGlyph(
                        glyphX = left,
                        glyphWidthPx = width,
                        unitStartPx = crossRow?.glyphStartPx ?: wordOffset,
                        unitWidthPx = crossRow?.wordWidthPx ?: total,
                        unitGlyphWidthPx = crossRow?.glyphWidthPx ?: width,
                    )
                }
                wordOffset += width
            }
        }
        return result
    }
}

/** Host layout passes can move a karaoke holder without changing the
 * TextView Layout that owns its glyph x positions. Avoid remeasuring every
 * timed glyph on such passes, but never reuse advances after a new Layout,
 * wrap width, font, letter spacing or text/timing bind. This tracker stores
 * only primitives and view identities; the 16-ms paint path never calls it. */
internal class AppleReadingSweepMeasureTracker {
    private var observed = false
    private var lastLayout: Any? = null
    private var lastLayoutWidth = -1
    private var lastLineCount = -1
    private var lastTextSizePx = Float.NaN
    private var lastTypeface: Any? = null
    private var lastLetterSpacing = Float.NaN
    private var lastTextScaleX = Float.NaN

    fun invalidate() {
        observed = false
    }

    fun markIfChanged(
        layoutIdentity: Any?, layoutWidth: Int, lineCount: Int,
        textSizePx: Float, typefaceIdentity: Any?,
        letterSpacing: Float, textScaleX: Float,
    ): Boolean {
        if (observed && lastLayout === layoutIdentity &&
            lastLayoutWidth == layoutWidth && lastLineCount == lineCount &&
            lastTextSizePx == textSizePx && lastTypeface === typefaceIdentity &&
            lastLetterSpacing == letterSpacing && lastTextScaleX == textScaleX
        ) return false
        observed = true
        lastLayout = layoutIdentity
        lastLayoutWidth = layoutWidth
        lastLineCount = lineCount
        lastTextSizePx = textSizePx
        lastTypeface = typefaceIdentity
        lastLetterSpacing = letterSpacing
        lastTextScaleX = textScaleX
        return true
    }
}

/** Each glyph owns at most one native Shader. Android can draw the same
 * partially lit glyph repeatedly without another playback advance (paused
 * lyrics, an unrelated parent invalidate, a focus animation). Rebuilding a
 * LinearGradient on every CharacterStyle.updateDrawState allocates Java and
 * native graphics objects for identical paint parameters. Only exact reuse
 * is permitted: a changed edge, feather or color always creates a new one. */
internal class AppleReadingGradientCache<T : Any>(
    private val create: (Float, Float, Int, Int) -> T,
) {
    private var lastBoundary = Float.NaN
    private var lastFeather = Float.NaN
    private var lastBrightColor = -1
    private var lastDimColor = -1
    private var cached: T? = null

    fun get(boundary: Float, feather: Float, bright: Int, dim: Int): T {
        val previous = cached
        if (previous != null && lastBoundary == boundary && lastFeather == feather &&
            lastBrightColor == bright && lastDimColor == dim
        ) return previous
        val created = create(boundary, feather, bright, dim)
        cached = created
        lastBoundary = boundary
        lastFeather = feather
        lastBrightColor = bright
        lastDimColor = dim
        return created
    }
}

/** Visual brightness and native View alpha are distinct. RGB(0,0,0) is
 * opaque black, NOT an invisible source word at alpha zero. */
internal object AppleReadingPaintColorPolicy {
    fun monochrome(channel: Int, opacity: Float): Int {
        val shade = channel.coerceIn(0, 255)
        val alpha = (255f * opacity.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return (alpha shl 24) or (shade shl 16) or (shade shl 8) or shade
    }
}

/** A verified native word clock is not permission to fade *every* glyph of
 * its Hangul sound in unison while the text Layout is being rebound. Until
 * the actual glyph/word sweep widths are known, keep unfinished glyphs dim;
 * completed native words remain lit, including through a real word rest.
 * The explicitly coarse line fallback is not misrepresented as a word sweep. */
internal object AppleReadingUnmeasuredSweepPolicy {
    fun visibleProgress(
        progress: Float,
        coarseLineClock: Boolean,
        hasMeasuredGlyph: Boolean,
    ): Float {
        val bounded = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        return if (!coarseLineClock && !hasMeasuredGlyph && bounded < 1f) 0f else bounded
    }

    /** Both real reading painters must keep the completed-word branch when
     * a recycled TextView has not remeasured the glyphs yet. Passing zero
     * from the caller erased that proof before updateDrawState saw it. */
    fun wordCoverage(
        nativeWordProgress: Float,
        measured: AppleMeasuredReadingGlyph?,
    ): Float = measured?.let { glyph ->
        AppleReadingSweepGeometry.glyphCoverage(
            nativeWordProgress, glyph.unitStartPx, glyph.unitGlyphWidthPx, glyph.unitWidthPx,
        )
    } ?: visibleProgress(nativeWordProgress, coarseLineClock = false, hasMeasuredGlyph = false)

    /** A one-percent paint threshold cannot discard the exact completed
     * endpoint: without measured geometry, 0.995 is rendered as ZERO. */
    fun shouldUpdateProgress(
        previous: Float,
        next: Float,
        geometryChanged: Boolean,
    ): Boolean = previous != next && (
        !previous.isFinite() || !next.isFinite() || geometryChanged ||
            next == 0f || next == 1f || abs(previous - next) > 0.01f
        )
}

/**
 * The same paint owner for a regular full-width reading and a native soft-wrap
 * overlay. A partly sung glyph contains a horizontal shader: its *left pixels*
 * are already lit and its right pixels remain dim. An unsupported whole-line
 * clock retains the honest coarse tint instead of inventing syllable clocks.
 */
internal class AppleReadingKaraokeStyle : CharacterStyle(), UpdateAppearance {
    var progress = 0f
    var brightness = 1f
    var opacity = 1f
    var measured: AppleMeasuredReadingGlyph? = null
    var coarseLineClock = false
    private val gradientCache = AppleReadingGradientCache {
            boundary: Float, feather: Float, bright: Int, dim: Int ->
        LinearGradient(
            boundary - feather / 2f, 0f,
            boundary + feather / 2f, 0f,
            bright,
            dim,
            Shader.TileMode.CLAMP,
        )
    }

    override fun updateDrawState(paint: TextPaint) {
        val lit = brightness.coerceIn(0f, 1f)
        val dim = lit * 0.56f
        val fraction = AppleReadingUnmeasuredSweepPolicy.visibleProgress(
            progress, coarseLineClock, measured != null,
        )
        paint.shader = null
        if (coarseLineClock || measured == null || fraction <= 0f || fraction >= 1f) {
            val intensity = dim + (lit - dim) * fraction
            val channel = (255f * intensity).toInt().coerceIn(0, 255)
            paint.color = AppleReadingPaintColorPolicy.monochrome(channel, opacity)
            return
        }
        val glyph = measured ?: return
        val boundary = glyph.glyphX + fraction * glyph.glyphWidthPx
        // Keep a narrow anti-aliased transition like the host's karaoke mask,
        // without brightening the entire glyph to one intermediate grey.
        val feather = min(2f, glyph.glyphWidthPx * 0.16f)
        if (feather <= 0f) {
            paint.color = AppleReadingPaintColorPolicy.monochrome(
                (255f * lit).toInt(), opacity,
            )
            return
        }
        val brightChannel = (255f * lit).toInt().coerceIn(0, 255)
        val dimChannel = (255f * dim).toInt().coerceIn(0, 255)
        paint.color = Color.WHITE
        paint.shader = gradientCache.get(
            boundary, feather,
            AppleReadingPaintColorPolicy.monochrome(brightChannel, opacity),
            AppleReadingPaintColorPolicy.monochrome(dimChannel, opacity),
        )
    }
}
