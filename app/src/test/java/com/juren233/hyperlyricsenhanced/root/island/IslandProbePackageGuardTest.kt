package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandProbePackageGuardTest {
    @Test
    fun `throwing native Bundle package getter is treated as unknown package`() {
        assertNull(IslandProbeUtils.safeMediaIslandPackageName { error("bad parceled extras") })
    }

    @Test
    fun `missing package value is not media identity`() {
        assertNull(IslandProbeUtils.safeMediaIslandPackageName { null })
    }

    @Test
    fun `blank package is not media identity`() {
        assertNull(IslandProbeUtils.safeMediaIslandPackageName { "" })
        assertNull(IslandProbeUtils.safeMediaIslandPackageName { "  \n" })
    }

    @Test
    fun `valid package value is preserved verbatim`() {
        assertEquals(
            "com.example.player",
            IslandProbeUtils.safeMediaIslandPackageName { "com.example.player" },
        )
    }

    @Test
    fun `media probe guards the actual extras getter and keeps PendingIntent requirement`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandProbeUtils.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val probe = source.substringAfter("fun extractMediaIslandInfo(")
            .substringBefore("fun isMediaIsland(")

        assertTrue(probe.contains("safeMediaIslandPackageName { extras.getString(\"miui.pkg.name\") }"))
        assertTrue(probe.contains("hasMediaPendingIntent(extras)"))
    }
}
