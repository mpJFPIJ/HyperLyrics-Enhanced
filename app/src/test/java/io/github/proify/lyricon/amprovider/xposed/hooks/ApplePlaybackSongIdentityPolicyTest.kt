package io.github.proify.lyricon.amprovider.xposed.hooks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplePlaybackSongIdentityPolicyTest {
    @Test fun metadataTransitionChangesPhysicalClockOwnerWithoutConflatingPresentation() {
        val start = ApplePlaybackSongIdentitySnapshot(
            lyricsSongId = "song-a", metadataSongId = "song-a",
        )
        val halfway = ApplePlaybackSongIdentitySnapshot(
            lyricsSongId = "song-a", metadataSongId = "song-b",
        )
        assertFalse(ApplePlaybackSongIdentityPolicy.sameObservedIdentity(start, halfway))
        // The physical seek still belongs to the new playback metadata,
        // not the older visible lyric. The row wake checks its own owner.
        assertEquals("song-b", ApplePlaybackSongIdentityPolicy.playbackSongId(halfway))
        assertEquals(null, ApplePlaybackSongIdentityPolicy.trustedPresentationWakeSongId(halfway))
        val settled = halfway.copy(lyricsSongId = "song-b")
        assertEquals("song-b", ApplePlaybackSongIdentityPolicy.trustedPresentationWakeSongId(settled))
        assertTrue(ApplePlaybackSongIdentityPolicy.sameObservedIdentity(settled, settled.copy()))
        // A physical seek during A→B presentation is still deliverable to
        // Central/Direct as long as the active queue B and player are stable.
        assertTrue(ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(halfway, settled))
        assertFalse(ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(
            halfway, settled.copy(metadataSongId = "song-c"),
        ))
    }

    @Test fun identityRecheckDoesNotCollapseTwoSourcesToOneFallbackKey() {
        val start = ApplePlaybackSongIdentitySnapshot("song-a", null)
        val transition = ApplePlaybackSongIdentitySnapshot("song-a", "song-a")
        // Resolved ID is equal; the metadata source nonetheless changed
        // while the slow Exo getter was running and must invalidate it.
        assertEquals(ApplePlaybackSongIdentityPolicy.playbackSongId(start),
            ApplePlaybackSongIdentityPolicy.playbackSongId(transition))
        assertFalse(ApplePlaybackSongIdentityPolicy.sameObservedIdentity(start, transition))
        assertFalse(ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(start, transition))
        assertEquals("song-a", ApplePlaybackSongIdentityPolicy.playbackSongId(start))
    }

    @Test fun localLibraryContentIdMayDifferFromNativeLyricsAdamId() {
        val alias = ApplePlaybackSongIdentitySnapshot(
            lyricsSongId = "123", metadataSongId = "catalog-123",
        )
        // The identity snapshot is NOT proof that a different ID is another
        // track; the same playback item may expose a catalog/ADAM alias.
        // Never blank physical Exo clocks merely for unequal strings.
        assertEquals("catalog-123", ApplePlaybackSongIdentityPolicy.playbackSongId(alias))
        assertTrue(ApplePlaybackSongIdentityPolicy.sameObservedIdentity(alias, alias.copy()))
        assertEquals(null, ApplePlaybackSongIdentityPolicy.trustedPresentationWakeSongId(alias))
    }

    @Test fun physicalSeekIsDeliveredExactlyOnceThroughLyricTransition() {
        val gate = ApplePlaybackClockEventGate()
        val player = Any()
        var activePlayer = player
        val before = ApplePlaybackSongIdentitySnapshot("song-a", "song-b")
        var visible = before
        var delivered = 0
        val accepted = gate.acceptSeek(stillCurrent = {
            activePlayer === player &&
                ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(before, visible)
        }) { delivered++ }
        assertTrue(accepted)
        assertEquals(1, delivered)
        visible = ApplePlaybackSongIdentitySnapshot("song-b", "song-b")
        assertTrue(ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(before, visible))
        // A queued callback that sampled A's presentation still targets the
        // same B audio item; changing the ViewModel cannot cancel its seek.
        assertTrue(gate.acceptSeek(stillCurrent = {
            activePlayer === player &&
                ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(before, visible)
        }) { delivered++ })
        assertEquals(2, delivered)
        visible = visible.copy(metadataSongId = "song-c")
        assertFalse(gate.acceptSeek(stillCurrent = {
            activePlayer === player &&
                ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(before, visible)
        }) { delivered++ })
        assertEquals(2, delivered)
        activePlayer = Any()
        assertFalse(gate.acceptSeek(stillCurrent = {
            activePlayer === player &&
                ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(before, visible)
        }) { delivered++ })
    }

    @Test fun unknownSongIdentityMayStillDeliverPhysicalSeekWithoutAttributingLyric() {
        val unknown = ApplePlaybackSongIdentitySnapshot(null, null)
        assertEquals(null, ApplePlaybackSongIdentityPolicy.playbackSongId(unknown))
        assertEquals(null, ApplePlaybackSongIdentityPolicy.trustedPresentationWakeSongId(unknown))
        val gate = ApplePlaybackClockEventGate()
        var physicalDeliveryCount = 0
        assertTrue(gate.acceptSeek(stillCurrent = {
            ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(unknown, unknown)
        }) { physicalDeliveryCount++ })
        assertEquals(1, physicalDeliveryCount)
    }

    @Test fun presentationCatchUpCannotErasePhysicalPlaybackAnchor() {
        val before = ApplePlaybackSongIdentitySnapshot(
            lyricsSongId = null, metadataSongId = "song-b",
        )
        val after = before.copy(lyricsSongId = "song-b")
        val gate = ApplePlaybackClockEventGate()
        val ticket = gate.readTicket()
        val foreground = gate.readIfCurrent(ticket, stillCurrent = {
            ApplePlaybackSongIdentityPolicy.sameObservedIdentity(before, after)
        }) { 47_000L }
        assertEquals(null, foreground)
        val physical = gate.readIfCurrent(ticket, stillCurrent = {
            ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(before, after)
        }) { 47_000L }
        assertEquals(47_000L, physical)
    }

    @Test fun postedSeekWakeRechecksQueueAndPresentationAtDelivery() {
        val atDelivery = ApplePlaybackSongIdentitySnapshot("song-a", "song-b")
        assertFalse(ApplePlaybackSongIdentityPolicy.mayDeliverPostedPresentationWake(
            requestedSongId = "song-a", now = atDelivery,
        ))
        assertTrue(ApplePlaybackSongIdentityPolicy.mayDeliverPostedPresentationWake(
            requestedSongId = "song-a", now = atDelivery.copy(metadataSongId = "song-a"),
        ))
        assertFalse(ApplePlaybackSongIdentityPolicy.mayDeliverPostedPresentationWake(
            requestedSongId = "song-a", now = atDelivery.copy(lyricsSongId = "song-c"),
        ))
    }
}
