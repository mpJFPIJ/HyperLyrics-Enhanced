/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Test

class IslandTransitionCleanupTest {
    @Test
    fun `throwing observer cleanup cannot prevent other slot restoration`() {
        val visited = mutableListOf<Int>()
        val errors = mutableListOf<String>()
        IslandTransitionCleanup.run(
            listOf(
                { visited += 1 },
                { throw IllegalStateException("observer") },
                { visited += 3 }
            ),
            onFailure = { errors += it.message.orEmpty() }
        )
        assertEquals(listOf(1, 3), visited)
        assertEquals(listOf("observer"), errors)
    }

    @Test
    fun `throwing logger also cannot prevent final callback release`() {
        val visited = mutableListOf<Int>()
        IslandTransitionCleanup.run(
            listOf(
                { throw IllegalStateException("paint") },
                { visited += 2 }
            ),
            onFailure = { throw IllegalStateException("logger") }
        )
        assertEquals(listOf(2), visited)
    }
}
