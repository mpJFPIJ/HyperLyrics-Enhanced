package com.juren233.hyperlyricsenhanced.service.source

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.juren233.hyperlyricsenhanced.common.ServiceConstants

class AppLyricFetchPolicyTest {
    @Test fun `AUTO fetch key includes both metadata values even if lyric info is present`() {
        val left = AppLyricFetchPolicy.inputKey(
            ServiceConstants.LYRIC_SOURCE_AUTO, "[00:01.00]same", "[00:01.00]Aa",
        )
        val right = AppLyricFetchPolicy.inputKey(
            ServiceConstants.LYRIC_SOURCE_AUTO, "[00:01.00]same", "[00:01.00]BB",
        )
        assertTrue(left != right)
        assertTrue(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = true, cachedRawInput = left, currentRawInput = right,
            activeFetch = false, activeFetchRawInput = null,
        ))
        assertFalse(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = false, cachedRawInput = null, currentRawInput = right,
            activeFetch = true, activeFetchRawInput = right,
        ))
    }

    @Test fun `raw string hash collision does not reuse lyrics or stale pending request`() {
        val old = AppLyricFetchPolicy.inputKey(
            ServiceConstants.LYRIC_SOURCE_LRC, null, "[00:01.00]Aa",
        )
        val replacement = AppLyricFetchPolicy.inputKey(
            ServiceConstants.LYRIC_SOURCE_LRC, null, "[00:01.00]BB",
        )
        assertTrue(old != replacement)
        assertTrue(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = true, cachedRawInput = old, currentRawInput = replacement,
            activeFetch = false, activeFetchRawInput = null,
        ))
        assertTrue(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = false, cachedRawInput = null, currentRawInput = replacement,
            activeFetch = true, activeFetchRawInput = old,
        ))
    }

    @Test fun `returning to cached A cancels in flight B even without refetch`() {
        val a = AppLyricRawInputKey(null, "A")
        val b = AppLyricRawInputKey(null, "B")
        assertTrue(AppLyricFetchPolicy.shouldCancelStaleFetch(true, b, a))
        assertFalse(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = true, cachedRawInput = a, currentRawInput = a,
            activeFetch = false, activeFetchRawInput = null,
        ))
        assertFalse(AppLyricFetchPolicy.shouldCancelStaleFetch(true, a, a))
        assertFalse(AppLyricFetchPolicy.shouldCancelStaleFetch(false, b, a))
    }

    @Test fun `removing available metadata invalidates cached text`() {
        val old = AppLyricRawInputKey(null, "[00:10.00]stale")
        val removed = AppLyricRawInputKey(null, null)
        assertTrue(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = true, cachedRawInput = old, currentRawInput = removed,
            activeFetch = false, activeFetchRawInput = null,
        ))
    }

    @Test fun `online misses get bounded retry delays but local misses do not`() {
        assertTrue(AppLyricFetchPolicy.onlineRetryDelayMs(ServiceConstants.LYRIC_SOURCE_ONLINE, 1)!! > 0)
        assertTrue(AppLyricFetchPolicy.onlineRetryDelayMs(ServiceConstants.LYRIC_SOURCE_ONLINE, 2)!! > 0)
        assertTrue(AppLyricFetchPolicy.onlineRetryDelayMs(ServiceConstants.LYRIC_SOURCE_ONLINE, 2)!! >
            AppLyricFetchPolicy.onlineRetryDelayMs(ServiceConstants.LYRIC_SOURCE_ONLINE, 1)!!)
        assertTrue(AppLyricFetchPolicy.onlineRetryDelayMs(ServiceConstants.LYRIC_SOURCE_ONLINE, 3) == null)
        assertTrue(AppLyricFetchPolicy.onlineRetryDelayMs(ServiceConstants.LYRIC_SOURCE_AUTO, 1) == null)
    }

    @Test fun `same pending metadata does not restart active fetch every tick`() {
        assertFalse(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = false,
            cachedRawInput = null,
            currentRawInput = AppLyricRawInputKey(null, "713"),
            activeFetch = true,
            activeFetchRawInput = AppLyricRawInputKey(null, "713"),
        ))
    }

    @Test fun `new raw metadata supersedes pending request`() {
        assertTrue(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = false,
            cachedRawInput = null,
            currentRawInput = AppLyricRawInputKey(null, "714"),
            activeFetch = true,
            activeFetchRawInput = AppLyricRawInputKey(null, "713"),
        ))
    }

    @Test fun `failed completed fetch is retried instead of retained forever`() {
        assertTrue(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = false,
            cachedRawInput = null,
            currentRawInput = AppLyricRawInputKey(null, null),
            activeFetch = false,
            activeFetchRawInput = null,
        ))
    }

    @Test fun `unchanged cached lyrics stay cached until metadata changes`() {
        val known = AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = true,
            cachedRawInput = AppLyricRawInputKey(null, "100"),
            currentRawInput = AppLyricRawInputKey(null, "100"),
            activeFetch = false,
            activeFetchRawInput = null,
        )
        assertFalse(known)
        assertTrue(AppLyricFetchPolicy.shouldFetch(
            hasCachedLines = true,
            cachedRawInput = AppLyricRawInputKey(null, "100"),
            currentRawInput = AppLyricRawInputKey(null, "101"),
            activeFetch = false,
            activeFetchRawInput = null,
        ))
    }

    @Test fun `switching source on same song invalidates previous result`() {
        assertFalse(AppLyricFetchPolicy.sourceChanged(previousSource = null, newSource = 1))
        assertFalse(AppLyricFetchPolicy.sourceChanged(previousSource = 1, newSource = 1))
        assertTrue(AppLyricFetchPolicy.sourceChanged(previousSource = 1, newSource = 2))
    }

    @Test fun `late new song notice cannot cancel already processed fresh fetch`() {
        assertFalse(AppLyricFetchPolicy.shouldRetireForEarlySongNotice(
            notifiedEpoch = 7, processedEpoch = 7,
        ))
        assertFalse(AppLyricFetchPolicy.shouldRetireForEarlySongNotice(
            notifiedEpoch = 6, processedEpoch = 7,
        ))
        assertTrue(AppLyricFetchPolicy.shouldRetireForEarlySongNotice(
            notifiedEpoch = 8, processedEpoch = 7,
        ))
    }
}
