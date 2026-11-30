/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.amprovider.xposed

import android.annotation.SuppressLint
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.content.Intent
import android.media.MediaDescription
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.graphics.Rect
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import android.text.style.TypefaceSpan
import android.util.Log
import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.PopupWindow
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.juren233.hyperlyricsenhanced.BuildConfig
import com.juren233.hyperlyricsenhanced.common.UIConstants
import com.juren233.hyperlyricsenhanced.common.RootConstants
import com.juren233.hyperlyricsenhanced.common.lyric.AppleOriginalMetadataPolicy
import com.juren233.hyperlyricsenhanced.common.lyric.AppleLyricsBlurPolicy
import com.juren233.hyperlyricsenhanced.common.lyric.ApplePronunciationVisibilityPolicy
import com.juren233.hyperlyricsenhanced.common.lyric.AppleSystemFontWeightPolicy
import com.juren233.hyperlyricsenhanced.common.lyric.LyricMetadataKeys
import com.juren233.hyperlyricsenhanced.common.lyric.RomanizationPolicy
import com.juren233.hyperlyricsenhanced.lyric.model.Song as LocalSong
import io.github.libxposed.api.XposedInterface.Chain
import io.github.libxposed.api.XposedModule
import io.github.proify.extensions.android.ScreenStateMonitor
import io.github.proify.extensions.inflate
import io.github.proify.extensions.json
import io.github.proify.lyricon.amprovider.xposed.hooks.AppleContentLocalizationHooks
import io.github.proify.lyricon.amprovider.xposed.hooks.AppleDebugNetworkHooks
import io.github.proify.lyricon.amprovider.xposed.hooks.AppleFrameworkMetadataHooks
import io.github.proify.lyricon.amprovider.xposed.hooks.ApplePlaybackHooks
import io.github.proify.lyricon.amprovider.xposed.hooks.FunctionalAppleMusicHookModule
import io.github.proify.lyricon.amprovider.xposed.lyrics.AppleOnlineSourceMenuHooks
import io.github.proify.lyricon.amprovider.xposed.internal.WeakIdentityMap
import io.github.proify.lyricon.amprovider.xposed.internal.ThreadLocalReentryGuard
import io.github.proify.lyricon.amprovider.xposed.internal.ThreadLocalStack
import io.github.proify.lyricon.lyric.model.Song as LyriconSong
import io.github.proify.lyricon.provider.LyriconFactory
import io.github.proify.lyricon.provider.ProviderConstants
import io.github.proify.lyricon.provider.ProviderLogo
import io.github.proify.lyricon.provider.RemotePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.ref.WeakReference
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToInt

import android.content.SharedPreferences

internal class AppleLyricsSupplementHooks(
    internal val runtime: AppleMusicProviderRuntime,
    private val preferences: () -> SharedPreferences?,
    internal val playbackHooks: () -> ApplePlaybackHooks,
    internal val onlineSourceMenuHooks: () -> AppleOnlineSourceMenuHooks,
    internal val lyricRequester: () -> LyricRequester,
    internal val catalogResolver: () -> AppleInternalCatalogResolver?,
    internal val applyConfiguredContentUiLanguageCallback: () -> Unit,
    internal val recordLyricsRequestSource: (String, String) -> Unit,
    internal val currentPlaybackQueueMediaId: () -> String?,
    internal val registeredPlaybackItems: (String) -> List<Any>,
    internal val registeredPlaybackItemId: (Any) -> String?,
    private val epoxyDataBindingFromHolderCallback: (Any?) -> Any?,
    internal val missingLyricsSupplement: () -> AppleMissingLyricsHooks,
) {
    /** Bridge module request identity from the build callback to native presentation. */
    internal val moduleLyricsPointerReceipts =
        WeakIdentityMap<Any, AppleModuleLyricsRequestOwner.Receipt>()
    internal val nativeLyricsRequestTrack = AppleNativeLyricsVisitRequestTrack()
    /** Separate equal-but-distinct JNI wrappers; provenance must never leak across pointers. */
    internal val nativeLyricsPointerOrigins =
        WeakIdentityMap<Any, AppleNativeLyricsVisitRequestTrack.Origin>()
    internal companion object {
        const val MAX_APPLE_SYSTEM_FONT_VARIATION_CACHE_ENTRIES = 64
        const val LEGACY_MODULE_PROMOTION_DELAY_MS = 1_000L
        const val SUPPLEMENT_ACTIVE_LINE_INTERVAL_MS = 300L
        const val BLANK_NATIVE_LYRICS_PAGE_RECOVERY_DELAY_MS = 1_500L
    }

    internal val application: Application
        get() = runtime.application
    internal val classLoader: ClassLoader
        get() = runtime.classLoader
    internal val hookResolver: AppleMusicHookResolver
        get() = runtime.hookResolver
    internal val hookRegistrar
        get() = runtime.hookRegistrar
    internal val mainHandler: Handler
        get() = runtime.mainHandler
    internal val contentUiLanguagePrefs: SharedPreferences?
        get() = preferences()
    /** Dedicated host-private store: song IDs and offsets never enter the global hook config. */
    private val lyricsSongOffsetStore by lazy {
        val prefs = application.getSharedPreferences(
            "hyperlyrics_enhanced_song_sync_offsets",
            android.content.Context.MODE_PRIVATE,
        )
        AppleLyricsSongOffsetStore(object : AppleLyricsSongOffsetStore.Preferences {
            override fun read(key: String): Int = prefs.getInt(key, 0)
            override fun write(key: String, value: Int?) {
                prefs.edit().apply {
                    if (value == null) remove(key) else putInt(key, value)
                }.apply()
            }
        })
    }

    /** User corrections are persisted separately from provider/AI caches and Android backup. */
    internal val lyricsLineCorrections by lazy {
        AppleLyricsLineCorrectionStore(AppleLyricsLineCorrectionFileStorage(application))
    }

    internal fun hasUserTranslationCorrection(songId: String?): Boolean =
        lyricsLineCorrections.hasAny(songId, AppleLyricsLineCorrectionStore.Field.TRANSLATION)

    internal fun hasUserPronunciationCorrection(songId: String?): Boolean =
        lyricsLineCorrections.hasAny(songId, AppleLyricsLineCorrectionStore.Field.PRONUNCIATION)

    /** Reject late editor callbacks after a track switch; refresh only the matching song. */
    internal fun changeUserLineCorrection(
        songId: String?,
        begin: Long,
        end: Long,
        sourceText: String?,
        field: AppleLyricsLineCorrectionStore.Field,
        value: String?,
    ): Boolean {
        if (songId.isNullOrBlank() || currentAppleLyricsSongId != songId) return false
        val changed = lyricsLineCorrections.update(songId, begin, end, sourceText, field, value)
        if (changed) refreshAppleLyricsSupplementPresentation(expectedSongId = songId)
        return changed
    }

    internal fun saveUserLineTranslationAndPronunciation(
        line: AppleLyricsEditableLine,
        translation: String?,
        pronunciation: String?,
    ): Boolean {
        if (line.songId != currentAppleLyricsSongId) return false
        val key = line.line
        val before = lyricsLineCorrections.correction(line.songId, key.begin, key.end, key.text)
        val saved = lyricsLineCorrections.replaceTranslationAndPronunciation(
            line.songId, key.begin, key.end, key.text, translation, pronunciation,
        )
        if (saved && before != lyricsLineCorrections.correction(
                line.songId, key.begin, key.end, key.text,
            )
        ) refreshAppleLyricsSupplementPresentation(expectedSongId = line.songId)
        return saved
    }

    internal fun lyricSyncOffsetForSong(songId: String?): Int = lyricsSongOffsetStore.get(songId)

    internal fun changeLyricSyncOffset(songId: String?, deltaMs: Int): Int? {
        if (songId.isNullOrBlank() || currentAppleLyricsSongId != songId) return null
        val next = AppleLyricsSyncOffset.nextOffsetMs(lyricsSongOffsetStore.get(songId), deltaMs)
        if (!lyricsSongOffsetStore.set(songId, next)) return null
        activeLineUpdateController.stop()
        updateSupplementActiveLine()
        return next
    }
    internal val coroutineScope by lazy { CoroutineScope(Dispatchers.Default + SupervisorJob()) }

    /** 方法发现与安装去重；各 Hook 家族独立，互不共享第一次安装判定。 */
    internal val lyricTextInstallDedup = AppleLyricsMethodInstallDedup()
    internal val nativeTextInstallDedup = AppleLyricsMethodInstallDedup()
    internal val pronunciationRenderInstallDedup = AppleLyricsMethodInstallDedup()
    internal val appleOfficialTranslationProbeGuard = ThreadLocalReentryGuard()
    internal val pronunciationDiagnostics = AppleLyricsPronunciationDiagnostics()
    internal val pronunciationState = AppleLyricsPronunciationState()
    val nativeOnlineTranslationStore = AppleNativeOnlineTranslationStore()
    internal val deferredTranslationPresentation = AppleLyricsDeferredPresentation()
    @Volatile
    internal var appleLyricsLoadMethod: Method? = null
    @Volatile
    private var activeLyricsResultObserver: Pair<WeakReference<Any>, Any>? = null
    @Volatile
    internal var appleLyricsPresentationMethod: Method? = null
    @Volatile
    internal var appleLyricsResultPresentationMethod: Method? = null
    internal val presentationBinding = AppleLyricsPresentationBinding()
    internal val playbackBinding = AppleLyricsPlaybackBinding()
    internal val currentAppleLyricsSongId: String?
        get() = presentationBinding.songId()
    private data class AppleLyricsPresentationPerformanceContext(
        val stagePrefix: String,
        val songId: String?,
        val methodName: String,
        val startedAtNanos: Long,
    )
    private val appleLyricsPresentationPerformanceContexts =
        ThreadLocalStack<AppleLyricsPresentationPerformanceContext>()
    private val appleLyricsPresentationPerformanceMethods =
        ConcurrentHashMap.newKeySet<Executable>()
    /** 已绑定「可见即隐藏」监听的 loading_progress View 与已强制的翻译按钮，按实例去重。 */
    internal val viewTracking = AppleLyricsViewTracking()
    internal val scrollPresentationState = AppleLyricsScrollPresentationState()
    internal val activeLineUpdateController by lazy {
        AppleLyricsActiveLineUpdateController(
            post = { task, delayMs -> mainHandler.postDelayed(task, delayMs) },
            intervalMs = SUPPLEMENT_ACTIVE_LINE_INTERVAL_MS,
            update = ::updateSupplementActiveLine,
        )
    }
    internal lateinit var lyricsRuntimeTarget: AppleMusicHookTarget
    private val lyricsUiTarget by lazy {
        hookResolver.resolveClass(AppleMusicHookPoint.LYRICS_UI_ON_CREATE_VIEW).target
    }
    private val lyricsSongTarget by lazy {
        hookResolver.resolveClass(AppleMusicHookPoint.APPLE_SONG_MODEL_CLASS).target
    }
    private val systemFontHooks by lazy {
        AppleSystemFontHooks(
            runtime = runtime,
            preferences = preferences,
            currentSongId = ::currentSongId,
            nativeRawWordVectorText = { nativeRawWordVectorText(it) },
            currentPlaybackPositionMs = { appleLyricsCurrentPlaybackPositionMs() },
        )
    }
    internal val blurHooks by lazy {
        AppleLyricsBlurHooks(
            runtime = runtime,
            preferences = preferences,
            playbackHooks = playbackHooks,
            currentFragment = { presentationBinding.fragment() },
            currentSongId = ::currentSongId,
            currentRevision = { nativeOnlineTranslationStore.revision() },
        )
    }
    internal val diagnostics by lazy {
        AppleLyricsDiagnostics(
            runtime = runtime,
            currentSongId = ::currentSongId,
            currentRevision = { nativeOnlineTranslationStore.revision() },
            epoxyDataBindingFromHolderCallback = epoxyDataBindingFromHolderCallback,
            bindingDiagnostic = { stage, context, details, dedupeKey -> logApplePronunciationBindingDiagnostic(stage, context, details, dedupeKey) },
            uiStateDiagnostic = { fragment, stage ->
                logAppleLyricsUiState(fragment, stage)
            },
            recyclerLifecycleDiagnostic = { recyclerView, stage -> logAppleLyricsRecyclerLifecycle(recyclerView, stage) },
            appleRecyclerViewPredicate = { isAppleRecyclerViewInstance(it) },
            holderBindingStart = { context, root ->
                pronunciationState.beginHolderBinding(context.holder)
                translationLineHighlight.beginHolderBinding(context.holder, root)
                root?.let { view ->
                    lineWideLayoutRecheck.forget(view)
                    lineWideBindingGeneration[view] =
                        (lineWideBindingGeneration[view] ?: 0L) + 1L
                }
                // A confirmed holderBound call decides reuse/replacement.
                // Clearing here recreated the same measured reading on every
                // native rebind and flickered its mask bypass foreground.
            },
            holderBound = { context, root ->
                bindLineWidePronunciation(context, root)
            },
        )
    }
    internal val lineWidePronunciationRow = AppleLineWidePronunciationRow()
    internal val lineWideLayoutRecheck by lazy { AppleNativePronunciationLayoutRecheck(this) }
    internal val translationLineHighlight = AppleNativeTranslationHighlight(
        nativeActivePositions = { recyclerView ->
            appleRecyclerAdapter(recyclerView)?.let { adapter ->
                blurHooks.appleLyricsNativeActiveAdapterPositionsOrNull(adapter)
            }
        },
        verifiedNativeTimedPosition = { recyclerView, nativeActive, positionMs ->
            appleRecyclerAdapter(recyclerView)?.let { adapter ->
                // Includes original timed rows even when their translated
                // string is blank and they have no meaning foreground.
                blurHooks.verifiedAdapterPositionForPlayback(adapter, positionMs, nativeActive)
            }
        },
        presentedSongId = { currentAppleLyricsSongId },
        presentedRevision = { nativeOnlineTranslationStore.revision() },
        currentMeaningEligible = {
            AppleNativeTranslationHighlightPolicy.eligibleKoreanMeaning(
                translationVisible = requestedAppleLyricsRowVisibility().translation,
                koreanTargetSelected = koreanTranslationTargetSelected(),
            )
        },
    )
    private val profiledNativeItemChanged by lazy {
        val point = AppleMusicHookPoint.RECYCLER_NOTIFY_ITEM_CHANGED
        if (AppleMusicHookProfiles.exactTargets(hookResolver.version, point).isEmpty()) null
        else runCatching { hookResolver.resolveMethodOrNull(point)?.method }.getOrNull()
    }
    internal val lineWideBindingGeneration =
        java.util.WeakHashMap<android.view.View, Long>()
    private val frameRefreshQueueByView =
        java.util.WeakHashMap<View, AppleLyricsFrameRefreshQueue>()
    internal val lineWideMissingDiagnosticCount = AtomicInteger()
    internal val lineWideShownDiagnosticCount = AtomicInteger()
    internal val lineWideRegisteredDiagnosticCount = AtomicInteger()
    /** Content-free C ownership anomalies; never log one event per lyric indefinitely. */
    internal val wordKeyAmbiguityDiagnosticCount = AtomicInteger()

    fun currentSongId(): String? = currentAppleLyricsSongId

    /** Exo accepted a discontinuous seek; do not wait for the fallback row's
     * next 400ms idle poll to discover a newly active reading. */
    internal fun onAcceptedPlaybackSeek(songId: String?) {
        if (songId.isNullOrBlank() || currentAppleLyricsSongId != songId) return
        val revision = nativeOnlineTranslationStore.revision()
        lineWidePronunciationRow.refreshVisibleForAcceptedSeek(songId, revision)
        translationLineHighlight.refreshForAcceptedSeek(songId, revision)
    }

    internal fun installSourceSwitchPresentationPerformanceHook(
        method: Method,
        stagePrefix: String,
    ) {
        if (!BuildConfig.DEBUG || !appleLyricsPresentationPerformanceMethods.add(method)) return
        hookRegistrar.installScopedHook(
            executable = method,
            enter = { chain ->
                val pointer = chain.args.firstOrNull()
                val songId = pointer?.let { candidate ->
                    runCatching {
                        lyricsNativeCall(
                            candidate,
                            AppleMusicRuntimeMember.LYRICS_NATIVE_POINTER_GET_METHOD,
                        )
                    }.getOrNull()?.let { this.nativeSongId(it) }
                } ?: currentAppleLyricsSongId
                if (!AppleSourceSwitchPerformanceDiagnostics.isTracing(songId)) {
                    return@installScopedHook false
                }
                val context = AppleLyricsPresentationPerformanceContext(
                    stagePrefix = stagePrefix,
                    songId = songId,
                    methodName = "${method.declaringClass.name}.${method.name}/${method.parameterCount}",
                    startedAtNanos = SystemClock.elapsedRealtimeNanos(),
                )
                appleLyricsPresentationPerformanceContexts.push(context)
                AppleSourceSwitchPerformanceDiagnostics.stageForSong(
                    songId = songId,
                    stage = "${stagePrefix}_started",
                    details = "method=${context.methodName},pointer=${pointer?.javaClass?.name ?: "none"}",
                )
                true
            },
            after = { _, _ ->
                val context = appleLyricsPresentationPerformanceContexts.current
                    ?: return@installScopedHook
                val elapsedNanos =
                    SystemClock.elapsedRealtimeNanos() - context.startedAtNanos
                AppleSourceSwitchPerformanceDiagnostics.record(
                    songId = context.songId,
                    event = context.stagePrefix,
                    durationNanos = elapsedNanos,
                    details = "method=${context.methodName}",
                )
                AppleSourceSwitchPerformanceDiagnostics.stageForSong(
                    songId = context.songId,
                    stage = "${context.stagePrefix}_finished",
                    details = "method=${context.methodName},elapsedMs=${elapsedNanos / 1_000_000.0}",
                )
            },
            exit = { appleLyricsPresentationPerformanceContexts.pop() },
        )
    }

    internal fun lyricsRuntimeMember(member: AppleMusicRuntimeMember): String =
        lyricsRuntimeTarget.runtimeMemberName(member)

    internal fun lyricsUiMember(member: AppleMusicRuntimeMember): String =
        lyricsUiTarget.runtimeMemberName(member)

    internal fun lyricsSongMember(member: AppleMusicRuntimeMember): String =
        lyricsSongTarget.runtimeMemberName(member)

    internal fun lyricsNativeCall(
        instance: Any?,
        member: AppleMusicRuntimeMember,
        vararg args: Any?,
    ): Any? = instance?.let {
        AppleReflection.call(it, lyricsRuntimeMember(member), *args)
    }

    internal fun lyricsUiField(instance: Any?, member: AppleMusicRuntimeMember): Any? =
        instance?.let { AppleReflection.field(it, lyricsUiMember(member)) }

    fun isSimplifyTraditionalLyricsEnabled(): Boolean =
        contentUiLanguagePrefs?.getBoolean(
            RootConstants.KEY_HOOK_APPLE_MUSIC_SIMPLIFY_TRADITIONAL_CONTENT,
            RootConstants.DEFAULT_HOOK_APPLE_MUSIC_SIMPLIFY_TRADITIONAL_CONTENT,
        ) == true

    /** Read from the existing configuration bridge; unknown values safely use Hangul-first. */
    internal fun pronunciationSourcePriority(): Int =
        contentUiLanguagePrefs?.getInt(
            RootConstants.KEY_HOOK_APPLE_MUSIC_PRONUNCIATION_SOURCE_PRIORITY,
            RootConstants.DEFAULT_HOOK_APPLE_MUSIC_PRONUNCIATION_SOURCE_PRIORITY,
        ) ?: RootConstants.DEFAULT_HOOK_APPLE_MUSIC_PRONUNCIATION_SOURCE_PRIORITY

    /** Apple Latin romanization is independent from the AI/online Hangul channel. */
    internal fun showNativeApplePronunciation(): Boolean =
        contentUiLanguagePrefs?.getBoolean(
            RootConstants.KEY_HOOK_APPLE_MUSIC_SHOW_NATIVE_PRONUNCIATION,
            RootConstants.DEFAULT_HOOK_APPLE_MUSIC_SHOW_NATIVE_PRONUNCIATION,
        ) ?: RootConstants.DEFAULT_HOOK_APPLE_MUSIC_SHOW_NATIVE_PRONUNCIATION

    internal fun showHangulSupplementPronunciation(): Boolean =
        contentUiLanguagePrefs?.getBoolean(
            RootConstants.KEY_HOOK_APPLE_MUSIC_SHOW_HANGUL_PRONUNCIATION,
            RootConstants.DEFAULT_HOOK_APPLE_MUSIC_SHOW_HANGUL_PRONUNCIATION,
        ) ?: RootConstants.DEFAULT_HOOK_APPLE_MUSIC_SHOW_HANGUL_PRONUNCIATION

    internal fun koreanTranslationTargetSelected(): Boolean {
        val target = contentUiLanguagePrefs?.getString(
            RootConstants.KEY_HOOK_AI_TRANS_TARGET_LANG, "한국어",
        )?.trim()?.lowercase().orEmpty()
        return target in setOf("한국어", "한국말", "korean", "ko", "ko-kr")
    }

    /** Requested row visibility; three-line is opt-in and host defaults are untouched. */
    internal fun appleLyricsDisplayMode(): Int =
        contentUiLanguagePrefs?.getInt(
            RootConstants.KEY_HOOK_APPLE_MUSIC_LYRICS_DISPLAY_MODE,
            RootConstants.DEFAULT_HOOK_APPLE_MUSIC_LYRICS_DISPLAY_MODE,
        ) ?: RootConstants.DEFAULT_HOOK_APPLE_MUSIC_LYRICS_DISPLAY_MODE

    internal fun requestedAppleLyricsRowVisibility(): AppleLyricsVisibilityPolicy.Result {
        val prefs = contentUiLanguagePrefs
        return AppleLyricsVisibilityPolicy.resolve(
            appleTranslation = PreferencesMonitor.isTranslationSelected(),
            applePronunciation = PreferencesMonitor.isPronunciationSelected(),
            mode = appleLyricsDisplayMode(),
            translationOverride = prefs?.getInt(
                RootConstants.KEY_HOOK_APPLE_MUSIC_TRANSLATION_DISPLAY_OVERRIDE,
                RootConstants.DEFAULT_HOOK_APPLE_MUSIC_LYRICS_DISPLAY_OVERRIDE,
            ) ?: RootConstants.DEFAULT_HOOK_APPLE_MUSIC_LYRICS_DISPLAY_OVERRIDE,
            pronunciationOverride = prefs?.getInt(
                RootConstants.KEY_HOOK_APPLE_MUSIC_PRONUNCIATION_DISPLAY_OVERRIDE,
                RootConstants.DEFAULT_HOOK_APPLE_MUSIC_LYRICS_DISPLAY_OVERRIDE,
            ) ?: RootConstants.DEFAULT_HOOK_APPLE_MUSIC_LYRICS_DISPLAY_OVERRIDE,
            translationMenuSelection = PreferencesMonitor.latestTranslationToggleEvent(),
            pronunciationMenuSelection = PreferencesMonitor.latestPronunciationToggleEvent(),
        )
    }

    private val translationPreferenceHitLogged = AtomicBoolean(false)
    private val pronunciationPreferenceHitLogged = AtomicBoolean(false)

    fun hookTranslationPreference() {
        val exact = hookResolver.exactLyricsPreferences()
        if (exact != null) {
            installPreferenceBindings(exact)
            return
        }
        // Base Application.onCreate is still inside the host subclass onCreate. Only
        // initialize discovered preference keys after that call returns, off the UI thread.
        mainHandler.post {
            coroutineScope.launch(Dispatchers.IO) {
                runCatching { hookResolver.discoverLyricsPreferences() }
                    .onSuccess { bindings ->
                        if (bindings != null) mainHandler.post {
                            hookRegistrar.withModule("hookTranslationPreference") {
                                installPreferenceBindings(bindings)
                            }
                        }
                    }
                    .onFailure { ProviderLogger.error("Apple Music 歌词偏好自动定位失败，其他歌词功能继续运行", it) }
            }
        }
    }

    private fun installPreferenceBindings(bindings: AppleLyricsPreferenceBindings) {
        // Keep distinct literal diagnostics for source-level regression checks and log filtering.
        // 歌词翻译偏好 Hook 已安装 / 歌词发音偏好 Hook 已安装
        // 歌词翻译偏好 Hook 首次命中 / 歌词发音偏好 Hook 首次命中
        installAppleLyricsPreferenceHooks(bindings, install = { pronunciation, binding ->
            val label = if (pronunciation) "发音" else "翻译"
            val logged = if (pronunciation) pronunciationPreferenceHitLogged else translationPreferenceHitLogged
            hookRegistrar.installHook(binding.setter, after = { chain, _ ->
                (chain.args.firstOrNull() as? Boolean)?.let { selected ->
                    if (BuildConfig.DEBUG && logged.compareAndSet(false, true)) {
                        ProviderLogger.diagnostic("Apple Music 歌词${label}偏好 Hook 首次命中: selected=$selected")
                    }
                    if (pronunciation) PreferencesMonitor.notifyPronunciationSelectedChanged(selected)
                    else PreferencesMonitor.notifyTranslationSelectedChanged(selected)
                    // Apple's menu can update its saved preference before the
                    // karaoke adapter sees the new flag. Force a full row bind
                    // with the effective visibility so Hide takes effect now.
                    clearPendingApplePronunciationRenderPlans()
                    refreshAppleLyricsSupplementPresentation(syncDisplayFlags = true)
                }
            })
            ProviderLogger.debug("Apple Music 歌词${label}偏好 Hook 已安装")
        }, onFailure = { pronunciation, error ->
            ProviderLogger.error("Apple Music 歌词偏好 Hook 降级: pronunciation=$pronunciation", error)
        })
    }


    fun hasCurrentOnlineContentConsumption(
        songId: String?,
        contentType: String,
    ): Boolean {
        if (songId.isNullOrBlank() || songId != currentAppleLyricsSongId) return false
        if (contentType == "lyrics") {
            return missingLyricsSupplement().sourceInfo(songId)?.selectedSource != null
        }
        if (contentType == "translation" && missingLyricsSupplement().hasTranslation(songId)) {
            return true
        }
        if (!isNativeOnlineTranslationEnabled()) return false
        val songNative = currentAppleLyricsNativeSong(songId) ?: return false
        val lines = currentAppleLyricsNativeLines(songNative)
        if (lines.isEmpty()) return false

        return when (contentType) {
            "translation" -> lines.any { line ->
                AppleNativeOnlineTranslationStore.sanitizeContent(
                    nativeRawLineText(
                        line,
                        lyricsRuntimeMember(
                            AppleMusicRuntimeMember.LYRICS_NATIVE_TRANSLATION_TEXT_METHOD
                        ),
                    )
                ) == null && onlineTranslationForNativeLine(line) != null
            }
            "pronunciation" -> {
                if (shouldHideMandarinPronunciation(songId = songId)) return false
                lines.any { line ->
                    val originalText = nativeOriginalLineText(line)
                    val officialPronunciation = RomanizationPolicy.sanitize(
                        originalText = originalText,
                        pronunciation = nativeRawLineText(
                            line,
                            lyricsRuntimeMember(
                                AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_TEXT_METHOD
                            ),
                        ),
                    )
                    officialPronunciation == null &&
                        onlinePronunciationForNativeLine(line) != null
                }
            }
            else -> false
        }
    }

    internal fun observePlayerLyricsViewModelResult(viewModel: Any, songId: String) {
        val resultLiveData = runCatching {
            AppleReflection.call(
                viewModel,
                lyricsRuntimeMember(
                    AppleMusicRuntimeMember.LYRICS_VIEW_MODEL_RESULT_GETTER
                ),
            )
        }.getOrNull() ?: return

        val initialValue = runCatching {
            AppleReflection.call(resultLiveData, "getValue")
        }.getOrNull()

        mainHandler.post {
            // 清理上一个 Observer，避免泄露或重复监听
            activeLyricsResultObserver?.let { (liveDataRef, oldObserver) ->
                val oldLiveData = liveDataRef.get()
                if (oldLiveData != null) {
                    runCatching {
                        AppleReflection.call(oldLiveData, "removeObserver", oldObserver)
                    }
                }
            }

            val observerClass = runCatching {
                classLoader.loadClass("androidx.lifecycle.Observer")
            }.getOrNull() ?: return@post

            val observer = java.lang.reflect.Proxy.newProxyInstance(
                classLoader,
                arrayOf(observerClass),
            ) { _, method, args ->
                if (method.name == "onChanged") {
                    val result = args?.firstOrNull()
                    if (result !== initialValue) {
                        handleNativeLyricsResultEmitted(viewModel, songId, result)
                    }
                }
                null
            }

            activeLyricsResultObserver = Pair(WeakReference(resultLiveData), observer)
            runCatching {
                AppleReflection.call(resultLiveData, "observeForever", observer)
            }.onFailure {
                ProviderLogger.debug("Apple Music 原生歌词 LiveData 观察者安装失败: ${it.message}")
            }
        }
    }

    private fun handleNativeLyricsResultEmitted(viewModel: Any, songId: String, result: Any?) {
        if (result == null) return
        val pointer = runCatching {
            AppleReflection.call(result, "getFirst")
        }.getOrNull()

        // 如果是本模块注入的三方补充模型，绝不能当作 Apple 原生歌词结果处理
        if (pointer != null && missingLyricsSupplement().isSupplementPointer(pointer)) {
            return
        }

        if (pointer != null) {
            val songNative = runCatching {
                lyricsNativeCall(pointer, AppleMusicRuntimeMember.LYRICS_NATIVE_POINTER_GET_METHOD)
            }.getOrNull()
            val nativeSongId = songNative?.let { this.nativeSongId(it) }
            if (!canReportNativeLyricsPointerAvailability(songNative, nativeSongId)) {
                // A failed JNI/reflection read is not an Apple-confirmed "no lyrics"
                // response. In particular, do not reuse the observer's song ID to
                // report a false native-empty result and trigger source takeover.
                ProviderLogger.diagnostic(
                    "Apple Music: 읽을 수 없는 가사 포인터의 가용성 판정 보류"
                )
                return
            }
            val resolvedSongId = nativeSongId ?: return
            val requester = lyricRequester()
            val moduleProven = requester.ownsViewModel(viewModel) &&
                requester.isCurrentRequest(
                    viewModel, resolvedSongId,
                    missingLyricsSupplement().supplementReceiptTrack.visitEpoch(),
                    currentPlaybackQueueMediaId()?.let {
                        MediaMetadataCache.getMetadataById(it)?.queueId
                    },
                )
            val origin = if (requester.ownsViewModel(viewModel)) null else
                nativeLyricsPointerOrigins[pointer] ?: nativeLyricsRequestTrack.claim(
                    viewModel, nativeSongId, songNative?.let { nativeLyricsQueueId(it) },
                ).also { nativeLyricsPointerOrigins[pointer] = it }
            if (!moduleProven &&
                (origin !is AppleNativeLyricsVisitRequestTrack.Origin.Verified ||
                    origin.visitEpoch != missingLyricsSupplement().supplementReceiptTrack.visitEpoch())
            ) {
                ProviderLogger.diagnostic(
                    "Apple Music: 출처가 불명확한 네이티브 결과의 가용성 변경 거부"
                )
                return
            }
            val hasLines = songNative?.let { confirmedAppleNativeSongHasLines(it) }
            if (hasLines == null) {
                ProviderLogger.diagnostic(
                    "Apple Music: 네이티브 가사 목록 조회 실패로 가용성 판정 보류"
                )
                return
            }
            ProviderLogger.info(
                "Apple Music 原生歌词请求结果已发射: id=$resolvedSongId, " +
                    "hasLines=$hasLines"
            )
            missingLyricsSupplement().onNativeLyricsState(
                songId = resolvedSongId,
                hasLines = hasLines,
            )
        } else {
            // pointer 为 null 表示 Apple 原生歌词请求已结束且无歌词（404 / 异常 / 空结果）
            val requester = lyricRequester()
            val moduleProven = requester.ownsViewModel(viewModel) &&
                requester.isCurrentRequest(
                    viewModel, songId,
                    missingLyricsSupplement().supplementReceiptTrack.visitEpoch(),
                    currentPlaybackQueueMediaId()?.let {
                        MediaMetadataCache.getMetadataById(it)?.queueId
                    },
                )
            val origin = if (requester.ownsViewModel(viewModel)) null else
                nativeLyricsRequestTrack.claimPointerless(viewModel, songId)
            if ((!moduleProven &&
                    (origin !is AppleNativeLyricsVisitRequestTrack.Origin.Verified ||
                        origin.visitEpoch != missingLyricsSupplement().supplementReceiptTrack.visitEpoch())) ||
                songId != currentPlaybackQueueMediaId()
            ) return
            val exception = runCatching {
                AppleReflection.call(result, "getSecond")
            }.getOrNull()
            ProviderLogger.info(
                "Apple Music 原生歌词请求结果已发射: id=$songId, " +
                    "result=empty, error=${exception?.javaClass?.name}"
            )
            missingLyricsSupplement().onNativeLyricsState(
                songId = songId,
                hasLines = false,
            )
        }
    }

    internal fun cleanupLyricsResultObserver() {
        mainHandler.post {
            activeLyricsResultObserver?.let { (liveDataRef, oldObserver) ->
                val oldLiveData = liveDataRef.get()
                if (oldLiveData != null) {
                    runCatching {
                        AppleReflection.call(oldLiveData, "removeObserver", oldObserver)
                    }
                }
            }
            activeLyricsResultObserver = null
        }
    }



    fun refreshAppleLyricsDisplay() {
        mainHandler.post {
            val method = appleLyricsLoadMethod ?: return@post
            val binding = playbackBinding.snapshot()
            val viewModel = binding.viewModel ?: return@post
            val item = binding.item ?: return@post
            runCatching {
                method.invoke(viewModel, item)
            }.onFailure {
                ProviderLogger.error("Apple Music 当前歌词页刷新失败", it)
            }
        }
    }

    fun refreshAppleLyricsBlurEffect() = blurHooks.refreshAppleLyricsBlurEffect()

    fun refreshAppleSystemFont() = systemFontHooks.refreshAppleSystemFont()

    fun refreshAppleSystemFontWeight() = refreshAppleSystemFont()

    internal fun scheduleAppleLyricsBlur(
        recyclerView: Any?,
        delayMs: Long = 0L,
    ) = blurHooks.scheduleAppleLyricsBlur(recyclerView, delayMs)

    internal fun refreshAppleLyricsRecyclerView(
        fragment: Any,
        expectedSongId: String?,
        expectedRevision: Long?,
        syncDisplayFlags: Boolean = false,
    ) {
        if (BuildConfig.DEBUG) {
            ProviderLogger.debug(
                "[LyricsScrollDiag] refreshAppleLyricsRecyclerView: expectedSongId=$expectedSongId, expectedRevision=$expectedRevision"
            )
        }
        val recyclerView = resolveAppleLyricsRecyclerView(fragment) ?: run {
            logAppleLyricsUiState(
                fragment = fragment,
                stage = "refresh_resolve_failed",
                expectedSongId = expectedSongId,
                expectedRevision = expectedRevision,
            )
            ProviderLogger.debug(
                "Apple Music 歌词 RecyclerView 解析失败: fragment=${fragment.javaClass.name}"
            )
            return
        }
        logAppleLyricsUiState(
            fragment = fragment,
            stage = "refresh_resolved",
            expectedSongId = expectedSongId,
            expectedRevision = expectedRevision,
        )

        val bindingTicket = presentationBinding.ticket()
        fun isRefreshCurrent(request: AppleLyricsRefreshKey): Boolean =
            presentationBinding.isCurrent(bindingTicket) &&
                (request.songId == null || bindingTicket.songId == request.songId) &&
                (request.revision == null ||
                    nativeOnlineTranslationStore.isCurrentRevision(
                        songId = request.songId,
                        revision = request.revision,
                    ))

        val recyclerViewAsView = recyclerView as? View ?: return
        val key = AppleLyricsRefreshKey(
            songId = expectedSongId,
            revision = expectedRevision,
            syncDisplayFlags = syncDisplayFlags,
            presentationGeneration = bindingTicket.generation,
        )
        val queue = synchronized(frameRefreshQueueByView) {
            frameRefreshQueueByView.getOrPut(recyclerViewAsView) {
                AppleLyricsFrameRefreshQueue()
            }
        }
        if (!queue.offer(key)) return

        fun isComputingLayout(): Boolean =
            runCatching {
                AppleReflection.call(recyclerView, "isComputingLayout") as? Boolean
            }.getOrNull() == true

        fun rebindAllRows(stage: String, layoutRetries: Int = 0) {
            val queuedRequest = queue.peek(key) ?: return
            if (!isRefreshCurrent(queuedRequest)) {
                queue.consume(key)
                return
            }
            if (isComputingLayout()) {
                if (!AppleLyricsRefreshRetryPolicy.shouldRetry(layoutRetries)) {
                    queue.consume(key)
                    ProviderLogger.error(
                        "Apple Music 歌词列表布局持续占用，取消本轮重绑: " +
                            "id=$expectedSongId, attempts=$layoutRetries"
                    )
                    return
                }
                runCatching {
                    recyclerViewAsView.postOnAnimation {
                        rebindAllRows(stage, layoutRetries + 1)
                    }
                }.onFailure {
                    queue.consume(key)
                    ProviderLogger.error("Apple Music 歌词列表重绑帧调度失败", it)
                }
                return
            }
            val request = queue.consume(key) ?: return
            if (!isRefreshCurrent(request)) return
            val adapter = appleRecyclerAdapter(recyclerView) ?: return
            val itemCount = appleRecyclerAdapterItemCount(adapter)
            if (itemCount <= 0) return
            if (request.syncDisplayFlags ||
                appleLyricsDisplayMode() != RootConstants.APPLE_MUSIC_LYRICS_MODE_APPLE
            ) {
                syncAppleLyricsAdapterDisplayFlags(adapter)
                invalidateAppleLyricsVisibleHolderTextCaches(recyclerView)
            }
            if (BuildConfig.DEBUG) {
                ProviderLogger.debug(
                    "[LyricsScrollDiag] rebindAllRows: stage=$stage, expectedSongId=$expectedSongId, itemCount=$itemCount"
                )
            }
            runCatching {
                appleRecyclerNotifyDataSetChanged(adapter)
            }.onFailure {
                ProviderLogger.error(
                    "Apple Music 歌词列表完整重绑失败: stage=$stage",
                    it,
                )
            }
            if (BuildConfig.DEBUG) {
                ProviderLogger.diagnostic(
                    "Apple Music 歌词列表已请求完整重绑: " +
                        "id=$expectedSongId, revision=${request.revision ?: "none"}, " +
                        "stage=$stage, adapter=${adapter.javaClass.name}, " +
                        "itemCount=$itemCount"
                )
            }
        }

        // Apple Music's karaoke adapter appends translation child views when it handles
        // PAYLOAD_TOGGLE_TRANSLATION. A scroll fixes duplicate rows because the normal full bind
        // clears and rebuilds the holder. Request the same full-bind path for all rows instead of
        // sending the partial translation payload or directly binding foreign-ClassLoader holders.
        try {
            recyclerViewAsView.postOnAnimation {
                rebindAllRows("next_frame")
            }
        } catch (error: Throwable) {
            queue.consume(key)
            throw error
        }
    }

    /**
     * Apple 的适配器显示开关由 ViewModel LiveData 驱动，偏好刚切换时会滞后数秒。
     * 本轮重绑若继续按旧开关执行，adapter 会整段跳过翻译/发音子行的渲染。
     */
    internal fun syncAppleLyricsAdapterDisplayFlags(adapter: Any) {
        val requested = requestedAppleLyricsRowVisibility()
        syncAppleLyricsAdapterBooleanFlag(
            adapter = adapter,
            member = AppleMusicRuntimeMember.LYRICS_ADAPTER_TRANSLATION_SELECTED_FIELD,
            selected = requested.translation,
            label = "translation",
        )
        syncAppleLyricsAdapterBooleanFlag(
            adapter = adapter,
            member = AppleMusicRuntimeMember.LYRICS_ADAPTER_PRONUNCIATION_SELECTED_FIELD,
            selected = requested.pronunciation,
            label = "pronunciation",
        )
    }

    private fun syncAppleLyricsAdapterBooleanFlag(
        adapter: Any,
        member: AppleMusicRuntimeMember,
        selected: Boolean,
        label: String,
    ) {
        runCatching {
            val name = blurHooks.lyricsAdapterMember(adapter, member)
            val previous = AppleReflection.field(adapter, name) as? Boolean
            if (previous != selected) {
                AppleReflection.setField(adapter, name, selected)
                if (BuildConfig.DEBUG) {
                    ProviderLogger.diagnostic(
                        "[LyricsToggleDiag] adapter_$label synced: $previous->$selected, " +
                            "adapter=${adapter.javaClass.name}"
                    )
                }
            }
        }.onFailure {
            ProviderLogger.debug("Apple Music 歌词适配器 $label 显示开关同步失败: $it")
        }
    }

    private fun invalidateAppleLyricsVisibleHolderTextCaches(recyclerView: Any) {
        val group = recyclerView as? ViewGroup ?: return
        var holders = 0
        var fields = 0
        for (index in 0 until group.childCount) {
            val child = group.getChildAt(index) ?: continue
            val holder = blurHooks.appleLyricsChildViewHolder(recyclerView, child) ?: continue
            holders++
            fields += clearAppleLyricsHolderTextCaches(holder)
        }
        if (BuildConfig.DEBUG) {
            val candidates = if (holders == 0) {
                runCatching {
                    blurHooks.findAppleLyricsChildViewHolderMethods(recyclerView.javaClass)
                        .joinToString(",") { "${it.name}(${it.parameterTypes.singleOrNull()?.name})" }
                }.getOrNull().orEmpty().ifBlank { "none" }
            } else {
                "-"
            }
            ProviderLogger.diagnostic(
                "[LyricsToggleDiag] holder_text_cache_cleared: " +
                    "holders=$holders, fields=$fields, candidates=$candidates"
            )
        }
    }

    internal fun refreshVisibleAppleLyricsRows(
        recyclerView: Any,
        songId: String,
        retryAfterLayout: Boolean = true,
        isCurrent: () -> Boolean = { true },
    ) {
        if (!isCurrent()) return
        if (BuildConfig.DEBUG) {
            ProviderLogger.debug(
                "[LyricsScrollDiag] refreshVisibleAppleLyricsRows: songId=$songId, retryAfterLayout=$retryAfterLayout"
            )
        }
        val recyclerViewAsView = recyclerView as? View ?: return
        val computingLayout = runCatching {
            AppleReflection.call(recyclerView, "isComputingLayout") as? Boolean
        }.getOrNull() == true
        if (computingLayout) {
            if (retryAfterLayout) {
                recyclerViewAsView.postOnAnimation {
                    refreshVisibleAppleLyricsRows(
                        recyclerView = recyclerView,
                        songId = songId,
                        retryAfterLayout = false,
                        isCurrent = isCurrent,
                    )
                }
            }
            return
        }
        val adapter = appleRecyclerAdapter(recyclerView) ?: return
        val positions = (recyclerView as? ViewGroup)
            ?.let { group ->
                (0 until group.childCount).mapNotNull { index ->
                    val child = group.getChildAt(index)
                    blurHooks.appleLyricsChildAdapterPosition(recyclerView, child)
                        .takeIf { it >= 0 }
                }
            }
            .orEmpty()
        val range = visibleAdapterRange(positions)
            ?: runCatching {
                val layoutManager = AppleReflection.call(recyclerView, "getLayoutManager")
                val first = (layoutManager?.let {
                    AppleReflection.call(it, "findFirstVisibleItemPosition")
                } as? Number)?.toInt() ?: return@runCatching null
                val childCount = (recyclerView as? ViewGroup)?.childCount ?: return@runCatching null
                visibleAdapterRange(first until (first + childCount))
            }.getOrNull()
            ?: return
        val count = range.last - range.first + 1
        runCatching {
            AppleLyricsAdapterRefreshPolicy.notifyRange(
                adapter, range, profiledNativeItemChanged,
            )
        }.onFailure {
            ProviderLogger.error(
                "Apple Music 补充歌词翻译可见行重绑失败: id=$songId, range=$range",
                it,
            )
        }
        AppleSourceSwitchPerformanceDiagnostics.record(
            songId = songId,
            event = "supplement_translation_visible_rebind",
            units = count.toLong(),
            details = "range=$range,adapter=${adapter.javaClass.name}",
        )
    }

    fun hookAppleSystemFontWeight() = systemFontHooks.hookAppleSystemFontWeight()

    fun hookAppleLyricsBlurEffect() = blurHooks.hookAppleLyricsBlurEffect()

    fun hookAppleLyricsBindingDiagnostics() = diagnostics.hookAppleLyricsBindingDiagnostics()

    fun hookAppleLyricsUiDiagnostics() = diagnostics.hookAppleLyricsUiDiagnostics()

    fun isAppleLyricsRecyclerAdapter(adapter: Any?): Boolean =
        blurHooks.isAppleLyricsRecyclerAdapter(adapter)
}
