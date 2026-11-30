package com.juren233.hyperlyricsenhanced.root.island

import com.juren233.hyperlyricsenhanced.root.reload.SystemUiHookLifetime
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import com.juren233.hyperlyricsenhanced.BuildConfig
import com.juren233.hyperlyricsenhanced.common.IslandMusicWaveColorMode
import com.juren233.hyperlyricsenhanced.common.RootConstants
import com.juren233.hyperlyricsenhanced.common.color.ColorExtractor
import com.juren233.hyperlyricsenhanced.common.media.MediaMetadataHelper
import com.juren233.hyperlyricsenhanced.root.HookEntry
import com.juren233.hyperlyricsenhanced.root.LyriconDataBridge
import com.juren233.hyperlyricsenhanced.root.SystemUiEnhancementGate
import com.juren233.hyperlyricsenhanced.root.mediacard.MediaArtworkSampler
import com.juren233.hyperlyricsenhanced.root.utils.CoverColorHelper
import com.juren233.hyperlyricsenhanced.root.utils.HookLogger
import com.juren233.hyperlyricsenhanced.root.utils.RuntimeResourceCleanup
import io.github.libxposed.api.XposedInterface.Chain
import io.github.libxposed.api.XposedInterface.Hooker
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

internal object IslandMusicWaveColorHooker {
    private const val TAG = "IslandMusicWaveColorHooker"
    private const val ICON_HOLDER_CLASS =
        "miui.systemui.dynamicisland.module.IslandIconViewHolder"
    private const val ICON_HOLDER_COMPANION_CLASS =
        "miui.systemui.dynamicisland.module.IslandIconViewHolder\$Companion"
    private const val NATIVE_COLOR_ALPHA = 230

    /** 岛重绑回调触发媒体重取的节流间隔，避免逐句重绑时反复查询 MediaSession。 */
    private const val MEDIA_REFRESH_MIN_INTERVAL_MS = 1_500L

    /** 切歌后元数据可能晚于歌词到达，安排延迟复查以纠正竞态取到的旧封面。 */
    private const val MEDIA_RECHECK_DELAY_MS = 2_000L

    /** 延迟复查最大次数（间隔按次数递增：2s、4s）。 */
    private const val MEDIA_RECHECK_MAX_ATTEMPTS = 2

    /** 模式对账看门狗（窗口内）周期：窗口内事件触发链失效时，模式切换最迟延迟一个周期生效。 */
    private const val MODE_WATCHDOG_INTERVAL_MS = 1_000L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val hookedClassLoaders = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<ClassLoader, Boolean>())
    )
    private val trackedLottieViews = WeakHashMap<View, Boolean>()
    private val trackedHolders = WeakHashMap<Any, Boolean>()
    @Volatile
    private var registerLottieCallbackMethod: java.lang.reflect.Method? = null

    /** 防止"重挂回调 → 触发自身 Hook → 又重挂"的递归。 */
    @Volatile
    private var reapplyingLottieCallbacks = false
    private val firstColorCallbacks = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<ClassLoader, Boolean>())
    )
    private val firstClampHits = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<ClassLoader, Boolean>())
    )
    private val colorRequest = AtomicInteger()
    private val waveResultDeliveryFailures = WaveResultDeliveryFailures()
    private val colorCache = LruCache<String, WaveColors>(8)

    @Volatile
    private var colorExecutor: ExecutorService = newColorExecutor()

    @Volatile
    private var module: XposedModule? = null

    @Volatile
    private var colorAccessor: ColorAccessor? = null

    @Volatile
    private var desiredColors: WaveColors? = null

    @Volatile
    private var desiredSongStamp: WaveArtworkSongStamp? = null

    @Volatile
    private var desiredToken: String? = null

    @Volatile
    private var pendingToken: String? = null

    @Volatile
    private var pendingSongStamp: WaveArtworkSongStamp? = null

    @Volatile
    private var inputToken: String? = null

    @Volatile
    private var nativeColors: WaveColors? = null

    @Volatile
    private var overrideApplied = false

    private data class AcceptedArtwork(
        val bitmap: WeakReference<Bitmap>,
        val song: WaveArtworkSongStamp,
    )

    @Volatile
    private var lastArtworkRef: AcceptedArtwork? = null

    /** Stable snapshot on either side of song updates; missing identity is
     * never permission to reuse another track's artwork. */
    private fun currentArtworkSongStamp(): WaveArtworkSongStamp? {
        val generation = LyriconDataBridge.versionCounter.get()
        val song = LyriconDataBridge.currentSong
        val title = song?.name?.takeIf { it.isNotBlank() }
            ?: LyriconDataBridge.currentSongName
        val stamp = WaveArtworkProvenancePolicy.snapshot(generation, song?.id, title)
        return stamp.takeIf { generation == LyriconDataBridge.versionCounter.get() }
    }

    private fun rememberAcceptedArtwork(bitmap: Bitmap, song: WaveArtworkSongStamp) {
        if (WaveArtworkProvenancePolicy.canReuse(song, currentArtworkSongStamp())) {
            lastArtworkRef = AcceptedArtwork(WeakReference(bitmap), song)
        }
    }

    private fun liveDesiredColors(): WaveColors? = desiredColors?.takeIf {
        WaveArtworkProvenancePolicy.canReuse(desiredSongStamp, currentArtworkSongStamp())
    }

    /** `clearState` does not emit songChangedListeners, so the root lyric sink
     * must explicitly retire an old palette even without a following song. */
    internal fun onLyricTrackCleared() {
        val boundaryGeneration = LyriconDataBridge.versionCounter.get()
        runOnMain {
            if (isWaveRetired() || LyriconDataBridge.versionCounter.get() != boundaryGeneration) {
                return@runOnMain
            }
            val current = currentArtworkSongStamp()
            if (!WaveArtworkProvenancePolicy.canReuse(lastArtworkRef?.song, current)) {
                lastArtworkRef = null
            }
            if (!WaveArtworkProvenancePolicy.canReuse(desiredSongStamp, current)) {
                runCatching { restoreNativeColors() }.onFailure { error ->
                    HookLogger.e(TAG, "清曲后恢复原生律动颜色失败", error)
                }
            }
        }
    }

    @Volatile
    private var mediaTriggersInstalled = false
    private val mediaTriggerLock = Any()

    @Volatile
    private var lastMediaFetchAt: Long = 0L

    @Volatile
    private var lastAppliedMode: Int = IslandMusicWaveColorMode.UNSPECIFIED

    private val watchdogLock = Any()
    private var watchdogScheduled = false
    private var watchdogRetired = false

    @Volatile
    private var watchdogDeadlineMs = 0L

    private val mediaRecheckToken = AtomicInteger()

    private val songChangedListener = {
        scheduleColorsFromMediaChange()
    }

    private fun isWaveRetired(): Boolean =
        SystemUiHookLifetime.retired || synchronized(watchdogLock) { watchdogRetired }

    private val prefs: SharedPreferences?
        get() = (module as? HookEntry)?.prefs

    /** 诊断追踪日志仅存在于 debug 构建，用于排查切句时律动动画重置等运行时问题。 */
    private inline fun trace(message: () -> String) {
        if (BuildConfig.DEBUG) {
            HookLogger.i(TAG, "[trace] ${message()}")
        }
    }

    fun hook(xposedModule: XposedModule, classLoader: ClassLoader) {
        module = xposedModule
        ensureMediaTriggers()
        if (colorExecutor.isShutdown) colorExecutor = newColorExecutor()
        if (!hookedClassLoaders.add(classLoader)) return

        try {
            val holderClass = classLoader.loadClass(ICON_HOLDER_CLASS)
            colorAccessor = ColorAccessor(
                topField = holderClass.getDeclaredField("gradientTopColor").apply {
                    isAccessible = true
                },
                bottomField = holderClass.getDeclaredField("gradientBottomColor").apply {
                    isAccessible = true
                }
            )

            val colorInputMethods = holderClass.declaredMethods
                .filter { IslandMusicWaveMethodProfile.isLegacyColorMethod(it) ||
                    IslandMusicWaveMethodProfile.isOs4ColorMethod(it) }
                .distinctBy { it.name + it.parameterTypes.contentToString() }
            colorInputMethods.forEach { method ->
                method.isAccessible = true
                xposedModule.deoptimize(method)
                xposedModule.hook(method).intercept(SetLottieColorHook(method.name))
            }
            if (colorInputMethods.isEmpty()) {
                HookLogger.w(TAG, "音频律动原生取色接口不可用: targets=setLottieColor/getLottieColor")
            } else {
                HookLogger.i(
                    TAG,
                    "音频律动原生取色接口已匹配: targets=${colorInputMethods.joinToString { it.name }}"
                )
            }

            installNativeColorWriteClamp(xposedModule, classLoader)

            val lottieViewField = holderClass.getDeclaredField("lottieView").apply {
                isAccessible = true
            }
            val picInfoField = holderClass.getDeclaredField("picInfo").apply {
                isAccessible = true
            }
            val registerCallbackMethod = holderClass.declaredMethods.firstOrNull {
                it.name == "registerLottieCallback" && it.parameterTypes.isEmpty()
            }
            if (registerCallbackMethod != null) {
                registerCallbackMethod.isAccessible = true
                registerLottieCallbackMethod = registerCallbackMethod
                xposedModule.deoptimize(registerCallbackMethod)
                xposedModule.hook(registerCallbackMethod).intercept(
                    RegisterLottieCallbackHook(lottieViewField, picInfoField)
                )
            } else {
                HookLogger.w(TAG, "音频律动刷新接口不可用: target=registerLottieCallback")
            }

            HookLogger.i(TAG, "音频律动封面色 Hook 已初始化")
        } catch (e: ClassNotFoundException) {
            hookedClassLoaders.remove(classLoader)
            HookLogger.w(TAG, "当前插件不支持音频律动封面色: reason=${e.message}")
        } catch (e: NoSuchFieldException) {
            hookedClassLoaders.remove(classLoader)
            HookLogger.w(TAG, "音频律动颜色字段不可用: reason=${e.message}")
        } catch (e: Throwable) {
            hookedClassLoaders.remove(classLoader)
            HookLogger.e(TAG, "初始化音频律动封面色 Hook 失败", e)
        }
    }

    fun refresh() {
        runOnMain {
            if (isWaveRetired()) return@runOnMain
            armModeWatchdog()
            val sharedPrefs = prefs
            if (sharedPrefs == null || !isEnabled(sharedPrefs)) {
                trace { "refresh: 功能未启用，恢复原生色" }
                restoreNativeColors()
                return@runOnMain
            }
            if (refreshColorsFromMediaSession("preference_refresh", allowDeferredRetry = false)) {
                return@runOnMain
            }
            val remembered = lastArtworkRef?.takeIf {
                WaveArtworkProvenancePolicy.canReuse(it.song, currentArtworkSongStamp())
            }
            val lastBitmap = remembered?.bitmap?.get()
            if (remembered != null && lastBitmap != null &&
                isWaveBitmapNotRecycled(isRecycled = { lastBitmap.isRecycled })
            ) {
                // 媒体会话暂不可用时退回最近的封面，仍按最新偏好重算，保证模式切换立即生效
                trace { "refresh: 媒体会话不可用，按最近封面重取色 bitmap=${System.identityHashCode(lastBitmap)}" }
                scheduleOptimizedColors(lastBitmap, sharedPrefs, remembered.song)
            } else {
                trace { "refresh: 无同曲封面，恢复原生色" }
                lastArtworkRef = null
                restoreNativeColors()
            }
        }
    }

    /** 渲染管线捎带入口：宿主内容刷新已取得最新媒体信息时直接喂给取色管线。 */
    fun onMediaArtworkUpdated(mediaInfo: MediaMetadataHelper.MediaInfo?) {
        if (isWaveRetired()) return
        val sharedPrefs = prefs ?: return
        val artwork = mediaInfo?.albumArt
        if (artwork == null || !isWaveBitmapNotRecycled(isRecycled = { artwork.isRecycled })) return
        val stamp = currentArtworkSongStamp() ?: return
        val lyricSong = LyriconDataBridge.currentSong
        val lyricTitle = lyricSong?.name?.takeIf { it.isNotBlank() }
            ?: LyriconDataBridge.currentSongName?.takeIf { it.isNotBlank() }
        if (IslandSlotContentAssembler.shouldRejectArtworkForTitleMismatch(
                lyricTitle = lyricTitle,
                mediaTitle = mediaInfo.title,
                lyricArtist = lyricSong?.artist?.takeIf { it.isNotBlank() },
                mediaArtist = mediaInfo.artist,
                mediaAlbum = mediaInfo.album,
            ) || !WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
                lyricTitle = lyricTitle,
                mediaTitle = mediaInfo.title,
                mediaAlbum = mediaInfo.album,
            )
        ) {
            // 切歌竞态：封面可能还是上一首的，不采用，交给切歌监听的延迟复查纠正
            trace { "渲染封面与歌词标题不一致，跳过本次律动取色" }
            scheduleDeferredMediaRecheck()
            return
        }
        rememberAcceptedArtwork(artwork, stamp)
        if (!isEnabled(sharedPrefs)) return
        runOnMain {
            if (isWaveRetired()) return@runOnMain
            if (!WaveArtworkProvenancePolicy.canReuse(stamp, currentArtworkSongStamp())) return@runOnMain
            runCatching { scheduleOptimizedColors(artwork, sharedPrefs, stamp) }.onFailure { e ->
                HookLogger.e(TAG, "应用音频律动颜色失败", e)
            }
        }
    }

    private fun ensureMediaTriggers() {
        synchronized(mediaTriggerLock) {
            if (SystemUiHookLifetime.retired || mediaTriggersInstalled) return
            LyriconDataBridge.addSongChangedListener(songChangedListener)
            mediaTriggersInstalled = true
        }
        armModeWatchdog()
    }

    /**
     * 模式对账看门狗（窗口化）：同一首歌内颜色只来自封面，封面不变颜色就不该变，
     * 常驻 1Hz 对账是纯空转。仅在事件（初始化/切歌/设置修改/取色应用）后布防一个
     * [IslandWaveColorWatchdogPolicy.WINDOW_MS] 窗口；功能关闭且原生色已还原时不再
     * 布防。窗口内发现「设置的模式 ≠ 已应用的模式」立即补一次重取/还原。
     */
    private val modeWatchdog = object : Runnable {
        override fun run() {
            synchronized(watchdogLock) { watchdogScheduled = false }
            if (isWaveRetired()) return
            runCatching {
                val sharedPrefs = prefs
                if (sharedPrefs != null && isEnabled(sharedPrefs)) {
                    val mode = IslandRuntimePreferenceReader.getMusicWaveColorMode(sharedPrefs)
                    if (mode != lastAppliedMode) {
                        HookLogger.i(TAG, "模式对账触发重取色: applied=$lastAppliedMode, current=$mode")
                        refresh()
                    }
                } else if (sharedPrefs != null && overrideApplied) {
                    HookLogger.i(TAG, "模式对账触发恢复原生色")
                    refresh()
                }
            }.onFailure { e ->
                runCatching { HookLogger.e(TAG, "模式对账看门狗异常", e) }
            }
            if (!IslandWaveColorWatchdogPolicy.shouldKeepRunning(
                    nowMs = SystemClock.uptimeMillis(),
                    deadlineMs = watchdogDeadlineMs,
                )
            ) {
                return
            }
            runCatching { scheduleModeWatchdog() }.onFailure { error ->
                runCatching { HookLogger.e(TAG, "模式看门狗重新调度失败", error) }
            }
        }
    }

    private fun scheduleModeWatchdog() {
        synchronized(watchdogLock) {
            if (SystemUiHookLifetime.retired || watchdogRetired || watchdogScheduled) return
            watchdogScheduled = true
            try {
                if (!mainHandler.postDelayed(modeWatchdog, MODE_WATCHDOG_INTERVAL_MS)) {
                    watchdogScheduled = false
                }
            } catch (failure: Throwable) {
                watchdogScheduled = false
                throw failure
            }
        }
    }

    private fun armModeWatchdog() {
        val sharedPrefs = prefs ?: return
        if (!IslandWaveColorWatchdogPolicy.shouldArm(
                featureEnabled = isEnabled(sharedPrefs),
                overrideApplied = overrideApplied,
            )
        ) {
            return
        }
        watchdogDeadlineMs = SystemClock.uptimeMillis() + IslandWaveColorWatchdogPolicy.WINDOW_MS
        runCatching { scheduleModeWatchdog() }.onFailure { error ->
            runCatching { HookLogger.e(TAG, "模式看门狗布防失败", error) }
        }
    }

    private fun scheduleColorsFromMediaChange() {
        if (isWaveRetired()) return
        val sharedPrefs = prefs ?: return
        if (!isEnabled(sharedPrefs)) return
        runOnMain {
            if (isWaveRetired()) return@runOnMain
            armModeWatchdog()
            val current = currentArtworkSongStamp()
            if (!WaveArtworkProvenancePolicy.canReuse(lastArtworkRef?.song, current)) {
                lastArtworkRef = null
            }
            if (!WaveArtworkProvenancePolicy.canReuse(desiredSongStamp, current)) {
                // Accepted B artwork is not evidence that A's applied colors
                // have been retired. Rollback failures must not skip B's fetch.
                runCatching { restoreNativeColors() }.onFailure { error ->
                    HookLogger.e(TAG, "切歌后恢复原生律动颜色失败", error)
                }
            }
            runCatching {
                refreshColorsFromMediaSession("song_changed", allowDeferredRetry = true)
            }.onFailure { e ->
                runCatching { HookLogger.e(TAG, "切歌后重取音频律动颜色失败", e) }
            }
        }
    }

    /**
     * 从当前媒体会话封面按最新偏好重取色。必须在主线程调用。
     * @return true 表示已按媒体封面调度重算；false 表示媒体信息不可用或与歌词竞态不匹配。
     */
    private fun refreshColorsFromMediaSession(
        reason: String,
        allowDeferredRetry: Boolean
    ): Boolean {
        val sharedPrefs = prefs ?: return deferredRetryFailure(allowDeferredRetry)
        val stamp = currentArtworkSongStamp() ?: return deferredRetryFailure(allowDeferredRetry)
        val context = resolveColorContext() ?: return deferredRetryFailure(allowDeferredRetry)
        val packageName = LyriconDataBridge.currentLyricPackageName?.takeIf { it.isNotEmpty() }
            ?: LyriconDataBridge.activePackageName?.takeIf { it.isNotEmpty() }
            ?: return deferredRetryFailure(allowDeferredRetry)
        lastMediaFetchAt = SystemClock.uptimeMillis()
        val mediaInfo = runCatching {
            MediaMetadataHelper.getMediaInfo(context, packageName, HookLogger)
        }.getOrNull() ?: return deferredRetryFailure(allowDeferredRetry)
        val artwork = mediaInfo.albumArt
        if (artwork == null || !isWaveBitmapNotRecycled(isRecycled = { artwork.isRecycled })) {
            return deferredRetryFailure(allowDeferredRetry)
        }
        val lyricSong = LyriconDataBridge.currentSong
        val lyricTitle = lyricSong?.name?.takeIf { it.isNotBlank() }
            ?: LyriconDataBridge.currentSongName?.takeIf { it.isNotBlank() }
        if (IslandSlotContentAssembler.shouldRejectArtworkForTitleMismatch(
                lyricTitle = lyricTitle,
                mediaTitle = mediaInfo.title,
                lyricArtist = lyricSong?.artist?.takeIf { it.isNotBlank() },
                mediaArtist = mediaInfo.artist,
                mediaAlbum = mediaInfo.album,
            ) || !WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
                lyricTitle = lyricTitle,
                mediaTitle = mediaInfo.title,
                mediaAlbum = mediaInfo.album,
            )
        ) {
            // 切歌竞态：MediaSession 元数据可能仍是上一首，封面不可信，交给延迟复查
            trace { "媒体封面与歌词标题不一致，跳过本轮: reason=$reason" }
            return deferredRetryFailure(allowDeferredRetry)
        }
        if (!WaveArtworkProvenancePolicy.canReuse(stamp, currentArtworkSongStamp())) {
            return deferredRetryFailure(allowDeferredRetry)
        }
        rememberAcceptedArtwork(artwork, stamp)
        trace { "按媒体会话封面重取色: reason=$reason, bitmap=${System.identityHashCode(artwork)}" }
        if (!scheduleOptimizedColors(artwork, sharedPrefs, stamp)) {
            return deferredRetryFailure(allowDeferredRetry)
        }
        return true
    }

    private fun deferredRetryFailure(allowDeferredRetry: Boolean): Boolean {
        if (allowDeferredRetry) scheduleDeferredMediaRecheck()
        return false
    }

    private fun scheduleDeferredMediaRecheck(attempt: Int = 1) {
        if (attempt > MEDIA_RECHECK_MAX_ATTEMPTS) return
        val token = mediaRecheckToken.incrementAndGet()
        mainHandler.postDelayed({
            if (mediaRecheckToken.get() != token) return@postDelayed
            runCatching {
                val refreshed = refreshColorsFromMediaSession(
                    "deferred_recheck_$attempt",
                    allowDeferredRetry = false,
                )
                if (!refreshed) scheduleDeferredMediaRecheck(attempt + 1)
            }.onFailure { e ->
                HookLogger.e(TAG, "延迟复查音频律动封面失败", e)
            }
        }, MEDIA_RECHECK_DELAY_MS * attempt)
    }

    private fun resolveColorContext(): Context? {
        (module as? HookEntry)?.runtimeAppContext()?.let { return it }
        return synchronized(trackedLottieViews) {
            trackedLottieViews.keys.firstOrNull()
        }?.context
    }

    /**
     * 原生取色协程会把 MIUI 自算颜色异步写回静态字段，落在我们覆盖之后就会出现一帧
     * 原生色（闪烁）。钳制写入：覆盖生效期间，原生写色后立即用期望色覆盖回来。
     * 类名与方法名已对照 20260912 手机 SystemUI 插件原始 dex 验证
     * （Lmiui/systemui/dynamicisland/module/IslandIconViewHolder$Companion;）。
     */
    private fun installNativeColorWriteClamp(xposedModule: XposedModule, classLoader: ClassLoader) {
        val companionClass = runCatching {
            classLoader.loadClass(ICON_HOLDER_COMPANION_CLASS)
        }.getOrNull()
        if (companionClass == null) {
            HookLogger.w(TAG, "音频律动颜色写入钳制不可用: 类不存在")
            return
        }
        val clampMethods = companionClass.declaredMethods
            .filter { it.name == "setGradientTopColor" || it.name == "setGradientBottomColor" }
            .distinctBy { it.name + it.parameterTypes.contentToString() }
        if (clampMethods.isEmpty()) {
            HookLogger.w(TAG, "音频律动颜色写入钳制不可用: 未找到静态色 setter")
            return
        }
        clampMethods.forEach { method ->
            method.isAccessible = true
            xposedModule.deoptimize(method)
            xposedModule.hook(method).intercept(NativeColorWriteClampHook(method.name))
        }
        HookLogger.i(
            TAG,
            "音频律动颜色写入钳制已安装: targets=${clampMethods.joinToString { it.name }}"
        )
    }

    internal fun snapshotForReload(): Array<Any> =
        synchronized(trackedHolders) { trackedHolders.keys.toTypedArray() }

    internal fun restoreAfterReload(holders: List<Any>) {
        holders.forEach { holder ->
            runCatching { registerLottieCallbackMethod?.invoke(holder) }
                .onFailure { HookLogger.e(TAG, "热重载后恢复音频律动失败", it) }
        }
        refresh()
    }

    internal fun releaseForReload() {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "Island wave-color hot reload must release synchronously on the main thread"
        }
        mediaRecheckToken.incrementAndGet()
        val retirement = RuntimeResourceCleanup()
        retirement.attempt("wave song listener") {
            synchronized(mediaTriggerLock) {
                if (mediaTriggersInstalled) {
                    LyriconDataBridge.removeSongChangedListener(songChangedListener)
                    // Keep registration ownership if removal failed; a later cleanup can retry.
                    mediaTriggersInstalled = false
                }
            }
        }
        watchdogDeadlineMs = 0L
        retirement.attempt("wave watchdog") {
            synchronized(watchdogLock) {
                watchdogRetired = true
                watchdogScheduled = false
            }
        }
        retirement.attempt("wave native colors") { cleanup() }
        retirement.attempt("wave handler") { mainHandler.removeCallbacksAndMessages(null) }
        retirement.attempt("wave worker") { colorExecutor.shutdownNow() }
        retirement.throwIfFailed()
    }

    fun cleanup() {
        colorRequest.incrementAndGet()
        waveResultDeliveryFailures.clear()
        val retirement = RuntimeResourceCleanup()
        retirement.attempt("wave color worker") { colorExecutor.shutdown() }
        retirement.attempt("wave UI restoration") {
            runOnMain {
                val uiRetirement = RuntimeResourceCleanup()
                uiRetirement.attempt("native wave colors") { restoreNativeColors() }
                // A failed native static-field write leaves the override active. Retain
                // the original colors, accessor and weak owners so rollback can retry.
                if (!overrideApplied) {
                    uiRetirement.attempt("wave Lottie views") {
                        synchronized(trackedLottieViews) { trackedLottieViews.clear() }
                    }
                    uiRetirement.attempt("wave Lottie holders") {
                        synchronized(trackedHolders) { trackedHolders.clear() }
                    }
                    uiRetirement.attempt("wave first color callbacks") { firstColorCallbacks.clear() }
                    uiRetirement.attempt("original wave colors") { nativeColors = null }
                    uiRetirement.attempt("native wave accessor") { colorAccessor = null }
                }
                uiRetirement.attempt("wave artwork reference") { lastArtworkRef = null }
                uiRetirement.throwIfFailed()
            }
        }
        retirement.throwIfFailed()
    }

    private fun scheduleOptimizedColors(
        bitmap: Bitmap,
        sharedPrefs: SharedPreferences,
        song: WaveArtworkSongStamp,
    ): Boolean {
        if (isWaveRetired()) return false
        if (!WaveArtworkProvenancePolicy.canReuse(song, currentArtworkSongStamp())) return false
        // cleanup()（如环境重初始化）会关掉取色线程；不复活的话异步重算会静默失败，
        // 表现为切模式/切歌后颜色永远停留在旧值，只有重放路径还活着。
        if (colorExecutor.isShutdown) {
            colorExecutor = newColorExecutor()
            trace { "取色线程已复活" }
        }
        val useGradient = IslandMusicWaveColorMode.usesCoverGradient(
            IslandRuntimePreferenceReader.getMusicWaveColorMode(sharedPrefs)
        )
        val bitmapInputToken = waveBitmapInputToken(
            identity = System.identityHashCode(bitmap),
            generationId = { bitmap.generationId },
            width = { bitmap.width },
            height = { bitmap.height },
            gradient = useGradient,
        ) ?: return false
        val nextInputToken = "$bitmapInputToken:${song.generation}:${song.songId}:${song.title}"
        if (waveResultDeliveryFailures.consumeIfCurrent(colorRequest.get(), pendingToken, inputToken)) {
            pendingToken = null
            pendingSongStamp = null
            inputToken = null
        }
        if (inputToken == nextInputToken) {
            if (pendingToken != null &&
                WaveArtworkProvenancePolicy.canReuse(pendingSongStamp, song)
            ) {
                trace { "调度早退: 输入未变且有在途任务 inputToken=$inputToken" }
                return true
            }
            val token = desiredToken
            val colors = liveDesiredColors()
            trace { "调度早退: 输入未变，重放期望色 token=$token" }
            if (token != null && colors != null) {
                applyOptimizedColors(colors, token, song)
                return true
            }
            // A retired request or an unowned palette is not accepted work.
            inputToken = null
        }
        trace { "调度重算: inputToken=$nextInputToken" }

        val (sample, token) = captureWaveSampleToken(
            sample = { MediaArtworkSampler.sample(bitmap) },
            fingerprint = { sample -> MediaArtworkSampler.fingerprint(sample) },
            gradient = useGradient,
            discard = { sample -> if (!sample.isRecycled) sample.recycle() },
        ) ?: return false
        inputToken = nextInputToken

        if (desiredToken == token && liveDesiredColors() != null) {
            retireSupersededPendingOnReuse(token)
            discardWaveSampleSafely { sample.recycle() }
            trace { "调度早退: 同一封面已取色，直接复用 token=$token" }
            liveDesiredColors()?.let { applyOptimizedColors(it, token, song) }
            return true
        }
        if (pendingToken == token &&
            WaveArtworkProvenancePolicy.canReuse(pendingSongStamp, song)
        ) {
            discardWaveSampleSafely { sample.recycle() }
            return true
        }

        colorCache.get(token)?.let { colors ->
            retireSupersededPendingOnReuse(token)
            discardWaveSampleSafely { sample.recycle() }
            applyOptimizedColors(colors, token, song)
            return true
        }

        val request = colorRequest.incrementAndGet()
        pendingToken = token
        pendingSongStamp = song
        return runCatching {
            colorExecutor.execute {
                if (!WaveArtworkProvenancePolicy.canReuse(song, currentArtworkSongStamp())) {
                    // Same-song lyric replacement advances the generation but
                    // does not notify songChangedListeners. Do not leave the
                    // old pending token stuck in the same-input fast path.
                    postWaveResultOrRecord(
                        post = {
                            mainHandler.post {
                                if (colorRequest.get() == request && pendingToken == token) {
                                    pendingToken = null
                                    pendingSongStamp = null
                                    inputToken = null
                                }
                            }
                        },
                        failed = {
                            waveResultDeliveryFailures.record(request, token, nextInputToken)
                        },
                    )
                    runCatching { if (!sample.isRecycled) sample.recycle() }
                    return@execute
                }
                if (colorRequest.get() != request || pendingToken != token) {
                    runCatching { if (!sample.isRecycled) sample.recycle() }
                    return@execute
                }
                val colors = processOwnedWaveSample(
                    sample = sample,
                    extract = { owned ->
                        colorsFromPalette(
                            ColorExtractor.extractThemePalette(
                                owned,
                                if (useGradient) 4 else 1
                            ).onBlackBackground,
                            useGradient
                        )
                    },
                    discard = { owned -> if (!owned.isRecycled) owned.recycle() },
                    reportFailure = { failure -> HookLogger.e(TAG, "提取音频律动颜色失败", failure) },
                )

                postWaveResultOrRecord(
                    post = {
                        mainHandler.post uiResult@{
                            if (colors != null) colorCache.put(token, colors)
                            if (!WaveArtworkProvenancePolicy.canReuse(song, currentArtworkSongStamp())) {
                                if (colorRequest.get() == request) {
                                    pendingToken = null
                                    pendingSongStamp = null
                                    inputToken = null
                                }
                                return@uiResult
                            }
                            if (colorRequest.get() != request || pendingToken != token) return@uiResult
                            pendingToken = null
                            pendingSongStamp = null
                            val currentPrefs = prefs
                            if (colors == null || currentPrefs == null || !isEnabled(currentPrefs)) {
                                if (colors == null) inputToken = null
                                return@uiResult
                            }
                            val currentGradient = IslandMusicWaveColorMode.usesCoverGradient(
                                IslandRuntimePreferenceReader.getMusicWaveColorMode(currentPrefs)
                            )
                            if (currentGradient != useGradient) return@uiResult
                            applyOptimizedColors(colors, token, song)
                        }
                    },
                    failed = {
                        waveResultDeliveryFailures.record(request, token, nextInputToken)
                        runCatching { HookLogger.w(TAG, "音频律动取色结果提交主线程失败") }
                    },
                )
            }
            true
        }.getOrElse { e ->
            runCatching { if (!sample.isRecycled) sample.recycle() }
            val currentRequest = colorRequest.get()
            val rejectedCurrent = currentRequest == request && pendingToken == token
            val retryInput = shouldRetryRejectedWaveInput(
                currentRequest = currentRequest,
                rejectedRequest = request,
                pendingToken = pendingToken,
                rejectedToken = token,
                inputToken = inputToken,
                rejectedInputToken = nextInputToken,
            )
            if (rejectedCurrent) pendingToken = null
            if (rejectedCurrent) pendingSongStamp = null
            if (retryInput) inputToken = null
            runCatching { HookLogger.e(TAG, "调度音频律动取色任务失败", e) }
            false
        }
    }

    private fun retireSupersededPendingOnReuse(token: String) {
        if (!shouldRetirePendingWaveOnReuse(pendingToken, token)) return
        // Main-thread ownership: an old A result must not overwrite a reused B palette.
        colorRequest.incrementAndGet()
        pendingToken = null
        pendingSongStamp = null
    }

    private fun applyOptimizedColors(
        colors: WaveColors,
        token: String,
        song: WaveArtworkSongStamp,
    ) {
        if (!WaveArtworkProvenancePolicy.canReuse(song, currentArtworkSongStamp())) return
        // 可见的 Lottie 不会因静态字段变化而自动重读（用户实测必须重绑才变色），
        // 因此记录应用前颜色，仅在颜色真正变化时重挂原生颜色回调。
        val colorsChanged = desiredColors != colors
        desiredSongStamp = song
        desiredColors = colors
        desiredToken = token
        if (pendingToken == token) {
            pendingToken = null
            pendingSongStamp = null
        }
        val accessor = colorAccessor ?: return
        if (!overrideApplied && nativeColors == null) {
            nativeColors = accessor.read()
        }
        // Two reflective field writes are not atomic. Claim restoration ownership
        // before writing the first field so a partial write cannot lose rollback.
        overrideApplied = true
        accessor.write(colors)
        prefs?.let { lastAppliedMode = IslandRuntimePreferenceReader.getMusicWaveColorMode(it) }
        armModeWatchdog()
        trace { "应用取色: token=$token, colors=$colors, colorsChanged=$colorsChanged" }
        if (colorsChanged) {
            reapplyLottieValueCallbacks()
        } else {
            invalidateTrackedLottieViews()
        }
    }

    /**
     * 重挂原生颜色回调（等价原生重绑时的刷新动作，不重启动画）。
     * 原生回调读取静态色字段的时机由 Lottie 回调绑定决定，字段写入本身不触发重绘取值，
     * 这就是"必须暂停/播放才变色"的根因。
     */
    private fun reapplyLottieValueCallbacks() {
        val method = registerLottieCallbackMethod
        if (method == null) {
            invalidateTrackedLottieViews()
            return
        }
        reapplyingLottieCallbacks = true
        try {
            val holders = synchronized(trackedHolders) { trackedHolders.keys.toList() }
            holders.forEach { holder ->
                runCatching { method.invoke(holder) }.onFailure { e ->
                    runCatching {
                        HookLogger.w(
                            TAG,
                            "重挂律动颜色回调失败: holder=${System.identityHashCode(holder)}",
                            e
                        )
                    }
                }
            }
            runCatching { trace { "重挂律动颜色回调: holders=${holders.size}" } }
        } finally {
            reapplyingLottieCallbacks = false
        }
        invalidateTrackedLottieViews()
    }

    private fun restoreNativeColors(rootView: ViewGroup? = null) {
        colorRequest.incrementAndGet()
        desiredColors = null
        desiredSongStamp = null
        desiredToken = null
        pendingToken = null
        pendingSongStamp = null
        inputToken = null
        lastAppliedMode = IslandMusicWaveColorMode.UNSPECIFIED
        val wasApplied = overrideApplied
        if (overrideApplied) {
            val original = checkNotNull(nativeColors) { "Missing original wave colors for rollback" }
            val accessor = checkNotNull(colorAccessor) { "Missing native wave accessor for rollback" }
            accessor.write(original)
            overrideApplied = false
        }
        if (wasApplied) {
            // 静态字段写回对可见 Lottie 不生效，必须同样重挂回调才能立即回到原生色
            reapplyLottieValueCallbacks()
        } else {
            invalidateTrackedLottieViews()
        }
        rootView?.let(::invalidateLottieViews)
    }

    private fun isEnabled(sharedPrefs: SharedPreferences): Boolean {
        return SystemUiEnhancementGate.isEnabled() && sharedPrefs.getBoolean(
            RootConstants.KEY_HOOK_ISLAND_RIGHT_ICON,
            RootConstants.DEFAULT_HOOK_ISLAND_RIGHT_ICON
        ) && IslandMusicWaveColorMode.isEnabled(
            IslandRuntimePreferenceReader.getMusicWaveColorMode(sharedPrefs)
        )
    }

    private fun withNativeAlpha(color: Int): Int {
        return (color and 0x00FFFFFF) or (NATIVE_COLOR_ALPHA shl 24)
    }

    private fun colorsFromPalette(colors: List<Int>, useGradient: Boolean): WaveColors? {
        val primary = colors.firstOrNull() ?: return null
        if (!useGradient) {
            return WaveColors(
                top = withNativeAlpha(primary),
                bottom = withNativeAlpha(primary)
            )
        }
        val gradientColors = CoverColorHelper.resolveNativeGradientColors(colors.toIntArray())
            ?: return WaveColors(
                top = withNativeAlpha(primary),
                bottom = withNativeAlpha(primary)
            )
        return WaveColors(
            top = withNativeAlpha(gradientColors.first),
            bottom = withNativeAlpha(gradientColors.second)
        )
    }

    private fun newColorExecutor(): ExecutorService {
        return Executors.newSingleThreadExecutor { task ->
            Thread(task, "HyperLyrics Enhanced-MusicWaveColor").apply { isDaemon = true }
        }
    }

    private fun invalidateTrackedLottieViews() {
        val views = synchronized(trackedLottieViews) {
            trackedLottieViews.keys.toList()
        }
        val retirement = RuntimeResourceCleanup()
        views.forEach { view -> retirement.attempt("wave Lottie view") { view.invalidate() } }
        retirement.throwIfFailed()
    }

    private fun invalidateLottieViews(view: View) {
        if (view.javaClass.name == "com.airbnb.lottie.LottieAnimationView") {
            view.invalidate()
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                invalidateLottieViews(view.getChildAt(index))
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private class SetLottieColorHook(private val methodName: String) : Hooker {
        override fun intercept(chain: Chain): Any? {
            if (SystemUiHookLifetime.retired) return chain.proceed()
            val result = chain.proceed()
            // Our own holder re-registration must not overwrite the rollback
            // snapshot or recursively launch another MediaSession fetch.
            if (reapplyingLottieCallbacks) return result
            runCatching {
                val bitmap = chain.args.firstOrNull() as? Bitmap ?: return@runCatching
                val holder = chain.thisObject
                val classLoader = holder?.javaClass?.classLoader
                if (classLoader != null && firstColorCallbacks.add(classLoader)) {
                    HookLogger.i(
                        TAG,
                        "音频律动取色首次回调: method=$methodName, " +
                            "return=${result?.javaClass?.name ?: "null"}"
                    )
                }
                nativeColors = readNativeColors(result, holder)
                trace {
                    "取色回调: method=$methodName, bitmap=${System.identityHashCode(bitmap)}, " +
                        "gen=${bitmap.generationId}, ${bitmap.width}x${bitmap.height}, " +
                        "nativeColors=$nativeColors"
                }

                val sharedPrefs = prefs ?: return@runCatching
                if (!isEnabled(sharedPrefs)) {
                    trace { "回调时功能未启用，重置覆盖状态" }
                    colorRequest.incrementAndGet()
                    desiredColors = null
                    desiredSongStamp = null
                    desiredToken = null
                    pendingToken = null
                    pendingSongStamp = null
                    inputToken = null
                    overrideApplied = false
                    invalidateTrackedLottieViews()
                    return@runCatching
                }

                runOnMain {
                    runCatching {
                        // 统一以媒体会话封面为取色源：原生缓存封面（64px 调色板位图）与
                        // 媒体封面采样指纹不同，双源调度会令颜色来回跳（闪烁）。
                        if (!refreshColorsFromMediaSession("native_color_callback", allowDeferredRetry = false)) {
                            val remembered = lastArtworkRef?.takeIf {
                                WaveArtworkProvenancePolicy.canReuse(it.song, currentArtworkSongStamp())
                            }
                            val verifiedArt = remembered?.bitmap?.get()
                            if (remembered != null && verifiedArt != null &&
                                isWaveBitmapNotRecycled(isRecycled = { verifiedArt.isRecycled })
                            ) {
                                trace { "媒体封面不可用，仅复用已确认同曲封面" }
                                scheduleOptimizedColors(verifiedArt, sharedPrefs, remembered.song)
                            }
                        }
                    }.onFailure { e ->
            HookLogger.e(TAG, "应用音频律动颜色失败", e)
                    }
                }
            }.onFailure { e ->
            HookLogger.e(TAG, "读取原生音频律动颜色失败", e)
            }
            return result
        }
    }

    private fun readNativeColors(result: Any?, holder: Any?): WaveColors? {
        val pair = result ?: return colorAccessor?.read(holder)
        val top = readPairInt(pair, "a") ?: return colorAccessor?.read(holder)
        val bottom = readPairInt(pair, "b") ?: return colorAccessor?.read(holder)
        return WaveColors(top, bottom)
    }

    private class NativeColorWriteClampHook(private val methodName: String) : Hooker {
        override fun intercept(chain: Chain): Any? {
            if (SystemUiHookLifetime.retired) return chain.proceed()
            val result = chain.proceed()
            runCatching {
                if (!overrideApplied) return@runCatching
                // Even if a song switch made our desired palette obsolete,
                // capture the host's newly written native value for rollback.
                (chain.args.firstOrNull() as? Int)?.let { value ->
                    recordNativeColor(methodName, value)
                }
                val colors = liveDesiredColors() ?: return@runCatching
                val sharedPrefs = prefs ?: return@runCatching
                if (!isEnabled(sharedPrefs)) return@runCatching
                val holder = chain.thisObject
                val classLoader = holder?.javaClass?.classLoader
                    ?: IslandMusicWaveColorHooker.module?.javaClass?.classLoader
                if (classLoader != null && firstClampHits.add(classLoader)) {
                    HookLogger.i(
                        TAG,
                        "音频律动颜色钳制首次命中: method=$methodName"
                    )
                }
                colorAccessor?.write(colors)
                trace { "钳制原生颜色写入: method=$methodName, 已恢复期望色" }
            }.onFailure { e ->
                HookLogger.e(TAG, "钳制原生音频律动颜色写入失败", e)
            }
            return result
        }
    }

    private fun recordNativeColor(methodName: String, value: Int) {
        val current = nativeColors
        nativeColors = if (methodName == "setGradientTopColor") {
            WaveColors(top = value, bottom = current?.bottom ?: value)
        } else {
            WaveColors(top = current?.top ?: value, bottom = value)
        }
    }

    private fun readPairInt(pair: Any, fieldName: String): Int? {
        return runCatching {
            val field = pair.javaClass.getDeclaredField(fieldName).apply { isAccessible = true }
            (field.get(pair) as? Number)?.toInt()
        }.getOrNull()
    }

    private class RegisterLottieCallbackHook(
        private val lottieViewField: Field,
        private val picInfoField: Field
    ) : Hooker {
        override fun intercept(chain: Chain): Any? {
            if (SystemUiHookLifetime.retired) return chain.proceed()
            val result = chain.proceed()
            runCatching {
                val holder = chain.thisObject ?: return@runCatching
                synchronized(trackedHolders) {
                    trackedHolders[holder] = true
                }
                if (!isMusicWave(picInfoField.get(holder))) return@runCatching

                val lottieView = lottieViewField.get(holder) as? View ?: return@runCatching
                synchronized(trackedLottieViews) {
                    trackedLottieViews[lottieView] = true
                }
                // 模块主动重挂回调期间不做取色调度，避免递归与重复查询
                if (reapplyingLottieCallbacks) {
                    lottieView.invalidate()
                    return@runCatching
                }
                val sharedPrefs = prefs
                val applied = sharedPrefs != null && isEnabled(sharedPrefs)
                trace {
                    "律动刷新回调: holder=${System.identityHashCode(holder)}, " +
                        "lottie=${System.identityHashCode(lottieView)}, " +
                        "lottieHash=${lottieView.hashCode()}, enabled=$applied, " +
                        "hasDesired=${desiredColors != null}"
                }
                if (sharedPrefs != null && isEnabled(sharedPrefs)) {
                    val now = SystemClock.uptimeMillis()
                    val refreshScheduled = now - lastMediaFetchAt >= MEDIA_REFRESH_MIN_INTERVAL_MS &&
                        refreshColorsFromMediaSession("lottie_rebind", allowDeferredRetry = false)
                    if (!refreshScheduled) {
                        liveDesiredColors()?.let { colorAccessor?.write(it, holder) }
                    }
                }
                lottieView.invalidate()
            }.onFailure { e ->
            HookLogger.e(TAG, "刷新音频律动动画失败", e)
            }
            return result
        }

        private fun isMusicWave(picInfo: Any?): Boolean {
            val pic = picInfo?.javaClass?.methods
                ?.firstOrNull { it.name == "getPic" && it.parameterTypes.isEmpty() }
                ?.invoke(picInfo) as? String
            return pic == "musicWave" || pic == "musicPause"
        }
    }

    private data class WaveColors(
        val top: Int,
        val bottom: Int
    )

    private data class ColorAccessor(
        val topField: Field,
        val bottomField: Field
    ) {
        fun read(holder: Any? = null): WaveColors = WaveColors(
            top = getInt(topField, holder),
            bottom = getInt(bottomField, holder)
        )

        fun write(colors: WaveColors, holder: Any? = null) {
            setInt(topField, colors.top, holder)
            setInt(bottomField, colors.bottom, holder)
        }

        private fun getInt(field: Field, holder: Any?): Int {
            return if (java.lang.reflect.Modifier.isStatic(field.modifiers)) {
                field.getInt(null)
            } else {
                field.getInt(holder)
            }
        }

        private fun setInt(field: Field, value: Int, holder: Any?) {
            if (java.lang.reflect.Modifier.isStatic(field.modifiers)) {
                field.setInt(null, value)
            } else if (holder != null) {
                field.setInt(holder, value)
            }
        }
    }
}
