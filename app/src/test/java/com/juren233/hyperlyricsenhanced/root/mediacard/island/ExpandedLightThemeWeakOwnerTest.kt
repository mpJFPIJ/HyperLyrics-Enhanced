package com.juren233.hyperlyricsenhanced.root.mediacard.island

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference
import java.lang.reflect.ParameterizedType

class ExpandedLightThemeWeakOwnerTest {
    @Test
    fun `light theme map does not strongly own expanded native owner View`() {
        val field = IslandExpandedMediaAmbientFlowHooker::class.java
            .getDeclaredField("themeStates")
        val mapType = field.genericType as ParameterizedType
        val valueType = mapType.actualTypeArguments[1] as ParameterizedType
        assertEquals(WeakReference::class.java, valueType.rawType)
    }

    @Test
    fun `native owner retains live theme snapshot until restored`() {
        val state = ViewThemeState::class.java
        assertTrue(View.OnAttachStateChangeListener::class.java.isAssignableFrom(state))
        assertTrue(state.declaredMethods.any { it.name == "attachToOwner" })
        assertTrue(state.declaredMethods.any { it.name == "detachFromOwner" })
    }
}
