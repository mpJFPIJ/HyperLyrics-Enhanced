package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandAmbientArtworkHandoffTest {
    @Test
    fun `successful native icon lookup dispatches the exact instance once`() {
        val icon = Any()
        val dispatched = mutableListOf<Any>()
        tryDispatchAmbientArtwork(read = { icon }, dispatch = { dispatched += it })
        assertEquals(1, dispatched.size)
        assertSame(icon, dispatched.single())
    }

    @Test
    fun `missing icon is left for the existing palette callback to ignore`() {
        var received: Any? = Any()
        tryDispatchAmbientArtwork<Any?>(read = { null }, dispatch = { received = it })
        assertNull(received)
    }

    @Test
    fun `throwing native icon getter cannot invoke palette dispatcher`() {
        var called = false
        val original = IllegalArgumentException("reflective image getter")
        var reported: Throwable? = null
        tryDispatchAmbientArtwork<Any>(
            read = { throw original },
            dispatch = { called = true },
            reportFailure = { reported = it },
        )
        assertEquals(false, called)
        assertSame(original, reported)
    }

    @Test
    fun `throwing optional palette dispatch leaves album style available`() {
        val events = mutableListOf<String>()
        tryDispatchAmbientArtwork(
            read = { events += "read"; Any() },
            dispatch = { events += "palette"; error("bad native constantState") },
            reportFailure = { events += "warn" },
        )
        events += "applyStyle"
        assertEquals(listOf("read", "palette", "warn", "applyStyle"), events)
    }

    @Test
    fun `throwing palette warning reporter cannot suppress style continuation`() {
        val events = mutableListOf<String>()
        tryDispatchAmbientArtwork(
            read = { "icon" },
            dispatch = { error("sampling failed") },
            reportFailure = { error("warning failed") },
        )
        events += "applyStyle"
        assertEquals(listOf("applyStyle"), events)
    }

    @Test
    fun `real hook isolates only ambient path before applying album style`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverStyleHooker.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val hook = source.substringAfter("private class SetIconHook(")
            .substringBefore("private class TemplateGeometryHook")

        assertTrue(hook.contains("tryDispatchAmbientArtwork("))
        assertTrue(hook.contains("IslandExpandedMediaAmbientFlowHooker.onIslandAlbumIconUpdated("))
        assertTrue(hook.indexOf("tryDispatchAmbientArtwork(") < hook.indexOf("applyStyle(accessor"))
        assertTrue(hook.contains("reportFailure ="))
    }
}
