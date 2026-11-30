package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleRowBindFailureIsolationTest {
    @Test
    fun `pronunciation exception still permits translation binding`() {
        val phases = mutableListOf<String>()
        val shown = AppleRowBindFailureIsolation.bindPronunciation(
            bind = { phases += "pronunciation"; error("layout") },
            recover = { phases += "recovered" },
        )
        phases += "meaning"
        assertFalse(shown)
        assertEquals(listOf("pronunciation", "recovered", "meaning"), phases)
    }

    @Test
    fun `recovery exception cannot abort later translation work`() {
        val phases = mutableListOf<String>()
        val shown = AppleRowBindFailureIsolation.bindPronunciation(
            bind = { error("bind failed") },
            recover = { phases += "cleanup"; error("cleanup failed") },
        )
        phases += "meaning"
        assertFalse(shown)
        assertEquals(listOf("cleanup", "meaning"), phases)
    }

    @Test
    fun `successful pronunciation binding skips rollback`() {
        var recovered = false
        val shown = AppleRowBindFailureIsolation.bindPronunciation(
            bind = { true },
            recover = { recovered = true },
        )
        assertTrue(shown)
        assertFalse(recovered)
    }
}
