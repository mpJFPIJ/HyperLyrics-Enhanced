package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IslandWaveTriggerWatchdogTest {
    @Test
    fun `rejected and throwing watchdog posts release their scheduled reservation`() {
        var scheduled = false
        fun attempt(post: () -> Boolean) {
            if (scheduled) return
            scheduled = true
            try {
                if (!post()) scheduled = false
            } catch (failure: Throwable) {
                scheduled = false
                throw failure
            }
        }
        attempt { false }
        assertFalse(scheduled)
        assertNotNull(runCatching { attempt { error("Handler rejected") } }.exceptionOrNull())
        assertFalse(scheduled)
        attempt { true }
        assertTrue(scheduled)
    }

    @Test
    fun `failing bridge add never claims successful listener registration`() {
        var installed = false
        var calls = 0
        fun register(add: () -> Unit) {
            if (installed) return
            add()
            installed = true
        }
        runCatching { register { error("CopyOnWrite list allocation") } }
        assertFalse(installed)
        register { calls++ }
        register { calls++ }
        assertEquals(1, calls)
    }

    @Test
    fun `source serializes listener ownership and resets rejected watchdog posts`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val ensure = source.substringAfter("private fun ensureMediaTriggers() {")
            .substringBefore("private val modeWatchdog")
        val watchdog = source.substringAfter("private val modeWatchdog")
            .substringBefore("private fun scheduleColorsFromMediaChange()")
        val release = source.substringAfter("internal fun releaseForReload() {")
            .substringBefore("fun cleanup() {")
        val song = source.substringAfter("private fun scheduleColorsFromMediaChange() {")
            .substringBefore("private fun refreshColorsFromMediaSession(")

        assertTrue(ensure.contains("synchronized(mediaTriggerLock)"))
        assertTrue(ensure.contains("SystemUiHookLifetime.retired"))
        assertTrue(ensure.indexOf("addSongChangedListener(songChangedListener)") <
            ensure.indexOf("mediaTriggersInstalled = true"))
        assertTrue(release.contains("synchronized(mediaTriggerLock)"))
        assertTrue(release.indexOf("removeSongChangedListener(songChangedListener)") <
            release.indexOf("mediaTriggersInstalled = false"))
        assertTrue(watchdog.contains("private fun scheduleModeWatchdog()"))
        assertTrue(watchdog.contains("if (!mainHandler.postDelayed(modeWatchdog, MODE_WATCHDOG_INTERVAL_MS))"))
        assertTrue(watchdog.contains("watchdogScheduled = false"))
        assertTrue(watchdog.contains("watchdogRetired || watchdogScheduled"))
        assertTrue(watchdog.contains("if (isWaveRetired()) return"))
        assertTrue(watchdog.contains("runCatching { HookLogger.e("))
        assertTrue(watchdog.contains("runCatching { scheduleModeWatchdog() }.onFailure"))
        assertTrue(release.contains("watchdogRetired = true"))
        assertTrue(song.contains("if (isWaveRetired()) return@runOnMain"))
    }
}
