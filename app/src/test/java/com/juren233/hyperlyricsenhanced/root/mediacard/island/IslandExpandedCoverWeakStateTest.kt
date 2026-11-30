package com.juren233.hyperlyricsenhanced.root.mediacard.island

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference
import java.lang.reflect.ParameterizedType

class IslandExpandedCoverWeakStateTest {
    @Test
    fun `singleton cache stores weak values without losing native album ownership`() {
        val mapField = IslandExpandedMediaElementController::class.java
            .getDeclaredField("states")
        val declared = mapField.genericType as ParameterizedType
        val valueType = declared.actualTypeArguments[1] as ParameterizedType
        assertEquals(WeakReference::class.java, valueType.rawType)

        val state = IslandExpandedMediaElementController::class.java.declaredClasses
            .single { it.simpleName == "ElementState" }
        assertTrue(View.OnAttachStateChangeListener::class.java.isAssignableFrom(state))
        assertTrue(state.declaredMethods.any { it.name == "attachToAlbum" })
        assertTrue(state.declaredMethods.any { it.name == "restoreAll" })
    }

    @Test
    fun `detached album does not install a player listener that pins it`() {
        assertFalse(shouldInstallVisibilityGuard(false, true, true))
        assertFalse(shouldInstallVisibilityGuard(false, true, false))
        assertFalse(shouldInstallVisibilityGuard(true, false, false))
        assertTrue(shouldInstallVisibilityGuard(true, true, false))
        assertTrue(shouldInstallVisibilityGuard(true, false, true))
    }
}
