package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class DozeHostRefreshSelectionTest {
    private val loaderA = object : ClassLoader(null) {}
    private val loaderB = object : ClassLoader(null) {}
    private val pluginLoader = object : ClassLoader(null) {}
    private val apiA = Any()
    private val apiB = Any()

    @Test
    fun `selects the exact live Doze host for an installed loader`() {
        assertSame(
            apiA,
            DozeHostRefreshSelection.choose(
                loaderA,
                requestedLoaderHasDozeApi = true,
                liveApis = listOf(loaderB to apiB, loaderA to apiA)
            )
        )
    }

    @Test
    fun `does not tick another loader when installed Doze host is missing`() {
        assertNull(
            DozeHostRefreshSelection.choose(
                loaderA,
                requestedLoaderHasDozeApi = true,
                liveApis = listOf(loaderB to apiB)
            )
        )
    }

    @Test
    fun `unrelated plugin loader retains legacy any-host fallback`() {
        assertSame(
            apiB,
            DozeHostRefreshSelection.choose(
                pluginLoader,
                requestedLoaderHasDozeApi = false,
                liveApis = listOf(loaderB to apiB)
            )
        )
    }

    @Test
    fun `unspecified loader falls back to a live host`() {
        assertSame(
            apiB,
            DozeHostRefreshSelection.choose(
                null,
                requestedLoaderHasDozeApi = false,
                liveApis = listOf(loaderB to apiB)
            )
        )
    }
}
