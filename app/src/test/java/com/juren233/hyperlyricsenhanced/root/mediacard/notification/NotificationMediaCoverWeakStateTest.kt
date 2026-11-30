package com.juren233.hyperlyricsenhanced.root.mediacard.notification

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference

/** Stored under a WeakHashMap<View, State>; the state cannot own the key. */
class NotificationMediaCoverWeakStateTest {
    @Test
    fun `album state stores no strong parent or child View`() {
        val state = NotificationMediaCoverStyleHooker::class.java.declaredClasses
            .single { it.simpleName == "CoverViewState" }
        val directViews = state.declaredFields.filter { field ->
            View::class.java.isAssignableFrom(field.type)
        }

        assertTrue(directViews.map { it.name }.toString(), directViews.isEmpty())
        assertEquals(WeakReference::class.java,
            state.declaredFields.single { it.name == "albumImageRef" }.type)
    }
}
