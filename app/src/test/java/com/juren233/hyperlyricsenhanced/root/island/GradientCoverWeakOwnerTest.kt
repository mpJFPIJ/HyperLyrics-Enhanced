package com.juren233.hyperlyricsenhanced.root.island

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference
import java.lang.reflect.ParameterizedType

class GradientCoverWeakOwnerTest {
    @Test
    fun `gradient state cache does not strongly own its native icon`() {
        val mapField = IslandAlbumCoverStyleHooker::class.java
            .getDeclaredField("gradientStates")
        val mapType = mapField.genericType as ParameterizedType
        val valueType = mapType.actualTypeArguments[1] as ParameterizedType
        assertEquals(WeakReference::class.java, valueType.rawType)
    }

    @Test
    fun `native icon keeps live state until explicit restoration`() {
        val state = GradientCoverState::class.java
        assertTrue(View.OnAttachStateChangeListener::class.java.isAssignableFrom(state))
        assertTrue(state.declaredMethods.any { it.name == "attachToIcon" })
        assertTrue(state.declaredMethods.any { it.name == "detachFromIcon" })
        assertEquals(WeakReference::class.java,
            state.getDeclaredField("preDrawObserver").type)
    }
}
