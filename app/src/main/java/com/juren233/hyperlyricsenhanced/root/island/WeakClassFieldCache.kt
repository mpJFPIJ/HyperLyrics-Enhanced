package com.juren233.hyperlyricsenhanced.root.island

import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.util.WeakHashMap

/**
 * Runtime-Class-keyed Field lookup. A reflective Field points back to its
 * declaring Class, so it must not be retained strongly behind a weak key.
 * A null reference is a cached negative lookup, not a collected Field.
 */
internal class WeakClassFieldCache(
    private val resolver: (Class<*>) -> Field?,
) {
    private data class Entry(val field: WeakReference<Field>?)

    private val values = WeakHashMap<Class<*>, Entry>()

    fun valueFor(type: Class<*>): Field? = synchronized(values) {
        val entry = values[type]
        if (entry != null) {
            if (entry.field == null) return@synchronized null
            entry.field.get()?.let { return@synchronized it }
        }

        val resolved = resolver(type)
        values[type] = Entry(resolved?.let(::WeakReference))
        resolved
    }
}
