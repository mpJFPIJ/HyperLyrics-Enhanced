package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveScheduleOutcomeTest {
    private val source by lazy {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        listOf(File(path), File("app/$path")).first { it.isFile }.readText()
    }

    private val scheduling by lazy {
        source.substringAfter("private fun scheduleOptimizedColors(")
            .substringBefore("private fun applyOptimizedColors(")
    }

    @Test
    fun `unavailable metadata and sampling report scheduling failure without changing input`() {
        assertTrue(scheduling.contains("): Boolean {"))
        assertTrue(scheduling.contains("if (isWaveRetired()) return false"))
        assertTrue(scheduling.contains(") ?: return false"))
        assertTrue(scheduling.indexOf("captureWaveSampleToken(") <
            scheduling.indexOf("inputToken = nextInputToken"))
    }

    @Test
    fun `existing pending same-input token still counts as accepted work`() {
        val sameInput = scheduling.substringAfter("if (inputToken == nextInputToken) {")
            .substringBefore("val (sample, token) =")
        assertTrue(sameInput.contains("if (pendingToken != null &&"))
        assertTrue(sameInput.contains("WaveArtworkProvenancePolicy.canReuse(pendingSongStamp, song)"))
        assertTrue(sameInput.contains("return true"))
    }

    @Test
    fun `desired pending and cached palette shortcuts all report reused work`() {
        val reused = scheduling.substringAfter("if (desiredToken == token && liveDesiredColors() != null) {")
            .substringBefore("val request = colorRequest.incrementAndGet()")
        assertTrue(reused.contains("if (pendingToken == token &&"))
        assertTrue(reused.contains("colorCache.get(token)?.let"))
        assertTrue(Regex("return true").findAll(reused).count() >= 3)
    }

    @Test
    fun `worker acceptance reports true and synchronous rejection reports false`() {
        val worker = scheduling.substringAfter("val request = colorRequest.incrementAndGet()")
        assertTrue(worker.contains("return runCatching {"))
        assertTrue(worker.contains("colorExecutor.execute {"))
        assertTrue(worker.contains("}.getOrElse { e ->"))
        assertTrue(worker.contains("if (retryInput) inputToken = null"))
        assertTrue(worker.contains("false\n        }"))
    }

    @Test
    fun `media session retries only when scheduler cannot accept artwork`() {
        val refresh = source.substringAfter("private fun refreshColorsFromMediaSession(")
            .substringBefore("private fun deferredRetryFailure(")
        assertTrue(refresh.contains("if (!scheduleOptimizedColors(artwork, sharedPrefs, stamp))"))
        assertTrue(refresh.contains("return deferredRetryFailure(allowDeferredRetry)"))
        assertTrue(refresh.contains("return true"))
    }
}
