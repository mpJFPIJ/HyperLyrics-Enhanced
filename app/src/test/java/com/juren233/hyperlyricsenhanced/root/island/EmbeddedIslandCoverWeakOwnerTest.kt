package com.juren233.hyperlyricsenhanced.root.island

import android.view.View
import org.junit.Assert.assertTrue
import org.junit.Test

/** A WeakHashMap does not free its key when its value still owns that View. */
class EmbeddedIslandCoverWeakOwnerTest {
    private fun strongViewsInState(name: String): List<String> {
        val state = EmbeddedIslandAlbumCoverController::class.java.declaredClasses
            .single { it.simpleName == name }
        return state.declaredFields.filter { field ->
            View::class.java.isAssignableFrom(field.type)
        }.map { it.name }
    }

    @Test
    fun `small cover state cannot retain its parent or child View`() {
        // A child View has a strong parent pointer, so retaining either one
        // defeats WeakHashMap<FrameLayout, SmallState> key collection.
        val retained = strongViewsInState("SmallState")
        assertTrue(retained.toString(), retained.isEmpty())
    }

    @Test
    fun `big cover state cannot retain its target View`() {
        val retained = strongViewsInState("BigState")
        assertTrue(retained.toString(), retained.isEmpty())
    }

    @Test
    fun `diagnostic callback owners cannot retain their target View`() {
        val retained = strongViewsInState("DiagnosticOwners")
        assertTrue(retained.toString(), retained.isEmpty())
    }
}
