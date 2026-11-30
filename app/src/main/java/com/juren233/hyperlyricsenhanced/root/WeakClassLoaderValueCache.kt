package com.juren233.hyperlyricsenhanced.root

import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Host reflection descriptors can point back to their loader via declaring Classes.
 * Both sides of this cache must therefore be weak to permit loader retirement. */
internal class WeakClassLoaderValueCache<V : Any>(
    private val factory: (ClassLoader) -> V,
) {
    private val values = WeakHashMap<ClassLoader, WeakReference<V>>()

    fun valueFor(loader: ClassLoader): V = synchronized(values) {
        values[loader]?.get() ?: factory(loader).also { values[loader] = WeakReference(it) }
    }

    /** Preserve a descriptor already resolved during native hook installation. */
    fun remember(loader: ClassLoader, resolved: V): Unit = synchronized(values) {
        values[loader] = WeakReference(resolved)
    }

    fun clear() = synchronized(values) { values.clear() }
}
