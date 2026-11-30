package com.juren233.hyperlyricsenhanced.root

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.WeakHashMap

class WeakClassLoaderValueCacheTest {
    private class Descriptor(val loader: ClassLoader, val method: Method)

    @Test
    fun `live descriptor remains stable for one loader`() {
        var resolutions = 0
        val cache = WeakClassLoaderValueCache<Descriptor> { loader ->
            resolutions++
            Descriptor(loader, String::class.java.getMethod("length"))
        }
        val loader = javaClass.classLoader!!
        val first = cache.valueFor(loader)

        assertSame(first, cache.valueFor(loader))
        assertEquals(1, resolutions)
    }

    @Test
    fun `descriptor containing its loader is stored behind a weak reference`() {
        val loader = javaClass.classLoader!!
        val cache = WeakClassLoaderValueCache<Descriptor> {
            Descriptor(it, String::class.java.getMethod("length"))
        }
        val descriptor = cache.valueFor(loader)
        assertSame(loader, descriptor.loader)

        val field = cache.javaClass.getDeclaredField("values").apply { isAccessible = true }
        val entries = field.get(cache) as WeakHashMap<*, *>
        val retained = entries[loader]
        assertTrue(retained is WeakReference<*>)
        assertSame(descriptor, (retained as WeakReference<*>).get())
    }

    @Test
    fun `cleared reference resolves a fresh descriptor`() {
        var resolutions = 0
        val cache = WeakClassLoaderValueCache<Descriptor> { loader ->
            resolutions++
            Descriptor(loader, String::class.java.getMethod("length"))
        }
        val loader = javaClass.classLoader!!
        val first = cache.valueFor(loader)
        val field = cache.javaClass.getDeclaredField("values").apply { isAccessible = true }
        val entries = field.get(cache) as WeakHashMap<*, *>
        (entries[loader] as WeakReference<*>).clear()

        assertNotSame(first, cache.valueFor(loader))
        assertEquals(2, resolutions)
        cache.clear()
        assertTrue(entries.isEmpty())
    }

    @Test
    fun `already resolved hook descriptor can be remembered without resolving twice`() {
        var resolutions = 0
        val cache = WeakClassLoaderValueCache<Descriptor> { loader ->
            resolutions++
            Descriptor(loader, String::class.java.getMethod("length"))
        }
        val loader = javaClass.classLoader!!
        val preResolved = Descriptor(loader, String::class.java.getMethod("length"))
        cache.remember(loader, preResolved)

        assertSame(preResolved, cache.valueFor(loader))
        assertEquals(0, resolutions)
    }
}
