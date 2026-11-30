/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.createBitmap
import com.juren233.hyperlyricsenhanced.BuildConfig
import com.juren233.hyperlyricsenhanced.common.IslandAlbumCoverWhitelist
import com.juren233.hyperlyricsenhanced.common.RootConstants
import com.juren233.hyperlyricsenhanced.common.media.MediaMetadataHelper
import com.juren233.hyperlyricsenhanced.root.HookEntry
import com.juren233.hyperlyricsenhanced.root.mediacard.island.IslandExpandedMediaAmbientFlowHooker
import com.juren233.hyperlyricsenhanced.root.mediacard.island.onIslandAlbumIconUpdated
import com.juren233.hyperlyricsenhanced.root.LyriconDataBridge
import com.juren233.hyperlyricsenhanced.root.SystemUiEnhancementGate
import com.juren233.hyperlyricsenhanced.root.utils.HookLogger
import com.juren233.hyperlyricsenhanced.lyric.view.line.LyricTextPaintOwner
import io.github.libxposed.api.XposedInterface.Chain
import io.github.libxposed.api.XposedInterface.Hooker
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.ArrayDeque
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class ArtworkIdentity(
    val packageName: String,
    val title: String,
    val cacheKey: String,
)

internal fun IslandAlbumCoverStyleHooker.resolveArtworkIdentity(
    fixIcon: ImageView,
    dynamicIslandData: Any,
): ArtworkIdentity? {
    val packageName = IslandProbeUtils.extractMediaIslandInfo(dynamicIslandData)
        ?.packageName
        ?.takeIf(String::isNotBlank)
        ?: return null
    val token = MediaMetadataHelper.currentArtworkCaptureToken(
        fixIcon.context,
        packageName,
    ) ?: return null
    val lyricSong = LyriconDataBridge.currentSong
    if (IslandSlotContentAssembler.shouldRejectArtworkForTitleMismatch(
            lyricTitle = lyricSong?.name ?: LyriconDataBridge.currentSongName,
            mediaTitle = token.title,
            lyricArtist = lyricSong?.artist,
            mediaArtist = token.artist,
            mediaAlbum = token.album,
        )
    ) {
        return null
    }
    return ArtworkIdentity(packageName = packageName, title = token.title, cacheKey = token.cacheKey)
}

internal fun IslandAlbumCoverStyleHooker.ensureArtworkContinuity(imageView: ImageView, source: String): Boolean {
    if (nativeArtworkProbeOrFalse { imageView.drawable.hasUsableArtworkPixels() }) return false
    val identity = synchronized(artworkIdentityByView) {
        artworkIdentityByView[imageView]
    } ?: return false
    return tryRecoverCurrentArtwork(
        lookup = {
            MediaMetadataHelper.currentCachedArtwork(
                context = imageView.context,
                packageName = identity.packageName,
                expectedTitle = identity.title,
                expectedCacheKey = identity.cacheKey,
            )
        },
        install = { bitmap -> imageView.setImageBitmap(bitmap) },
        diagnostic = { bitmap ->
            if (BuildConfig.DEBUG) {
                HookLogger.d(
                    IslandAlbumCoverStyleHooker.TAG,
                    "渐变封面复用当前歌曲缓存: source=$source, package=${identity.packageName}, " +
                        "title=${identity.title}, size=${bitmap.width}x${bitmap.height}",
                )
            }
        },
    )
}

internal fun Drawable?.hasUsableArtworkPixels(): Boolean {
    val drawable = this ?: return false
    return nativeArtworkProbeOrFalse {
        if (drawable !is BitmapDrawable) {
            drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0
        } else {
            val bitmap = drawable.bitmap
            bitmap != null && IslandAlbumCoverStyleHooker.hasVisibleArtworkPixels(bitmap)
        }
    }
}

internal fun IslandAlbumCoverStyleHooker.scheduleNativeArtworkCapture(fixIcon: ImageView, dynamicIslandData: Any) {
    val packageName = IslandProbeUtils.extractMediaIslandInfo(dynamicIslandData)
        ?.packageName
        ?.takeIf(String::isNotBlank)
        ?: return
    val request = artworkCaptureRequests.begin(fixIcon)
    val hostReference = WeakReference(fixIcon)
    CAPTURE_DELAYS_MS.forEach { delayMs ->
        val callback = artworkCaptureRequests.callback(
            hostReference,
            request,
            onFailure = { failure ->
                HookLogger.w(IslandAlbumCoverStyleHooker.TAG, "原生封面延迟采集回调失败", failure)
            },
        ) { target ->
            val token = MediaMetadataHelper.currentArtworkCaptureToken(
                target.context,
                packageName,
            ) ?: return@callback
            val lyricSong = LyriconDataBridge.currentSong
            if (IslandSlotContentAssembler.shouldRejectArtworkForTitleMismatch(
                    lyricTitle = lyricSong?.name
                        ?: LyriconDataBridge.currentSongName,
                    mediaTitle = token.title,
                    lyricArtist = lyricSong?.artist,
                    mediaArtist = token.artist,
                    mediaAlbum = token.album,
                )
            ) {
                return@callback
            }
            val capture = target.drawable.toCaptureBitmap(target) ?: return@callback
            publishOwnedCapture(
                sample = capture.bitmap,
                owned = capture.owned,
                publish = { sample ->
                    MediaMetadataHelper.cacheCapturedArtwork(
                        context = target.context,
                        token = token,
                        bitmap = sample,
                        logger = HookLogger,
                    )
                },
                complete = { artworkCaptureRequests.complete(target, request) },
                discard = { sample -> if (!sample.isRecycled) sample.recycle() },
                reportFailure = { failure ->
                    HookLogger.w(IslandAlbumCoverStyleHooker.TAG, "原生封面缓存提交/临时位图释放失败", failure)
                },
            )
        }
        attemptNativeArtworkPost(
            post = { fixIcon.postDelayed(callback, delayMs) },
            reportRejected = {
                if (BuildConfig.DEBUG) {
                    HookLogger.d(IslandAlbumCoverStyleHooker.TAG, "原生封面采集延迟排队被拒绝: delay=$delayMs")
                }
            },
            reportFailure = { failure ->
                HookLogger.w(IslandAlbumCoverStyleHooker.TAG, "原生封面采集延迟排队失败: delay=$delayMs", failure)
            },
        )
    }
}

internal fun Drawable?.toCaptureBitmap(view: ImageView): CapturedBitmap? {
    val drawable = this ?: return null
    if (drawable is BitmapDrawable) {
        return drawable.bitmap
            ?.takeIf{ IslandAlbumCoverStyleHooker.hasVisibleArtworkPixels(it) }
            ?.let { CapturedBitmap(it, owned = false) }
    }
    val sourceWidth = drawable.intrinsicWidth.takeIf { it > 0 }
        ?: view.width.takeIf { it > 0 }
        ?: return null
    val sourceHeight = drawable.intrinsicHeight.takeIf { it > 0 }
        ?: view.height.takeIf { it > 0 }
        ?: return null
    val maxDimension = maxOf(sourceWidth, sourceHeight)
    val scale = if (maxDimension > IslandAlbumCoverStyleHooker.CAPTURE_MAX_DIMENSION) {
        IslandAlbumCoverStyleHooker.CAPTURE_MAX_DIMENSION.toFloat() / maxDimension.toFloat()
    } else {
        1f
    }
    val width = (sourceWidth * scale).toInt().coerceAtLeast(1)
    val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
    // Source getter faults must happen before we allocate an owned sample.
    val oldBounds = runCatching { Rect(drawable.bounds) }.getOrNull() ?: return null
    val bitmap = createBitmap(width, height)
    return captureRestoringSource(
        capture = {
            drawable.setBounds(0, 0, width, height)
            drawable.draw(Canvas(bitmap))
            bitmap.takeIf { IslandAlbumCoverStyleHooker.hasVisibleArtworkPixels(it) }?.let {
                CapturedBitmap(it, owned = true)
            }
        },
        restore = { drawable.bounds = oldBounds },
        discard = { if (!bitmap.isRecycled) bitmap.recycle() },
        reportCleanupFailure = { failure ->
            HookLogger.w(IslandAlbumCoverStyleHooker.TAG, "原生封面临时位图/源边界恢复失败", failure)
        },
    )
}

internal fun IslandAlbumCoverStyleHooker.hasVisibleArtworkPixels(bitmap: Bitmap): Boolean {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return false
    return primaryThenCopiedSample(
        samplePrimary = {
            hasVisibleSampledPixels(bitmap.width, bitmap.height, bitmap::getPixel)
        },
        copy = { bitmap.copy(Bitmap.Config.ARGB_8888, false) },
        sampleCopy = { copy ->
            hasVisibleSampledPixels(copy.width, copy.height, copy::getPixel)
        },
        releaseCopy = { copy -> if (!copy.isRecycled) copy.recycle() },
    )
}

internal data class CapturedBitmap(
    val bitmap: Bitmap,
    val owned: Boolean,
)

internal data class CoverVisualSnapshot(
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
    val coverWidth: Int,
    val coverHeight: Int,
    val smallIsland: Boolean,
    val gradientBandFraction: Float,
    val islandColor: Int,
)

internal data class TextShadowTargetSnapshot(
    val view: View,
    val paint: Paint,
    val radius: Float,
    val dx: Float,
    val dy: Float,
    val color: Int,
)

