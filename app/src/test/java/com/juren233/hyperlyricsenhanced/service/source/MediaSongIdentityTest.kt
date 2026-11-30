package com.juren233.hyperlyricsenhanced.service.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSongIdentityTest {

    @Test
    fun `song identity changes when only title changes`() {
        val first = MediaSongIdentity.build(
            packageName = "com.apple.android.music",
            title = "First song",
            artist = "Artist",
            album = "Album",
            duration = 0L,
        )
        val second = MediaSongIdentity.build(
            packageName = "com.apple.android.music",
            title = "Second song",
            artist = "Artist",
            album = "Album",
            duration = 0L,
        )

        assertNotEquals(first, second)
    }

    @Test
    fun `canonical title chooses first nonblank trimmed line`() {
        assertEquals("First song", MediaSongIdentity.canonicalTitle("\n  First song  \r\nSecond line"))
        assertEquals("Second line", MediaSongIdentity.canonicalTitle(" \n\t\n Second line "))
    }

    @Test
    fun `missing title uses the same fallback as normal metadata sync`() {
        assertEquals("Playing~", MediaSongIdentity.canonicalTitle(null))
        assertEquals("Playing~", MediaSongIdentity.canonicalTitle("\n \t\n"))
    }

    @Test
    fun `retry identifier accepts canonical title formatting of the same song`() {
        val identifier = MediaSongIdentity.buildFromRawMetadata(
            packageName = "com.apple.android.music",
            rawTitle = "\n  First song \r\nMore metadata",
            artist = " Artist ",
            album = " Album ",
            duration = 203_000L,
        )

        assertEquals("com.apple.android.music\u001FFirst song\u001FArtist\u001FAlbum\u001F203000", identifier)
    }

    @Test
    fun `retry identifier rejects different recordings with identical title`() {
        val expected = "com.apple.android.music\u001FFirst song\u001FArtist\u001FAlbum\u001F203000"
        val changedArtist = MediaSongIdentity.buildFromRawMetadata(
            "com.apple.android.music", "First song", "Other artist", "Album", 203_000L,
        )
        val changedAlbum = MediaSongIdentity.buildFromRawMetadata(
            "com.apple.android.music", "First song", "Artist", "Other album", 203_000L,
        )
        val changedDuration = MediaSongIdentity.buildFromRawMetadata(
            "com.apple.android.music", "First song", "Artist", "Album", 204_000L,
        )
        val changedPackage = MediaSongIdentity.buildFromRawMetadata(
            "other.player", "First song", "Artist", "Album", 203_000L,
        )

        assertNotEquals(expected, changedArtist)
        assertNotEquals(expected, changedAlbum)
        assertNotEquals(expected, changedDuration)
        assertNotEquals(expected, changedPackage)
    }

    @Test
    fun `retry applies only while the tracked song and selected session still match`() {
        val expected = "com.apple.android.music\u001FFirst song\u001FArtist\u001FAlbum\u001F203000"
        assertTrue(MediaSongIdentity.canApplyArtworkRetry(expected, expected, expected, true))
        assertFalse(MediaSongIdentity.canApplyArtworkRetry(expected, "other song", expected, true))
        assertFalse(MediaSongIdentity.canApplyArtworkRetry(expected, expected, "other song", true))
        assertFalse(MediaSongIdentity.canApplyArtworkRetry(expected, expected, null, true))
        assertFalse(MediaSongIdentity.canApplyArtworkRetry(expected, expected, expected, false))
    }
}
