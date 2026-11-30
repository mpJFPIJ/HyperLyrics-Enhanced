package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.util.WeakHashMap

class WeakClassFieldCacheTest {
    private class First {
        class NativeContainer {
            @JvmField var drawable: String = "first"
        }
    }

    private class Second {
        class NativeContainer {
            @JvmField var drawable: String = "second"
        }
    }

    @Test
    fun `runtime classes with matching simple names use their own reflective fields`() {
        var resolutions = 0
        val cache = WeakClassFieldCache { type ->
            resolutions++
            type.getDeclaredField("drawable")
        }
        assertEquals(First.NativeContainer::class.java.simpleName, Second.NativeContainer::class.java.simpleName)

        val first = cache.valueFor(First.NativeContainer::class.java)!!
        val second = cache.valueFor(Second.NativeContainer::class.java)!!

        assertNotSame(first, second)
        assertEquals("first", first.get(First.NativeContainer()))
        assertEquals("second", second.get(Second.NativeContainer()))
        assertSame(first, cache.valueFor(First.NativeContainer::class.java))
        assertSame(second, cache.valueFor(Second.NativeContainer::class.java))
        assertEquals(2, resolutions)
    }

    @Test
    fun `weak-key field record does not hold a strong Field and rebuilds after clear`() {
        var resolutions = 0
        val cache = WeakClassFieldCache { type ->
            resolutions++
            type.getDeclaredField("drawable")
        }
        val type = First.NativeContainer::class.java
        val first = cache.valueFor(type)
        val valuesField = cache.javaClass.getDeclaredField("values").apply { isAccessible = true }
        val entries = valuesField.get(cache) as WeakHashMap<*, *>
        val entry = entries[type]!!
        assertTrue(entry.javaClass.declaredFields.none { Field::class.java.isAssignableFrom(it.type) })
        val weakField = entry.javaClass.declaredFields.first {
            WeakReference::class.java.isAssignableFrom(it.type)
        }.apply { isAccessible = true }
        val weak = weakField.get(entry) as WeakReference<*>
        assertSame(first, weak.get())

        weak.clear()
        val second = cache.valueFor(type)
        assertEquals("drawable", second?.name)
        assertEquals(2, resolutions)
    }

    @Test
    fun `negative reflection lookup is cached without holding a Field`() {
        var resolutions = 0
        val cache = WeakClassFieldCache { _ -> resolutions++; null }

        assertNull(cache.valueFor(First.NativeContainer::class.java))
        assertNull(cache.valueFor(First.NativeContainer::class.java))
        assertEquals(1, resolutions)
    }

    @Test
    fun `background resolver uses runtime class rather than class name for field lookup`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandBackgroundColorResolver.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val body = source.substringAfter("private val privateDrawableFields =")
            .substringBefore("private fun sampledColor(")

        assertTrue(body.contains("WeakClassFieldCache"))
        assertTrue(body.contains("privateDrawableFields.valueFor(view.javaClass)"))
        assertTrue(!body.contains("getOrPut(view.javaClass.name)"))
    }
}
