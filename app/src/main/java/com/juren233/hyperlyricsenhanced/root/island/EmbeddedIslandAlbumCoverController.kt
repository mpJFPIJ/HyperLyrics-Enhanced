/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import com.juren233.hyperlyricsenhanced.BuildConfig
import com.juren233.hyperlyricsenhanced.root.utils.HookLogger
import com.juren233.hyperlyricsenhanced.root.utils.RuntimeResourceCleanup
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal data class EmbeddedIslandArtwork(
    val bitmap: Bitmap,
    val owned: Boolean,
    val fingerprint: Int,
)

internal object EmbeddedIslandAlbumCoverController {
    private const val TAG = "EmbeddedIslandAlbumCover"
    private const val VIEW_TAG = "hyperlyricsenhanced.embedded_album_cover"
    private const val FALLBACK_ICON_DP = 24f
    // 与 PlaybackSmoothingPolicy.INACTIVE_ANCHOR_GRACE_MS 同源：缓冲期部分 app
    // （Apple Music）向 MediaSession 上报暂停，不能立刻按暂停态隐藏右侧模糊。
    private const val BUFFERING_BLUR_GRACE_MS = 8_000L

    private data class SmallState(
        // The installed child points strongly back to its FrameLayout parent.
        // A strong child value would therefore pin WeakHashMap's host key.
        val coverRef: WeakReference<EmbeddedIslandAlbumCoverView>,
        var source: WeakReference<ImageView>? = null,
        var fingerprint: Int = Int.MIN_VALUE,
        var retirementPending: Boolean = false,
        @Volatile var installationInProgress: Boolean = false,
    )

    private data class BigState(
        val originalBackground: Drawable?,
        val cover: EmbeddedIslandAlbumCoverDrawable,
        var source: WeakReference<ImageView>? = null,
        var fingerprint: Int,
        var retirementPending: Boolean = false,
        @Volatile var installationInProgress: Boolean = false,
    )

    private val smallStates = WeakHashMap<FrameLayout, SmallState>()
    private val bigStates = WeakHashMap<View, BigState>()
    private val originalVisibility = WeakHashMap<ImageView, Int>()
    private val backgroundDiagnosticListeners = WeakHashMap<View, OwnershipDiagnostic>()

    /** 持有注册时的 observer 引用：宿主离屏后 target.viewTreeObserver 是浮空实例，用它摘除会静默失败。 */
    private class OwnershipDiagnostic(
        val listener: ViewTreeObserver.OnPreDrawListener,
        private val registeredObserver: ViewTreeObserver,
    ) {
        fun detach() {
            runCatching { registeredObserver.removeOnPreDrawListener(listener) }
        }
    }

    /** An observer lives in a WeakHashMap keyed by its target: its callback
     * cannot strongly retain the target, its source or an ancestor host. */
    private class DiagnosticOwners(
        target: View,
        source: ImageView,
        host: ViewGroup,
        expected: EmbeddedIslandAlbumCoverDrawable,
    ) {
        val target = WeakReference(target)
        val source = WeakReference(source)
        val host = WeakReference(host)
        val expected = WeakReference(expected)
    }
    @Volatile
    private var playbackActive = true
    private var inactiveSinceMs = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bufferingGraceExpiry = Runnable { invalidateAllCovers() }

    fun setPlaybackActive(active: Boolean) {
        if (playbackActive == active) {
            // 重复暂停不能续期：有些 provider 暂停期间会周期性重发 false，续期会让
            // 真正暂停时右侧模糊永远不隐藏。只为“尚未开始计时”的暂停补一次。
            if (!active && inactiveSinceMs == 0L) restartBufferingGrace()
            return
        }
        playbackActive = active
        mainHandler.removeCallbacks(bufferingGraceExpiry)
        if (active) {
            inactiveSinceMs = 0L
        } else {
            restartBufferingGrace()
        }
        invalidateAllCovers()
    }

    private fun restartBufferingGrace() {
        inactiveSinceMs = SystemClock.elapsedRealtime()
        mainHandler.removeCallbacks(bufferingGraceExpiry)
        // 宽限期结束后重绘一次，让真正持续暂停的收起态再隐藏模糊。
        mainHandler.postDelayed(bufferingGraceExpiry, BUFFERING_BLUR_GRACE_MS)
        if (BuildConfig.DEBUG) {
            HookLogger.d(
                TAG,
                "封面进入缓冲宽限: playbackActive=$playbackActive, " +
                    "graceMs=$BUFFERING_BLUR_GRACE_MS",
            )
        }
    }

    fun isPlaybackActive(): Boolean = playbackActive

    /** 刚转入非播放态：仍处于缓冲假暂停窗口，模糊按播放态处理。 */
    fun isBufferingGraceActive(): Boolean =
        !playbackActive && inactiveSinceMs > 0L &&
            SystemClock.elapsedRealtime() - inactiveSinceMs < BUFFERING_BLUR_GRACE_MS

    internal fun bufferingGraceAgeMs(): Long =
        if (inactiveSinceMs > 0L) SystemClock.elapsedRealtime() - inactiveSinceMs else -1L

    private fun invalidateAllCovers() {
        val smallViews = synchronized(smallStates) {
            smallStates.values.mapNotNull { it.coverRef.get() }
        }
        val bigViews = synchronized(bigStates) { bigStates.keys.toList() }
        val retirement = RuntimeResourceCleanup()
        smallViews.forEach { view ->
            retirement.attempt("embedded small cover invalidate") { view.invalidate() }
        }
        bigViews.forEach { view ->
            retirement.attempt("embedded big cover invalidate") { view.invalidate() }
        }
        retirement.failureOrNull()?.let { failure ->
            // This is also an 8-second Handler callback; log best-effort rather
            // than crashing the host's main queue after attempting every View.
            runCatching { HookLogger.w(TAG, "嵌入封面刷新失败", failure) }
        }
    }

    fun apply(host: ViewGroup, source: ImageView, smallIsland: Boolean): Boolean {
        val artwork = artworkFrom(source) ?: return false
        val applied = if (smallIsland) {
            applySmall(host, source, artwork)
        } else {
            applyBig(host, source, artwork)
        }
        if (!applied) {
            if (artwork.owned && !artwork.bitmap.isRecycled) artwork.bitmap.recycle()
            return false
        }

        try {
            synchronized(originalVisibility) {
                originalVisibility.putIfAbsent(source, source.visibility)
            }
            source.visibility = View.INVISIBLE
        } finally { reconcileUnusedSourceVisibility(source) }
        return true
    }

    fun restoreForSource(source: ImageView) {
        val retirement = RuntimeResourceCleanup()
        releaseMatchingCoverStates(
            retirement,
            matchesSmall = { _, state -> state.source?.get() === source },
            matchesBig = { _, state -> state.source?.get() === source },
        )
        retirement.attempt("embedded source visibility") { restoreSourceVisibilityIfUnowned(source) }
        retirement.throwIfFailed()
    }

    fun cleanup() {
        val retirement = RuntimeResourceCleanup()
        releaseMatchingCoverStates(
            retirement,
            matchesSmall = { _, _ -> true },
            matchesBig = { _, _ -> true },
        )
        retirement.attempt("embedded diagnostics") {
            synchronized(backgroundDiagnosticListeners) {
                backgroundDiagnosticListeners.values.forEach { it.detach() }
                backgroundDiagnosticListeners.clear()
            }
        }
        val visibilityOwners = synchronized(originalVisibility) { originalVisibility.keys.toList() }
        visibilityOwners.forEach { view ->
            retirement.attempt("embedded source visibility") {
                restoreSourceVisibilityIfUnowned(view)
            }
        }
        retirement.attempt("embedded buffering grace timer") {
            mainHandler.removeCallbacks(bufferingGraceExpiry)
        }
        inactiveSinceMs = 0L
        playbackActive = true
        retirement.throwIfFailed()
    }

    private fun hasCoverForSource(source: ImageView): Boolean {
        val smallOwners = synchronized(smallStates) {
            smallStates.entries.filter { (_, state) -> state.source?.get() === source }
                .map { (frame, state) -> frame to state }
        }
        smallOwners.forEach { (frame, state) ->
            // An in-flight addView can still attach after a reentrant callback.
            if (state.installationInProgress) return true
            val cover = state.coverRef.get() ?: return@forEach
            val parent = try { cover.parent } catch (_: Throwable) { return true }
            if (parent === frame) return true
        }
        val bigOwners = synchronized(bigStates) {
            bigStates.entries.filter { (_, state) -> state.source?.get() === source }
                .map { (target, state) -> target to state }
        }
        bigOwners.forEach { (target, state) ->
            if (state.installationInProgress) return true
            val installed = try { target.background === state.cover } catch (_: Throwable) {
                return true
            }
            if (installed) return true
        }
        // Failed bitmap disposal may retain a weak state after its visual
        // cover is already detached. That state still needs release retry,
        // but must not keep the native source icon hidden indefinitely.
        return false
    }

    private fun restoreSourceVisibilityIfUnowned(source: ImageView) {
        synchronized(originalVisibility) {
            val visibility = originalVisibility[source] ?: return
            // Native detach can reenter apply() and install a fresh owner for
            // the same source. Do not reveal that owner's hidden native icon.
            if (hasCoverForSource(source)) return
            source.visibility = visibility
            if (!hasCoverForSource(source)) originalVisibility.remove(source)
        }
    }

    private fun reconcileUnusedSourceVisibility(activeSource: ImageView) {
        val oldSources = synchronized(originalVisibility) {
            originalVisibility.keys.filter { it !== activeSource }.toList()
        }
        val retirement = RuntimeResourceCleanup()
        oldSources.forEach { oldSource ->
            retirement.attempt("embedded previous source visibility") {
                restoreSourceVisibilityIfUnowned(oldSource)
            }
        }
        // Hiding the new icon can reenter native removal before its setter
        // returns. Recheck it too: normal live ownership leaves it hidden.
        retirement.attempt("embedded current source visibility") {
            restoreSourceVisibilityIfUnowned(activeSource)
        }
        retirement.failureOrNull()?.let { failure ->
            // A native setter may fail while restoring a former icon; retain
            // that weak snapshot for the next reconciliation and continue.
            runCatching { HookLogger.w(TAG, "嵌入封面旧图标可见性恢复失败", failure) }
        }
    }

    private fun releaseMatchingCoverStates(
        retirement: RuntimeResourceCleanup,
        matchesSmall: (FrameLayout, SmallState) -> Boolean,
        matchesBig: (View, BigState) -> Boolean,
    ) {
        val smallOwners = synchronized(smallStates) {
            smallStates.entries.filter { (frame, state) -> matchesSmall(frame, state) }
                .map { (frame, state) -> frame to state }
        }
        // Snapshot both owner groups before a native removeView/background setter
        // can reenter apply() and register a brand-new cover in either map.
        val bigOwners = synchronized(bigStates) {
            bigStates.entries.filter { (target, state) -> matchesBig(target, state) }
                .map { (target, state) -> target to state }
        }
        smallOwners.forEach { (frame, state) ->
            retirement.attempt("embedded small cover") { retireSmallState(frame, state) }
        }
        bigOwners.forEach { (target, state) ->
            retirement.attempt("embedded big cover") { retireBigState(target, state) }
        }
    }

    private fun retireSmallState(frame: FrameLayout, state: SmallState) {
        synchronized(smallStates) {
            state.retirementPending = true
            check(!state.installationInProgress) {
                "Embedded small child installation still in progress"
            }
        }
        state.coverRef.get()?.let { cover ->
            check(cover.parent == null || cover.parent === frame) {
                "Embedded small cover reparented before release"
            }
            if (cover.parent === frame) frame.removeView(cover)
            check(cover.parent == null) { "Embedded small cover still attached after removal" }
            // Never recycle a bitmap still drawable by a native parent.
            cover.release()
        }
        synchronized(smallStates) {
            if (smallStates[frame] === state) smallStates.remove(frame)
        }
    }

    private fun retireBigState(target: View, state: BigState) {
        // A later bitmap recycle can fail after the main image was recycled.
        // Such a retained record must never be reattached as a live drawable.
        synchronized(bigStates) {
            state.retirementPending = true
            check(!state.installationInProgress) {
                "Embedded big background installation still in progress"
            }
        }
        if (target.background === state.cover) {
            target.background = state.originalBackground
        }
        check(target.background !== state.cover) {
            "Embedded big cover still installed after background restoration"
        }
        state.cover.release()
        synchronized(bigStates) {
            if (bigStates[target] === state) bigStates.remove(target)
        }
    }

    /** The new bitmap is not owned by any cover until the old host is retired. */
    private fun retireBeforeArtworkTransfer(
        source: ImageView,
        keepSmall: FrameLayout?,
        keepBig: View?,
        artwork: EmbeddedIslandArtwork,
    ) {
        try {
            removeOtherStatesForSource(source, keepSmall, keepBig)
        } catch (failure: Throwable) {
            discardUntransferredArtwork(artwork, failure)
        }
    }

    private fun discardUntransferredArtwork(
        artwork: EmbeddedIslandArtwork,
        failure: Throwable,
    ): Nothing {
        if (artwork.owned && !artwork.bitmap.isRecycled) {
            try {
                artwork.bitmap.recycle()
            } catch (recycleFailure: Throwable) {
                if (recycleFailure !== failure) failure.addSuppressed(recycleFailure)
            }
        }
        throw failure
    }

    private fun ensureCurrentBigOwner(
        target: View,
        state: BigState,
        created: Boolean,
        artwork: EmbeddedIslandArtwork,
    ) {
        val stillOwned = synchronized(bigStates) {
            bigStates[target] === state && !state.retirementPending
        }
        if (!stillOwned) {
            val failure = IllegalStateException("Embedded big cover retired during native callback")
            if (!created) discardUntransferredArtwork(artwork, failure)
            throw failure
        }
    }

    private fun ensureCurrentSmallOwner(
        frame: FrameLayout,
        state: SmallState,
        cover: EmbeddedIslandAlbumCoverView,
        artwork: EmbeddedIslandArtwork,
    ) {
        val stillOwned = synchronized(smallStates) {
            smallStates[frame] === state && !state.retirementPending && cover.parent === frame
        }
        if (!stillOwned) {
            discardUntransferredArtwork(
                artwork,
                IllegalStateException("Embedded small child retired during native addView")
            )
        }
    }

    private fun applySmall(
        host: ViewGroup,
        source: ImageView,
        artwork: EmbeddedIslandArtwork,
    ): Boolean {
        val frame = host as? FrameLayout ?: return false
        retireBeforeArtworkTransfer(source, keepSmall = frame, keepBig = null, artwork)
        synchronized(smallStates) {
            smallStates[frame]?.takeIf {
                it.retirementPending || it.installationInProgress || it.coverRef.get()?.parent !== frame
            }
        }?.let { stale ->
            try {
                retireSmallState(frame, stale)
            } catch (failure: Throwable) {
                discardUntransferredArtwork(artwork, failure)
            }
        }
        val (state, cover, created) = try {
            synchronized(smallStates) {
                val previous = smallStates[frame]
                val installedCover = previous?.let { existing ->
                    existing.coverRef.get()?.takeIf { candidate ->
                        !existing.retirementPending && !existing.installationInProgress &&
                            candidate.parent === frame
                    }
                }
                if (previous != null && installedCover != null) {
                    Triple(previous, installedCover, false)
                } else {
                    // A stale record must be retired safely before a new child is
                    // installed; never recycle a View adopted by another parent.
                    check(previous == null) { "Unretired embedded small cover during apply" }
                    val cover = EmbeddedIslandAlbumCoverView(frame.context).apply {
                        tag = VIEW_TAG
                        isClickable = false
                        isFocusable = false
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }
                    val created = SmallState(
                        coverRef = WeakReference(cover),
                        source = WeakReference(source),
                        installationInProgress = true,
                    )
                    smallStates[frame] = created
                    Triple(created, cover, true)
                }
            }
        } catch (failure: Throwable) {
            discardUntransferredArtwork(artwork, failure)
        }
        if (created) {
            try {
                frame.addView(
                    cover,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            } catch (failure: Throwable) {
                discardUntransferredArtwork(artwork, failure)
            } finally {
                synchronized(smallStates) { state.installationInProgress = false }
            }
        }
        ensureCurrentSmallOwner(frame, state, cover, artwork)
        state.source = WeakReference(source)
        if (state.fingerprint != artwork.fingerprint) {
            transferArtworkOrDiscardIfUnadopted(
                transfer = { cover.updateArtwork(artwork) },
                adopted = { cover.hasAdoptedArtwork(artwork) },
                discard = { if (artwork.owned && !artwork.bitmap.isRecycled) artwork.bitmap.recycle() },
            )
            state.fingerprint = artwork.fingerprint
        } else if (artwork.owned && !artwork.bitmap.isRecycled) {
            artwork.bitmap.recycle()
        }
        if (frame.indexOfChild(cover) != frame.childCount - 1) {
            cover.bringToFront()
        }
        logSmallState(frame, cover, source, artwork)
        return true
    }

    private fun applyBig(
        host: ViewGroup,
        source: ImageView,
        artwork: EmbeddedIslandArtwork,
    ): Boolean {
        val target = findAreaLeft(host) ?: return false
        retireBeforeArtworkTransfer(source, keepSmall = null, keepBig = target, artwork)
        // A failed previous teardown may have recycled the old main image but
        // failed to release a transition texture. Retry that release before
        // installing any drawable; fail closed if it is still incomplete.
        synchronized(bigStates) { bigStates[target]?.takeIf { it.retirementPending } }
            ?.let { retiring ->
                try {
                    retireBigState(target, retiring)
                } catch (failure: Throwable) {
                    discardUntransferredArtwork(artwork, failure)
                }
            }
        var created = false
        val state = synchronized(bigStates) {
            bigStates[target] ?: run {
                created = true
                val original = try {
                    target.background
                } catch (failure: Throwable) {
                    discardUntransferredArtwork(artwork, failure)
                }
                val cover = try {
                    EmbeddedIslandAlbumCoverDrawable(
                        originalBackground = original,
                        artwork = artwork,
                        density = target.resources.displayMetrics.density,
                    )
                } catch (failure: Throwable) {
                    discardUntransferredArtwork(artwork, failure)
                }
                // Native background assignment may succeed and still throw.
                // Register the owner first, including its source, so either
                // a same-source switch or terminal cleanup can retire it.
                val state = BigState(
                    originalBackground = original,
                    cover = cover,
                    source = WeakReference(source),
                    fingerprint = artwork.fingerprint,
                )
                bigStates[target] = state
                state
            }
        }
        ensureCurrentBigOwner(target, state, created, artwork)
        val needsBind = try {
            state.cover !== target.background
        } catch (failure: Throwable) {
            if (!created) discardUntransferredArtwork(artwork, failure)
            throw failure
        }
        if (needsBind) {
            // An OEM background setter may call the source retirement hook
            // before assigning its Drawable. Never recycle that in-flight
            // bitmap; fail closed and retain ownership for a later retry.
            val acquired = synchronized(bigStates) {
                if (bigStates[target] !== state || state.retirementPending) false
                else {
                    state.installationInProgress = true
                    true
                }
            }
            if (!acquired) {
                val failure = IllegalStateException("Embedded big cover retired before native bind")
                if (!created) discardUntransferredArtwork(artwork, failure)
                throw failure
            }
            try {
                target.background = state.cover
            } catch (failure: Throwable) {
                if (!created) discardUntransferredArtwork(artwork, failure)
                throw failure
            } finally {
                synchronized(bigStates) { state.installationInProgress = false }
            }
        }
        ensureCurrentBigOwner(target, state, created, artwork)
        state.source = WeakReference(source)
        try {
            monitorBackgroundOwnership(target, state.cover, source, host)
        } catch (failure: Throwable) {
            if (!created) discardUntransferredArtwork(artwork, failure)
            throw failure
        }
        ensureCurrentBigOwner(target, state, created, artwork)
        if (!created && state.fingerprint != artwork.fingerprint) {
            transferArtworkOrDiscardIfUnadopted(
                transfer = { state.cover.updateArtwork(artwork) },
                adopted = { state.cover.hasAdoptedArtwork(artwork) },
                discard = { if (artwork.owned && !artwork.bitmap.isRecycled) artwork.bitmap.recycle() },
            )
            state.fingerprint = artwork.fingerprint
        } else if (!created && artwork.owned && !artwork.bitmap.isRecycled) {
            artwork.bitmap.recycle()
        }
        val stableHeight = target.height.takeIf { it > 0 }
            ?: target.measuredHeight.takeIf { it > 0 }
            ?: host.height.takeIf { it > 0 }
        stableHeight?.let(state.cover::prewarmTransitionCache)
        if (BuildConfig.DEBUG) {
            val location = IntArray(2).also(target::getLocationInWindow)
            HookLogger.i(
                TAG,
                "大岛封面背景诊断: host=${resourceName(host) ?: host.javaClass.simpleName}, " +
                    "hostClass=${host.javaClass.name}, hostSize=${host.width}x${host.height}, " +
                    "target=${resourceName(target) ?: target.javaClass.simpleName}, " +
                    "targetClass=${target.javaClass.name}, targetSize=${target.width}x${target.height}, " +
                    "targetLocation=${location[0]},${location[1]}, " +
                    "source=${System.identityHashCode(source)}, drawable=${source.drawable?.javaClass?.simpleName}, " +
                    "bitmap=${artwork.bitmap.width}x${artwork.bitmap.height}, " +
                    "fingerprint=${artwork.fingerprint.toUInt().toString(16)}",
            )
        }
        return true
    }

    private fun monitorBackgroundOwnership(
        target: View,
        expected: EmbeddedIslandAlbumCoverDrawable,
        source: ImageView,
        host: ViewGroup,
    ) {
        if (!BuildConfig.DEBUG) return
        synchronized(backgroundDiagnosticListeners) {
            backgroundDiagnosticListeners.remove(target)?.let { old ->
                old.detach()
            }
            // 宿主已离屏时不再注册：多 App 轮流切换会累积失效 fake/real 宿主，
            // 为它们注册诊断只会把监听器越挂越多（2026-09-29 真机：≥10 个宿主同时泵）。
            if (!target.isAttachedToWindow) return
            var frames = 0
            lateinit var listener: ViewTreeObserver.OnPreDrawListener
            // 注册时保存 observer 引用：宿主离屏后 target.viewTreeObserver 返回新建的
            // 浮空实例（isAlive=false），用它摘除会静默失败——监听器永久滞留在窗口
            // 共享 observer 上，每帧回调并重复打退出日志，还把死宿主视图树钉死无法
            // 回收（真机：死宿主泵到 frame=24872、lastDrawAgeMs≈48min）。摘除必须用
            // 注册时的那个 observer。
            val registeredObserver = target.viewTreeObserver
            val owners = DiagnosticOwners(target, source, host, expected)
            listener = ViewTreeObserver.OnPreDrawListener {
                val target = owners.target.get()
                val host = owners.host.get()
                val source = owners.source.get()
                val expected = owners.expected.get()
                if (target == null || host == null || source == null || expected == null) {
                    runCatching { registeredObserver.removeOnPreDrawListener(listener) }
                    target?.let { liveTarget ->
                        synchronized(backgroundDiagnosticListeners) {
                            if (backgroundDiagnosticListeners[liveTarget]?.listener === listener) {
                                backgroundDiagnosticListeners.remove(liveTarget)
                            }
                        }
                    }
                    return@OnPreDrawListener true
                }
                frames += 1
                val current = target.background
                val replaced = current !== expected
                if (frames == 1 || frames == 60 || frames == 120 || frames == 240) {
                    HookLogger.i(
                        TAG,
                        "大岛背景可见性采样: frame=$frames, " +
                            "host=${resourceName(host) ?: host.javaClass.simpleName}@" +
                            System.identityHashCode(host) +
                            ", target=${resourceName(target) ?: target.javaClass.simpleName}@" +
                            System.identityHashCode(target) +
                            ", drawableState=${expected.diagnosticState()}, " +
                            "targetForeground=${drawableDiagnostic(target.foreground)}, " +
                            "sourceState=${imageDrawableDiagnostic(source)}, " +
                            "descendants=${viewDescendantDiagnostic(target)}",
                    )
                }
                if (replaced || frames >= 240 || !target.isAttachedToWindow) {
                    runCatching { registeredObserver.removeOnPreDrawListener(listener) }
                    target.viewTreeObserver
                        .takeIf { it.isAlive && it !== registeredObserver }
                        ?.removeOnPreDrawListener(listener)
                    synchronized(backgroundDiagnosticListeners) {
                        if (backgroundDiagnosticListeners[target]?.listener === listener) {
                            backgroundDiagnosticListeners.remove(target)
                        }
                    }
                    HookLogger.i(
                        TAG,
                        "大岛背景所有权诊断: result=${if (replaced) "replaced" else "stable"}, " +
                            "frame=$frames, host=${resourceName(host) ?: host.javaClass.simpleName}@" +
                            System.identityHashCode(host) +
                            ", target=${resourceName(target) ?: target.javaClass.simpleName}@" +
                            System.identityHashCode(target) +
                            ", attached=${target.isAttachedToWindow}, size=${target.width}x${target.height}, " +
                            "expected=${expected.javaClass.name}, actual=${current?.javaClass?.name}, " +
                            "drawableAlpha=${expected.diagnosticAlpha()}, " +
                            "drawableState=${expected.diagnosticState()}, " +
                            "targetVisibility=${target.visibility}, targetAlpha=${target.alpha}, " +
                            "hostVisibility=${host.visibility}, hostAlpha=${host.alpha}, " +
                            "ancestors=${viewAncestorDiagnostic(target)}, " +
                            "source=${System.identityHashCode(source)}, visibility=${source.visibility}, " +
                            "drawable=${source.drawable?.javaClass?.name}, " +
                            "sourceState=${imageDrawableDiagnostic(source)}, " +
                            "targetForeground=${drawableDiagnostic(target.foreground)}, " +
                            "descendants=${viewDescendantDiagnostic(target)}",
                    )
                }
                true
            }
            backgroundDiagnosticListeners[target] = OwnershipDiagnostic(listener, registeredObserver)
            registeredObserver.takeIf { it.isAlive }?.addOnPreDrawListener(listener)
        }
    }

    private fun viewAncestorDiagnostic(view: View): String {
        val parts = ArrayList<String>()
        var current: View? = view
        var depth = 0
        while (current != null && depth < 8) {
            val location = IntArray(2)
            current.getLocationInWindow(location)
            parts += "${resourceName(current) ?: current.javaClass.simpleName}@" +
                "${System.identityHashCode(current)}:" +
                "v=${current.visibility},a=${current.alpha},s=${current.width}x${current.height}," +
                "xy=${location[0]},${location[1]}"
            current = current.parent as? View
            depth += 1
        }
        return parts.joinToString(">")
    }

    private fun viewDescendantDiagnostic(root: View): String {
        val parts = ArrayList<String>()
        fun visit(view: View, depth: Int) {
            if (parts.size >= 32 || depth > 5) return
            val location = IntArray(2)
            view.getLocationInWindow(location)
            parts += "${resourceName(view) ?: view.javaClass.simpleName}@" +
                "${System.identityHashCode(view)}:" +
                "d=$depth,v=${view.visibility},wv=${view.windowVisibility},shown=${view.isShown}," +
                "a=${view.alpha},opaque=${view.isOpaque},z=${view.z}," +
                "s=${view.width}x${view.height},xy=${location[0]},${location[1]}," +
                "bg=${drawableDiagnostic(view.background)},fg=${drawableDiagnostic(view.foreground)}"
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    visit(view.getChildAt(index), depth + 1)
                    if (parts.size >= 32) break
                }
            }
        }
        visit(root, 0)
        return parts.joinToString(">")
    }

    private fun imageDrawableDiagnostic(view: ImageView): String {
        val drawable = view.drawable
        val bitmapState = (drawable as? BitmapDrawable)?.bitmap?.let(::bitmapDiagnostic)
        return "view=${System.identityHashCode(view)},drawable=${drawableDiagnostic(drawable)}," +
            "bitmap=$bitmapState"
    }

    private fun drawableDiagnostic(drawable: Drawable?): String {
        drawable ?: return "null"
        val color = (drawable as? ColorDrawable)?.color?.toUInt()?.toString(16)
        return "${drawable.javaClass.simpleName}@${System.identityHashCode(drawable)}:" +
            "a=${drawable.alpha}" + (color?.let { ",color=$it" } ?: "")
    }

    private fun findAreaLeft(host: ViewGroup): View? {
        return findViewByNames(host, "area_left", "fake_area_left")
    }

    private fun removeOtherStatesForSource(
        source: ImageView,
        keepSmall: FrameLayout?,
        keepBig: View?,
    ) {
        val retirement = RuntimeResourceCleanup()
        releaseMatchingCoverStates(
            retirement,
            matchesSmall = { frame, state ->
                frame !== keepSmall && state.source?.get() === source
            },
            matchesBig = { target, state ->
                target !== keepBig && state.source?.get() === source
            },
        )
        retirement.throwIfFailed()
    }

    private fun findViewByNames(root: ViewGroup, vararg names: String): View? {
        names.forEach { name ->
            if (resourceName(root) == name) return root
            IslandViewHelper.findViewByName(root, name)?.let { return it }
        }
        for (index in 0 until root.childCount) {
            val child = root.getChildAt(index)
            if (resourceName(child) in names) return child
        }
        return null
    }

    private fun logSmallState(
        frame: FrameLayout,
        cover: EmbeddedIslandAlbumCoverView,
        source: ImageView,
        artwork: EmbeddedIslandArtwork,
    ) {
        if (!BuildConfig.DEBUG) return
        HookLogger.i(
            TAG,
            "小岛封面嵌入诊断: host=${resourceName(frame) ?: frame.javaClass.simpleName}, " +
                "hostSize=${frame.width}x${frame.height}, " +
                "source=${System.identityHashCode(source)}, sourceSize=${source.width}x${source.height}, " +
                "bitmap=${artwork.bitmap.width}x${artwork.bitmap.height}, " +
                "index=${frame.indexOfChild(cover)}, children=${frame.childCount}",
        )
    }

    private fun artworkFrom(source: ImageView): EmbeddedIslandArtwork? {
        val drawable = source.drawable ?: return null
        if (drawable is BitmapDrawable) {
            val bitmap = drawable.bitmap ?: return null
            if (!bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
                return EmbeddedIslandArtwork(
                    bitmap = bitmap,
                    owned = false,
                    fingerprint = artworkFingerprint(bitmap),
                )
            }
        }

        val density = source.resources.displayMetrics.density
        val sourceWidth = drawable.intrinsicWidth.takeIf { it > 0 }
            ?: source.width.takeIf { it > 0 }
            ?: (FALLBACK_ICON_DP * density).roundToInt()
        val sourceHeight = drawable.intrinsicHeight.takeIf { it > 0 }
            ?: source.height.takeIf { it > 0 }
            ?: (FALLBACK_ICON_DP * density).roundToInt()
        if (sourceWidth <= 0 || sourceHeight <= 0) return null
        val scale = min(1f, 512f / max(sourceWidth, sourceHeight).toFloat())
        val width = (sourceWidth * scale).roundToInt().coerceAtLeast(1)
        val height = (sourceHeight * scale).roundToInt().coerceAtLeast(1)
        // A native Drawable can throw while exposing its bounds. Do this
        // before allocating the temporary owned Bitmap so no allocation is lost.
        val oldBounds = runCatching { Rect(drawable.bounds) }.getOrNull() ?: return null
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return captureRestoringSource(
            capture = {
                drawable.setBounds(0, 0, width, height)
                drawable.draw(Canvas(bitmap))
                EmbeddedIslandArtwork(
                    bitmap = bitmap,
                    owned = true,
                    fingerprint = artworkFingerprint(bitmap),
                )
            },
            restore = { drawable.bounds = oldBounds },
            discard = { if (!bitmap.isRecycled) bitmap.recycle() },
            reportCleanupFailure = { failure ->
                HookLogger.w(TAG, "嵌入封面临时位图/源边界恢复失败", failure)
            },
        )
    }

    private fun artworkFingerprint(bitmap: Bitmap): Int {
        var hash = 31 * bitmap.width + bitmap.height
        return runCatching {
            val columns = minOf(bitmap.width, 3)
            val rows = minOf(bitmap.height, 3)
            repeat(rows) { row ->
                val y = if (rows == 1) 0 else row * (bitmap.height - 1) / (rows - 1)
                repeat(columns) { column ->
                    val x = if (columns == 1) 0 else column * (bitmap.width - 1) / (columns - 1)
                    hash = 31 * hash + bitmap.getPixel(x, y)
                }
            }
            hash
        }.getOrElse {
            31 * hash + bitmap.generationId
        }
    }

}

internal fun drawCenterCrop(canvas: Canvas, source: Bitmap, target: RectF, paint: Paint) {
    val scale = max(target.width() / source.width, target.height() / source.height)
    val drawWidth = source.width * scale
    val drawHeight = source.height * scale
    val left = target.centerX() - drawWidth / 2f
    val top = target.centerY() - drawHeight / 2f
    canvas.drawBitmap(source, null, RectF(left, top, left + drawWidth, top + drawHeight), paint)
}

internal fun bitmapDiagnostic(bitmap: Bitmap?): String {
    bitmap ?: return "null"
    if (bitmap.isRecycled) return "recycled@${System.identityHashCode(bitmap)}"
    return "${bitmap.width}x${bitmap.height}@${System.identityHashCode(bitmap)}:" +
        "config=${bitmap.config},gen=${bitmap.generationId},alpha=${bitmap.hasAlpha()}"
}

internal fun findDescendantByResourceName(root: View, name: String): View? {
    if (resourceName(root) == name) return root
    val group = root as? ViewGroup ?: return null
    for (index in 0 until group.childCount) {
        findDescendantByResourceName(group.getChildAt(index), name)?.let { return it }
    }
    return null
}

internal fun blendArgbColors(from: Int, to: Int, fraction: Float): Int {
    val progress = fraction.coerceIn(0f, 1f)
    fun blend(start: Int, end: Int): Int =
        (start + (end - start) * progress).roundToInt().coerceIn(0, 255)
    return Color.argb(
        blend(Color.alpha(from), Color.alpha(to)),
        blend(Color.red(from), Color.red(to)),
        blend(Color.green(from), Color.green(to)),
        blend(Color.blue(from), Color.blue(to)),
    )
}

internal fun blurArgbPixelsInPlace(
    pixels: IntArray,
    width: Int,
    height: Int,
    radiusX: Int,
    radiusY: Int,
) {
    if (pixels.isEmpty() || width <= 0 || height <= 0) return
    val horizontal = IntArray(pixels.size)
    boxBlurHorizontal(pixels, horizontal, width, height, radiusX.coerceAtLeast(0))
    boxBlurVertical(horizontal, pixels, width, height, radiusY.coerceAtLeast(0))
}

private fun boxBlurHorizontal(
    source: IntArray,
    destination: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    if (radius == 0) {
        source.copyInto(destination)
        return
    }
    val alpha = IntArray(width + 1)
    val red = IntArray(width + 1)
    val green = IntArray(width + 1)
    val blue = IntArray(width + 1)
    for (y in 0 until height) {
        alpha[0] = 0
        red[0] = 0
        green[0] = 0
        blue[0] = 0
        for (x in 0 until width) {
            val color = source[y * width + x]
            alpha[x + 1] = alpha[x] + Color.alpha(color)
            red[x + 1] = red[x] + Color.red(color)
            green[x + 1] = green[x] + Color.green(color)
            blue[x + 1] = blue[x] + Color.blue(color)
        }
        for (x in 0 until width) {
            val start = (x - radius).coerceAtLeast(0)
            val end = (x + radius).coerceAtMost(width - 1)
            val count = end - start + 1
            destination[y * width + x] = Color.argb(
                (alpha[end + 1] - alpha[start] + count / 2) / count,
                (red[end + 1] - red[start] + count / 2) / count,
                (green[end + 1] - green[start] + count / 2) / count,
                (blue[end + 1] - blue[start] + count / 2) / count,
            )
        }
    }
}

private fun boxBlurVertical(
    source: IntArray,
    destination: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    if (radius == 0) {
        source.copyInto(destination)
        return
    }
    val alpha = IntArray(height + 1)
    val red = IntArray(height + 1)
    val green = IntArray(height + 1)
    val blue = IntArray(height + 1)
    for (x in 0 until width) {
        alpha[0] = 0
        red[0] = 0
        green[0] = 0
        blue[0] = 0
        for (y in 0 until height) {
            val color = source[y * width + x]
            alpha[y + 1] = alpha[y] + Color.alpha(color)
            red[y + 1] = red[y] + Color.red(color)
            green[y + 1] = green[y] + Color.green(color)
            blue[y + 1] = blue[y] + Color.blue(color)
        }
        for (y in 0 until height) {
            val start = (y - radius).coerceAtLeast(0)
            val end = (y + radius).coerceAtMost(height - 1)
            val count = end - start + 1
            destination[y * width + x] = Color.argb(
                (alpha[end + 1] - alpha[start] + count / 2) / count,
                (red[end + 1] - red[start] + count / 2) / count,
                (green[end + 1] - green[start] + count / 2) / count,
                (blue[end + 1] - blue[start] + count / 2) / count,
            )
        }
    }
}

internal fun resourceName(view: View?): String? {
    val target = view ?: return null
    if (target.id == View.NO_ID) return null
    return runCatching { target.resources.getResourceEntryName(target.id) }.getOrNull()
}
