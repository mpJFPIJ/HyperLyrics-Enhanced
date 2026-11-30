package com.juren233.hyperlyricsenhanced.root.island

import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** View-owned callbacks anchor an active transition; the global index must not. */
internal class WeakTransitionRegistry<K : Any, V : Any> {
    private val entries = WeakHashMap<K, WeakReference<V>>()

    operator fun get(key: K): V? = entries[key]?.get()

    operator fun set(key: K, value: V) {
        entries[key] = WeakReference(value)
    }

    fun contains(key: K): Boolean = get(key) != null

    fun removeIfSame(key: K, expected: V): Boolean {
        if (get(key) !== expected) return false
        entries.remove(key)
        return true
    }
}
