package com.juren233.hyperlyricsenhanced.root.mediacard.notification.background

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.graphics.drawable.TransitionDrawable
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import com.juren233.hyperlyricsenhanced.common.RootConstants
import com.juren233.hyperlyricsenhanced.root.HookEntry
import com.juren233.hyperlyricsenhanced.root.SystemUiEnhancementGate
import com.juren233.hyperlyricsenhanced.root.mediacard.notification.BestEffortCleanup
import com.juren233.hyperlyricsenhanced.root.utils.HookLogger
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.util.ArrayDeque
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Drawable ownership and geometry ownership can diverge when SystemUI
 * replaces only ImageView.drawable on the same native media card. */
internal object NotificationMediaBackgroundGeometryOwnership {
    fun shouldRestorePadding(
        moduleTouchedGeometry: Boolean,
        currentPadding: List<Int>,
    ): Boolean = moduleTouchedGeometry && currentPadding.size == 4 &&
        currentPadding.all { it == 0 }

    fun shouldRestoreClip(
        moduleTouchedGeometry: Boolean,
        currentClipToOutline: Boolean,
    ): Boolean = moduleTouchedGeometry && currentClipToOutline
}

internal object NotificationMediaBackgroundController {
    private const val TAG = "NotificationMediaBackgroundController"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val states = Collections.synchronizedMap(WeakHashMap<Any, ControllerState>())
    private val unavailableLoaders = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<ClassLoader, Boolean>())
    )
    private val supportedLoaders = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<ClassLoader, Boolean>())
    )
    private val seekBarColors = Collections.synchronizedMap(WeakHashMap<SeekBar, Int>())
    private val seekBarStates = Collections.synchronizedMap(WeakHashMap<SeekBar, SeekBarState>())
    private val controllerOwnerGenerations = Collections.synchronizedMap(WeakHashMap<Any, Long>())
    private val seekBarOwnerGenerations = Collections.synchronizedMap(WeakHashMap<SeekBar, Long>())
    private val nextOwnerGeneration = AtomicLong()
    private val pendingReleaseLock = Any()
    private val pendingReleases = ArrayDeque<Runnable>()
    // Main-thread-only barrier: a native setter may synchronously reenter bind.
    private var releaseCleanupActive = false

    @Volatile
    private var module: XposedModule? = null

    @Volatile
    private var executor: ExecutorService = newExecutor()

    private val prefs
        get() = (module as? HookEntry)?.prefs

    fun initialize(xposedModule: XposedModule) {
        module = xposedModule
        if (executor.isShutdown) executor = newExecutor()
    }

    private fun stateFor(controller: Any): ControllerState = states.getOrPut(controller) {
        ControllerState(ownerGeneration = nextOwnerGeneration.incrementAndGet()).also { created ->
            controllerOwnerGenerations[controller] = created.ownerGeneration
        }
    }

    /** Flush an older shutdown before a new bind snapshots native View colors. */
    private fun drainPendingReleases(): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) return true
        if (releaseCleanupActive) return false
        releaseCleanupActive = true
        try {
            while (true) {
                val pending = synchronized(pendingReleaseLock) {
                    if (pendingReleases.isEmpty()) null else pendingReleases.removeFirst()
                } ?: break
                runCatching { pending.run() }.onFailure { error ->
                    runCatching { HookLogger.e(TAG, "执行通知媒体背景待处理关闭失败", error) }
                }
            }
        } finally {
            releaseCleanupActive = false
        }
        return true
    }

    fun isActive(controller: Any): Boolean {
        if (currentStyle() == RootConstants.NOTIFICATION_MEDIA_BACKGROUND_STYLE_DEFAULT) return false
        val classLoader = controller.javaClass.classLoader ?: return false
        return supportedLoaders.contains(classLoader) && resolveRenderer(classLoader) != null
    }

    fun setNativeHooksAvailable(classLoader: ClassLoader, available: Boolean) {
        if (available) supportedLoaders.add(classLoader) else supportedLoaders.remove(classLoader)
    }

    /** Undo the previous module painting before SystemUI binds new native artwork. */
    fun restoreBeforeNativeBind(controller: Any) {
        if (!drainPendingReleases()) return
        if (isActive(controller)) return
        val state = states[controller] ?: return
        state.request.incrementAndGet()
        try {
            if (state.customApplied || state.geometryOverrideAttempted) {
                runCatching { restoreMediaBackground(state) }
                    .onFailure { HookLogger.e(TAG, "恢复通知媒体原生背景失败", it) }
            }
            runCatching { clearSeekBarColor(controller) }
                .onFailure { HookLogger.e(TAG, "恢复通知媒体进度条颜色失败", it) }
            state.trackedSeekBar?.get()?.let { previousSeekBar ->
                runCatching { clearSeekBarColor(previousSeekBar) }
                    .onFailure { HookLogger.e(TAG, "恢复原媒体进度条颜色失败", it) }
            }
        } finally {
            state.customApplied = false
            state.renderPending = false
            state.token = null
            state.appliedToken = null
            state.requestedArtwork = null
            state.appliedArtwork = null
            state.appliedArtworkValid = false
            state.artworkFingerprint = null
            // The native bind will supply fresh media. Do not re-restore the
            // previous holder's image when a later preference refresh runs.
            state.mediaBg = null
            state.holderRef = null
            state.trackedSeekBar = null
            state.moduleSettledDrawable = null
            state.moduleTransitionDrawable = null
            state.originalDrawable = null
            state.geometryOverrideAttempted = false
        }
    }

    fun onBind(controller: Any, mediaData: Any?) {
        if (!drainPendingReleases()) {
            // Avoid capturing partially restored native colors during a
            // synchronous host callback from a release-time View setter.
            // Never replay this potentially stale mediaData after a detach
            // or a later native bind; the next real host bind owns refresh.
            return
        }
        val state = stateFor(controller)
        state.lastMediaData = mediaData
        if (!isActive(controller)) {
            // Native binder hooks restore first, so a fresh native bind stays the
            // last writer. This fallback only invalidates pending custom renders.
            state.request.incrementAndGet()
            state.token = null
            state.appliedToken = null
            state.requestedArtwork = null
            state.appliedArtwork = null
            state.appliedArtworkValid = false
            state.artworkFingerprint = null
            state.customApplied = false
            state.renderPending = false
            state.holderRef = null
            state.trackedSeekBar = null
            state.moduleSettledDrawable = null
            state.moduleTransitionDrawable = null
            return
        }
        val holder = readField(controller, "holder") ?: return
        val mediaBg = readField(holder, "mediaBg") as? ImageView ?: return
        val holderChanged = state.holderRef?.get() !== holder
        val mediaBgChanged = state.mediaBg !== mediaBg
        // SystemUI paints native art before this callback. A live native
        // replacement on the same ImageView must not reuse a previous custom
        // success token or an outdated native-background snapshot.
        val nativeBackgroundReplaced = state.customApplied && !isModuleBackgroundDisplayed(state)
        val seekBar = readField(holder, "seekBar") as? SeekBar
        val previousSeekBar = state.trackedSeekBar?.get()
        if (previousSeekBar != null && previousSeekBar !== seekBar) {
            runCatching { clearSeekBarColor(previousSeekBar) }
                .onFailure { HookLogger.e(TAG, "恢复上一个媒体进度条失败", it) }
        }
        state.trackedSeekBar = seekBar?.let(::WeakReference)
        if (holderChanged || mediaBgChanged || nativeBackgroundReplaced) {
            state.request.incrementAndGet()
            if (mediaBgChanged || nativeBackgroundReplaced) {
                runCatching { restoreMediaBackground(state) }
                    .onFailure { HookLogger.e(TAG, "恢复上一个媒体背景失败", it) }
                state.customApplied = false
                state.mediaBg = null
                state.moduleSettledDrawable = null
                state.moduleTransitionDrawable = null
            }
            state.renderPending = false
            state.token = null
            state.requestedArtwork = null
            state.appliedToken = null
            state.appliedArtwork = null
            state.appliedArtworkValid = false
            state.artworkFingerprint = null
        }
        state.holderRef = WeakReference(holder)
        if (mediaBgChanged || nativeBackgroundReplaced ||
            (!state.customApplied && !state.renderPending)
        ) {
            captureNativeBackground(state, mediaBg)
        }
        if (mediaData == null) {
            state.request.incrementAndGet()
            runCatching { restoreMediaBackground(state) }
                .onFailure { HookLogger.e(TAG, "清空媒体时恢复背景失败", it) }
            state.customApplied = false
            state.renderPending = false
            state.token = null
            state.requestedArtwork = null
            state.appliedToken = null
            state.appliedArtwork = null
            state.appliedArtworkValid = false
            state.moduleSettledDrawable = null
            state.moduleTransitionDrawable = null
            return
        }
        val context = readField(controller, "context") as? Context ?: return
        val packageName = readField(mediaData, "packageName") as? String ?: return
        val artwork = readField(mediaData, "artwork") as? Icon
        val width = mediaBg.measuredWidth.takeIf { it > 0 }
            ?: mediaBg.layoutParams?.width?.takeIf { it > 0 }
            ?: return
        val height = mediaBg.measuredHeight.takeIf { it > 0 }
            ?: mediaBg.layoutParams?.height?.takeIf { it > 0 }
            ?: return
        val style = currentStyle()
        val blurAmount = currentBlurAmount()
        val autoInvert = currentAutoInvert()
        val softCoverTone = currentSoftCoverTone()
        val artworkUpdated = readField(controller, "isArtWorkUpdate") == true
        val token = "$style:$blurAmount:$autoInvert:$softCoverTone:$packageName:$width:$height"
        if (artworkUpdated) {
            state.appliedArtwork = null
            state.appliedArtworkValid = false
        }
        if (
            !artworkUpdated && state.renderPending && state.token == token &&
            state.requestedArtwork === artwork
        ) return
        if (
            !artworkUpdated && !state.renderPending && state.customApplied &&
            state.appliedArtworkValid &&
            state.token == token &&
            state.appliedToken == token &&
            state.appliedArtwork === artwork
        ) {
            return
        }
        state.token = token
        state.requestedArtwork = artwork
        state.renderPending = true
        val request = state.request.incrementAndGet()
        val renderer = resolveRenderer(controller.javaClass.classLoader) ?: run {
            state.renderPending = false
            return
        }

        runCatching { executor.execute {
            val rendered = runCatching {
                renderer.render(
                    context, artwork, packageName, style, blurAmount,
                    autoInvert, softCoverTone, width, height
                )
            }.onFailure { error ->
                HookLogger.e(TAG, "渲染通知中心媒体背景失败", error)
            }.getOrNull()
            if (rendered == null) {
                val posted = mainHandler.post {
                    if (states[controller] === state && state.request.get() == request) {
                        state.renderPending = false
                    }
                }
                if (!posted && states[controller] === state && state.request.get() == request) {
                    state.renderPending = false
                }
                return@execute
            }
            // View.post can hold this bitmap closure forever when the old
            // holder was detached before the renderer completed.
            val posted = mainHandler.post {
                var bitmapTransferred = false
                try {
                    val current = states[controller]
                    if (
                        current !== state || current.request.get() != request ||
                        currentStyle() != style || !isActive(controller)
                    ) {
                        rendered.bitmap.recycle()
                        return@post
                    }
                    if (
                        state.customApplied && state.appliedToken == token &&
                        state.artworkFingerprint == rendered.artworkFingerprint
                    ) {
                        rendered.bitmap.recycle()
                        state.appliedArtwork = artwork
                        state.appliedArtworkValid = true
                        return@post
                    }
                    val applied = applyBackground(state, mediaBg, rendered.bitmap)
                    bitmapTransferred = true
                    // A host setter may synchronously cause a newer bind.
                    // The bitmap is already installed on the old View, but
                    // its ownership metadata must not overwrite new state.
                    if (states[controller] !== state || state.request.get() != request ||
                        state.mediaBg !== mediaBg
                    ) return@post
                    state.moduleSettledDrawable = applied.settled
                    state.moduleTransitionDrawable = applied.transition
                    state.customApplied = true
                    applyForeground(holder, rendered.colors)
                    if (states[controller] !== state || state.request.get() != request ||
                        state.mediaBg !== mediaBg
                    ) return@post
                    state.appliedToken = token
                    state.appliedArtwork = artwork
                    state.appliedArtworkValid = true
                    state.artworkFingerprint = rendered.artworkFingerprint
                } catch (error: Throwable) {
                    if (!bitmapTransferred) {
                        val discovered = runCatching {
                            findDisplayedRenderedBackground(mediaBg, rendered.bitmap)
                        }
                        discovered.getOrNull()?.let { applied ->
                            bitmapTransferred = true
                            if (states[controller] === state &&
                                state.request.get() == request
                            ) {
                                state.moduleSettledDrawable = applied.settled
                                state.moduleTransitionDrawable = applied.transition
                                state.customApplied = true
                            }
                        }
                        // A failed drawable ownership probe cannot prove
                        // that the Bitmap is safe to recycle.
                        if (discovered.isFailure) bitmapTransferred = true
                    }
                    if (!bitmapTransferred && !rendered.bitmap.isRecycled) {
                        rendered.bitmap.recycle()
                    }
                    if (states[controller] === state && state.request.get() == request) {
                        state.appliedToken = null
                        state.appliedArtwork = null
                        state.appliedArtworkValid = false
                        state.artworkFingerprint = null
                    }
                    runCatching { HookLogger.e(TAG, "应用通知媒体背景失败", error) }
                } finally {
                    if (states[controller] === state && state.request.get() == request) {
                        state.renderPending = false
                    }
                }
            }
            if (!posted) {
                rendered.bitmap.recycle()
                if (states[controller] === state && state.request.get() == request) {
                    state.renderPending = false
                }
            }
        } }.onFailure { error ->
            if (states[controller] === state && state.request.get() == request) {
                state.renderPending = false
            }
            HookLogger.e(TAG, "通知媒体背景任务提交失败", error)
        }
    }

    fun onDetach(controller: Any) {
        if (!drainPendingReleases()) return
        runCatching { clearSeekBarColor(controller) }
            .onFailure { HookLogger.e(TAG, "恢复当前媒体进度条失败", it) }
        states.remove(controller)?.let { state ->
            state.request.incrementAndGet()
            state.trackedSeekBar?.get()?.let { previousSeekBar ->
                runCatching { clearSeekBarColor(previousSeekBar) }
                    .onFailure { HookLogger.e(TAG, "恢复已替换媒体进度条失败", it) }
            }
            runCatching { restoreMediaBackground(state) }
                .onFailure { HookLogger.e(TAG, "分离媒体卡片时恢复背景失败", it) }
        }
    }

    fun refresh(controllers: Collection<Any>, refreshNative: (Any) -> Unit) {
        val task = Runnable {
            if (!drainPendingReleases()) {
                // Release is terminal for the captured owner list. Replaying
                // it later could resurrect an already detached controller.
                return@Runnable
            }
            controllers.forEach { controller ->
                val state = stateFor(controller)
                state.token = null
                state.renderPending = false
                state.request.incrementAndGet()
                if (isActive(controller)) {
                    onBind(controller, state.lastMediaData)
                } else {
                    runCatching { clearSeekBarColor(controller) }
                        .onFailure { HookLogger.e(TAG, "刷新时恢复进度条失败", it) }
                    state.trackedSeekBar?.get()?.let { previousSeekBar ->
                        runCatching { clearSeekBarColor(previousSeekBar) }
                            .onFailure { HookLogger.e(TAG, "刷新时恢复旧进度条失败", it) }
                    }
                    runCatching { restoreMediaBackground(state) }
                        .onFailure { HookLogger.e(TAG, "刷新时恢复原生背景失败", it) }
                    state.appliedToken = null
                    state.appliedArtwork = null
                    state.requestedArtwork = null
                    state.appliedArtworkValid = false
                    state.artworkFingerprint = null
                    runCatching { refreshNative(controller) }
                        .onFailure { HookLogger.e(TAG, "刷新媒体原生背景失败", it) }
                    // Keep restoration ownership when both paths fail and
                    // the old module drawable is still actually displayed.
                    state.customApplied = isModuleBackgroundDisplayed(state)
                    if (!state.customApplied) {
                        state.moduleSettledDrawable = null
                        state.moduleTransitionDrawable = null
                    }
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) task.run()
        else Handler(Looper.getMainLooper()).post(task)
    }

    fun applySeekBarColor(seekBar: Any) {
        // Never perform a whole native teardown in a per-frame SeekBar draw.
        if (releaseCleanupActive || synchronized(pendingReleaseLock) {
                pendingReleases.isNotEmpty()
            }
        ) return
        val view = seekBar as? SeekBar ?: return
        val color = seekBarColors[view] ?: return
        val filter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        (readField(view, "mPaint") as? Paint)?.colorFilter = filter
        (readField(view, "mProgressDrawable") as? Drawable)?.colorFilter = filter
        (readField(view, "mBackgroundDrawable") as? Drawable)?.colorFilter =
            PorterDuffColorFilter(
                color and 0x00ffffff or (0x33 shl 24),
                PorterDuff.Mode.SRC_IN
            )
    }

    fun releaseAll() {
        // Worker shutdown is independent of main-thread native View cleanup.
        BestEffortCleanup.run(
            actions = listOf<() -> Unit>({ executor.shutdownNow() }),
            onFailure = { error -> HookLogger.e(TAG, "关闭通知媒体背景请求失败", error) }
        )
        // Loader bookkeeping is safe off-main. Clear it now so a subsequent
        // hot-reload registration is not wiped by older queued UI cleanup.
        unavailableLoaders.clear()
        supportedLoaders.clear()
        val cleanup = Runnable {
            // Snapshot, clear and restore atomically with respect to regular
            // main-thread binds. A new bind must not capture stale module
            // tints as its supposedly native originals.
            val snapshot = synchronized(states) { states.toMap() }
            val seekBarSnapshot = synchronized(seekBarStates) { seekBarStates.toMap() }
            states.clear()
            seekBarStates.clear()
            seekBarColors.clear()
            val actions = mutableListOf<() -> Unit>()
            snapshot.forEach { (controller, state) ->
                actions.add { state.request.incrementAndGet() }
                actions.add {
                    if (NotificationMediaReleaseOwnership.isCurrent(
                            state.ownerGeneration,
                            controllerOwnerGenerations[controller]
                        )
                    ) {
                        restoreMediaBackground(state)
                    }
                }
            }
            seekBarSnapshot.forEach { (seekBar, state) ->
                actions.add {
                    if (NotificationMediaReleaseOwnership.isCurrent(
                            state.ownerGeneration,
                            seekBarOwnerGenerations[seekBar]
                        )
                    ) {
                        restoreSeekBarState(seekBar, state)
                    }
                }
            }
            BestEffortCleanup.run(actions) { error ->
                HookLogger.e(TAG, "关闭时恢复通知媒体原生控件失败", error)
            }
        }
        synchronized(pendingReleaseLock) { pendingReleases.addLast(cleanup) }
        if (Looper.myLooper() == Looper.getMainLooper()) drainPendingReleases()
        else if (!mainHandler.post { drainPendingReleases() }) {
            runCatching { HookLogger.e(TAG, "主线程不可用，无法恢复通知媒体原生控件", null) }
        }
    }

    private data class AppliedBackground(val settled: Drawable, val transition: Drawable?)

    private fun applyBackground(
        state: ControllerState, mediaBg: ImageView, bitmap: Bitmap,
    ): AppliedBackground {
        // Remember the property ownership before touching the host View:
        // image/padding setters can reenter native binding synchronously.
        state.geometryOverrideAttempted = true
        mediaBg.setPadding(0, 0, 0, 0)
        mediaBg.clipToOutline = true
        val next = BitmapDrawable(mediaBg.resources, bitmap)
        if (!currentColorAnimation() || !mediaBg.isShown || !mediaBg.isAttachedToWindow) {
            mediaBg.setImageDrawable(next)
            return AppliedBackground(next, null)
        }
        val previous = mediaBg.drawable
        if (previous == null) {
            mediaBg.setImageDrawable(next)
            return AppliedBackground(next, null)
        }
        val transition = TransitionDrawable(arrayOf(previous, next)).apply {
            isCrossFadeEnabled = true
        }
        mediaBg.setImageDrawable(transition)
        transition.startTransition(333)
        mediaBg.postDelayed({
            if (mediaBg.drawable === transition) {
                mediaBg.setImageDrawable(next)
            }
        }, 350L)
        return AppliedBackground(next, transition)
    }

    private fun applyForeground(holder: Any, colors: NotificationMediaColorConfig) {
        val primary = ColorStateList.valueOf(colors.textPrimary)
        (readField(holder, "titleText") as? TextView)?.setTextColor(colors.textPrimary)
        (readField(holder, "artistText") as? TextView)?.setTextColor(colors.textSecondary)
        listOf("seamlessIcon", "action0", "action1", "action2", "action3", "action4")
            .forEach { fieldName ->
                (readField(holder, fieldName) as? ImageView)?.imageTintList = primary
            }
        (readField(holder, "elapsedTimeView") as? TextView)?.setTextColor(colors.textPrimary)
        (readField(holder, "totalTimeView") as? TextView)?.setTextColor(colors.textPrimary)
        val seekBar = readField(holder, "seekBar") as? SeekBar ?: return
        seekBarStates.getOrPut(seekBar) {
            SeekBarState(
                thumbTintList = seekBar.thumbTintList,
                progressTintList = seekBar.progressTintList,
                progressBackgroundTintList = seekBar.progressBackgroundTintList,
                paintColorFilter = (readField(seekBar, "mPaint") as? Paint)?.colorFilter,
                progressDrawableColorFilter =
                    (readField(seekBar, "mProgressDrawable") as? Drawable)?.colorFilter,
                backgroundDrawableColorFilter =
                    (readField(seekBar, "mBackgroundDrawable") as? Drawable)?.colorFilter,
                ownerGeneration = nextOwnerGeneration.incrementAndGet()
            ).also { created ->
                seekBarOwnerGenerations[seekBar] = created.ownerGeneration
            }
        }
        seekBar.thumbTintList = primary
        seekBar.progressTintList = primary
        seekBar.progressBackgroundTintList = ColorStateList.valueOf(
            colors.textPrimary and 0x00ffffff or (0x33 shl 24)
        )
        seekBarColors[seekBar] = colors.textPrimary
        seekBar.invalidate()
    }

    private fun clearSeekBarColor(controller: Any) {
        val holder = readField(controller, "holder") ?: return
        val seekBar = readField(holder, "seekBar") as? SeekBar ?: return
        clearSeekBarColor(seekBar)
    }

    private fun clearSeekBarColor(seekBar: SeekBar) {
        seekBarColors.remove(seekBar)
        seekBarStates.remove(seekBar)?.let { state ->
            restoreSeekBarState(seekBar, state)
        }
    }

    private fun restoreSeekBarState(seekBar: SeekBar, state: SeekBarState) {
        seekBar.thumbTintList = state.thumbTintList
        seekBar.progressTintList = state.progressTintList
        seekBar.progressBackgroundTintList = state.progressBackgroundTintList
        (readField(seekBar, "mPaint") as? Paint)?.colorFilter = state.paintColorFilter
        (readField(seekBar, "mProgressDrawable") as? Drawable)?.colorFilter =
            state.progressDrawableColorFilter
        (readField(seekBar, "mBackgroundDrawable") as? Drawable)?.colorFilter =
            state.backgroundDrawableColorFilter
        seekBar.invalidate()
    }

    private fun captureNativeBackground(state: ControllerState, mediaBg: ImageView) {
        state.mediaBg = mediaBg
        state.originalDrawable = mediaBg.drawable
        state.originalClipToOutline = mediaBg.clipToOutline
        state.originalPadding = intArrayOf(
            mediaBg.paddingLeft,
            mediaBg.paddingTop,
            mediaBg.paddingRight,
            mediaBg.paddingBottom
        )
        state.geometryOverrideAttempted = false
    }

    private fun findDisplayedRenderedBackground(
        mediaBg: ImageView,
        bitmap: Bitmap
    ): AppliedBackground? {
        return when (val current = mediaBg.drawable) {
            is BitmapDrawable -> current.takeIf { drawable ->
                drawable.bitmap === bitmap
            }?.let { AppliedBackground(it, null) }
            is TransitionDrawable -> {
                val settled = (0 until current.numberOfLayers)
                    .map { current.getDrawable(it) }
                    .filterIsInstance<BitmapDrawable>()
                    .firstOrNull { drawable -> drawable.bitmap === bitmap }
                settled?.let { AppliedBackground(it, current) }
            }
            else -> null
        }
    }

    private fun restoreMediaBackground(state: ControllerState) {
        val mediaBg = state.mediaBg ?: return
        val moduleDrawableShown = isModuleBackgroundDisplayed(state)
        val moduleTouchedGeometry = state.geometryOverrideAttempted || state.customApplied
        if (!moduleDrawableShown && !moduleTouchedGeometry) return
        var firstFailure: Throwable? = null
        fun attemptRestore(action: () -> Unit) {
            runCatching(action).onFailure { error ->
                if (firstFailure == null) firstFailure = error
            }
        }
        // Native SystemUI may already have replaced only the drawable. That
        // new image is the real host owner: never replace it with stale A.
        if (moduleDrawableShown) attemptRestore {
            mediaBg.setImageDrawable(state.originalDrawable)
        }
        val padding = state.originalPadding
        if (NotificationMediaBackgroundGeometryOwnership.shouldRestorePadding(
                moduleTouchedGeometry,
                listOf(mediaBg.paddingLeft, mediaBg.paddingTop,
                    mediaBg.paddingRight, mediaBg.paddingBottom),
            )
        ) attemptRestore { mediaBg.setPadding(padding[0], padding[1], padding[2], padding[3]) }
        if (NotificationMediaBackgroundGeometryOwnership.shouldRestoreClip(
                moduleTouchedGeometry, mediaBg.clipToOutline,
            )
        ) attemptRestore { mediaBg.clipToOutline = state.originalClipToOutline }
        attemptRestore { mediaBg.invalidate() }
        if (firstFailure == null) state.geometryOverrideAttempted = false
        firstFailure?.let { throw it }
    }

    private fun isModuleBackgroundDisplayed(state: ControllerState): Boolean {
        val current = state.mediaBg?.drawable ?: return false
        return state.moduleSettledDrawable?.let { it === current } == true ||
            state.moduleTransitionDrawable?.let { it === current } == true
    }

    private fun resolveRenderer(classLoader: ClassLoader?): NotificationMediaBackgroundRenderer? {
        classLoader ?: return null
        if (unavailableLoaders.contains(classLoader)) return null
        return runCatching { MediaBackgroundRendererPool.get(classLoader) }
            .onFailure { error ->
                unavailableLoaders.add(classLoader)
            HookLogger.w(TAG, "通知中心 Monet 背景接口不可用: reason=${error.message}")
            }
            .getOrNull()
    }

    private fun currentStyle(): Int {
        if (!SystemUiEnhancementGate.isEnabled()) {
            return RootConstants.NOTIFICATION_MEDIA_BACKGROUND_STYLE_DEFAULT
        }
        return prefs?.getInt(
            RootConstants.KEY_HOOK_NOTIFICATION_MEDIA_BACKGROUND_STYLE,
            RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_BACKGROUND_STYLE
        )?.coerceIn(
            RootConstants.NOTIFICATION_MEDIA_BACKGROUND_STYLE_DEFAULT,
            RootConstants.NOTIFICATION_MEDIA_BACKGROUND_STYLE_SOFT_COVER
        ) ?: RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_BACKGROUND_STYLE
    }

    private fun currentSoftCoverTone(): Int = prefs?.getInt(
        RootConstants.KEY_HOOK_NOTIFICATION_MEDIA_SOFT_COVER_TONE,
        RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_SOFT_COVER_TONE
    )?.coerceIn(
        RootConstants.MEDIA_SOFT_COVER_TONE_LIGHT,
        RootConstants.MEDIA_SOFT_COVER_TONE_DARK
    ) ?: RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_SOFT_COVER_TONE

    private fun currentBlurAmount(): Int = prefs?.getInt(
        RootConstants.KEY_HOOK_NOTIFICATION_MEDIA_BACKGROUND_BLUR,
        RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_BACKGROUND_BLUR
    )?.coerceIn(1, 20) ?: RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_BACKGROUND_BLUR

    private fun currentAutoInvert(): Boolean = prefs?.getBoolean(
        RootConstants.KEY_HOOK_NOTIFICATION_MEDIA_BACKGROUND_AUTO_INVERT,
        RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_BACKGROUND_AUTO_INVERT
    ) ?: RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_BACKGROUND_AUTO_INVERT

    private fun currentColorAnimation(): Boolean = prefs?.getBoolean(
        RootConstants.KEY_HOOK_NOTIFICATION_MEDIA_BACKGROUND_COLOR_ANIMATION,
        RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_BACKGROUND_COLOR_ANIMATION
    ) ?: RootConstants.DEFAULT_HOOK_NOTIFICATION_MEDIA_BACKGROUND_COLOR_ANIMATION

    private fun readField(receiver: Any, name: String): Any? {
        return findField(receiver.javaClass, name)?.let { field ->
            runCatching { field.get(receiver) }.getOrNull()
        }
    }

    private fun findField(type: Class<*>, name: String): Field? {
        var current: Class<*>? = type
        while (current != null) {
            runCatching { current.getDeclaredField(name) }.getOrNull()?.let { field ->
                field.isAccessible = true
                return field
            }
            current = current.superclass
        }
        return null
    }

    private fun newExecutor(): ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "HyperLyrics Enhanced-MediaBackground").apply { isDaemon = true }
    }

    private data class ControllerState(
        val ownerGeneration: Long,
        var lastMediaData: Any? = null,
        var token: String? = null,
        var appliedToken: String? = null,
        var requestedArtwork: Icon? = null,
        var appliedArtwork: Icon? = null,
        var appliedArtworkValid: Boolean = false,
        var artworkFingerprint: Long? = null,
        var customApplied: Boolean = false,
        var renderPending: Boolean = false,
        var mediaBg: ImageView? = null,
        var holderRef: WeakReference<Any>? = null,
        var trackedSeekBar: WeakReference<SeekBar>? = null,
        var moduleSettledDrawable: Drawable? = null,
        var moduleTransitionDrawable: Drawable? = null,
        var originalDrawable: Drawable? = null,
        var originalPadding: IntArray = intArrayOf(0, 0, 0, 0),
        var originalClipToOutline: Boolean = false,
        var geometryOverrideAttempted: Boolean = false,
        val request: AtomicInteger = AtomicInteger()
    )

    private data class SeekBarState(
        val ownerGeneration: Long,
        val thumbTintList: ColorStateList?,
        val progressTintList: ColorStateList?,
        val progressBackgroundTintList: ColorStateList?,
        val paintColorFilter: ColorFilter?,
        val progressDrawableColorFilter: ColorFilter?,
        val backgroundDrawableColorFilter: ColorFilter?
    )
}
