package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.WeakHashMap

class WeakClassValueCacheTest {
    private class Descriptor(val method: Method)

    @Test
    fun `live reflective descriptors are reused for the same class`() {
        var resolutions = 0
        val cache = WeakClassValueCache<Descriptor> { type ->
            resolutions++
            Descriptor(type.getMethod("length"))
        }
        val descriptor = cache.valueFor(String::class.java)

        assertSame(descriptor, cache.valueFor(String::class.java))
        assertEquals(1, resolutions)
    }

    @Test
    fun `a descriptor pointing at its declaring class is stored weakly`() {
        val cache = WeakClassValueCache<Descriptor> { type ->
            Descriptor(type.getMethod("length"))
        }
        val descriptor = cache.valueFor(String::class.java)
        assertSame(String::class.java, descriptor.method.declaringClass)

        val field = cache.javaClass.getDeclaredField("values").apply { isAccessible = true }
        val retained = field.get(cache) as WeakHashMap<*, *>
        val entry = retained[String::class.java]
        assertTrue(entry is WeakReference<*>)
        assertSame(descriptor, (entry as WeakReference<*>).get())
    }

    @Test
    fun `cleared descriptor is resolved again without a stale result`() {
        var resolutions = 0
        val cache = WeakClassValueCache<Descriptor> { type ->
            resolutions++
            Descriptor(type.getMethod("length"))
        }
        val first = cache.valueFor(String::class.java)
        val field = cache.javaClass.getDeclaredField("values").apply { isAccessible = true }
        val retained = field.get(cache) as WeakHashMap<*, *>
        (retained[String::class.java] as WeakReference<*>).clear()

        assertNotSame(first, cache.valueFor(String::class.java))
        assertEquals(2, resolutions)
    }
}
