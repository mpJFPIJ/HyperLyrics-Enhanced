package com.juren233.hyperlyricsenhanced.root.island

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandArtworkIdentitySelectionTest {
    private val first = ArtworkIdentity("player", "Encore", "player\u001Fid\u001Fone")

    @Test
    fun `empty sibling identities provide no shared binding`() {
        assertNull(selectSharedArtworkIdentity(emptyList()))
        assertNull(selectSharedArtworkIdentity(listOf(null, null)))
    }

    @Test
    fun `one live sibling can restore a missing target identity`() {
        assertEquals(first, selectSharedArtworkIdentity(listOf(null, first, null)))
    }

    @Test
    fun `equal separately constructed identities are safe to share`() {
        val equivalent = ArtworkIdentity("player", "Encore", "player\u001Fid\u001Fone")
        assertEquals(first, selectSharedArtworkIdentity(listOf(first, null, equivalent)))
    }

    @Test
    fun `conflicting track titles forbid sibling identity transfer`() {
        val next = ArtworkIdentity("player", "Next", "player\u001Fid\u001Ftwo")
        assertNull(selectSharedArtworkIdentity(listOf(first, next)))
        assertNull(selectSharedArtworkIdentity(listOf(next, first)))
    }

    @Test
    fun `same display title with different track key is a conflict`() {
        val sameTitleNextTrack = ArtworkIdentity("player", "Encore", "player\u001Fid\u001Ftwo")
        assertNull(selectSharedArtworkIdentity(listOf(first, sameTitleNextTrack)))
    }

    @Test
    fun `fake and real handoffs share only unanimous identities without overwriting view binding`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/"
        for (file in listOf("IslandAlbumCoverStyleHooker.kt", "IslandAlbumCoverGeometry.kt")) {
            val path = "$relative$file"
            val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
            val handoff = if (file == "IslandAlbumCoverStyleHooker.kt") {
                source.substringAfter("fun applyFakeTransitionCover(").substringBefore("internal fun snapshotForReload()")
            } else {
                source.substringAfter("internal fun IslandAlbumCoverStyleHooker.syncRealTransitionCover(")
                    .substringBefore("internal fun IslandAlbumCoverStyleHooker.resolveFakeEmbeddedHost(")
            }
            assertTrue("$file must reject conflicting identities", handoff.contains("selectSharedArtworkIdentity("))
            assertTrue("$file must preserve selected view identity", handoff.contains("putIfAbsent(imageView"))
        }
    }
}
