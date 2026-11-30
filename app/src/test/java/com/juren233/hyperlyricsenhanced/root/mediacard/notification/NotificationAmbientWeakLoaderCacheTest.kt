package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import com.juren233.hyperlyricsenhanced.root.WeakClassLoaderValueCache
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationAmbientWeakLoaderCacheTest {
    @Test
    fun `native ambient API has no strong reflective loader map`() {
        val field = NotificationMediaAmbientFlowHooker::class.java
            .getDeclaredField("nativeApis")
        assertEquals(WeakClassLoaderValueCache::class.java, field.type)
    }

    @Test
    fun `card theme API has no strong reflective loader map`() {
        val field = NotificationMediaAmbientFlowHooker::class.java
            .getDeclaredField("themeApis")
        assertEquals(WeakClassLoaderValueCache::class.java, field.type)
    }
}
