package com.juren233.hyperlyricsenhanced.root.mediacard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import kotlin.math.sqrt

internal object MediaArtworkSampler {
    private const val MAX_SAMPLE_PIXELS = 100 * 100

    fun sample(bitmap: Bitmap): Bitmap? {
        val (sourceWidth, sourceHeight) = validMediaBitmapSize(
            isRecycled = { bitmap.isRecycled },
            width = { bitmap.width },
            height = { bitmap.height },
        ) ?: return null
        val pixelCount = sourceWidth.toLong() * sourceHeight
        if (pixelCount <= MAX_SAMPLE_PIXELS) {
            return runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        }
        val scale = sqrt(MAX_SAMPLE_PIXELS.toDouble() / pixelCount)
        val width = (sourceWidth * scale).toInt().coerceAtLeast(1)
        val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
        val scaled = runCatching {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        }.getOrNull() ?: return null
        return normalizeOwnedScaledArtwork(
            sample = scaled,
            isAccepted = { scaled -> scaled.config == Bitmap.Config.ARGB_8888 },
            convert = { scaled -> scaled.copy(Bitmap.Config.ARGB_8888, false) },
            discard = { scaled -> if (!scaled.isRecycled) scaled.recycle() },
        )
    }

    fun sample(drawable: Drawable): Bitmap? {
        if (drawable is BitmapDrawable) {
            safeMediaDrawableRead { drawable.bitmap }?.let { return sample(it) }
        }
        val sourceWidth = positiveMediaDrawableDimension { drawable.intrinsicWidth } ?: return null
        val sourceHeight = positiveMediaDrawableDimension { drawable.intrinsicHeight } ?: return null
        val pixelCount = sourceWidth.toLong() * sourceHeight
        val scale = if (pixelCount > MAX_SAMPLE_PIXELS) {
            sqrt(MAX_SAMPLE_PIXELS.toDouble() / pixelCount)
        } else {
            1.0
        }
        val width = (sourceWidth * scale).toInt().coerceAtLeast(1)
        val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
        // Native bounds access can throw; read before owning any temporary bitmap.
        val originalBounds = runCatching { Rect(drawable.bounds) }.getOrNull() ?: return null
        return captureOwnedMediaSample(
            allocate = { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) },
            draw = { result ->
                drawable.setBounds(0, 0, width, height)
                drawable.draw(Canvas(result))
            },
            restore = { drawable.bounds = originalBounds },
            discard = { result -> if (!result.isRecycled) result.recycle() },
        )
    }

    fun fingerprint(bitmap: Bitmap): Long {
        var hash = 1125899906842597L
        hash = hash * 31 + bitmap.width
        hash = hash * 31 + bitmap.height
        val stepX = maxOf(1, bitmap.width / 16)
        val stepY = maxOf(1, bitmap.height / 16)
        for (x in 0 until bitmap.width step stepX) {
            for (y in 0 until bitmap.height step stepY) {
                hash = hash * 31 + bitmap.getPixel(x, y).toLong()
            }
        }
        return hash
    }
}
