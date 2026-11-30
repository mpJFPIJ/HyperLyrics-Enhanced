/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source evidence for View-anchored transitions and weak singleton indices. */
class IslandTransitionWeakOwnerEvidenceTest {
    private fun source(name: String): String {
        val path = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/$name.kt"
        return listOf(File(path), File("app/$path")).first(File::isFile).readText()
    }

    @Test
    fun `short lyric transition registry is weak valued and view anchored`() {
        val file = source("IslandShortLyricTransition")
        assertTrue(file.contains("WeakTransitionRegistry<SpaceGateRichLyricLineView, Transition>()"))
        assertTrue(file.contains("left.cancelLayoutRoleTransition = transition.cancelCallback"))
        assertTrue(file.contains("right.cancelLayoutRoleTransition = transition.cancelCallback"))
        assertTrue(file.contains("running.removeIfSame(right, this)"))
    }

    @Test
    fun `separated transition registry is weak valued and view anchored`() {
        val file = source("IslandSeparatedLyricTransition")
        assertTrue(file.contains("WeakTransitionRegistry<RichLyricLineView, Transition>()"))
        assertTrue(file.contains("left.cancelLayoutRoleTransition = transition.cancelCallback"))
        assertTrue(file.contains("right.cancelLayoutRoleTransition = transition.cancelCallback"))
        assertTrue(file.contains("running.removeIfSame(left, this)"))
        assertTrue(file.contains("running.removeIfSame(right, this)"))
    }
}
