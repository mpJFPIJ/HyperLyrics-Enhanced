package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NativeArtworkCachePublicationTest {
    @Test
    fun `accepted owned sample transfers to cache then completes the delayed request`() {
        val events = mutableListOf<String>()
        val sample = Any()
        val accepted = publishOwnedCapture(
            sample = sample,
            owned = true,
            publish = { assertTrue(it === sample); events += "publish"; true },
            complete = { events += "complete" },
            discard = { events += "discard" },
        )

        assertTrue(accepted)
        assertEquals(listOf("publish", "complete"), events)
    }

    @Test
    fun `rejected owned sample is disposed but its request remains retryable`() {
        val events = mutableListOf<String>()
        val accepted = publishOwnedCapture(
            sample = Any(),
            owned = true,
            publish = { events += "publish"; false },
            complete = { events += "complete" },
            discard = { events += "discard" },
        )

        assertFalse(accepted)
        assertEquals(listOf("publish", "discard"), events)
    }

    @Test
    fun `accepted borrowed sample completes without ever transferring recycle responsibility`() {
        val events = mutableListOf<String>()
        val accepted = publishOwnedCapture(
            sample = Any(),
            owned = false,
            publish = { events += "publish"; true },
            complete = { events += "complete" },
            discard = { events += "discard" },
        )

        assertTrue(accepted)
        assertEquals(listOf("publish", "complete"), events)
    }

    @Test
    fun `unaccepted borrowed bitmap is never recycled`() {
        val events = mutableListOf<String>()
        val accepted = publishOwnedCapture(
            sample = Any(),
            owned = false,
            publish = { events += "publish"; false },
            complete = { events += "complete" },
            discard = { events += "discard" },
        )

        assertFalse(accepted)
        assertEquals(listOf("publish"), events)
    }

    @Test
    fun `throwing native cache write still discards unaccepted sample despite broken logger`() {
        val events = mutableListOf<String>()
        val accepted = publishOwnedCapture(
            sample = Any(),
            owned = true,
            publish = { events += "publish"; error("native cache") },
            complete = { events += "complete" },
            discard = { events += "discard" },
            reportFailure = { events += "report ${it.message}"; error("log failed") },
        )

        assertFalse(accepted)
        assertEquals(listOf("publish", "report native cache", "discard"), events)
    }

    @Test
    fun `post-accept completion error never disposes cache-owned bitmap`() {
        val events = mutableListOf<String>()
        val accepted = publishOwnedCapture(
            sample = Any(),
            owned = true,
            publish = { events += "publish"; true },
            complete = { events += "complete"; error("request ledger") },
            discard = { events += "discard" },
            reportFailure = { events += "report ${it.message}" },
        )

        assertTrue(accepted)
        assertEquals(listOf("publish", "complete", "report request ledger"), events)
    }

    @Test
    fun `cleanup exception does not escape the delayed native callback`() {
        val events = mutableListOf<String>()
        val accepted = publishOwnedCapture(
            sample = Any(),
            owned = true,
            publish = { false },
            complete = { events += "complete" },
            discard = { events += "discard"; error("bitmap recycle") },
            reportFailure = { events += "report ${it.message}"; error("diagnostic") },
        )

        assertFalse(accepted)
        assertEquals(listOf("discard", "report bitmap recycle"), events)
    }

    @Test
    fun `native artwork callback and media cache isolate publication ownership`() {
        fun source(relative: String): String =
            listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val artwork = source("src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverArtwork.kt")
            .substringAfter("internal fun IslandAlbumCoverStyleHooker.scheduleNativeArtworkCapture(")
            .substringBefore("internal fun Drawable?.toCaptureBitmap(")
        val metadata = source("src/main/java/com/juren233/hyperlyricsenhanced/common/media/MediaMetadataHelper.kt")
            .substringAfter("fun cacheCapturedArtwork(")
            .substringBefore("fun getNextMediaInfo(")

        assertTrue(artwork.contains("publishOwnedCapture("))
        assertTrue(artwork.contains("MediaMetadataHelper.cacheCapturedArtwork("))
        assertTrue(artwork.contains("artworkCaptureRequests.complete(target, request)"))
        assertTrue(metadata.contains("artworkCache[token.cacheKey]?.bitmap === bitmap"))
        assertTrue(metadata.contains("runCatching { notifyArtworkResolved() }"))
        assertTrue(metadata.contains("runCatching {\n                debugLog("))
    }
}
