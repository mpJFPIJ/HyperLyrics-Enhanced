package com.juren233.hyperlyricsenhanced.service.source

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.toColorInt
import com.juren233.hyperlyricsenhanced.common.image.AlbumImageHelper
import com.juren233.hyperlyricsenhanced.lyric.ConfigRepository
import com.juren233.hyperlyricsenhanced.lyric.DynamicLyricData
import com.juren233.hyperlyricsenhanced.lyric.LrcLine
import com.juren233.hyperlyricsenhanced.service.NotificationPresenter
import com.juren233.hyperlyricsenhanced.service.scheduler.LyricScheduler
import com.juren233.hyperlyricsenhanced.service.scheduler.LyricSchedulerListener
import com.juren233.hyperlyricsenhanced.utils.LogManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import com.juren233.hyperlyricsenhanced.common.RootConstants
import com.juren233.hyperlyricsenhanced.common.ClassicAodSongInfoConfig
import com.juren233.hyperlyricsenhanced.common.ServiceConstants
import com.juren233.hyperlyricsenhanced.common.UIConstants

class AppLyricSink(
    private val context: Context,
    private val scope: CoroutineScope,
    private val notificationPresenter: NotificationPresenter
) : LyricSchedulerListener {
    @Volatile
    private var currentSongIdentifier = ""
    private var cachedNotificationEnabled = false
    private var lastPermissionCheckTime = 0L
    private val permissionCheckInterval = 30_000L

    @Volatile
    private var cachedLyricLines: List<LrcLine>? = null
    @Volatile
    private var cachedRawInput: AppLyricRawInputKey? = null

    private val sourceManager = ServiceSourceManager(context)
    private val lyricScheduler = LyricScheduler(context, scope, this)
    private val songNoticeLock = Any()
    @Volatile
    private var latestProcessedSongEpoch = -1L
    @Volatile
    private var latestNotifiedSongEpoch = -1L

    private var collectJob: Job? = null
    @Volatile
    private var fetchJob: Job? = null
    @Volatile
    private var activeFetchRawInput: AppLyricRawInputKey? = null
    @Volatile
    private var previousLyricSource: Int? = null
    @Volatile
    private var isCurrentlyPlaying: Boolean = false
    @Volatile
    private var lastDispatchedLrc: String = ""
    @Volatile
    private var currentSyncData: SyncData? = null

    /**
     * 取词代次。新 fetch 启动、切歌、停止、清空状态时自增；
     * Some providers run blocking IO even when coroutine cancellation occurs.
     * Revalidate this generation after IO returns so an obsolete result never
     * revives an older song or scheduler (Issue #34).
     */
    private val fetchGeneration = AtomicLong(0L)

    fun startCollecting(lyricUpdateFlow: Flow<SyncData>, newSongFlow: Flow<Long>) {
        // Metadata snapshots, early song notices and fetch publications must
        // share the service Main dispatcher to avoid check/commit races.
        collectJob = scope.launch {
            lyricUpdateFlow.conflate().collectLatest { data -> processSyncData(data) }
        }
        scope.launch {
            newSongFlow.collect { songEpoch ->
                synchronized(songNoticeLock) {
                    latestNotifiedSongEpoch = maxOf(latestNotifiedSongEpoch, songEpoch)
                    if (AppLyricFetchPolicy.shouldRetireForEarlySongNotice(
                            songEpoch, latestProcessedSongEpoch,
                        )
                    ) {
                        fetchJob?.cancel()
                        fetchJob = null
                        fetchGeneration.incrementAndGet()
                        activeFetchRawInput = null
                        lyricScheduler.stop()
                    }
                }
            }
        }
    }

    fun stop() {
        collectJob?.cancel()
        collectJob = null
        fetchJob?.cancel()
        fetchJob = null
        fetchGeneration.incrementAndGet()
        activeFetchRawInput = null
        previousLyricSource = null
        lyricScheduler.stop()
    }

    fun clearState() {
        fetchJob?.cancel()
        fetchJob = null
        fetchGeneration.incrementAndGet()
        activeFetchRawInput = null
        previousLyricSource = null
        currentSongIdentifier = ""
        isCurrentlyPlaying = false
        cachedLyricLines = null
        cachedRawInput = null
        lastDispatchedLrc = ""
        lyricScheduler.stop()
        DynamicLyricData.clearBitmaps()
        DynamicLyricData.updateLoadingAlbumArt(false)
        DynamicLyricData.updateFetchingLyrics(false)
        DynamicLyricData.updateAnchor(0L, false)
        DynamicLyricData.updateTrackInfo("", "", "")
        DynamicLyricData.updateRightTitles(" ", " ", " ", " ", 0L, false, "")
        notificationPresenter.clearNotifications()
    }

    private fun suspendLyricPresentation() {
        fetchJob?.cancel()
        fetchJob = null
        fetchGeneration.incrementAndGet()
        activeFetchRawInput = null
        lyricScheduler.stop()
        DynamicLyricData.updateFetchingLyrics(false)
    }

    private suspend fun processSyncData(data: SyncData) {
        val obsoleteSongEvent = synchronized(songNoticeLock) {
            if (data.songEpoch < latestNotifiedSongEpoch) true
            else {
                latestProcessedSongEpoch = maxOf(latestProcessedSongEpoch, data.songEpoch)
                false
            }
        }
        if (obsoleteSongEvent) return
        if (data.currentPackageName.isEmpty()) {
            clearState()
            return
        }

        val sp = context.getSharedPreferences(UIConstants.PREF_NAME, Context.MODE_PRIVATE)
        val enableDynamicIsland = sp.getBoolean(RootConstants.KEY_HOOK_ENABLE_DYNAMIC_ISLAND, RootConstants.DEFAULT_HOOK_ENABLE_DYNAMIC_ISLAND)
        val classicAodSongInfoEnabled = sp.getBoolean(
            RootConstants.KEY_HOOK_ENABLE_AOD_LYRICS,
            RootConstants.DEFAULT_HOOK_ENABLE_AOD_LYRICS,
        ) && ClassicAodSongInfoConfig.displayStyle(sp) ==
            RootConstants.AOD_SONG_INFO_DISPLAY_STYLE_FOCUS_NOTIFICATION
        val pauseListening = !enableDynamicIsland && !classicAodSongInfoEnabled
        val isWhitelisted = ConfigRepository.whitelistState.value.contains(data.currentPackageName)
        LogManager.d(
            "AppLyricSink",
            "processSyncData: 超级岛开关=$enableDynamicIsland, 经典AOD歌曲信息=$classicAodSongInfoEnabled, " +
                "白名单通过=$isWhitelisted, pkg=${data.currentPackageName}"
        )

        if (pauseListening || (!isWhitelisted && !classicAodSongInfoEnabled)) {
            suspendLyricPresentation()
            isCurrentlyPlaying = false
            DynamicLyricData.updateAnchor(data.position, false)
            DynamicLyricData.updateRightTitles(
                islandText = " ",
                notificationText = " ",
                newSongLyric = " ",
                newSongInfo = " ",
                newDuration = 0L,
                newIsPlaying = false,
                newPackageName = data.currentPackageName
            )
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastPermissionCheckTime > permissionCheckInterval) {
            cachedNotificationEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            lastPermissionCheckTime = now
        }
        if (!cachedNotificationEnabled) {
            LogManager.w("AppLyricSink", "通知权限未授予，跳过处理")
            suspendLyricPresentation()
            isCurrentlyPlaying = false
            DynamicLyricData.updateAnchor(data.position, false)
            return
        }

        DynamicLyricData.updateAnchor(data.position, data.isPlaying)

        val isSongChanged = data.isNewSong || currentSongIdentifier != data.identifier

        if (isSongChanged) {
            val progressColorEnabled = sp.getBoolean(ServiceConstants.KEY_NOTIFICATION_PROGRESS_COLOR, ServiceConstants.DEFAULT_NOTIFICATION_PROGRESS_COLOR)
            val highlightColorEnabled = sp.getBoolean(ServiceConstants.KEY_NOTIFICATION_HIGHLIGHT_COLOR, ServiceConstants.DEFAULT_NOTIFICATION_HIGHLIGHT_COLOR)
            val songInfoHighlightColorEnabled = sp.getBoolean(ServiceConstants.KEY_NOTIFICATION_SONG_INFO_HIGHLIGHT_COLOR, ServiceConstants.DEFAULT_NOTIFICATION_SONG_INFO_HIGHLIGHT_COLOR)

            val shouldExtract = progressColorEnabled || highlightColorEnabled || songInfoHighlightColorEnabled

            val colors = if (shouldExtract) {
                // Palette extraction scales and inspects bitmap pixels; it
                // must not block Main while metadata/ticker commits serialize.
                withContext(Dispatchers.Default) { AlbumImageHelper.extractColors(data.albumBitmap) }
            } else {
                val default = "#E0E0E0".toColorInt()
                AlbumImageHelper.ExtractedColors(default, default)
            }
            // The bitmap calculation may have been superseded by a new song
            // notice while on Default. Never publish that older palette.
            if (data.songEpoch < latestNotifiedSongEpoch) return
            LogManager.d("AppLyricSink", "正在提取封面取色: 主色=${String.format("#%06X", 0xFFFFFF and colors.main)}, 次色=${String.format("#%06X", 0xFFFFFF and colors.secondary)}")
            DynamicLyricData.updateColor(colors.main, colors.secondary)
        }

        // 1. 新歌初始化与缓存清空
        if (isSongChanged) {
            synchronized(songNoticeLock) {
                fetchJob?.cancel()
                fetchJob = null
                fetchGeneration.incrementAndGet()
                activeFetchRawInput = null
                currentSongIdentifier = data.identifier
            }
            cachedLyricLines = null
            cachedRawInput = null
            DynamicLyricData.updateFetchingLyrics(false)
            lyricScheduler.stop()

            // 一切歌，就发送 艺术家 - 标题 的通知，当作占位符
            val placeholder = if (data.identityArtist.isNotBlank()) {
                "${data.identityArtist} - ${data.identityTitle}"
            } else {
                data.identityTitle
            }
            lastDispatchedLrc = placeholder
            notificationPresenter.dispatchLyricContent(placeholder, data, false)
            notificationPresenter.updateState(DynamicLyricData.currentState, force = true)
        }

        val playStateChanged = data.isPlaying != isCurrentlyPlaying
        isCurrentlyPlaying = data.isPlaying
        currentSyncData = data

        val lyricSource = sp.getInt(ServiceConstants.KEY_SERVICE_LYRIC_SOURCE, ServiceConstants.DEFAULT_SERVICE_LYRIC_SOURCE)
        val sourceChanged = AppLyricFetchPolicy.sourceChanged(previousLyricSource, lyricSource)
        previousLyricSource = lyricSource
        if (sourceChanged && !isSongChanged) {
            fetchJob?.cancel()
            fetchJob = null
            fetchGeneration.incrementAndGet()
            activeFetchRawInput = null
            cachedLyricLines = null
            cachedRawInput = null
            lastDispatchedLrc = ""
            DynamicLyricData.updateFetchingLyrics(false)
            lyricScheduler.stop()
        }

        // 2. 本地元数据与在线歌词获取和解析（如果在歌曲生命周期中延迟到达或需要重新解析）
        val source = sourceManager.getSource(lyricSource)
        val currentRawInput = AppLyricFetchPolicy.inputKey(
            lyricSource, data.lyricInfoRaw, data.lyricRaw,
        )
        // A -> B -> A while B is in flight must revoke B, even though the
        // existing A cache means no *new* fetch is necessary.
        if (AppLyricFetchPolicy.shouldCancelStaleFetch(
                fetchJob?.isActive == true, activeFetchRawInput, currentRawInput,
            )
        ) {
            fetchJob?.cancel()
            fetchJob = null
            fetchGeneration.incrementAndGet()
            activeFetchRawInput = null
        }

        val needFetchLyrics = AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = cachedLyricLines != null,
            cachedRawInput = cachedRawInput,
            currentRawInput = currentRawInput,
            activeFetch = fetchJob?.isActive == true,
            activeFetchRawInput = activeFetchRawInput,
        )

        if (data.songEpoch < latestNotifiedSongEpoch) return
        if (needFetchLyrics && lyricSource != ServiceConstants.LYRIC_SOURCE_TITLE) {
            fetchJob?.cancel()
            val generation = fetchGeneration.incrementAndGet()
            activeFetchRawInput = currentRawInput
            fetchJob = scope.launch {
                val isOnline = lyricSource == ServiceConstants.LYRIC_SOURCE_ONLINE
                try {
                    var attempt = 0
                    while (true) {
                        if (attempt > 0) {
                            val retryDelay = AppLyricFetchPolicy.onlineRetryDelayMs(lyricSource, attempt)
                                ?: break
                            delay(retryDelay)
                        }
                        if (isOnline) DynamicLyricData.updateFetchingLyrics(true)
                        var fetchFailed = false
                        val rawLines = try {
                            withContext(Dispatchers.IO) { source.getLyrics(data) }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            fetchFailed = true
                            LogManager.w(
                                "AppLyricSink",
                                "歌词获取失败，按退避策略重试: type=${failure.javaClass.simpleName}",
                            )
                            null
                        }

                        // Superseded fetches may finish despite cancellation.
                        // Verify and publish on Main using the newest state.
                        val latest = currentSyncData
                        if (latest == null || currentSongIdentifier != data.identifier ||
                            latest.identifier != data.identifier || latest.songEpoch != data.songEpoch ||
                            fetchGeneration.get() != generation ||
                            data.songEpoch < latestNotifiedSongEpoch
                        ) break
                        if (!fetchFailed && !rawLines.isNullOrEmpty()) {
                            cachedLyricLines = rawLines
                            cachedRawInput = currentRawInput
                            lastDispatchedLrc = ""
                            lyricScheduler.updateLyrics(rawLines, isSongChanged)
                            lyricScheduler.updateSyncData(latest)
                            lyricScheduler.startSchedulers(
                                isSongChanged, playStateChanged || latest.isPlaying != data.isPlaying,
                            )
                            notificationPresenter.updateState(DynamicLyricData.currentState, force = true)
                        } else if (!fetchFailed) {
                            // 歌词拉取完成但为空，代表“歌词源无数据”静态状态
                            cachedLyricLines = emptyList()
                            cachedRawInput = currentRawInput
                            lyricScheduler.updateLyrics(null, isSongChanged)
                            lyricScheduler.updateSyncData(latest)
                            lyricScheduler.startSchedulers(
                                isSongChanged, playStateChanged || latest.isPlaying != data.isPlaying,
                            )

                            val noLyricText = context.getString(com.juren233.hyperlyricsenhanced.R.string.no_lyric_data)
                            if (lastDispatchedLrc != noLyricText) {
                                lastDispatchedLrc = noLyricText
                                notificationPresenter.dispatchLyricContent(noLyricText, latest, false)
                                notificationPresenter.updateState(DynamicLyricData.currentState, force = true)
                            }
                        }
                        if (!isOnline || !rawLines.isNullOrEmpty()) break
                        // Keep the no-lyric placeholder visible but do not keep
                        // the UI stuck in an active fetching state during backoff.
                        DynamicLyricData.updateFetchingLyrics(false)
                        attempt++
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    LogManager.w(
                        "AppLyricSink",
                        "歌词获取失败，等待后续媒体更新重试: type=${failure.javaClass.simpleName}",
                    )
                } finally {
                    if (fetchGeneration.get() == generation) {
                        if (isOnline) DynamicLyricData.updateFetchingLyrics(false)
                    }
                }
            }
        } else if (lyricSource == ServiceConstants.LYRIC_SOURCE_TITLE && cachedLyricLines == null) {
            // 如果是 Title 模式本身，切歌后立刻标记 cachedLyricLines 为 emptyList 以终止“获取中”挂起态，走静态标题通道
            cachedLyricLines = emptyList()
        }

        // 3. 通知分发与调度器控制
        val linesCache = cachedLyricLines
        if (linesCache != null) {
            if (linesCache.isNotEmpty()) {
                // 有有效的滚动歌词：更新调度状态
                lyricScheduler.updateLyrics(linesCache, isSongChanged)
                lyricScheduler.updateSyncData(data)
                lyricScheduler.startSchedulers(isSongChanged, playStateChanged)
            } else {
                // 静态无歌词状态，或者 Title 模式
                if (lyricSource == ServiceConstants.LYRIC_SOURCE_TITLE) {
                    val titleChanged = data.dynamicTitle != lastDispatchedLrc
                    if (isSongChanged || playStateChanged || titleChanged) {
                        lastDispatchedLrc = data.dynamicTitle
                        notificationPresenter.dispatchLyricContent(data.dynamicTitle, data, false)
                        notificationPresenter.updateState(DynamicLyricData.currentState, force = isSongChanged || playStateChanged)
                    }
                } else {
                    // “歌词源无数据”静态通知：仅在状态改变或歌曲切换时发送，不跑 Ticker 调度器
                    val noLyricText = context.getString(com.juren233.hyperlyricsenhanced.R.string.no_lyric_data)
                    val textChanged = noLyricText != lastDispatchedLrc
                    if (isSongChanged || playStateChanged || textChanged) {
                        lastDispatchedLrc = noLyricText
                        notificationPresenter.dispatchLyricContent(noLyricText, data, false)
                        notificationPresenter.updateState(DynamicLyricData.currentState, force = isSongChanged || playStateChanged)
                    }
                }

                // 进度条依然可以在后台运行（若有配置开启），但歌词 ticker 不会启动
                if (isSongChanged || playStateChanged) {
                    lyricScheduler.updateSyncData(data)
                    lyricScheduler.startSchedulers(isSongChanged, playStateChanged)
                }
            }
        }
    }

    override fun onLyricTick(lyricText: String, data: SyncData) {
        notificationPresenter.dispatchLyricContent(lyricText, data, true)
        notificationPresenter.updateState(DynamicLyricData.currentState, force = true)
    }

    override fun onProgressTick(progressPercent: Float) {
        DynamicLyricData.emitProgress(progressPercent)
    }
}
