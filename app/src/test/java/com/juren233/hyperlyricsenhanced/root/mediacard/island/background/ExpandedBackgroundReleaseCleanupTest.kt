package com.juren233.hyperlyricsenhanced.root.mediacard.island.background

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExpandedBackgroundReleaseCleanupTest {
    @Test
    fun `throwing target invalidation and restore do not skip following views`() {
        val events = mutableListOf<String>()
        val targets = listOf("broken", "healthy")
        ExpandedBackgroundReleaseCleanup.invalidateTargets(
            targets = targets,
            invalidateTarget = {
                events += "invalidate:$it"
                if (it == "broken") error("invalidate")
            },
            onFailure = { throw IllegalStateException("logger") }
        )
        ExpandedBackgroundReleaseCleanup.restore(
            targets = targets,
            fakeStates = listOf("fake"),
            restoreTarget = {
                events += "restore:$it"
                if (it == "broken") error("native")
            },
            restoreFake = { events += "fake:$it"; true },
            retainFailedFake = { events += "retain:$it" },
            drainCollectedLeases = { events += "drain" },
            onFailure = { throw IllegalStateException("logger") }
        )
        assertEquals(
            listOf("invalidate:broken", "invalidate:healthy", "restore:broken",
                "restore:healthy", "fake:fake", "drain"),
            events
        )
    }

    @Test
    fun `failed native fake restoration retains discoverability and never releases live leases`() {
        val events = mutableListOf<String>()
        ExpandedBackgroundReleaseCleanup.restore(
            targets = emptyList<String>(),
            fakeStates = listOf("failed-result", "throws", "healthy"),
            restoreTarget = {},
            restoreFake = {
                events += "restore:$it"
                if (it == "throws") error("native setter")
                it == "healthy"
            },
            retainFailedFake = { events += "retain:$it" },
            drainCollectedLeases = { events += "drain" },
            onFailure = { throw IllegalStateException("logger") }
        )
        assertEquals(
            listOf("restore:failed-result", "retain:failed-result", "restore:throws",
                "retain:throws", "restore:healthy", "drain"),
            events
        )
        assertFalse("release" in events)
    }

    @Test
    fun `broken retry retention and lease callback are reported without aborting`() {
        val events = mutableListOf<String>()
        ExpandedBackgroundReleaseCleanup.restore(
            targets = emptyList<Int>(),
            fakeStates = listOf("failed", "failed-too"),
            restoreTarget = {},
            restoreFake = { false },
            retainFailedFake = {
                events += "retain:$it"
                if (it == "failed") error("map")
            },
            drainCollectedLeases = { events += "drain"; error("recycle") },
            onFailure = { throw IllegalStateException("logger") }
        )
        assertEquals(listOf("retain:failed", "retain:failed-too", "drain"), events)
    }

    @Test
    fun `queued snapshot ownership accepts same owner but rejects replacement by identity`() {
        data class Owner(val id: Int)
        val old = Owner(1)
        val equalButNew = Owner(1)
        assertTrue(ExpandedBackgroundReleaseCleanup.isUnreplaced(old, null))
        assertTrue(ExpandedBackgroundReleaseCleanup.isUnreplaced(old, old))
        assertFalse(ExpandedBackgroundReleaseCleanup.isUnreplaced(old, equalButNew))
    }

    @Test
    fun `overlapping release cannot treat a cleared active map as old target ownership`() {
        val first = 41L
        val second = 42L
        assertTrue(ExpandedBackgroundReleaseCleanup.isCurrentGeneration(first, first))
        assertFalse(ExpandedBackgroundReleaseCleanup.isCurrentGeneration(first, second))
        assertFalse(ExpandedBackgroundReleaseCleanup.isCurrentGeneration(first, null))
    }

    @Test
    fun `controller release dispatches on main and preserves failed weak fake states`() {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/island/background/IslandExpandedMediaBackgroundController.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val release = source.substringAfter("fun releaseAll() {").substringBefore("private fun applyTarget(")
        assertTrue(release.contains("ExpandedBackgroundReleaseCleanup.invalidateTargets("))
        assertTrue(release.contains("ExpandedBackgroundReleaseCleanup.restore("))
        assertTrue(release.contains("retainFailedFake ="))
        assertTrue(release.contains("WeakReference(state)"))
        assertTrue(release.contains("drainCollectedLeases ="))
        assertFalse(release.contains("fakeLeases.releaseAll()"))
        assertTrue(release.contains("targetOwnerGenerations[target.target.expandedView]"))
        assertTrue(source.contains("targetOwnerGenerations[view] = created.ownerGeneration"))
        assertTrue(release.contains("isUnreplaced(state, current)"))
        assertTrue(release.contains("state.transitionRoot.background !== state.transitionBackground"))
        assertTrue(release.contains("isCurrentGeneration("))
        assertTrue(release.contains("Looper.getMainLooper()"))
    }
}
