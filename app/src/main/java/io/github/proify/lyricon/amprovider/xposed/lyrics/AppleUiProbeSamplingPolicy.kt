package io.github.proify.lyricon.amprovider.xposed

import kotlin.math.ceil
import kotlin.math.floor

/** Expensive UI diagnostic geometry is not useful in a release build:
 * its logger and rootless IPC are already DEBUG-only. Keep this gate
 * separate from the playback/rendering paths. */
internal object AppleUiProbeExecutionPolicy {
    fun enabled(debugBuild: Boolean): Boolean = debugBuild
}

/** The transport intentionally strips View-tree details for these
 * aggregate-only mask and ownership/follow stages. Keep numeric metrics
 * without an additional 120-descendant traversal per sample. */
internal object AppleUiProbeViewShapePolicy {
    private val aggregateOnly = setOf(
        "linewide_host_mask_immutable",
        "linewide_host_mask_rect_state",
        "linewide_host_mask_composition",
        "translation_painter_active",
        "translation_painter_inactive",
        "meaning_native_alpha_takeover",
        "native_follow_offscreen_candidate",
        "native_follow_recovery_requested",
        "scroll_restore_duplicate_suppressed",
        "linewide_seek_wake",
    )

    fun needsSummary(stage: String): Boolean = stage !in aggregateOnly
}

/** Sparse, deterministic checkpoints across the Apple Music process lifetime.
 * The early Fibonacci samples capture first-bind geometry. A very slow fixed
 * cadence keeps subsequent songs observable without per-frame or per-row logs. */
internal object AppleUiProbeSamplingPolicy {
    private val checkpoints = setOf(1, 2, 3, 5, 8, 13, 21, 34, 55, 89, 144, 233)

    fun shouldRecord(ordinal: Int): Boolean = ordinal in checkpoints ||
        (ordinal > 233 && ordinal % 233 == 0)
}

/** A per-callback capture ID joins the five sequential host-mask observations.
 * Stage-local ordinals still control the sparse workload, but cannot prove a
 * common callback when a previous observation exits exceptionally. The public
 * number remains an aggregate counter, not a View/song/runtime identifier. */
internal object AppleUiProbeCaptureSamplePolicy {
    fun emittedSample(stageOrdinal: Int, captureSample: Int?): Int? = when {
        stageOrdinal <= 0 -> null
        captureSample == null -> stageOrdinal
        captureSample > 0 -> captureSample
        else -> null
    }
}

/** The ordinary single-line case must not spend the sparse checkpoints
 * reserved for rare wrapped or multirow hosts. Only counter names change;
 * the privacy-safe stage name and the posted capture ID do not. */
internal enum class AppleUiProbeSampleBudget { ORDINARY_MASK }

internal object AppleUiProbeSampleBudgetPolicy {
    fun counterKey(stage: String, budget: AppleUiProbeSampleBudget?): String =
        if (budget == null) stage else "$stage#${budget.name}"
}

internal data class AppleNativeBoundSourceShape(
    val maxLines: Int,
    val allLayoutsReady: Boolean,
)

/** Reserve the host-gradient probe's sparse samples for the wrapped rows
 * reported in the user video. Ordinary one-line rows can exhaust the shared
 * process-lifetime Fibonacci checkpoints before the problematic lyric plays.
 * Null multi-cell geometry is itself diagnostic evidence worth sampling. */
internal object AppleNativeGradientMaskSamplingPolicy {
    /** Read every bound source line count exactly once per cheap DEBUG shape
     * inspection; no copied lyric text, View IDs or temporary row list. */
    fun <T> boundSourceShape(
        boundSourceWords: Collection<T>, lineCount: (T) -> Int,
    ): AppleNativeBoundSourceShape {
        var maxLines = 0
        var ready = boundSourceWords.isNotEmpty()
        for (word in boundSourceWords) {
            val lines = lineCount(word)
            if (lines > maxLines) maxLines = lines
            if (lines <= 0) ready = false
        }
        return AppleNativeBoundSourceShape(maxLines, ready)
    }

    /** The t02 reference also shows a visible single-line karaoke row:
     * a wrapped-only probe cannot establish its mask state. Keep ordinary
     * geometry bounded and sampled under an independent DEBUG-only budget. */
    fun targetClass(
        nativeCellCount: Int,
        nativeOnlyRows: Int?,
        readingLines: Int,
        nativeSourceMaxLines: Int,
        allSourceLayoutsReady: Boolean,
    ): AppleNativeGradientMaskTargetClass? = when {
        shouldSample(nativeCellCount, nativeOnlyRows, readingLines,
            nativeSourceMaxLines) -> AppleNativeGradientMaskTargetClass.WRAPPED_OR_MULTIROW
        allSourceLayoutsReady && nativeCellCount > 0 &&
            nativeOnlyRows == 1 && readingLines == 1 &&
            nativeSourceMaxLines == 1 -> AppleNativeGradientMaskTargetClass.ORDINARY_SINGLE_LINE
        else -> null
    }

    /** These are the bound song_lyrics_word descendants, not merely direct
     * Flex children; the latter may all be non-TextView native row wrappers. */
    fun <T> maxBoundSourceLines(
        boundSourceWords: Collection<T>, lineCount: (T) -> Int,
    ): Int = boundSourceShape(boundSourceWords, lineCount).maxLines

    fun shouldSample(
        nativeCellCount: Int,
        nativeOnlyRows: Int?,
        readingLines: Int,
        nativeSourceMaxLines: Int,
    ): Boolean = readingLines > 1 || nativeSourceMaxLines > 1 || nativeCellCount > 1 &&
            (nativeOnlyRows == null || nativeOnlyRows > 1)
}

internal enum class AppleNativeGradientMaskTargetClass {
    WRAPPED_OR_MULTIROW,
    ORDINARY_SINGLE_LINE,
}

/** Cheap host shape and bound-source *line-count flag*: avoid full native
 * word bounds and text scans on each karaoke paint, but notice a previously
 * single-line native word wrapping within unchanged holder dimensions. */
internal data class AppleNativeGradientMaskProbeShape(
    val hostWidth: Int,
    val hostHeight: Int,
    val childCount: Int,
    val firstChildTop: Int?,
    val lastChildBottom: Int?,
    val readingLines: Int,
    val wrappedBoundSource: Boolean = false,
    /** Native source Layout can become ready without changing outer bounds. */
    val boundSourceLayoutsReady: Boolean = false,
)

/** The posted mask observation must still refer to the geometry that
 * queued it. This does not prove that shader state or pixels were identical
 * at draw time; never label a posted mask snapshot as same-frame evidence. */
internal data class AppleNativeMaskCaptureGeometry(
    val owners: List<Any>,
    val geometry: List<Int>,
) {
    fun matches(other: AppleNativeMaskCaptureGeometry?): Boolean =
        other != null && owners.size == other.owners.size &&
            owners.indices.all { owners[it] === other.owners[it] } &&
            geometry == other.geometry
}

internal class AppleNativeGradientMaskProbeGate {
    private var previousShape: AppleNativeGradientMaskProbeShape? = null
    private var submitted = false
    private var queued = false
    val isSubmitted: Boolean get() = submitted
    val isQueued: Boolean get() = queued

    fun mayInspect(shape: AppleNativeGradientMaskProbeShape): Boolean =
        !submitted && !queued && previousShape != shape

    fun shouldInspect(shape: AppleNativeGradientMaskProbeShape): Boolean {
        if (!mayInspect(shape)) return false
        previousShape = shape
        return true
    }

    /** An inspected shape of the *other* budget needs no repeated geometry
     * walk until the host shape changes; it does not consume this gate. */
    fun noteNonTargetShape(shape: AppleNativeGradientMaskProbeShape) {
        if (!submitted && !queued) previousShape = shape
    }

    fun markQueued() {
        queued = true
    }

    /** Invalidated before the posted UI callback read actual host masks. */
    fun markAborted() {
        queued = false
        previousShape = null
    }

    fun markSubmitted() {
        queued = false
        submitted = true
    }
}

/** The actual 6.5.3 mask builder indexes its two SparseArrays by the
 * obfuscated FlexLine.o integer. Compare only *populations* of keys, never
 * transfer individual keys or treat a missing mask as an invalid row: Apple
 * can legitimately create a gradient only for selected Flex lines.
 * An orphan is evidence worth correlating with a same-build frame, not proof
 * that a historical cached entry was drawn during the sampled frame. */
internal data class AppleNativeMaskCacheKeyMetrics(
    val flexLineKeys: Int,
    val topCacheKeys: Int,
    val bottomCacheKeys: Int,
    val orphanTopKeys: Int,
    val orphanBottomKeys: Int,
    val unpairedMaskKeys: Int,
    val cacheKeyComplete: Boolean,
) {
    fun details(): String = "flexLineKeys=$flexLineKeys " +
        "topCacheKeys=$topCacheKeys bottomCacheKeys=$bottomCacheKeys " +
        "orphanTopKeys=$orphanTopKeys orphanBottomKeys=$orphanBottomKeys " +
        "unpairedMaskKeys=$unpairedMaskKeys " +
        "cacheKeyComplete=${if (cacheKeyComplete) 1 else 0}"
}

internal object AppleNativeMaskCacheKeyPolicy {
    fun compare(
        currentRows: List<Int>?,
        topKeys: List<Int>?,
        bottomKeys: List<Int>?,
    ): AppleNativeMaskCacheKeyMetrics {
        val maxCount = AppleNativeMaskGeometryCoverage.MAX_SAMPLED + 1
        val complete = currentRows != null && topKeys != null && bottomKeys != null &&
            currentRows.isNotEmpty() &&
            currentRows.size <= AppleNativeMaskGeometryCoverage.MAX_SAMPLED &&
            topKeys.size <= AppleNativeMaskGeometryCoverage.MAX_SAMPLED &&
            bottomKeys.size <= AppleNativeMaskGeometryCoverage.MAX_SAMPLED &&
            currentRows.distinct().size == currentRows.size &&
            topKeys.distinct().size == topKeys.size &&
            bottomKeys.distinct().size == bottomKeys.size
        val rows = if (complete) currentRows!!.toSet() else emptySet()
        val top = if (complete) topKeys!!.toSet() else emptySet()
        val bottom = if (complete) bottomKeys!!.toSet() else emptySet()
        return AppleNativeMaskCacheKeyMetrics(
            flexLineKeys = currentRows?.size?.coerceAtMost(maxCount) ?: 0,
            topCacheKeys = topKeys?.size?.coerceAtMost(maxCount) ?: 0,
            bottomCacheKeys = bottomKeys?.size?.coerceAtMost(maxCount) ?: 0,
            orphanTopKeys = top.count { it !in rows },
            orphanBottomKeys = bottom.count { it !in rows },
            unpairedMaskKeys = (top - bottom).size + (bottom - top).size,
            cacheKeyComplete = complete,
        )
    }
}

/** Verified 6.5.3 `LCc/c;` fields: `o` is the mask-cache key, `g` advances
 * the running native cross extent and `h` contributes the mask's other edge. */
internal data class AppleNativeMaskFlexLine(
    val key: Int, val advance: Int, val span: Int,
)

/** Immutable constructor fields in 6.5.3's
 * `FullWidthAlphaGradientFlexboxLayout$a` (not mutable draw Rect `e`). */
internal data class AppleNativeCachedMask(
    val key: Int, val a: Int, val b: Int, val c: Int, val d: Int,
)

internal data class AppleNativeMaskImmutableGeometryMetrics(
    val liveFlexLines: Int,
    val topStoredMasks: Int,
    val bottomStoredMasks: Int,
    val comparedTopMasks: Int,
    val comparedBottomMasks: Int,
    val topEdgeMismatch: Int,
    val bottomEdgeMismatch: Int,
    val incomparableMasks: Int,
    val immutableComplete: Boolean,
) {
    fun details(): String = "liveFlexLines=$liveFlexLines " +
        "topStoredMasks=$topStoredMasks bottomStoredMasks=$bottomStoredMasks " +
        "comparedTopMasks=$comparedTopMasks comparedBottomMasks=$comparedBottomMasks " +
        "topEdgeMismatch=$topEdgeMismatch bottomEdgeMismatch=$bottomEdgeMismatch " +
        "incomparableMasks=$incomparableMasks " +
        "immutableComplete=${if (immutableComplete) 1 else 0}"
}

/** DEX-backed *partial* constructor invariants, not an approximation of
 * pixel paint. `w()` always constructs a TOP mask with (a=prefix, c=o,
 * d=o+h-1), and conditionally constructs BOTTOM with
 * (b=prefix+g, c=o, d=o+h). The caller's Integer/predicate changes the
 * remaining boundaries, so top.b and bottom.a are intentionally unchecked.
 * A missing bottom mask is legitimate and is never counted as a mismatch. */
internal object AppleNativeMaskImmutableGeometryPolicy {
    private data class Expected(
        val prefix: Int, val after: Int, val topEnd: Int, val bottomEnd: Int,
    )

    fun compare(
        lines: List<AppleNativeMaskFlexLine>?,
        topMasks: List<AppleNativeCachedMask>?,
        bottomMasks: List<AppleNativeCachedMask>?,
    ): AppleNativeMaskImmutableGeometryMetrics {
        val max = AppleNativeMaskGeometryCoverage.MAX_SAMPLED
        val counts = Triple(
            lines?.size?.coerceAtMost(max + 1) ?: 0,
            topMasks?.size?.coerceAtMost(max + 1) ?: 0,
            bottomMasks?.size?.coerceAtMost(max + 1) ?: 0,
        )
        fun incomplete() = AppleNativeMaskImmutableGeometryMetrics(
            counts.first, counts.second, counts.third,
            0, 0, 0, 0, 0, false,
        )
        if (lines == null || topMasks == null || bottomMasks == null ||
            lines.isEmpty() || lines.size > max || topMasks.size > max ||
            bottomMasks.size > max || lines.map { it.key }.distinct().size != lines.size ||
            topMasks.map { it.key }.distinct().size != topMasks.size ||
            bottomMasks.map { it.key }.distinct().size != bottomMasks.size
        ) return incomplete()

        val expected = HashMap<Int, Expected>(lines.size)
        var prefix = 0L
        for (line in lines) {
            if (line.advance < 0 || line.span <= 0) return incomplete()
            val after = prefix + line.advance
            val bottomEnd = line.key.toLong() + line.span
            val topEnd = bottomEnd - 1
            if (prefix !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() ||
                after !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() ||
                topEnd !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() ||
                bottomEnd !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()
            ) return incomplete()
            expected[line.key] = Expected(
                prefix.toInt(), after.toInt(), topEnd.toInt(), bottomEnd.toInt(),
            )
            prefix = after
        }

        val topCompared = topMasks.filter { it.key in expected }
        val bottomCompared = bottomMasks.filter { it.key in expected }
        return AppleNativeMaskImmutableGeometryMetrics(
            liveFlexLines = counts.first,
            topStoredMasks = counts.second,
            bottomStoredMasks = counts.third,
            comparedTopMasks = topCompared.size,
            comparedBottomMasks = bottomCompared.size,
            topEdgeMismatch = topCompared.count { mask ->
                val current = expected.getValue(mask.key)
                mask.a != current.prefix || mask.c != mask.key || mask.d != current.topEnd
            },
            bottomEdgeMismatch = bottomCompared.count { mask ->
                val current = expected.getValue(mask.key)
                mask.b != current.after || mask.c != mask.key || mask.d != current.bottomEnd
            },
            incomparableMasks = topMasks.size - topCompared.size +
                bottomMasks.size - bottomCompared.size,
            immutableComplete = true,
        )
    }
}

/** Numeric-only host mask observation. Native Flex child rows and the
 * TextView.Layout lines inside those children are distinct measurements. */
internal data class AppleNativeGradientRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val hasArea: Boolean get() = right > left && bottom > top
}

/** An immutable copy of the *mutable* draw state of a 6.5.3 native mask.
 * Constructor values a/b are read, not recalculated from current Flex rows. */
internal data class AppleNativeDrawMask(
    val a: Int,
    val b: Int,
    val dirty: Boolean,
    val rect: AppleNativeGradientRect,
)

internal data class AppleNativeMaskDrawRectMetrics(
    val maskRectTopEntries: Int,
    val maskRectBottomEntries: Int,
    val maskRectCleanCompared: Int,
    val maskRectDirty: Int,
    val maskRectMismatch: Int,
    val maskRectEmpty: Int,
    val maskRectUnresolved: Int,
    val maskRectComplete: Boolean,
    val maskLayerActive: Boolean,
) {
    fun details(): String = "maskRectTopEntries=$maskRectTopEntries " +
        "maskRectBottomEntries=$maskRectBottomEntries " +
        "maskRectCleanCompared=$maskRectCleanCompared maskRectDirty=$maskRectDirty " +
        "maskRectMismatch=$maskRectMismatch maskRectEmpty=$maskRectEmpty " +
        "maskRectUnresolved=$maskRectUnresolved " +
        "maskRectComplete=${if (maskRectComplete) 1 else 0} " +
        "maskLayerActive=${if (maskLayerActive) 1 else 0}"
}

/** The original 6.5.3 `dispatchDraw()` enters its saveLayer branch only
 * with a visible, positive-size host and **nonempty TOP cache O**.
 * `getAllMasks()` can still enumerate BOTTOM P when O is empty. */
internal object AppleNativeMaskLayerDrawGatePolicy {
    fun eligible(notGone: Boolean, width: Int, height: Int, topEntries: Int?): Boolean =
        notGone && width > 0 && height > 0 && (topEntries ?: 0) > 0
}

/** Intersect a cached mask Rect with the host-sized Canvas.saveLayer
 * bounds. These are potential *visible* areas, not captured GPU pixels:
 * the platform treats saveLayer bounds as a maximum offscreen target size
 * and further inherited Canvas clips can still shrink visible output. */
internal object AppleNativeMaskViewportPolicy {
    fun visibleArea(
        rect: AppleNativeGradientRect, width: Int, height: Int,
    ): AppleNativeGradientRect? {
        if (width <= 0 || height <= 0 || !rect.hasArea) return null
        val left = maxOf(0, rect.left)
        val right = minOf(width, rect.right)
        val top = maxOf(0, rect.top)
        val bottom = minOf(height, rect.bottom)
        return if (left < right && top < bottom)
            AppleNativeGradientRect(left, top, right, bottom) else null
    }
}

/** E-4 source-glyph intersection candidates must come from cached masks
 * that could have been drawn *without* a pending Rect/shader rebuild.
 * Absence of returned candidates cannot independently prove coverage. */
internal data class AppleNativeMaskEdgeCandidate(
    val rect: AppleNativeGradientRect,
    val dirty: Boolean,
)

internal object AppleNativeMaskEdgeCandidatePolicy {
    fun drawableRects(
        drawLayerEligible: Boolean,
        width: Int,
        height: Int,
        candidates: List<AppleNativeMaskEdgeCandidate>,
    ): List<AppleNativeGradientRect> = if (!drawLayerEligible) emptyList() else
        candidates.filter {
            !it.dirty && AppleNativeMaskViewportPolicy.visibleArea(
                it.rect, width, height,
            ) != null
        }.map { it.rect } // Original edges, not synthetic viewport edges.
}

/** Exact 6.5.3 `dispatchDraw` Rect.set branch for a cached mask:
 * left=0, right=host.width, top=(a>0 ? a+paddingTop : 0),
 * bottom=(b+paddingTop == height-paddingBottom ? height : b+paddingTop).
 * The gradient is horizontal, `(0,top)` -> `(width,top)`, and `j` gates
 * Rect/shader refresh. This policy never approximates actual pixel alpha. */
internal object AppleNativeMaskDrawRectPolicy {
    private val intRange = Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()

    fun expected(
        a: Int, b: Int, width: Int, height: Int,
        paddingTop: Int, paddingBottom: Int,
    ): AppleNativeGradientRect? {
        if (width <= 0 || height <= 0) return null
        val top = if (a > 0) a.toLong() + paddingTop else 0L
        val requestedBottom = b.toLong() + paddingTop
        val contentBottom = height.toLong() - paddingBottom
        if (top !in intRange || requestedBottom !in intRange ||
            contentBottom !in intRange
        ) return null
        val bottom = if (requestedBottom == contentBottom)
            height else requestedBottom.toInt()
        return AppleNativeGradientRect(0, top.toInt(), width, bottom)
    }

    fun compare(
        topMasks: List<AppleNativeDrawMask>?,
        bottomMasks: List<AppleNativeDrawMask>?,
        width: Int, height: Int, paddingTop: Int, paddingBottom: Int,
        notGone: Boolean,
    ): AppleNativeMaskDrawRectMetrics {
        val max = AppleNativeMaskGeometryCoverage.MAX_SAMPLED
        val topCount = topMasks?.size?.coerceAtMost(max + 1) ?: 0
        val bottomCount = bottomMasks?.size?.coerceAtMost(max + 1) ?: 0
        // The host's dispatchDraw() does not enter saveLayer at all unless
        // a TOP cache entry exists, even if BOTTOM entries are still present.
        val active = AppleNativeMaskLayerDrawGatePolicy.eligible(
            notGone, width, height, topCount,
        )
        fun incomplete() = AppleNativeMaskDrawRectMetrics(
            topCount, bottomCount, 0, 0, 0, 0, 0, false, active,
        )
        if (!active || topMasks == null || bottomMasks == null ||
            topMasks.size > max || bottomMasks.size > max
        ) return incomplete()

        var clean = 0
        var dirty = 0
        var mismatch = 0
        var empty = 0
        var unresolved = 0
        for (mask in topMasks + bottomMasks) {
            if (mask.dirty) {
                dirty++
                continue
            }
            val expectedRect = expected(
                mask.a, mask.b, width, height, paddingTop, paddingBottom,
            )
            if (expectedRect == null) {
                unresolved++
                continue
            }
            clean++
            if (mask.rect != expectedRect) mismatch++
            if (!mask.rect.hasArea) empty++
        }
        return AppleNativeMaskDrawRectMetrics(
            maskRectTopEntries = topCount,
            maskRectBottomEntries = bottomCount,
            maskRectCleanCompared = clean,
            maskRectDirty = dirty,
            maskRectMismatch = mismatch,
            maskRectEmpty = empty,
            maskRectUnresolved = unresolved,
            maskRectComplete = dirty == 0 && unresolved == 0 &&
                clean == topCount + bottomCount,
            maskLayerActive = active,
        )
    }
}

/** A one-shot local-only copy of Apple's cached gradient state. No colors,
 * stops or actual native rectangle coordinates are exported to IPC. `i`
 * is a controller scalar, not a Paint alpha sampled by dispatchDraw. */
internal data class AppleNativeMaskLayerSnapshot(
    val rect: AppleNativeGradientRect,
    val dirty: Boolean,
    val colors: List<Int>,
    val stops: List<Float>?,
    val shaderPresent: Boolean,
)

internal data class AppleNativeMaskLayerCompositionMetrics(
    val compTopEntries: Int,
    val compBottomEntries: Int,
    val compDrawableRects: Int,
    val compOverlapPairs: Int,
    val compTranslucentRects: Int,
    val compTranslucentPairs: Int,
    val compDirtyEntries: Int,
    val compMissingShaders: Int,
    val compStopAnomalies: Int,
    val compComplete: Boolean,
) {
    fun details(): String = "compTopEntries=$compTopEntries " +
        "compBottomEntries=$compBottomEntries compDrawableRects=$compDrawableRects " +
        "compOverlapPairs=$compOverlapPairs compTranslucentRects=$compTranslucentRects " +
        "compTranslucentPairs=$compTranslucentPairs compDirtyEntries=$compDirtyEntries " +
        "compMissingShaders=$compMissingShaders compStopAnomalies=$compStopAnomalies " +
        "compComplete=${if (compComplete) 1 else 0}"
}

/** SOURCE-SHAPE evidence, not a computation of rendered pixel alpha. A
 * non-opaque color stop might be confined to a different horizontal x
 * range. The same geometric Rect can be drawn with an opaque shader.
 * Two clean DST_IN rectangles might multiply alpha in their strict overlap,
 * but that says nothing about the old video's actual native frame. */
internal object AppleNativeMaskLayerCompositionPolicy {
    const val MAX_GRADIENT_STOPS = 32

    private data class DrawCandidate(
        val rect: AppleNativeGradientRect,
        val hasTranslucentStop: Boolean,
    )

    fun compare(
        topMasks: List<AppleNativeMaskLayerSnapshot>?,
        bottomMasks: List<AppleNativeMaskLayerSnapshot>?,
        notGone: Boolean,
        width: Int,
        height: Int,
    ): AppleNativeMaskLayerCompositionMetrics {
        val limit = AppleNativeMaskGeometryCoverage.MAX_SAMPLED
        val topCount = topMasks?.size?.coerceAtMost(limit + 1) ?: 0
        val bottomCount = bottomMasks?.size?.coerceAtMost(limit + 1) ?: 0
        fun incomplete() = AppleNativeMaskLayerCompositionMetrics(
            topCount, bottomCount, 0, 0, 0, 0, 0, 0, 0, false,
        )
        if (!AppleNativeMaskLayerDrawGatePolicy.eligible(
                notGone, width, height, topCount,
            ) ||
            topMasks == null || bottomMasks == null ||
            topMasks.size > limit || bottomMasks.size > limit
        ) return incomplete()

        val cleanDrawable = ArrayList<DrawCandidate>(topCount + bottomCount)
        var dirty = 0
        var missingShaders = 0
        var stopAnomalies = 0
        for (mask in topMasks + bottomMasks) {
            if (mask.dirty) {
                dirty++
                continue
            }
            if (!mask.shaderPresent) {
                missingShaders++
                continue
            }
            val colors = mask.colors
            val stops = mask.stops
            val badStops = colors.size !in 2..MAX_GRADIENT_STOPS ||
                stops != null && (
                    stops.size != colors.size || stops.size > MAX_GRADIENT_STOPS ||
                        stops.any { !it.isFinite() || it < 0f || it > 1f } ||
                        stops.zipWithNext().any { (a, b) -> a > b }
                    )
            if (badStops) {
                stopAnomalies++
                continue
            }
            AppleNativeMaskViewportPolicy.visibleArea(mask.rect, width, height)
                ?.let { visible ->
                    cleanDrawable += DrawCandidate(
                        visible, colors.any { (it ushr 24) != 255 },
                    )
                }
        }
        var overlapPairs = 0
        var translucentPairs = 0
        for (i in cleanDrawable.indices) {
            val a = cleanDrawable[i]
            for (j in i + 1 until cleanDrawable.size) {
                val b = cleanDrawable[j]
                if (a.rect.left < b.rect.right && b.rect.left < a.rect.right &&
                    a.rect.top < b.rect.bottom && b.rect.top < a.rect.bottom
                ) {
                    overlapPairs++
                    if (a.hasTranslucentStop && b.hasTranslucentStop) translucentPairs++
                }
            }
        }
        return AppleNativeMaskLayerCompositionMetrics(
            compTopEntries = topCount,
            compBottomEntries = bottomCount,
            compDrawableRects = cleanDrawable.size,
            compOverlapPairs = overlapPairs,
            compTranslucentRects = cleanDrawable.count { it.hasTranslucentStop },
            compTranslucentPairs = translucentPairs,
            compDirtyEntries = dirty,
            compMissingShaders = missingShaders,
            compStopAnomalies = stopAnomalies,
            compComplete = dirty == 0 && missingShaders == 0 && stopAnomalies == 0,
        )
    }
}

/** A rectangular DST_IN mask's horizontal edge inside a shaped glyph box is
 * worth investigating for a height-wise cut. The box can contain blank pixels:
 * this is an edge intersection, NOT proof of shader alpha or clipped ink.
 * Count distinct native text cells, not mask overlaps or lyric characters. */
internal object AppleNativeGradientMaskEdgePolicy {
    fun crossingInkCells(
        nativeInk: List<AppleNativeGradientRect>,
        maskRects: List<AppleNativeGradientRect>,
    ): Int = nativeInk.count { ink ->
        ink.hasArea && maskRects.any { mask ->
            mask.hasArea && mask.left < ink.right && ink.left < mask.right &&
                ((mask.top > ink.top && mask.top < ink.bottom) ||
                    (mask.bottom > ink.top && mask.bottom < ink.bottom))
        }
    }

    /** The original top/bottom, never a synthesized viewport-clamped mask
     * boundary, must bisect a *visible part* of a measured source envelope.
     * Shaped/nominal Rects are still geometry proxies, not pixel samples. */
    fun crossingVisibleInkCells(
        nativeInk: List<AppleNativeGradientRect>,
        maskRects: List<AppleNativeGradientRect>,
        hostWidth: Int,
        hostHeight: Int,
    ): Int = nativeInk.count { ink ->
        val visibleInk = AppleNativeMaskViewportPolicy.visibleArea(
            ink, hostWidth, hostHeight,
        ) ?: return@count false
        maskRects.any { mask ->
            val visibleMask = AppleNativeMaskViewportPolicy.visibleArea(
                mask, hostWidth, hostHeight,
            ) ?: return@any false
            visibleMask.left < visibleInk.right && visibleInk.left < visibleMask.right &&
                ((mask.top > visibleInk.top && mask.top < visibleInk.bottom) ||
                    (mask.bottom > visibleInk.top && mask.bottom < visibleInk.bottom))
        }
    }
}

/** Outward-project an already measured shaped glyph box. A float overflow
 * must never become a plausible Int rectangle in a diagnostic. */
internal object AppleNativeGradientInkProjection {
    fun outward(left: Double, top: Double, right: Double, bottom: Double):
        AppleNativeGradientRect? {
        if (!left.isFinite() || !top.isFinite() ||
            !right.isFinite() || !bottom.isFinite() ||
            right <= left || bottom <= top
        ) return null
        val l = floor(left)
        val t = floor(top)
        val r = ceil(right)
        val b = ceil(bottom)
        if (l < Int.MIN_VALUE || t < Int.MIN_VALUE ||
            r > Int.MAX_VALUE || b > Int.MAX_VALUE ||
            l > Int.MAX_VALUE || t > Int.MAX_VALUE ||
            r < Int.MIN_VALUE || b < Int.MIN_VALUE
        ) return null
        return AppleNativeGradientRect(l.toInt(), t.toInt(), r.toInt(), b.toInt())
            .takeIf { it.hasArea }
    }
}

/** A deliberately *nominal* per-visual-line envelope for wrapped native
 * TextViews. Unlike computeDrawingBoundingBox(), the public Layout line
 * bounds can be obtained for each visual line, but they are NOT shaped glyph
 * pixel bounds. This weaker second probe avoids treating the whitespace
 * between two wrapped lines as if it were drawn ink. */
internal object AppleNativeMaskLineEnvelopeProjection {
    fun outward(
        viewLeft: Int, viewTop: Int, paddingLeft: Int, paddingTop: Int,
        dx: Float, dy: Float,
        lineLeft: Float, lineRight: Float, lineTop: Int, lineBottom: Int,
    ): AppleNativeGradientRect? = AppleNativeGradientInkProjection.outward(
        left = viewLeft.toDouble() + paddingLeft + dx + lineLeft,
        top = viewTop.toDouble() + paddingTop + dy + lineTop,
        right = viewLeft.toDouble() + paddingLeft + dx + lineRight,
        bottom = viewTop.toDouble() + paddingTop + dy + lineBottom,
    )
}

/** Bound attempted Layout line reads, not just successful rectangles.
 * Failed/blank line projections must not give later native words another
 * full 24-line allocation inside this one-shot UI-thread diagnostic. */
internal class AppleNativeMaskLineEnvelopeBudget {
    private var attempted = 0

    fun reserve(availableLines: Int): Int {
        val remaining = AppleNativeMaskGeometryCoverage.MAX_SAMPLED - attempted
        val count = availableLines.coerceIn(0, remaining)
        attempted += count
        return count
    }
}

/** A zero edge count can rule out a mask-rectangle crossing only when the
 * *whole* bounded source/mask population supplied usable geometry. */
internal object AppleNativeMaskGeometryCoverage {
    const val MAX_SAMPLED = 24

    fun canMeasureShapedInk(
        sdk: Int,
        lineCount: Int,
        width: Int,
        height: Int,
        layoutPending: Boolean,
    ): Boolean = sdk >= 35 && lineCount == 1 &&
        width > 0 && height > 0 && !layoutPending

    fun isComplete(
        nativeSourceCells: Int,
        measuredSourceCells: Int,
        maskEntries: Int?,
        maskRectCount: Int,
    ): Boolean = nativeSourceCells in 1..MAX_SAMPLED &&
        measuredSourceCells == nativeSourceCells &&
        maskEntries != null && maskEntries in 0..MAX_SAMPLED &&
        maskRectCount == maskEntries
}

/** Complete only as a survey of nominal Layout line rectangles. Even full
 * coverage cannot rule out ink extending beyond the font's line envelope. */
internal object AppleNativeMaskLineEnvelopeCoverage {
    fun isComplete(
        nativeSourceCells: Int,
        allSourceLayoutsKnown: Boolean,
        nativeVisualLines: Long,
        measuredVisualLines: Int,
        maskEntries: Int?,
        maskRectCount: Int,
    ): Boolean = allSourceLayoutsKnown &&
        nativeSourceCells in 1..AppleNativeMaskGeometryCoverage.MAX_SAMPLED &&
        nativeVisualLines in 1L..AppleNativeMaskGeometryCoverage.MAX_SAMPLED.toLong() &&
        measuredVisualLines.toLong() == nativeVisualLines &&
        maskEntries != null &&
        maskEntries in 0..AppleNativeMaskGeometryCoverage.MAX_SAMPLED &&
        maskRectCount == maskEntries
}

internal data class AppleNativeGradientMaskMetrics(
    val nativeCells: Int,
    val injectedReadingRows: Int,
    val hostFlexRows: Int,
    val nativeOnlyFlexRows: Int,
    val readingLines: Int,
    val maxSourceLines: Int,
    val nativeMaskEntries: Int,
    val maskAvailable: Boolean,
    val maskRectCount: Int,
    val maskEdgeInkCells: Int,
    val maskMeasuredCells: Int,
    val maskGeometryComplete: Boolean,
    val maskLineEdgeRows: Int,
    val maskLineGeometryComplete: Boolean,
) {
    fun details(): String = "nativeCells=$nativeCells " +
        "injectedReadingRows=$injectedReadingRows " +
        "hostFlexRows=$hostFlexRows " +
        "nativeOnlyFlexRows=$nativeOnlyFlexRows " +
        "readingLines=$readingLines maxSourceLines=$maxSourceLines " +
        "nativeMaskEntries=$nativeMaskEntries " +
        "maskAvailable=${if (maskAvailable) 1 else 0} " +
        "maskRectCount=$maskRectCount maskEdgeInkCells=$maskEdgeInkCells " +
        "maskMeasuredCells=$maskMeasuredCells " +
        "maskGeometryComplete=${if (maskGeometryComplete) 1 else 0} " +
        "maskLineEdgeRows=$maskLineEdgeRows " +
        "maskLineGeometryComplete=${if (maskLineGeometryComplete) 1 else 0}"
}
