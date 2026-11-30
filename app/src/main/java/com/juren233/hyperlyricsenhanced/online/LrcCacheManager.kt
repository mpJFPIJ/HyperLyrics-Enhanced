package com.juren233.hyperlyricsenhanced.online

import android.content.Context
import com.juren233.hyperlyricsenhanced.lyric.LrcLine
import com.juren233.hyperlyricsenhanced.utils.LogManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.util.AtomicFile
import java.io.File

object LrcCacheManager {
    private const val MAX_LRC_CACHE_BYTES = 4 * 1024 * 1024
    private val cacheMutex = Mutex()

    private fun getCacheDir(context: Context): File {
        val dir = context.externalCacheDir ?: File(context.cacheDir, "online_lyrics")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun findCacheFile(
        context: Context,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
    ): File? = LrcCacheFilePolicy.findExistingFile(
        getCacheDir(context), title, artist, album, durationMs,
    )

    suspend fun getLyricFromCache(
        context: Context,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
    ): List<LrcLine>? = withContext(Dispatchers.IO) {
        cacheMutex.withLock {
            LogManager.d("LrcCache", "正在查找缓存")
            val file = findCacheFile(context, title, artist, album, durationMs)
            val readableFile = file?.let(OnlineAtomicCacheFilePolicy::readableSource)
            if (file != null && readableFile != null) {
                if (readableFile.length() > MAX_LRC_CACHE_BYTES) {
                    LogManager.w("LrcCache", "跳过过大的缓存")
                    return@withLock null
                }
                val content = try {
                    OnlineAtomicCacheFilePolicy.openRead(file) { AtomicFile(file).openRead() }.use {
                        LrcCacheCodec.decode(
                            OnlineBytePayloadLimit.read(it, MAX_LRC_CACHE_BYTES).toString(Charsets.UTF_8),
                        )
                    }
                } catch (e: Exception) {
                    LogManager.w("LrcCache", "缓存读取失败: ${e.javaClass.simpleName}")
                    null
                }
                if (content != null) {
                    file.setLastModified(System.currentTimeMillis())
                    LogManager.d("LrcCache", "缓存命中: 大小=${file.length()}B")
                }
                return@withLock content
            }
            LogManager.d("LrcCache", "缓存未命中")
            null
        }
    }

    suspend fun saveLyricToCache(
        context: Context,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        lines: List<LrcLine>,
    ) = withContext(Dispatchers.IO) {
        cacheMutex.withLock {
            val fileName = LrcCacheFilePolicy.fileName(title, artist, album, durationMs)
            val file = File(getCacheDir(context), fileName)
            try {
                val bytes = LrcCacheCodec.encode(lines).toByteArray(Charsets.UTF_8)
                if (bytes.size > MAX_LRC_CACHE_BYTES) {
                    LogManager.w("LrcCache", "跳过过大的歌词缓存")
                    return@withLock
                }
                val atomic = AtomicFile(file)
                val output = atomic.startWrite()
                try {
                    output.write(bytes)
                    atomic.finishWrite(output)
                    LogManager.d("LrcCache", "正在保存缓存: 大小=${bytes.size}B")
                } catch (failure: Exception) {
                    atomic.failWrite(output)
                    throw failure
                }
            } catch (e: Exception) {
                LogManager.w("LrcCache", "缓存保存失败: ${e.javaClass.simpleName}")
            }
        }
    }
}
