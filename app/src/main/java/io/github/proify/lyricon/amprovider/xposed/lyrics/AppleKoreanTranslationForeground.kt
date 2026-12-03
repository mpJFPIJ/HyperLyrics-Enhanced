package io.github.proify.lyricon.amprovider.xposed

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.juren233.hyperlyricsenhanced.BuildConfig
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Repaints one active Korean meaning *outside* the nested Apple lyric
 * FullWidthAlphaGradientFlexboxLayout. TextView color/alpha changes alone
 * cannot bypass the parent mask and caused only the lower half to light up.
 *
 * A single lightweight Drawable follows the original TextView.layout:
 * no duplicate TextViews, no new layout pass, no new OCR/translation, and no
 * secondary 33-ms timer. Original source/phonetic rendering is unchanged.
 */
internal class AppleKoreanTranslationForeground(
    private val holderRoot: View,
    private val translatedViews: List<TextView>,
    initialForegroundColor: Int,
    private val onTransformUnsupported: (() -> Unit)? = null,
    private val onNativePaintReclaimed: (() -> Unit)? = null,
) : Drawable() {
    private var opacity: Int = 255
    private var foregroundColor: Int = initialForegroundColor
    private val inheritedClip = Rect()
    private val appliedClip = Rect()
    private val mappedFragmentRect = Rect()
    private val viewport = AppleOverlayHolderViewport()
    private val translationOffset = AppleOverlayTranslationOffset()
    private var sampledClip = false
    private var reclaimReported = false
    private val ownership = AppleOverlayPaintOwnership()
    // The native Flex can relayout one wrapped meaning fragment without
    // changing another fragment or the shared pulse's active/inactive tone.
    // Watch each painted origin with the existing gated pre-draw machinery;
    // a stationary group creates no repeated invalidation or extra timer.
    private val motionWatchers = translatedViews.map { text ->
        AppleOverlayMotionFrameWatcher(
            holderRoot, text,
            paintOwnerCurrent = {
                ownership.isCurrent() &&
                    AppleNativeTranslationHighlightPolicy.canPaintMeaningFragment(
                        attached = text.isAttachedToWindow,
                        shown = text.isShown,
                        width = text.width,
                        height = text.height,
                        lineCount = text.layout?.lineCount ?: 0,
                    )
            },
            trackSharedOpacity = true,
            onUnsupportedTransform = onTransformUnsupported,
        ) { invalidateSelf() }
    }

    /** Native RecyclerView may paint before the next shared refresh tick. */
    fun bindOwner(check: () -> Boolean) = ownership.bind(check)

    /** Remove pre-draw listeners before RecyclerView detaches/reuses a row. */
    fun stopMotionTracking() = motionWatchers.forEach { it.stop() }

    /** Change only the color; never remove and recreate this visible painter. */
    fun setForegroundColor(color: Int) {
        if (foregroundColor == color) return
        foregroundColor = color
        invalidateSelf()
    }

    /** Overlay bounds are in holder content coordinates, not viewport pixels.
     * A ViewGroup's overlay Canvas inherits the holder's own scroll shift. */
    fun syncBounds() {
        val width = holderRoot.width
        val height = holderRoot.height
        if (width <= 0 || height <= 0) return
        viewport.capture(holderRoot.scrollX, holderRoot.scrollY, width, height)
        if (!viewport.matches(bounds.left, bounds.top, bounds.right, bounds.bottom)) {
            setBounds(viewport.left, viewport.top, viewport.right, viewport.bottom)
            // The old bounds are damaged by Drawable.setBounds, but the new
            // exposed scroll viewport also needs its own invalidation.
            invalidateSelf()
        }
    }

    override fun draw(canvas: Canvas) {
        if (!ownership.isCurrent()) return
        val parent = holderRoot as? ViewGroup ?: return
        if (parent.isLayoutRequested) return
        val reclaimed = translatedViews.any {
            !AppleNativeTranslationHighlightPolicy.nativeFragmentHidden(it.alpha)
        }
        if (reclaimed && !reclaimReported) onNativePaintReclaimed?.invoke()
        reclaimReported = reclaimed
        syncBounds()
        // Measure all native meaning fragments in one draw. Sampling only
        // the first TextView misses a clipped last wrapped translation row.
        val sampleAll = AppleOverlayClipSamplePolicy.shouldSample(
            BuildConfig.DEBUG, sampledClip,
        ) && translatedViews.isNotEmpty() &&
            translatedViews.all {
                AppleNativeTranslationHighlightPolicy.canPaintMeaningFragment(
                    attached = it.isAttachedToWindow,
                    shown = it.isShown,
                    width = it.width,
                    height = it.height,
                    lineCount = it.layout?.lineCount ?: 0,
                )
            } && canvas.getClipBounds(inheritedClip)
        var fragmentCount = 0
        var firstInkTop = Int.MAX_VALUE
        var lastInkBottom = Int.MIN_VALUE
        var maxTransformedAncestors = 0
        for (index in translatedViews.indices) {
            val text = translatedViews[index]
            val motionWatcher = motionWatchers[index]
            // Do not double-paint a child the host has made visible again.
            // Other still-hidden fragments retain their existing foreground.
            if (!AppleNativeTranslationHighlightPolicy.nativeFragmentHidden(text.alpha))
                continue
            if (!AppleNativeTranslationHighlightPolicy.canPaintMeaningFragment(
                    attached = text.isAttachedToWindow,
                    shown = text.isShown,
                    width = text.width,
                    height = text.height,
                    lineCount = text.layout?.lineCount ?: 0,
                    layoutPending = text.isLayoutRequested,
                )
            ) continue
            val layout = text.layout ?: continue
            // Reuse one Rect for all fragments; draw() may run every frame
            // while Apple's lyric Flexbox animates its baseline positions.
            val local = mappedFragmentRect
            local.set(0, 0, text.width, text.height)
            if (!runCatching {
                    parent.offsetDescendantRectToMyCoords(text, local)
                }.isSuccess
            ) continue
            val additiveTranslation = runCatching {
                translationOffset.capture(text, parent)
            }.getOrDefault(false)
            // Native scale/rotation would move this source along a matrix
            // our holder-level copied Layout cannot reconstruct. Wait for
            // the shared owner refresh to restore the real native painter.
            if (!additiveTranslation) continue
            val dx = translationOffset.dx
            val dy = translationOffset.dy
            val paintedX = AppleOverlayMappedTextOrigin.paintedLeft(
                local.left, text.compoundPaddingLeft, dx,
            )
            val paintedY = AppleOverlayMappedTextOrigin.paintedTop(
                local.top, text.totalPaddingTop, dy,
            )
            val save = canvas.save()
            try {
                // A tightly measured native TextView does not necessarily
                // include the ink overhang of its first/last glyph. Clip to
                // this lyric holder, as the Hangul-reading foreground does,
                // so no ascender/descender is cut at the TextView border.
                canvas.clipRect(viewport.left, viewport.top, viewport.right, viewport.bottom)
                if (sampleAll && canvas.getClipBounds(appliedClip)) {
                    val metrics = text.paint.fontMetricsInt
                    firstInkTop = minOf(
                        firstInkTop,
                        floor(paintedY + layout.getLineBaseline(0) + metrics.top).toInt(),
                    )
                    lastInkBottom = maxOf(
                        lastInkBottom,
                        ceil(paintedY + layout.getLineBaseline(layout.lineCount - 1) +
                            metrics.bottom).toInt(),
                    )
                    var transformed = 0
                    var ancestor: View? = text
                    while (ancestor != null && ancestor !== holderRoot) {
                        if (abs(ancestor.translationX) > 0.01f ||
                            abs(ancestor.translationY) > 0.01f ||
                            abs(ancestor.scaleX - 1f) > 0.01f ||
                            abs(ancestor.scaleY - 1f) > 0.01f ||
                            abs(ancestor.rotation) > 0.01f
                        ) transformed++
                        ancestor = ancestor.parent as? View
                    }
                    maxTransformedAncestors = maxOf(maxTransformedAncestors, transformed)
                    fragmentCount++
                }
                // The native translation Flexbox may fade independently
                // of the lyric holder, but the holder ViewOverlay bypasses
                // that ancestor. Never include text.alpha here: the pulse
                // intentionally sets it to zero while this overlay owns ink.
                val sharedOpacity = AppleReadingSharedFadePath.sample(
                    text.parent as? View, holderRoot,
                )
                val sharedAlpha = AppleReadingOpacityPathPolicy.overlayLayerAlpha(sharedOpacity)
                if (sharedAlpha == 0) {
                    // Record this transparent frame so a subsequent native
                    // flex fade-in wakes the same drawable, even at constant
                    // foreground color and fixed text coordinates.
                    motionWatcher.afterPaint(paintedX, paintedY, sharedOpacity)
                    continue
                }
                if (sharedAlpha < 255) canvas.saveLayerAlpha(
                    viewport.left.toFloat(), viewport.top.toFloat(),
                    viewport.right.toFloat(), viewport.bottom.toFloat(), sharedAlpha,
                )
                canvas.translate(paintedX, paintedY)
                // Layout.draw uses TextView's TextPaint; restore its state
                // immediately so Apple's native next frame is unaffected.
                val paint = layout.paint
                val previousColor = paint.color
                val previousShader = paint.shader
                val previousAlpha = paint.alpha
                try {
                    paint.shader = null
                    paint.color = foregroundColor
                    paint.alpha = opacity
                    layout.draw(canvas)
                    motionWatcher.afterPaint(paintedX, paintedY, sharedOpacity)
                } finally {
                    paint.shader = previousShader
                    paint.color = previousColor
                    paint.alpha = previousAlpha
                }
            } finally {
                canvas.restoreToCount(save)
            }
        }
        if (sampleAll && fragmentCount == translatedViews.size) {
            sampledClip = true
            val added = AppleOverlayClipPolicy.addedInkLoss(
                firstInkTop, lastInkBottom,
                inheritedClip.top, inheritedClip.bottom,
                appliedClip.top, appliedClip.bottom,
            )
            val summary = "hostH=${holderRoot.height} " +
                "canvasBeforeTop=${inheritedClip.top} " +
                "canvasBeforeBottom=${inheritedClip.bottom} " +
                "canvasAfterTop=${appliedClip.top} " +
                "canvasAfterBottom=${appliedClip.bottom} " +
                "inkTop=$firstInkTop inkBottom=$lastInkBottom " +
                "manualLostTop=${added.topPx} " +
                "manualLostBottom=${added.bottomPx} " +
                "transformedAncestors=$maxTransformedAncestors"
            holderRoot.post {
                if (AppleOverlayPostedClipPolicy.shouldRecord(
                        ownership.isCurrent(), holderRoot.isAttachedToWindow,
                        translatedViews.all { text ->
                            AppleNativeTranslationHighlightPolicy.canPaintMeaningFragment(
                                text.isAttachedToWindow, text.isShown,
                                text.width, text.height, text.layout?.lineCount ?: 0,
                            )
                        },
                    )
                ) {
                    AppleLyricUiRuntimeProbe.record(
                        "meaning_paint_clip", summary, holderRoot,
                    )
                }
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        opacity = alpha.coerceIn(0, 255)
        invalidateSelf()
    }
    override fun setColorFilter(colorFilter: ColorFilter?) {
        // Highlight foreground is deliberately one uniform user-visible
        // color; never import Apple's native gradient color filter.
    }
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
