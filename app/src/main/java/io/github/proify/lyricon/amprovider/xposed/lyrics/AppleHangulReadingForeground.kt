package io.github.proify.lyricon.amprovider.xposed

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.Layout
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import com.juren233.hyperlyricsenhanced.BuildConfig
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The observed shaped glyph box is the strongest diagnostic on API 35+;
 * Android's public Layout API explicitly distinguishes that from font/line
 * heights. Fallback calculations include every measured visual line. */
internal object AppleOverlayTextInkBounds {
    fun glyphBounds(layout: Layout): Pair<Int, Int>? {
        if (Build.VERSION.SDK_INT < 35) return null
        return runCatching {
            // StaticLayout may return a cached mutable RectF. Read its values;
            // never translate or otherwise mutate the returned object.
            val bounds = layout.computeDrawingBoundingBox()
            val top = floor(bounds.top.toDouble())
            val bottom = ceil(bounds.bottom.toDouble())
            if (!top.isFinite() || !bottom.isFinite() || bottom <= top ||
                top < Int.MIN_VALUE || bottom > Int.MAX_VALUE
            ) null else top.toInt() to bottom.toInt()
        }.getOrNull()
    }

    fun fontEnvelope(layout: Layout, metrics: Paint.FontMetricsInt): Pair<Int, Int> {
        require(layout.lineCount > 0)
        val firstBaseline = layout.getLineBaseline(0)
        val lastBaseline = layout.getLineBaseline(layout.lineCount - 1)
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
        val top = firstBaseline.toLong() + envelope.first
        val bottom = lastBaseline.toLong() + envelope.second
        require(top in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() &&
            bottom in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
        return top.toInt() to bottom.toInt()
    }

    fun diagnosticBounds(layout: Layout, metrics: Paint.FontMetricsInt): Pair<Int, Int> =
        glyphBounds(layout) ?: fontEnvelope(layout, metrics)
}

internal data class AppleOverlayAddedInkLoss(val topPx: Int, val bottomPx: Int)

/** AOSP ViewGroup.offsetDescendantRectToMyCoords() already subtracts the
 * mapped TextView's own scrollX/Y and every intervening ancestor scroll.
 * Layout.draw() needs the original padding, not another scroll subtraction. */
internal object AppleOverlayMappedTextOrigin {
    fun left(mappedLeft: Int, paddingLeft: Int): Int = mappedLeft + paddingLeft
    fun top(mappedTop: Int, paddingTop: Int): Int = mappedTop + paddingTop

    /** The exact text-content origin supplied to Canvas, also sampled by
     * the pre-draw watcher. View.layout() can move a child without changing
     * either View.translationX or View.translationY. */
    fun paintedLeft(mappedLeft: Int, paddingLeft: Int, dx: Float): Float =
        left(mappedLeft, paddingLeft).toFloat() + dx

    fun paintedTop(mappedTop: Int, paddingTop: Int, dy: Float): Float =
        top(mappedTop, paddingTop).toFloat() + dy
}

/** AOSP ViewGroup.offsetDescendantRectToMyCoords() maps raw left/top and
 * descendant scroll, not translationX/Y or the view's transform matrix.
 * Accumulate only provably additive translation-only ancestors. A scale or
 * rotation needs full Canvas matrix composition; preserve the old measured
 * origin for that unsupported shape rather than inventing an offset.
 * Mutable and reusable: no allocation on each karaoke paint frame. */
internal class AppleOverlayTranslationOffset {
    var dx = 0f
        private set
    var dy = 0f
        private set
    private var supported = true

    fun reset() {
        dx = 0f
        dy = 0f
        supported = true
    }

    fun include(
        translationX: Float,
        translationY: Float,
        scaleX: Float,
        scaleY: Float,
        rotation: Float,
        rotationX: Float,
        rotationY: Float,
    ): Boolean {
        if (!supported) return false
        if (!translationX.isFinite() || !translationY.isFinite() ||
            !scaleX.isFinite() || !scaleY.isFinite() ||
            !rotation.isFinite() || !rotationX.isFinite() ||
            !rotationY.isFinite() ||
            scaleX != 1f || scaleY != 1f ||
            rotation != 0f || rotationX != 0f || rotationY != 0f
        ) {
            supported = false
            return false
        }
        dx += translationX
        dy += translationY
        if (!dx.isFinite() || !dy.isFinite()) supported = false
        return supported
    }

    fun capture(descendant: View, holder: View): Boolean {
        reset()
        var current: View? = descendant
        while (current != null && current !== holder) {
            if (!include(
                    current.translationX, current.translationY,
                    current.scaleX, current.scaleY,
                    current.rotation, current.rotationX, current.rotationY,
                )
            ) return false
            current = current.parent as? View
        }
        return current === holder
    }
}

/** Shared content-space viewport for both the actual hard clip and the
 * Drawable's invalidation bounds. The holder's Canvas is already shifted by
 * its own scroll; invalidating an unshifted [0,width) rectangle would miss
 * the visible bottom/right pixels on a scrolled holder. */
internal class AppleOverlayHolderViewport {
    var left = 0
        private set
    var top = 0
        private set
    var right = 0
        private set
    var bottom = 0
        private set

    fun capture(scrollX: Int, scrollY: Int, width: Int, height: Int) {
        left = scrollX
        top = scrollY
        right = scrollX + width
        bottom = scrollY + height
    }

    fun matches(left: Int, top: Int, right: Int, bottom: Int): Boolean =
        this.left == left && this.top == top &&
            this.right == right && this.bottom == bottom
}

/** Compare the last drawn holder-relative *text origin*, not only View
 * translation. A native Flex layout may change its children's left/top
 * while every translationX/Y remains zero. Steady origins must not generate
 * a frame-by-frame invalidation loop. */
internal class AppleOverlayMotionInvalidationGate {
    private var sampled = false
    private var previousX = 0f
    private var previousY = 0f

    fun reset() {
        sampled = false
        previousX = 0f
        previousY = 0f
    }

    fun painted(dx: Float, dy: Float) {
        if (!dx.isFinite() || !dy.isFinite()) return
        sampled = true
        previousX = dx
        previousY = dy
    }

    fun observe(dx: Float, dy: Float): Boolean {
        if (!dx.isFinite() || !dy.isFinite()) return false
        val changed = sampled && (previousX != dx || previousY != dy)
        painted(dx, dy)
        return changed
    }
}

/** Drawable.draw() cannot revoke pixels already recorded in a host RenderNode.
 * When a native word changes without a holder rebind, invalidate the holder
 * once on the next pre-draw (and once more if the original source returns).
 * An unpainted owner has no cached foreground to invalidate. */
internal class AppleOverlayOwnerInvalidationGate {
    private var previousCurrent: Boolean? = null

    fun painted() {
        previousCurrent = true
    }

    fun observe(current: Boolean): Boolean {
        val changed = previousCurrent?.let { it != current } == true
        previousCurrent = current
        return changed
    }

    fun reset() {
        previousCurrent = null
    }
}

/** A holder-overlay draw can use additive child translations but cannot
 * inherit a native descendant's scale or 3D rotation. Detect an unsupported
 * path once at pre-draw so its existing paint owner can reconcile promptly,
 * without starting another per-row timer or guessing a Canvas matrix. */
internal class AppleOverlayTransformSupportGate {
    private var lastSupported: Boolean? = null
    var changed: Boolean = false
        private set

    fun paintedSupported() {
        lastSupported = true
        changed = false
    }

    fun observe(supported: Boolean): Boolean {
        changed = lastSupported != null && lastSupported != supported
        val lostSupport = !supported && lastSupported != false
        lastSupported = supported
        return lostSupport
    }

    fun reset() {
        lastSupported = null
        changed = false
    }
}

/** Register only after the drawable's first attached draw/recording pass
 * (including an intentionally transparent shared-fade frame), since a
 * soft-wrap overlay may be installed before its ReadingView is attached.
 * The exact ViewTreeObserver is removed on disposal; after a detach/reattach,
 * the next eligible paint can register against the new observer. */
internal class AppleOverlayMotionFrameWatcher(
    private val holderRoot: View,
    private val descendant: View,
    private val paintOwnerCurrent: (() -> Boolean)? = null,
    private val trackMotion: Boolean = true,
    private val trackSharedOpacity: Boolean = false,
    private val onUnsupportedTransform: (() -> Unit)? = null,
    private val onMoved: () -> Unit,
) {
    private val offsets = AppleOverlayTranslationOffset()
    private val mappedBounds = Rect()
    private val gate = AppleOverlayMotionInvalidationGate()
    private val sharedOpacityGate = AppleOverlayMotionInvalidationGate()
    private val transformSupportGate = AppleOverlayTransformSupportGate()
    private val ownerGate = paintOwnerCurrent?.let { AppleOverlayOwnerInvalidationGate() }
    private var observer: ViewTreeObserver? = null
    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        if (observer != null && holderRoot.isAttachedToWindow &&
            descendant.isAttachedToWindow
        ) {
            // An optional host overlay callback must never cancel Apple's
            // pre-draw dispatch if its Drawable has just been detached.
            var unsupportedTransform = false
            val moved = if (trackMotion) runCatching {
                val root = holderRoot as? ViewGroup ?: return@runCatching false
                val text = descendant as? TextView ?: return@runCatching false
                mappedBounds.set(0, 0, text.width, text.height)
                root.offsetDescendantRectToMyCoords(text, mappedBounds)
                val supported = offsets.capture(text, root)
                unsupportedTransform = transformSupportGate.observe(supported)
                val dx = if (supported) offsets.dx else 0f
                val dy = if (supported) offsets.dy else 0f
                gate.observe(
                    AppleOverlayMappedTextOrigin.paintedLeft(
                        mappedBounds.left, text.compoundPaddingLeft, dx,
                    ),
                    AppleOverlayMappedTextOrigin.paintedTop(
                        mappedBounds.top, text.totalPaddingTop, dy,
                    ),
                ) || unsupportedTransform || transformSupportGate.changed
            }.getOrDefault(false) else false
            val sharedOpacityChanged = if (trackSharedOpacity) runCatching {
                sharedOpacityGate.observe(
                    AppleReadingOpacityPathPolicy.overlayLayerAlpha(
                        AppleReadingSharedFadePath.sample(
                            descendant.parent as? View, holderRoot,
                        ),
                    ).toFloat(),
                    0f,
                )
            }.getOrDefault(false) else false
            val ownerCurrent = paintOwnerCurrent?.let { check ->
                runCatching { check() }.getOrDefault(false)
            }
            val ownerChanged = ownerCurrent?.let { ownerGate?.observe(it) == true } ?: false
            if (unsupportedTransform && ownerCurrent == true) {
                runCatching { onUnsupportedTransform?.invoke() }
            }
            if (moved || sharedOpacityChanged || ownerChanged) runCatching { onMoved() }
        }
        true
    }

    /** The native fallback may become visible before Android re-records its
     * TextView RenderNode. Watch ownership now, without claiming a successful
     * paint; record the current owner so later pre-draw transitions can wake. */
    fun watchOwnerWithoutPaint() {
        val ownerCheck = paintOwnerCurrent ?: return
        if (!holderRoot.isAttachedToWindow || !descendant.isAttachedToWindow) return
        val current = holderRoot.viewTreeObserver
        if (observer === current && current.isAlive) return
        stop()
        if (!current.isAlive) return
        ownerGate?.observe(runCatching { ownerCheck() }.getOrDefault(false))
        if (runCatching { current.addOnPreDrawListener(preDraw) }.isSuccess) {
            observer = current
        }
    }

    /** Pass the text origin actually used by Canvas, including mapped
     * left/top, padding and additive translation (not translation alone). */
    fun afterPaint(paintedX: Float, paintedY: Float, sharedOpacity: Float? = null) {
        if (!holderRoot.isAttachedToWindow || !descendant.isAttachedToWindow) return
        val current = holderRoot.viewTreeObserver
        // Pre-draw listeners may themselves move native views before the
        // recording pass; compare the *last painted* position next frame.
        if (observer === current && current.isAlive) {
            gate.painted(paintedX, paintedY)
            if (trackMotion) transformSupportGate.paintedSupported()
            if (trackSharedOpacity) sharedOpacityGate.painted(
                AppleReadingOpacityPathPolicy.overlayLayerAlpha(sharedOpacity).toFloat(), 0f,
            )
            ownerGate?.painted()
            return
        }
        stop()
        if (!current.isAlive) return
        gate.painted(paintedX, paintedY)
        if (trackMotion) transformSupportGate.paintedSupported()
        if (trackSharedOpacity) sharedOpacityGate.painted(
            AppleReadingOpacityPathPolicy.overlayLayerAlpha(sharedOpacity).toFloat(), 0f,
        )
        ownerGate?.painted()
        if (runCatching { current.addOnPreDrawListener(preDraw) }.isSuccess) {
            observer = current
        }
    }

    fun stop() {
        val previous = observer
        observer = null
        gate.reset()
        sharedOpacityGate.reset()
        transformSupportGate.reset()
        ownerGate?.reset()
        if (previous?.isAlive == true) {
            runCatching { previous.removeOnPreDrawListener(preDraw) }
        }
    }
}

/** An alpha animated on Apple's Flexbox does not automatically affect a
 * drawable painted in the holder's ViewOverlay. These numeric measurements
 * describe both paths without assuming that the host animates either one.
 * "Pm" means per-mille; no text, view identity or absolute timestamp leaves
 * the patched process. */
internal data class AppleReadingOpacityPathEvidence(
    val sourceWords: Int,
    val nativeWordMinPm: Int,
    val nativeWordMaxPm: Int,
    val flexToHolderPm: Int,
    val overlayWordMinPm: Int,
    val overlayWordMaxPm: Int,
    val sharedAlphaLayers: Int,
)

internal object AppleReadingOpacityPathPolicy {
    /** The native Flex paints this alpha on its entire child group, while a
     * holder Drawable bypasses it. Apply it to the whole overlay Layout, not
     * only the characters with a timing span; the native fallback must never
     * receive the additional layer. Invalid/unresolved paths stay opaque. */
    fun overlayLayerAlpha(flexToHolderOpacity: Float?): Int =
        ((flexToHolderOpacity?.takeIf { it.isFinite() && it in 0f..1f } ?: 1f) *
            255f).roundToInt().coerceIn(0, 255)

    fun summarize(
        wordToFlexAlphas: List<List<Float>>,
        flexToHolderAlphas: List<Float>,
    ): AppleReadingOpacityPathEvidence? {
        if (wordToFlexAlphas.isEmpty() ||
            wordToFlexAlphas.any { it.isEmpty() }
        ) return null
        if ((wordToFlexAlphas.flatten() + flexToHolderAlphas).any {
                !it.isFinite() || it < 0f || it > 1f
            }
        ) return null
        val nativeWordOpacity = wordToFlexAlphas.map { path ->
            path.fold(1f) { current, alpha -> current * alpha }
        }
        val sharedOpacity = flexToHolderAlphas.fold(1f) { current, alpha ->
            current * alpha
        }
        fun pm(value: Float) = (value * 1000f).roundToInt().coerceIn(0, 1000)
        return AppleReadingOpacityPathEvidence(
            sourceWords = nativeWordOpacity.size,
            nativeWordMinPm = pm(nativeWordOpacity.min()),
            nativeWordMaxPm = pm(nativeWordOpacity.max()),
            flexToHolderPm = pm(sharedOpacity),
            overlayWordMinPm = pm(nativeWordOpacity.min() * sharedOpacity),
            overlayWordMaxPm = pm(nativeWordOpacity.max() * sharedOpacity),
            sharedAlphaLayers = flexToHolderAlphas.count { it < 0.999f },
        )
    }
}

/** The injected ReadingView sets its own alpha to zero when an outer
 * foreground is active, so start at its *parent* Flex and stop before the
 * holder. The holder itself already fades its own ViewOverlay. */
internal object AppleReadingSharedFadePath {
    fun sample(fromParent: View?, holder: View): Float? {
        var current = fromParent
        var opacity = 1f
        while (current != null && current !== holder) {
            val layerAlpha = current.alpha
            if (!layerAlpha.isFinite() || layerAlpha !in 0f..1f) return null
            opacity *= layerAlpha
            current = current.parent as? View
        }
        return opacity.takeIf { current === holder }
    }
}

/** An overlay can be drawn by Android before our next scheduled binder pulse.
 * Its identity is the live holder generation, not the lyric string alone. */
internal class AppleOverlayPaintOwnership {
    private var ownerCheck: (() -> Boolean)? = null

    fun bind(check: () -> Boolean) {
        ownerCheck = check
    }

    fun isCurrent(): Boolean = runCatching {
        ownerCheck?.invoke() == true
    }.getOrDefault(false)
}

/** A Drawable may post its one-shot ink diagnostic to avoid processing
 * view hierarchy while Canvas is recording. That posted callback must not
 * report old ink against a RecyclerView holder already recycled/detached. */
internal object AppleOverlayPostedClipPolicy {
    fun shouldRecord(
        ownerCurrent: Boolean,
        holderAttached: Boolean,
        sourceVisible: Boolean,
    ): Boolean = ownerCurrent && holderAttached && sourceVisible
}

/** These one-shot numeric diagnostics still sample Layout metrics and post
 * a Runnable even though release log/IPC discards the result. Perform no
 * extra clip-inspection work outside an identifiable DEBUG build. */
internal object AppleOverlayClipSamplePolicy {
    fun shouldSample(debugBuild: Boolean, alreadySampled: Boolean): Boolean =
        debugBuild && !alreadySampled
}

/** The holder's clip is not necessarily the first clip applied by Apple.
 * Report only ink lost *additionally* when our own hard clip is applied. */
internal object AppleOverlayClipPolicy {
    fun addedInkLoss(
        inkTop: Int,
        inkBottom: Int,
        inheritedClipTop: Int,
        inheritedClipBottom: Int,
        appliedClipTop: Int,
        appliedClipBottom: Int,
    ): AppleOverlayAddedInkLoss {
        val height = inkBottom - inkTop
        if (height <= 0) return AppleOverlayAddedInkLoss(0, 0)
        val inheritedTop = (inheritedClipTop - inkTop).coerceIn(0, height)
        val appliedTop = (appliedClipTop - inkTop).coerceIn(0, height)
        val inheritedBottom = (inkBottom - inheritedClipBottom).coerceIn(0, height)
        val appliedBottom = (inkBottom - appliedClipBottom).coerceIn(0, height)
        return AppleOverlayAddedInkLoss(
            topPx = (appliedTop - inheritedTop).coerceAtLeast(0),
            bottomPx = (appliedBottom - inheritedBottom).coerceAtLeast(0),
        )
    }
}

internal data class AppleHangulReadingPaintOwners(
    val nativeVisible: Boolean,
    val outerOverlayVisible: Boolean,
)

/** The native flexbox measures the reading but must not paint its masked glyphs
 * on top of an identical unmasked foreground. Until the foreground is ready,
 * native drawing remains as a fail-safe. */
internal object AppleHangulReadingPaintPolicy {
    /** An active *line* is not proof that an untimed Hangul glyph is active.
     * Both ordinary ReadingView and the internal-soft-wrap painter use this
     * rule; only an owned timing unit (possibly coarse whole-line) can raise
     * a glyph above idle grey. */
    fun timedGlyphBrightness(activeVariant: Boolean, glyphHasTimingOwner: Boolean): Float =
        if (activeVariant && glyphHasTimingOwner) 1f else 0.52f

    fun owners(
        rootAttached: Boolean,
        rootWidth: Int,
        rootHeight: Int,
        readingWidth: Int,
        readingHeight: Int,
        overlayAttached: Boolean,
        layoutReady: Boolean,
        nativeFallbackAllowed: Boolean = true,
        transformSupported: Boolean = true,
    ): AppleHangulReadingPaintOwners {
        val ready = rootAttached && rootWidth > 0 && rootHeight > 0 &&
            readingWidth > 0 && readingHeight > 0 && overlayAttached && layoutReady &&
            transformSupported
        return AppleHangulReadingPaintOwners(
            // When a native source soft-wrap has changed, the terminal
            // ReadingView is no longer the current fragment. Showing it as
            // a fallback would resurrect an old lyric until rebind.
            nativeVisible = !ready && nativeFallbackAllowed,
            outerOverlayVisible = ready && nativeFallbackAllowed,
        )
    }
}

/** Draw the *same* measured TextView Layout and live syllable spans above
 * Apple's FullWidthAlphaGradientFlexboxLayout. Unlike a second TextView, this
 * Drawable cannot reserve another line or drift to the next lyric row. */
internal class AppleHangulReadingForeground(
    private val holderRoot: ViewGroup,
    private val reading: TextView,
    private val nativeSourceWords: List<TextView>,
    private val onTransformUnsupported: (() -> Unit)? = null,
) : Drawable() {
    private val localRect = Rect()
    private val ownership = AppleOverlayPaintOwnership()
    private val inheritedClip = Rect()
    private val appliedClip = Rect()
    private val viewport = AppleOverlayHolderViewport()
    private val translationOffset = AppleOverlayTranslationOffset()
    private val motionWatcher = AppleOverlayMotionFrameWatcher(
        holderRoot, reading, paintOwnerCurrent = { ownership.isCurrent() },
        trackSharedOpacity = true,
        onUnsupportedTransform = onTransformUnsupported,
    ) {
        invalidateSelf()
    }
    private var sampledClip = false
    private val gradientProbeGate = AppleNativeGradientMaskProbeGate()
    private var ordinaryGradientProbeGate: AppleNativeGradientMaskProbeGate? = null

    fun bindOwner(check: () -> Boolean) = ownership.bind(check)

    fun stopMotionTracking() = motionWatcher.stop()

    fun syncBounds() {
        val width = holderRoot.width
        val height = holderRoot.height
        if (width <= 0 || height <= 0) return
        viewport.capture(holderRoot.scrollX, holderRoot.scrollY, width, height)
        if (!viewport.matches(bounds.left, bounds.top, bounds.right, bounds.bottom)) {
            setBounds(viewport.left, viewport.top, viewport.right, viewport.bottom)
            // Drawable.setBounds invalidates the OLD bounds only; ensure the
            // newly exposed scroll viewport is also repainted.
            invalidateSelf()
        }
    }

    override fun draw(canvas: Canvas) {
        if (!ownership.isCurrent() || !holderRoot.isAttachedToWindow || !reading.isShown ||
            holderRoot.width <= 0 || holderRoot.height <= 0 ||
            reading.width <= 0 || reading.height <= 0
        ) return
        val layout = reading.layout ?: return
        localRect.set(0, 0, reading.width, reading.height)
        if (runCatching {
                holderRoot.offsetDescendantRectToMyCoords(reading, localRect)
            }.isFailure
        ) return
        val additiveTranslation = runCatching {
            translationOffset.capture(reading, holderRoot)
        }.getOrDefault(false)
        // A native scale/rotation is not representable by our copied Layout's
        // translation-only origin. The paint owner restores native glyphs on
        // its next refresh; never display an unscaled copied row meanwhile.
        if (!additiveTranslation) return
        val translateX = translationOffset.dx
        val translateY = translationOffset.dy
        syncBounds()
        sampleNativeGradientMaskAfterDraw()
        val sharedOpacity = AppleReadingSharedFadePath.sample(reading.parent as? View, holderRoot)
        val inheritedClipVisible = AppleOverlayClipSamplePolicy.shouldSample(
            BuildConfig.DEBUG, sampledClip,
        ) && canvas.getClipBounds(inheritedClip)
        val save = canvas.save()
        try {
            // A native flexbox can measure the baseline tightly even after
            // font padding is enabled. Its TextView rectangle must not crop
            // the upper/lower glyph overhang in our unmasked foreground.
            // The holder remains the hard boundary between adjacent lyrics.
            canvas.clipRect(viewport.left, viewport.top, viewport.right, viewport.bottom)
            if (inheritedClipVisible && layout.lineCount > 0) {
                if (canvas.getClipBounds(appliedClip)) {
                    sampledClip = true
                    val ink = runCatching {
                        AppleOverlayTextInkBounds.diagnosticBounds(
                            layout, reading.paint.fontMetricsInt,
                        )
                    }.getOrElse {
                        // A diagnostic must never prevent the reading draw.
                        // Fall back to the legacy nominal envelope if an
                        // unfamiliar Layout cannot supply per-line metrics.
                        val metrics = reading.paint.fontMetricsInt
                        layout.getLineBaseline(0) + metrics.top to
                            layout.getLineBaseline(layout.lineCount - 1) + metrics.bottom
                    }
                    val inkOrigin = AppleOverlayMappedTextOrigin.top(
                        localRect.top, reading.totalPaddingTop,
                    ).toFloat() + translateY
                    val inkTop = floor(inkOrigin + ink.first).toInt()
                    val inkBottom = ceil(inkOrigin + ink.second).toInt()
                    val added = AppleOverlayClipPolicy.addedInkLoss(
                        inkTop, inkBottom,
                        inheritedClip.top, inheritedClip.bottom,
                        appliedClip.top, appliedClip.bottom,
                    )
                    var transformedAncestors = 0
                    var current: View? = reading
                    while (current != null && current !== holderRoot) {
                        if (abs(current.translationX) > 0.01f ||
                            abs(current.translationY) > 0.01f ||
                            abs(current.scaleX - 1f) > 0.01f ||
                            abs(current.scaleY - 1f) > 0.01f ||
                            abs(current.rotation) > 0.01f
                        ) transformedAncestors++
                        current = current.parent as? View
                    }
                    // Keep lyric content and canvas objects out of the log.
                    // A posted bounded sample avoids traversing the holder's
                    // view tree from the middle of Canvas.draw().
                    val summary = "hostH=${holderRoot.height} " +
                        "canvasBeforeTop=${inheritedClip.top} " +
                        "canvasBeforeBottom=${inheritedClip.bottom} " +
                        "canvasAfterTop=${appliedClip.top} " +
                        "canvasAfterBottom=${appliedClip.bottom} " +
                        "inkTop=$inkTop inkBottom=$inkBottom " +
                        "manualLostTop=${added.topPx} " +
                        "manualLostBottom=${added.bottomPx} " +
                        "transformedAncestors=$transformedAncestors"
                    holderRoot.post {
                        if (AppleOverlayPostedClipPolicy.shouldRecord(
                                ownership.isCurrent(), holderRoot.isAttachedToWindow,
                                reading.isAttachedToWindow && reading.isShown,
                            )
                        ) {
                            AppleLyricUiRuntimeProbe.record(
                                "linewide_paint_clip", summary, holderRoot,
                            )
                        }
                    }
                }
            }
            val paintedX = AppleOverlayMappedTextOrigin.paintedLeft(
                localRect.left, reading.compoundPaddingLeft, translateX,
            )
            val paintedY = AppleOverlayMappedTextOrigin.paintedTop(
                localRect.top, reading.totalPaddingTop, translateY,
            )
            // Native Flex.alpha affects its original Japanese children as
            // a GROUP but not this later holder-overlay Drawable. Place an
            // extra layer only during a fractional Flex fade; this covers
            // unspanned Hangul and leaves native fallback intact. An alpha-0
            // frame must still register the watcher for a later fade-in.
            val sharedAlpha = AppleReadingOpacityPathPolicy.overlayLayerAlpha(sharedOpacity)
            if (sharedAlpha == 0) {
                motionWatcher.afterPaint(paintedX, paintedY, sharedOpacity)
                return
            }
            if (sharedAlpha < 255) canvas.saveLayerAlpha(
                viewport.left.toFloat(), viewport.top.toFloat(),
                viewport.right.toFloat(), viewport.bottom.toFloat(), sharedAlpha,
            )
            canvas.translate(paintedX, paintedY)
            layout.draw(canvas)
            motionWatcher.afterPaint(paintedX, paintedY, sharedOpacity)
        } finally {
            canvas.restoreToCount(save)
        }
    }

    /** A read-only, one-shot comparison of immutable 6.5.3 mask boundaries.
     * This method is invoked from the post-draw probe callback only. */
    private fun nativeMaskImmutableGeometryDetails(flex: ViewGroup): String {
        val limit = AppleNativeMaskGeometryCoverage.MAX_SAMPLED
        val rawLines = runCatching {
            AppleReflection.call(flex, "getFlexLines")
        }.getOrNull() as? Collection<*>
        val lines = rawLines?.let { source ->
            if (source.size > limit) {
                // Keep the true overflow distinguishable from an empty row
                // without evaluating any unsupported partial population.
                List(limit + 1) { AppleNativeMaskFlexLine(0, 0, 0) }
            } else {
                source.map { native ->
                    if (native == null || native.javaClass.name !=
                        AppleNativeMaskReflectionProfile.FLEX_LINE_CLASS) null else
                        runCatching {
                            val key = AppleReflection.field(native, AppleNativeMaskReflectionProfile.LINE_KEY) as? Int
                            val advance = AppleReflection.field(native, AppleNativeMaskReflectionProfile.LINE_ADVANCE) as? Int
                            val span = AppleReflection.field(native, AppleNativeMaskReflectionProfile.LINE_SPAN) as? Int
                            if (key != null && advance != null && span != null)
                                AppleNativeMaskFlexLine(key, advance, span)
                            else null
                        }.getOrNull()
                }.takeIf { sampled -> sampled.all { it != null } }?.filterNotNull()
            }
        }
        fun cached(field: String): List<AppleNativeCachedMask>? {
            val sparse = runCatching {
                AppleReflection.field(flex, field) as? android.util.SparseArray<*>
            }.getOrNull() ?: return null
            if (sparse.size() > limit) {
                return List(limit + 1) { AppleNativeCachedMask(0, 0, 0, 0, 0) }
            }
            val entries = (0 until sparse.size()).map { index ->
                runCatching {
                    val mask = sparse.valueAt(index)
                    if (mask == null || mask.javaClass.name !=
                        AppleNativeMaskReflectionProfile.MASK_CLASS
                    ) return@runCatching null
                    // The same cached key can be encountered after a host
                    // recycle. Never compare another Flexbox's immutable
                    // constructor coordinates to THIS host's live rows.
                    if (AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_OWNER) !== flex)
                        return@runCatching null
                    val a = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_START) as? Int
                    val b = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_END) as? Int
                    val c = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_BOTTOM) as? Int
                    val d = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_EXTENT) as? Int
                    if (a != null && b != null && c != null && d != null) {
                        AppleNativeCachedMask(sparse.keyAt(index), a, b, c, d)
                    } else null
                }.getOrNull()
            }
            return entries.takeIf { sampled -> sampled.all { it != null } }
                ?.filterNotNull()
        }
        return AppleNativeMaskImmutableGeometryPolicy.compare(
            lines = lines,
            topMasks = cached(AppleNativeMaskReflectionProfile.TOP_MASK_CACHE),
            bottomMasks = cached(AppleNativeMaskReflectionProfile.BOTTOM_MASK_CACHE),
        ).details()
    }

    /** Observe only the stored 6.5.3 draw rectangles and dirty flags after
     * the existing sampled draw callback. No shader or cache is recalculated. */
    private fun nativeMaskDrawRectStateDetails(flex: ViewGroup): String {
        val limit = AppleNativeMaskGeometryCoverage.MAX_SAMPLED
        fun cached(field: String): List<AppleNativeDrawMask>? {
            val sparse = runCatching {
                AppleReflection.field(flex, field) as? android.util.SparseArray<*>
            }.getOrNull() ?: return null
            if (sparse.size() > limit) {
                return List(limit + 1) {
                    AppleNativeDrawMask(0, 0, true, AppleNativeGradientRect(0, 0, 0, 0))
                }
            }
            val entries = (0 until sparse.size()).map { index ->
                runCatching {
                    val mask = sparse.valueAt(index)
                    if (mask == null || mask.javaClass.name !=
                        AppleNativeMaskReflectionProfile.MASK_CLASS
                    ) return@runCatching null
                    // A mask's immutable `k` owner must be this exact host;
                    // another view's padding/size cannot be used to judge it.
                    if (AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_OWNER) !== flex)
                        return@runCatching null
                    val a = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_START) as? Int
                    val b = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_END) as? Int
                    val dirty = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_DIRTY) as? Boolean
                    val rect = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_RECT) as? Rect
                    if (a != null && b != null && dirty != null && rect != null) {
                        AppleNativeDrawMask(
                            a = a, b = b, dirty = dirty,
                            rect = AppleNativeGradientRect(
                                rect.left, rect.top, rect.right, rect.bottom,
                            ),
                        )
                    } else null
                }.getOrNull()
            }
            return entries.takeIf { sampled -> sampled.all { it != null } }
                ?.filterNotNull()
        }
        return AppleNativeMaskDrawRectPolicy.compare(
            topMasks = cached(AppleNativeMaskReflectionProfile.TOP_MASK_CACHE),
            bottomMasks = cached(AppleNativeMaskReflectionProfile.BOTTOM_MASK_CACHE),
            width = flex.width,
            height = flex.height,
            paddingTop = flex.paddingTop,
            paddingBottom = flex.paddingBottom,
            notGone = flex.visibility != View.GONE,
        ).details()
    }

    /** A second, separately bounded inspection of gradient alpha/geometry
     * *candidates* after the sampled draw. The native Paint, Rect and color
     * arrays are read but never altered or transported across IPC. */
    private fun nativeMaskCompositionDetails(flex: ViewGroup): String {
        val limit = AppleNativeMaskGeometryCoverage.MAX_SAMPLED
        val maxStops = AppleNativeMaskLayerCompositionPolicy.MAX_GRADIENT_STOPS
        fun cached(field: String): List<AppleNativeMaskLayerSnapshot>? {
            val sparse = runCatching {
                AppleReflection.field(flex, field) as? android.util.SparseArray<*>
            }.getOrNull() ?: return null
            if (sparse.size() > limit) {
                return List(limit + 1) {
                    AppleNativeMaskLayerSnapshot(
                        AppleNativeGradientRect(0, 0, 0, 0), true,
                        emptyList(), null, false,
                    )
                }
            }
            val entries = (0 until sparse.size()).map { index ->
                runCatching {
                    val mask = sparse.valueAt(index)
                    if (mask == null || mask.javaClass.name !=
                        AppleNativeMaskReflectionProfile.MASK_CLASS
                    ) return@runCatching null
                    if (AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_OWNER) !== flex)
                        return@runCatching null
                    val dirty = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_DIRTY) as? Boolean
                    val rect = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_RECT) as? Rect
                    val paint = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_PAINT) as? Paint
                    val colors = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_COLORS) as? IntArray
                    val rawStops = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_STOPS)
                    if (dirty == null || rect == null || paint == null || colors == null ||
                        colors.size > maxStops ||
                        (rawStops != null && rawStops !is FloatArray)
                    ) return@runCatching null
                    val stops = rawStops as? FloatArray
                    if (stops != null && stops.size > maxStops)
                        return@runCatching null
                    AppleNativeMaskLayerSnapshot(
                        rect = AppleNativeGradientRect(
                            rect.left, rect.top, rect.right, rect.bottom,
                        ),
                        dirty = dirty,
                        colors = colors.toList(),
                        stops = stops?.toList(),
                        shaderPresent = paint.shader != null,
                    )
                }.getOrNull()
            }
            return entries.takeIf { sampled -> sampled.all { it != null } }
                ?.filterNotNull()
        }
        return AppleNativeMaskLayerCompositionPolicy.compare(
            topMasks = cached(AppleNativeMaskReflectionProfile.TOP_MASK_CACHE),
            bottomMasks = cached(AppleNativeMaskReflectionProfile.BOTTOM_MASK_CACHE),
            notGone = flex.visibility != View.GONE,
            width = flex.width,
            height = flex.height,
        ).details()
    }

    /** Apple's real 6.5.3 FullWidthAlphaGradientFlexboxLayout computes alpha
     * masks from native Flex lines. A ReadingView changes that hierarchy even
     * while alpha=0. Observe both wrapped and ordinary single-line hosts
     * at most once per class/owner, without invoking
     * rendering methods or collecting lyric text.
     * This is diagnostic evidence, not a claim that the mask caused clipping. */
    private fun maskCaptureGeometry(flex: ViewGroup): AppleNativeMaskCaptureGeometry? {
        if (holderRoot.isLayoutRequested || flex.isLayoutRequested ||
            reading.isLayoutRequested || flex.width <= 0 || flex.height <= 0
        ) return null
        val owners = mutableListOf<Any>(holderRoot, flex, reading)
        val geometry = mutableListOf(
            holderRoot.width, holderRoot.height, holderRoot.scrollX, holderRoot.scrollY,
            flex.width, flex.height, flex.scrollX, flex.scrollY, flex.childCount,
        )
        for (index in 0 until flex.childCount) {
            val child = flex.getChildAt(index) ?: return null
            // Hidden native supplement cells can legitimately be zero-size.
            // Keep their identity and visibility, but do not block the mask
            // capture waiting for a GONE child to acquire measured ink.
            if (child.visibility != View.GONE &&
                (child.isLayoutRequested || child.width <= 0 || child.height <= 0)
            ) return null
            owners += child
            geometry += listOf(child.left, child.top, child.right, child.bottom, child.visibility)
        }
        for (word in nativeSourceWords + reading) {
            val layout = word.layout ?: return null
            if (word.isLayoutRequested || layout.lineCount <= 0) return null
            owners += word
            // Exact Layout identity and line boundaries: a rebuilt layout
            // with equal dimensions must not be attributed to the old draw.
            owners += layout
            geometry += listOf(word.width, word.height, word.totalPaddingTop,
                word.compoundPaddingLeft, word.compoundPaddingRight, layout.lineCount)
            for (line in 0 until layout.lineCount) {
                geometry += listOf(layout.getLineStart(line), layout.getLineEnd(line),
                    layout.getLineBaseline(line))
            }
        }
        return AppleNativeMaskCaptureGeometry(owners, geometry)
    }

    private fun sampleNativeGradientMaskAfterDraw() {
        // Release builds cannot emit this probe (logger and rootless IPC
        // are both DEBUG-only). Avoid hierarchy and line-count walks on
        // every karaoke foreground draw in that build type.
        if (!AppleUiProbeExecutionPolicy.enabled(BuildConfig.DEBUG)) return
        val ordinaryGate = ordinaryGradientProbeGate ?: AppleNativeGradientMaskProbeGate()
            .also { ordinaryGradientProbeGate = it }
        if (gradientProbeGate.isSubmitted && ordinaryGate.isSubmitted) return
        // Never enqueue two differently classified snapshots from the same
        // owner while an earlier posted snapshot is still pending.
        if (gradientProbeGate.isQueued || ordinaryGate.isQueued) return
        val flex = reading.parent as? ViewGroup ?: return
        if (flex.isLayoutRequested || holderRoot.isLayoutRequested || reading.isLayoutRequested)
            return
        if (generateSequence(flex.javaClass as Class<*>) { it.superclass }
                .none { it.name ==
                    "com.apple.android.music.common.views.FullWidthAlphaGradientFlexboxLayout" }
        ) return
        val sourceShape = AppleNativeGradientMaskSamplingPolicy.boundSourceShape(
            nativeSourceWords,
        ) { it.layout?.lineCount ?: 0 }
        val shape = AppleNativeGradientMaskProbeShape(
            hostWidth = flex.width,
            hostHeight = flex.height,
            childCount = flex.childCount,
            firstChildTop = flex.getChildAt(0)?.top,
            lastChildBottom = flex.getChildAt(flex.childCount - 1)?.bottom,
            readingLines = reading.layout?.lineCount ?: 0,
            wrappedBoundSource = sourceShape.maxLines > 1,
            boundSourceLayoutsReady = sourceShape.allLayoutsReady,
        )
        if (!gradientProbeGate.mayInspect(shape) &&
            !ordinaryGate.mayInspect(shape)
        ) return
        val nativeBefore = (0 until flex.childCount).map(flex::getChildAt)
            .filterNot { it.javaClass === reading.javaClass }
        val measuredRows = AppleMeasuredFlexRowPolicy.count(
            nativeBefore.map { it.top to it.bottom },
        )
        val targetClass = AppleNativeGradientMaskSamplingPolicy.targetClass(
            nativeCellCount = nativeBefore.size,
            nativeOnlyRows = measuredRows,
            readingLines = shape.readingLines,
            nativeSourceMaxLines = sourceShape.maxLines,
            allSourceLayoutsReady = sourceShape.allLayoutsReady,
        )
        if (targetClass == null) {
            gradientProbeGate.noteNonTargetShape(shape)
            ordinaryGate.noteNonTargetShape(shape)
            return
        }
        val ordinary = targetClass == AppleNativeGradientMaskTargetClass.ORDINARY_SINGLE_LINE
        val targetGate = if (ordinary) ordinaryGate else gradientProbeGate
        val otherGate = if (ordinary) gradientProbeGate else ordinaryGate
        otherGate.noteNonTargetShape(shape)
        if (!targetGate.shouldInspect(shape)) return
        val drawnGeometry = runCatching { maskCaptureGeometry(flex) }.getOrNull()
        if (drawnGeometry == null) {
            targetGate.markAborted()
            return
        }
        targetGate.markQueued()
        val posted = holderRoot.post {
            if (!ownership.isCurrent() || !holderRoot.isAttachedToWindow ||
                reading.parent !== flex
            ) {
                targetGate.markAborted()
                return@post
            }
            // The row may reflow between Drawable.draw() and this posted
            // callback. Do not stamp a newly wrapped mask as an ordinary
            // sample (or vice versa) using the class chosen at enqueue time.
            val postSourceShape = AppleNativeGradientMaskSamplingPolicy.boundSourceShape(
                nativeSourceWords,
            ) { it.layout?.lineCount ?: 0 }
            val postNativeChildren = (0 until flex.childCount).map(flex::getChildAt)
                .filterNot { it.javaClass === reading.javaClass }
            val postNativeRows = AppleMeasuredFlexRowPolicy.count(
                postNativeChildren.map { it.top to it.bottom },
            )
            val postTargetClass = AppleNativeGradientMaskSamplingPolicy.targetClass(
                nativeCellCount = postNativeChildren.size,
                nativeOnlyRows = postNativeRows,
                readingLines = reading.layout?.lineCount ?: 0,
                nativeSourceMaxLines = postSourceShape.maxLines,
                allSourceLayoutsReady = postSourceShape.allLayoutsReady,
            )
            val postedGeometry = runCatching { maskCaptureGeometry(flex) }.getOrNull()
            if (postTargetClass != targetClass || !drawnGeometry.matches(postedGeometry)) {
                targetGate.markAborted()
                return@post
            }
            targetGate.markSubmitted()
            // The five E-stage ordinals are sparse per-stage counters; a
            // shared capture number proves this exact callback grouped them.
            val maskCapture = AppleLyricUiRuntimeProbe.nextMaskCapture()
            val sampleBudget = if (ordinary) AppleUiProbeSampleBudget.ORDINARY_MASK else null
            val probeClass = if (ordinary) 0 else 1
            AppleLyricUiRuntimeProbe.recordLazy(
                "linewide_host_gradient_mask", holderRoot, maskCapture, sampleBudget,
            ) {
                val flexLines = runCatching {
                    AppleReflection.call(flex, "getFlexLines")
                }.getOrNull() as? Collection<*>
                val masks = runCatching {
                    AppleReflection.call(flex, "getAllMasks")
                }.getOrNull()
                val maskCount = when (masks) {
                    is android.util.SparseArray<*> -> masks.size()
                    is Collection<*> -> masks.size
                    is Map<*, *> -> masks.size
                    else -> null
                }
                // E-13: getAllMasks may expose P-only cached rectangles, but
                // native dispatchDraw *never* enters its mask layer when O is
                // empty. The original E-4 raw-list intersection could report
                // an edge for a mask that was not even eligible for drawing.
                val topCache = runCatching {
                    AppleReflection.field(flex, AppleNativeMaskReflectionProfile.TOP_MASK_CACHE) as? android.util.SparseArray<*>
                }.getOrNull()
                val drawLayerEligible = AppleNativeMaskLayerDrawGatePolicy.eligible(
                    notGone = flex.visibility != View.GONE,
                    width = flex.width, height = flex.height,
                    topEntries = topCache?.size(),
                )
                val nativeChildren = (0 until flex.childCount).map(flex::getChildAt)
                    .filterNot { it.javaClass === reading.javaClass }
                val injected = flex.childCount - nativeChildren.size
                val nativeOnlyRows = AppleMeasuredFlexRowPolicy.count(
                    nativeChildren.map { it.top to it.bottom },
                )
                // Exact class and Rect field were verified in the supplied
                // 6.5.3 classes2.dex. Its mask Paint uses PorterDuff DST_IN.
                // An unknown host revision deliberately yields no rectangles;
                // never mutate the actual host masks to inspect them.
                val rawMaskCandidates = (masks as? Collection<*>)?.asSequence()
                    ?.take(AppleNativeMaskGeometryCoverage.MAX_SAMPLED)?.mapNotNull { mask ->
                        if (mask?.javaClass?.name !=
                            AppleNativeMaskReflectionProfile.MASK_CLASS
                        ) return@mapNotNull null
                        runCatching {
                            if (AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_OWNER) !== flex)
                                return@runCatching null
                            val dirty = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_DIRTY) as? Boolean
                                ?: return@runCatching null
                            val rect = AppleReflection.field(mask, AppleNativeMaskReflectionProfile.MASK_RECT) as? Rect
                                ?: return@runCatching null
                            AppleNativeMaskEdgeCandidate(
                                AppleNativeGradientRect(
                                    rect.left, rect.top, rect.right, rect.bottom,
                                ),
                                dirty = dirty,
                            )
                        }.getOrNull()
                    }?.toList().orEmpty()
                val maskRects = AppleNativeMaskEdgeCandidatePolicy.drawableRects(
                    drawLayerEligible, flex.width, flex.height, rawMaskCandidates,
                )
                val mappedNative = Rect()
                val nativeTranslation = AppleOverlayTranslationOffset()
                // These are the exact Japanese source word views resolved at
                // binding, not arbitrary auxiliary/native TextViews in Flex.
                val sourceWords = nativeSourceWords.distinct()
                val sampledWords = sourceWords.take(AppleNativeMaskGeometryCoverage.MAX_SAMPLED)
                val nativeInkRects = sampledWords.asSequence().mapNotNull { word ->
                        runCatching {
                            val layout = word.layout ?: return@runCatching null
                            if (Build.VERSION.SDK_INT < 35 || !word.isShown ||
                                !AppleNativeMaskGeometryCoverage
                                    .canMeasureShapedInk(
                                        sdk = Build.VERSION.SDK_INT,
                                        lineCount = layout.lineCount,
                                        width = word.width,
                                        height = word.height,
                                        layoutPending = word.isLayoutRequested,
                                    )
                            ) return@runCatching null
                            mappedNative.set(0, 0, word.width, word.height)
                            flex.offsetDescendantRectToMyCoords(word, mappedNative)
                            if (!nativeTranslation.capture(word, flex))
                                return@runCatching null
                            // API 35+ computes the *drawn glyph* bounding box
                            // including shaped fallback runs. Multiline cells
                            // are skipped, not approximated across blank gaps.
                            val ink = layout.computeDrawingBoundingBox()
                            AppleNativeGradientInkProjection.outward(
                                left = mappedNative.left.toDouble() +
                                    word.compoundPaddingLeft + ink.left + nativeTranslation.dx,
                                top = mappedNative.top.toDouble() +
                                    word.totalPaddingTop + ink.top + nativeTranslation.dy,
                                right = mappedNative.left.toDouble() +
                                    word.compoundPaddingLeft + ink.right + nativeTranslation.dx,
                                bottom = mappedNative.top.toDouble() +
                                    word.totalPaddingTop + ink.bottom + nativeTranslation.dy,
                            )
                        }.getOrNull()
                    }.toList()
                // The affected Japanese source itself may wrap inside one
                // TextView. Android's shaped drawing box covers *all* its
                // visual lines as a single union, which falsely fills their
                // empty vertical gap. Measure distinct nominal Layout line
                // rectangles as a second, explicitly weaker mask probe.
                // Never call this shaped ink or infer sampled pixel alpha.
                val tooManySourceWords = sourceWords.size >
                    AppleNativeMaskGeometryCoverage.MAX_SAMPLED
                val nativeVisualLines = if (tooManySourceWords) 0L else
                    sampledWords.sumOf { (it.layout?.lineCount ?: 0).toLong() }
                val allLineLayoutsKnown = !tooManySourceWords &&
                    sampledWords.isNotEmpty() && sampledWords.all { word ->
                        word.layout != null && word.isShown && !word.isLayoutRequested &&
                            word.width > 0 && word.height > 0
                    }
                val nativeLineRects = buildList {
                    val lineMappedRect = Rect()
                    val lineTranslation = AppleOverlayTranslationOffset()
                    val lineBudget = AppleNativeMaskLineEnvelopeBudget()
                    for (word in sampledWords) {
                        val layout = word.layout ?: continue
                        if (layout.lineCount == 0 || !word.isShown ||
                            word.isLayoutRequested || word.width <= 0 || word.height <= 0
                        ) continue
                        val mapped = runCatching {
                            lineMappedRect.set(0, 0, word.width, word.height)
                            flex.offsetDescendantRectToMyCoords(word, lineMappedRect)
                            lineTranslation.capture(word, flex)
                        }.getOrDefault(false)
                        if (!mapped) continue
                        val inspected = lineBudget.reserve(layout.lineCount)
                        if (inspected == 0) break
                        for (line in 0 until inspected) {
                            runCatching {
                                AppleNativeMaskLineEnvelopeProjection.outward(
                                    viewLeft = lineMappedRect.left,
                                    viewTop = lineMappedRect.top,
                                    paddingLeft = word.compoundPaddingLeft,
                                    paddingTop = word.totalPaddingTop,
                                    dx = lineTranslation.dx, dy = lineTranslation.dy,
                                    lineLeft = layout.getLineLeft(line),
                                    lineRight = layout.getLineRight(line),
                                    lineTop = layout.getLineTop(line),
                                    // API 34+ can exclude the additional
                                    // line-spacing strip between visual rows.
                                    // The min-SDK 33 fallback is weaker and
                                    // may still include that empty strip.
                                    lineBottom = if (Build.VERSION.SDK_INT >= 34)
                                        layout.getLineBottom(line, false)
                                    else layout.getLineTop(line + 1),
                                )
                            }.getOrNull()?.let(::add)
                        }
                    }
                }
                AppleNativeGradientMaskMetrics(
                    nativeCells = nativeChildren.size,
                    injectedReadingRows = injected,
                    hostFlexRows = flexLines?.size ?: 0,
                    nativeOnlyFlexRows = nativeOnlyRows ?: 0,
                    readingLines = reading.layout?.lineCount ?: 0,
                    maxSourceLines = AppleNativeGradientMaskSamplingPolicy.maxBoundSourceLines(
                        sourceWords,
                    ) { it.layout?.lineCount ?: 0 },
                    nativeMaskEntries = maskCount ?: 0,
                    maskAvailable = maskCount != null,
                    maskRectCount = maskRects.size,
                    maskEdgeInkCells = AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells(
                        nativeInkRects, maskRects, flex.width, flex.height,
                    ),
                    maskMeasuredCells = nativeInkRects.size,
                    maskGeometryComplete = AppleNativeMaskGeometryCoverage.isComplete(
                        nativeSourceCells = sourceWords.size,
                        measuredSourceCells = nativeInkRects.size,
                        maskEntries = if (topCache != null) maskCount else null,
                        maskRectCount = maskRects.size,
                    ),
                    maskLineEdgeRows = AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells(
                        nativeLineRects, maskRects, flex.width, flex.height,
                    ),
                    maskLineGeometryComplete = AppleNativeMaskLineEnvelopeCoverage.isComplete(
                        nativeSourceCells = sourceWords.size,
                        allSourceLayoutsKnown = allLineLayoutsKnown,
                        nativeVisualLines = nativeVisualLines,
                        measuredVisualLines = nativeLineRects.size,
                        maskEntries = if (topCache != null) maskCount else null,
                        maskRectCount = maskRects.size,
                    ),
                ).details()
            }
            // E-7: Apple Music 6.5.3's w(Integer, LPg/l) looks up a Flex
            // line's obfuscated `o` key in native O/P SparseArrays. A stale
            // cache entry can survive a changed row arrangement. Measure
            // whether those populations diverge; NEVER clear, regenerate,
            // mark dirty or even export an individual native cache key.
            // This remains one-shot after a measured wrapped-row draw.
            AppleLyricUiRuntimeProbe.recordLazy(
                "linewide_host_mask_cache_keys", holderRoot, maskCapture, sampleBudget,
            ) {
                fun boundedKeys(cache: android.util.SparseArray<*>?): List<Int>? {
                    if (cache == null) return null
                    val count = cache.size()
                    if (count > AppleNativeMaskGeometryCoverage.MAX_SAMPLED) {
                        // A saturated sentinel records that the cache is too
                        // large to inspect, never a sampled subset that could
                        // masquerade as a complete matching population.
                        return List(AppleNativeMaskGeometryCoverage.MAX_SAMPLED + 1) { 0 }
                    }
                    return (0 until count).map(cache::keyAt)
                }
                val lines = runCatching {
                    AppleReflection.call(flex, "getFlexLines")
                }.getOrNull() as? Collection<*>
                val rowKeys = lines?.let { current ->
                    if (current.size > AppleNativeMaskGeometryCoverage.MAX_SAMPLED) {
                        List(AppleNativeMaskGeometryCoverage.MAX_SAMPLED + 1) { 0 }
                    } else {
                        current.map { row ->
                            if (row == null || row.javaClass.name !=
                                AppleNativeMaskReflectionProfile.FLEX_LINE_CLASS) null else
                                runCatching {
                                    AppleReflection.field(row, AppleNativeMaskReflectionProfile.LINE_KEY) as? Int
                                }
                                    .getOrNull()
                        }.takeIf { keys -> keys.all { it != null } }?.filterNotNull()
                    }
                }
                val top = runCatching {
                    AppleReflection.field(flex, AppleNativeMaskReflectionProfile.TOP_MASK_CACHE) as? android.util.SparseArray<*>
                }.getOrNull()
                val bottom = runCatching {
                    AppleReflection.field(flex, AppleNativeMaskReflectionProfile.BOTTOM_MASK_CACHE) as? android.util.SparseArray<*>
                }.getOrNull()
                AppleNativeMaskCacheKeyPolicy.compare(
                    currentRows = rowKeys,
                    topKeys = boundedKeys(top),
                    bottomKeys = boundedKeys(bottom),
                ).details() + " probeClass=$probeClass"
            }
            // The E-7 population snapshot cannot detect a cache entry whose
            // key is still current but whose immutable constructor bounds
            // came from a prior Flex arrangement. Inspect only the proven
            // 6.5.3 constructor invariants, after paint and once per owner.
            AppleLyricUiRuntimeProbe.recordLazy(
                "linewide_host_mask_immutable", holderRoot, maskCapture, sampleBudget,
            ) {
                nativeMaskImmutableGeometryDetails(flex)
            }
            // E-10: a valid constructor can still retain a stale mutable
            // Rect e if `j` was not dirtied/recomputed. The 6.5.3 host draws
            // Rect e with a horizontal DST_IN gradient only when TOP masks
            // exist. Observe it once, in debug builds, without touching paint.
            if (BuildConfig.DEBUG) {
                AppleLyricUiRuntimeProbe.recordLazy(
                    "linewide_host_mask_rect_state", holderRoot, maskCapture, sampleBudget,
                ) {
                    nativeMaskDrawRectStateDetails(flex)
                }
                // E-12: the default native mask is opaque. Only a clean
                // active gradient with non-opaque color stops is even a
                // candidate for repeat DST_IN attenuation. Count strictly
                // overlapping rectangles, not pixels or source lyrics.
                AppleLyricUiRuntimeProbe.recordLazy(
                    "linewide_host_mask_composition", holderRoot, maskCapture, sampleBudget,
                ) {
                    nativeMaskCompositionDetails(flex)
                }
            }
        }
        if (!posted) targetGate.markAborted()
    }

    override fun setAlpha(alpha: Int) {
        // The host lyric row already applies the owning row's fade.
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        // The existing KaraokeSyllableStyle is the one color owner.
    }

    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
