package com.juren233.hyperlyricsenhanced.service.source

import com.juren233.hyperlyricsenhanced.common.ServiceConstants

/** Structural lyric metadata identity: no String.hashCode collisions or
 * AUTO fallback masking a changed LRC behind an unchanged lyricInfo value. */
internal data class AppLyricRawInputKey(val lyricInfoRaw: String?, val lyricRaw: String?)

/** A pending fetch with unchanged inputs must not restart on every MediaSession tick.
 * A finished fetch without a cache entry, however, is eligible for a retry. */
internal object AppLyricFetchPolicy {
    fun shouldRetireForEarlySongNotice(notifiedEpoch: Long, processedEpoch: Long): Boolean =
        notifiedEpoch > processedEpoch

    fun sourceChanged(previousSource: Int?, newSource: Int): Boolean =
        previousSource != null && previousSource != newSource

    fun inputKey(source: Int, lyricInfoRaw: String?, lyricRaw: String?): AppLyricRawInputKey =
        when (source) {
            ServiceConstants.LYRIC_SOURCE_AUTO -> AppLyricRawInputKey(lyricInfoRaw, lyricRaw)
            ServiceConstants.LYRIC_SOURCE_LYRIC_INFO -> AppLyricRawInputKey(lyricInfoRaw, null)
            ServiceConstants.LYRIC_SOURCE_LRC -> AppLyricRawInputKey(null, lyricRaw)
            else -> AppLyricRawInputKey(null, null)
        }

    fun shouldCancelStaleFetch(
        activeFetch: Boolean,
        activeFetchRawInput: AppLyricRawInputKey?,
        currentRawInput: AppLyricRawInputKey,
    ): Boolean = activeFetch && activeFetchRawInput != currentRawInput

    /** No-match and temporary provider outage currently share a null result.
     * Retry twice inside the active song lifetime, never indefinitely. */
    fun onlineRetryDelayMs(source: Int, retryNumber: Int): Long? =
        if (source == ServiceConstants.LYRIC_SOURCE_ONLINE) when (retryNumber) {
            1 -> 10_000L
            2 -> 45_000L
            else -> null
        } else null

    fun shouldFetch(
        hasCachedLines: Boolean,
        cachedRawInput: AppLyricRawInputKey?,
        currentRawInput: AppLyricRawInputKey,
        activeFetch: Boolean,
        activeFetchRawInput: AppLyricRawInputKey?,
    ): Boolean {
        val cacheMissing = !hasCachedLines
        val metadataChanged = currentRawInput != cachedRawInput
        if (!cacheMissing && !metadataChanged) return false
        if (activeFetch && activeFetchRawInput == currentRawInput) return false
        return true
    }
}
