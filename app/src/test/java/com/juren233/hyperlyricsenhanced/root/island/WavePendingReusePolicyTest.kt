package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WavePendingReusePolicyTest {
    @Test
    fun `different pending cover A is retired when desired cover B is replayed`() {
        assertTrue(shouldRetirePendingWaveOnReuse("cover-A", "cover-B"))
    }

    @Test
    fun `matching pending cover remains valid when its own colors are replayed`() {
        assertFalse(shouldRetirePendingWaveOnReuse("cover-B", "cover-B"))
    }

    @Test
    fun `no pending request means reuse does not advance generation`() {
        assertFalse(shouldRetirePendingWaveOnReuse(null, "cover-B"))
    }

    @Test
    fun `newer reused cover A supersedes previously pending cover B`() {
        assertTrue(shouldRetirePendingWaveOnReuse("cover-B", "cover-A"))
    }

    @Test
    fun `desired and cached fast paths fence old worker before applying reused colors`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val scheduling = source.substringAfter("private fun scheduleOptimizedColors(")
            .substringBefore("private fun applyOptimizedColors(")
        val desired = scheduling.substringAfter("if (desiredToken == token && liveDesiredColors() != null) {")
            .substringBefore("if (pendingToken == token &&")
        val cached = scheduling.substringAfter("colorCache.get(token)?.let { colors ->")
            .substringBefore("val request = colorRequest.incrementAndGet()")
        assertTrue(desired.contains("retireSupersededPendingOnReuse(token)"))
        assertTrue(cached.contains("retireSupersededPendingOnReuse(token)"))
        assertTrue(desired.indexOf("retireSupersededPendingOnReuse(token)") <
            desired.indexOf("applyOptimizedColors("))
        assertTrue(cached.indexOf("retireSupersededPendingOnReuse(token)") <
            cached.indexOf("applyOptimizedColors("))
    }

    @Test
    fun `retirement increments request and clears only unmatched pending token`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val retirement = source.substringAfter("private fun retireSupersededPendingOnReuse(")
            .substringBefore("private fun applyOptimizedColors(")
        assertTrue(retirement.contains("shouldRetirePendingWaveOnReuse(pendingToken, token)"))
        assertTrue(retirement.contains("colorRequest.incrementAndGet()"))
        assertTrue(retirement.contains("pendingToken = null"))
        val delivery = source.substringAfter("mainHandler.post uiResult@{")
            .substringBefore("failed = {")
        assertTrue(delivery.contains("colorRequest.get() != request || pendingToken != token"))
    }
}
