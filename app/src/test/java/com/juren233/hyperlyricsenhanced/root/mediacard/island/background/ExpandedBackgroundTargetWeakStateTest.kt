package com.juren233.hyperlyricsenhanced.root.mediacard.island.background

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference
import java.lang.reflect.ParameterizedType

class ExpandedBackgroundTargetWeakStateTest {
    @Test
    fun `nested binder target map stores weak background state values`() {
        val binderState = IslandExpandedMediaBackgroundController::class.java
            .declaredClasses.single { it.simpleName == "BinderState" }
        val field = binderState.getDeclaredField("targets")
        val mapType = field.genericType as ParameterizedType
        val valueType = mapType.actualTypeArguments[1] as ParameterizedType

        assertEquals(WeakReference::class.java, valueType.rawType)
    }

    @Test
    fun `expanded native View anchors live render state until restoration`() {
        val targetState = IslandExpandedMediaBackgroundController::class.java
            .declaredClasses.single { it.simpleName == "TargetState" }
        assertTrue(View.OnAttachStateChangeListener::class.java.isAssignableFrom(targetState))
        assertTrue(targetState.declaredMethods.any { it.name == "attachToExpandedView" })
        assertTrue(targetState.declaredMethods.any { it.name == "detachFromExpandedView" })
    }
}
