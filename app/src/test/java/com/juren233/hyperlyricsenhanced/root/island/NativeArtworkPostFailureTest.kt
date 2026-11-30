package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NativeArtworkPostFailureTest {
    @Test
    fun `accepted delayed native post returns true without diagnostics`() {
        val events = mutableListOf<String>()
        val accepted = attemptNativeArtworkPost(
            post = { events += "post"; true },
            reportRejected = { events += "rejected" },
            reportFailure = { events += "failure" },
        )

        assertTrue(accepted)
        assertEquals(listOf("post"), events)
    }

    @Test
    fun `false delayed post reports rejection and remains unaccepted`() {
        val events = mutableListOf<String>()
        val accepted = attemptNativeArtworkPost(
            post = { events += "post"; false },
            reportRejected = { events += "rejected" },
            reportFailure = { events += "failure" },
        )

        assertFalse(accepted)
        assertEquals(listOf("post", "rejected"), events)
    }

    @Test
    fun `throwing delayed native post reports its actual cause without escaping`() {
        val events = mutableListOf<String>()
        val accepted = attemptNativeArtworkPost(
            post = { events += "post"; error("native handler closed") },
            reportRejected = { events += "rejected" },
            reportFailure = { events += it.message.orEmpty() },
        )

        assertFalse(accepted)
        assertEquals(listOf("post", "native handler closed"), events)
    }

    @Test
    fun `broken rejection or error reporter cannot prevent later delay attempts`() {
        val events = mutableListOf<String>()
        val accepted = listOf(0L, 200L, 600L).map { delay ->
            attemptNativeArtworkPost(
                post = {
                    events += "post $delay"
                    when (delay) {
                        0L -> false
                        200L -> error("native post")
                        else -> true
                    }
                },
                reportRejected = { events += "rejected"; error("broken rejection logger") },
                reportFailure = { events += "error"; error("broken failure logger") },
            )
        }

        assertEquals(listOf(false, false, true), accepted)
        assertEquals(listOf("post 0", "rejected", "post 200", "error", "post 600"), events)
    }

    @Test
    fun `source retains delay loop with per-attempt post isolation and weak callback`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverArtwork.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val scheduler = source.substringAfter("internal fun IslandAlbumCoverStyleHooker.scheduleNativeArtworkCapture(")
            .substringBefore("internal fun Drawable?.toCaptureBitmap(")

        assertTrue(scheduler.contains("CAPTURE_DELAYS_MS.forEach { delayMs ->"))
        assertTrue(scheduler.contains("attemptNativeArtworkPost("))
        assertTrue(scheduler.contains("fixIcon.postDelayed(callback, delayMs)"))
        assertTrue(scheduler.contains("artworkCaptureRequests.callback("))
        assertTrue(scheduler.contains("val hostReference = WeakReference(fixIcon)"))
    }
}
