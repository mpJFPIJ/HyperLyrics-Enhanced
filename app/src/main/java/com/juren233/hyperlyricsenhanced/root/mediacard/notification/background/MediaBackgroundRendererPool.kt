package com.juren233.hyperlyricsenhanced.root.mediacard.notification.background

import com.juren233.hyperlyricsenhanced.root.mediacard.notification.BestEffortCleanup
import com.juren233.hyperlyricsenhanced.root.utils.HookLogger
import java.util.WeakHashMap

internal object MediaBackgroundRendererPool {
    private val lock = Any()
    private val renderers = WeakHashMap<ClassLoader, NotificationMediaBackgroundRenderer>()

    fun get(classLoader: ClassLoader): NotificationMediaBackgroundRenderer {
        return synchronized(lock) {
            renderers.getOrPut(classLoader) {
                NotificationMediaBackgroundRenderer(classLoader)
            }
        }
    }

    fun releaseAll() {
        val snapshot = synchronized(lock) {
            renderers.values.toList().also { renderers.clear() }
        }
        BestEffortCleanup.run(
            actions = snapshot.map { renderer -> { renderer.close() } },
            onFailure = { error ->
                HookLogger.e("MediaBackgroundRendererPool", "关闭媒体背景渲染器失败", error)
            }
        )
    }
}
