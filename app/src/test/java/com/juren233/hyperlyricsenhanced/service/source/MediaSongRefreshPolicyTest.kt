package com.juren233.hyperlyricsenhanced.service.source

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSongRefreshPolicyTest {
    @Test fun `song without cover is not considered new on every playback callback`() {
        assertFalse(MediaSongRefreshPolicy.needsNewSongPresentation(
            currentIdentifier = "song-a", previousIdentifier = "song-a",
            existingCoverPresent = false, nativeCoverAvailable = false,
        ))
    }

    @Test fun `late arriving artwork refreshes presentation exactly when first available`() {
        assertTrue(MediaSongRefreshPolicy.needsNewSongPresentation(
            currentIdentifier = "song-a", previousIdentifier = "song-a",
            existingCoverPresent = false, nativeCoverAvailable = true,
        ))
        assertFalse(MediaSongRefreshPolicy.needsNewSongPresentation(
            currentIdentifier = "song-a", previousIdentifier = "song-a",
            existingCoverPresent = true, nativeCoverAvailable = true,
        ))
    }

    @Test fun `changed song identity always resets presentation even without artwork`() {
        assertTrue(MediaSongRefreshPolicy.needsNewSongPresentation(
            currentIdentifier = "song-b", previousIdentifier = "song-a",
            existingCoverPresent = false, nativeCoverAvailable = false,
        ))
    }
}
