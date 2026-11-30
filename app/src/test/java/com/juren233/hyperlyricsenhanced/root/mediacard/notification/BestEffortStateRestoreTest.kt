package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BestEffortStateRestoreTest {
    @Test
    fun `throwing middle action does not block native peer restoration`() {
        val entries = linkedMapOf("first" to 1, "middle" to 2, "last" to 3)
        val visited = mutableListOf<String>()
        val restored = mutableListOf<String>()
        val failures = mutableListOf<String>()

        BestEffortStateRestore.restoreAndClear(
            entries = entries,
            restore = { view, _ ->
                visited += view
                // Reentrant host code must see an empty old ownership map.
                assertTrue(entries.isEmpty())
                if (view == "middle") error("native setter failure")
                restored += view
            },
            onFailure = { failures += it.message.orEmpty() }
        )

        assertEquals(listOf("first", "middle", "last"), visited)
        assertEquals(listOf("first", "last"), restored)
        assertEquals(listOf("native setter failure"), failures)
        assertTrue(entries.isEmpty())
    }

    @Test
    fun `throwing failure logger cannot stop later restore`() {
        val entries = linkedMapOf(1 to 1, 2 to 2)
        val visited = mutableListOf<Int>()
        BestEffortStateRestore.restoreAndClear(
            entries,
            restore = { key, _ ->
                visited += key
                if (key == 1) error("broken setter")
            },
            onFailure = { error("broken logging") }
        )
        assertEquals(listOf(1, 2), visited)
        assertTrue(entries.isEmpty())
    }
}
