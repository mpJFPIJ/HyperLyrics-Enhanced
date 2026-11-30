package com.juren233.hyperlyricsenhanced.root.island

/** Preserve the original sparse 4×4 alpha probe for either Bitmap backing. */
internal fun hasVisibleSampledPixels(
    width: Int,
    height: Int,
    pixelAt: (Int, Int) -> Int,
): Boolean {
    if (width <= 0 || height <= 0) return false
    val columns = minOf(width, 4)
    val rows = minOf(height, 4)
    repeat(rows) { row ->
        val y = if (rows == 1) 0 else row * (height - 1) / (rows - 1)
        repeat(columns) { column ->
            val x = if (columns == 1) 0 else column * (width - 1) / (columns - 1)
            if ((pixelAt(x, y) ushr 24) != 0) return true
        }
    }
    return false
}

/** The native pixel fallback may copy once, never recurse or retry indefinitely. */
internal fun <T : Any> primaryThenCopiedSample(
    samplePrimary: () -> Boolean,
    copy: () -> T?,
    sampleCopy: (T) -> Boolean,
    releaseCopy: (T) -> Unit,
): Boolean {
    val primary = runCatching(samplePrimary)
    if (primary.isSuccess) return primary.getOrDefault(false)

    val fallback = runCatching(copy).getOrNull() ?: return false
    val visible = runCatching { sampleCopy(fallback) }.getOrDefault(false)
    runCatching { releaseCopy(fallback) }
    return visible
}
