package com.juren233.hyperlyricsenhanced.root.mediacard.notification.background

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference

/** The renderer is a value in a WeakHashMap keyed by its ClassLoader. */
class NotificationMediaRendererWeakOwnerTest {
    @Test
    fun `renderer has no strong ClassLoader field that pins its map key`() {
        val members = NotificationMediaBackgroundRenderer::class.java.declaredFields
        val strong = members.filter { ClassLoader::class.java.isAssignableFrom(it.type) }
        assertTrue(strong.map { it.name }.toString(), strong.isEmpty())
        assertEquals(WeakReference::class.java,
            members.single { it.name == "classLoaderRef" }.type)
    }

    @Test
    fun `renderer holds Monet class descriptors only through a weak handle`() {
        val renderer = NotificationMediaBackgroundRenderer::class.java
        val monetClass = renderer.declaredClasses.single { it.simpleName == "MonetApi" }
        val strong = renderer.declaredFields.filter { it.type == monetClass }
        assertTrue(strong.map { it.name }.toString(), strong.isEmpty())
        assertEquals(WeakReference::class.java,
            renderer.declaredFields.single { it.name == "monetRef" }.type)
    }
}
