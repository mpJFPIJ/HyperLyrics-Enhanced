package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import com.juren233.hyperlyricsenhanced.root.WeakClassLoaderValueCache
import org.junit.Assert.assertEquals
import org.junit.Test

class AodWeakLoaderCacheTest {
    @Test
    fun `native AOD reflective descriptors cannot retain a weak loader key`() {
        val field = NotificationMediaAodLyricHooker::class.java.getDeclaredField("nativeApis")
        assertEquals(WeakClassLoaderValueCache::class.java, field.type)
    }

    @Test
    fun `AOD plugin reflective descriptors cannot retain a weak loader key`() {
        val field = NotificationMediaAodLyricHooker::class.java.getDeclaredField("aodPluginApis")
        assertEquals(WeakClassLoaderValueCache::class.java, field.type)
    }
}
