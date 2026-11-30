package com.juren233.hyperlyricsenhanced.root.island

import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Cache reflective result descriptors without defeating the weak Class key.
 * Method/Constructor values can themselves retain their declaring Class,
 * so a WeakHashMap<Class, Descriptor> would pin a retired host classloader. */
internal class WeakClassValueCache<V : Any>(
    private val factory: (Class<*>) -> V,
) {
    private val values = WeakHashMap<Class<*>, WeakReference<V>>()

    fun valueFor(type: Class<*>): V = synchronized(values) {
        values[type]?.get() ?: factory(type).also { values[type] = WeakReference(it) }
    }
}
