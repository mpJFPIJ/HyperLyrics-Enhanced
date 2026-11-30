package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IslandCachedArtworkInstallTest {
    @Test
    fun `no current-song cache entry performs no native setter`() {
        val events = mutableListOf<String>()
        val recovered = tryRecoverCurrentArtwork<Any>(
            lookup = { events += "lookup"; null },
            install = { events += "install" },
            diagnostic = { events += "diagnostic" },
        )

        assertFalse(recovered)
        assertEquals(listOf("lookup"), events)
    }

    @Test
    fun `throwing MediaSession cache lookup leaves native image alone`() {
        val events = mutableListOf<String>()
        val recovered = tryRecoverCurrentArtwork<Any>(
            lookup = { events += "lookup"; error("native metadata") },
            install = { events += "install" },
            diagnostic = { events += "diagnostic" },
        )

        assertFalse(recovered)
        assertEquals(listOf("lookup"), events)
    }

    @Test
    fun `setter error before assigning image remains a safe failed recovery`() {
        val events = mutableListOf<String>()
        val artwork = Any()
        val recovered = tryRecoverCurrentArtwork(
            lookup = { artwork },
            install = { events += "install"; error("setter rejected") },
            diagnostic = { events += "diagnostic" },
        )

        assertFalse(recovered)
        assertEquals(listOf("install"), events)
    }

    @Test
    fun `setter throwing after adoption does not dispose a borrowed cached image`() {
        val artwork = Any()
        var nativeImage: Any? = null
        val recovered = tryRecoverCurrentArtwork(
            lookup = { artwork },
            install = { nativeImage = it; error("setter threw after assignment") },
            diagnostic = { error("must not log unsuccessful assignment") },
        )

        assertFalse(recovered)
        assertSame(artwork, nativeImage)
    }

    @Test
    fun `broken debug logging after successful native set cannot undo the recovery`() {
        val events = mutableListOf<String>()
        val recovered = tryRecoverCurrentArtwork(
            lookup = { events += "lookup"; Any() },
            install = { events += "install" },
            diagnostic = { events += "diagnostic"; error("log dimensions") },
        )

        assertTrue(recovered)
        assertEquals(listOf("lookup", "install", "diagnostic"), events)
    }

    @Test
    fun `actual island fallback keeps token-scoped lookup and borrowed setImageBitmap`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverArtwork.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val continuity = source.substringAfter("internal fun IslandAlbumCoverStyleHooker.ensureArtworkContinuity(")
            .substringBefore("internal fun Drawable?.hasUsableArtworkPixels()")

        assertTrue(continuity.contains("tryRecoverCurrentArtwork("))
        assertTrue(continuity.contains("MediaMetadataHelper.currentCachedArtwork("))
        assertTrue(continuity.contains("expectedTitle = identity.title"))
        assertTrue(continuity.contains("imageView.setImageBitmap(bitmap)"))
        assertTrue(continuity.contains("HookLogger.d("))
    }

    @Test
    fun `island identity captures and rechecks exact media cache key`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverArtwork.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val identity = source.substringAfter("internal data class ArtworkIdentity(")
            .substringBefore("internal fun IslandAlbumCoverStyleHooker.resolveArtworkIdentity(")
        val resolve = source.substringAfter("internal fun IslandAlbumCoverStyleHooker.resolveArtworkIdentity(")
            .substringBefore("internal fun IslandAlbumCoverStyleHooker.ensureArtworkContinuity(")
        val continuity = source.substringAfter("internal fun IslandAlbumCoverStyleHooker.ensureArtworkContinuity(")
            .substringBefore("internal fun Drawable?.hasUsableArtworkPixels()")

        assertTrue(identity.contains("val cacheKey: String"))
        assertTrue(resolve.contains("cacheKey = token.cacheKey"))
        assertTrue(continuity.contains("expectedCacheKey = identity.cacheKey"))
        assertTrue(continuity.contains("expectedTitle = identity.title"))
    }
}
