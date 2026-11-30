/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WeakTransitionRegistryTest {
    @Test
    fun `registered owner stays readable while a view callback holds it`() {
        val registry = WeakTransitionRegistry<Any, Any>()
        val view = Any()
        val transition = Any()
        registry[view] = transition
        assertTrue(registry.contains(view))
        assertSame(transition, registry[view])
    }

    @Test
    fun `stale completion cannot retire a newer transition for same view`() {
        val registry = WeakTransitionRegistry<Any, Any>()
        val view = Any()
        val old = Any()
        val replacement = Any()
        registry[view] = old
        registry[view] = replacement
        assertFalse(registry.removeIfSame(view, old))
        assertSame(replacement, registry[view])
        assertTrue(registry.removeIfSame(view, replacement))
        assertFalse(registry.contains(view))
    }
}
