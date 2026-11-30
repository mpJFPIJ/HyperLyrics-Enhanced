package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleKoreanTranslationForegroundPolicyTest {
    @Test fun postedMeaningReadingAndSoftWrapClipSamplesCannotOutlivePaintOwnerOrAttachment() {
        // A one-shot diagnostic is posted from Drawable.draw and can run
        // after the same RecyclerView holder is rebound to another lyric.
        // Its captured ink numbers then belong to the OLD owner, while a
        // fresh root traversal would label the NEW holder.
        assertTrue(AppleOverlayPostedClipPolicy.shouldRecord(
            ownerCurrent = true, holderAttached = true, sourceVisible = true,
        ))
        assertFalse(AppleOverlayPostedClipPolicy.shouldRecord(
            ownerCurrent = false, holderAttached = true, sourceVisible = true,
        ))
        assertFalse(AppleOverlayPostedClipPolicy.shouldRecord(
            ownerCurrent = true, holderAttached = false, sourceVisible = true,
        ))
        assertFalse(AppleOverlayPostedClipPolicy.shouldRecord(
            ownerCurrent = false, holderAttached = false, sourceVisible = true,
        ))
        assertFalse(AppleOverlayPostedClipPolicy.shouldRecord(
            ownerCurrent = true, holderAttached = true, sourceVisible = false,
        ))
    }

    @Test fun `meaning copied above native flex inherits shared ancestor fade but not native zero alpha`() {
        // Pulse makes every native TextView transparent. The copied outer
        // Layout must still track a changing *Flex ancestor* opacity, while
        // never multiplying its own already-hidden TextView.alpha again.
        assertEquals(255, AppleReadingOpacityPathPolicy.overlayLayerAlpha(1f))
        assertEquals(128, AppleReadingOpacityPathPolicy.overlayLayerAlpha(0.5f))
        assertEquals(0, AppleReadingOpacityPathPolicy.overlayLayerAlpha(0f))
        assertEquals(255, AppleReadingOpacityPathPolicy.overlayLayerAlpha(null))
        assertEquals(255, AppleReadingOpacityPathPolicy.overlayLayerAlpha(Float.NaN))

        val fade = AppleOverlayMotionInvalidationGate()
        fade.painted(255f, 0f)
        assertTrue(fade.observe(128f, 0f))
        assertFalse(fade.observe(128f, 0f))
        fade.painted(128f, 0f)
        assertTrue(fade.observe(0f, 0f))
        fade.painted(0f, 0f)
        assertTrue(fade.observe(255f, 0f)) // reveal after zero-opacity recording
    }

    @Test fun `independent wrapped meaning fragment relayout invalidates its own recorded origin`() {
        // The middle Korean fragment may reflow while the first and last
        // native meaning TextViews stay in place. One watcher per fragment
        // must detect its own changed left/top without a color transition.
        val fragments = List(3) { AppleOverlayMotionInvalidationGate() }
        fragments.forEachIndexed { index, gate ->
            gate.painted(12f, 50f + index * 25)
        }
        assertFalse(fragments[0].observe(12f, 50f))
        assertTrue(fragments[1].observe(12f, 81f))
        assertFalse(fragments[2].observe(12f, 100f))
        assertFalse(fragments[1].observe(12f, 81f))
        fragments[1].painted(12f, 81f)
        assertFalse(fragments[1].observe(12f, 81f))
    }

    @Test fun onlyActiveMeaningMayOverlayNativeKaraokeGradient() {
        assertFalse(AppleNativeTranslationHighlightPolicy.lineActive(
            9_999, 10_000, 13_000))
        assertTrue(AppleNativeTranslationHighlightPolicy.lineActive(
            10_001, 10_000, 13_000))
        assertFalse(AppleNativeTranslationHighlightPolicy.lineActive(
            13_001, 10_000, 13_000))
    }

    @Test fun recycledHolderCannotPaintOldMeaningBetweenBindAndRefresh() {
        val context = AppleTranslationLineContext(
            "song-a", "同じ", 1_000L, 2_000L, "같음", 3L,
        )
        var acceptedGeneration = 10L
        var holderGeneration = 10L
        fun canPaint() = AppleTranslationPaintOwnershipPolicy.canPaint(
            running = true,
            controlledTextsIntact = true,
            registered = true,
            acceptedGeneration = acceptedGeneration,
            holderGeneration = holderGeneration,
            context = context,
            presentedSongId = "song-a",
            presentedRevision = 3L,
            indexedSongId = "song-a",
            indexedRevision = 3L,
        )
        assertTrue(canPaint())

        // The host can begin a new bind while the old Korean text object is
        // still identical. A draw before the next refresh must not borrow it.
        holderGeneration++
        assertFalse(canPaint())

        // A verified same-holder/same-line rebind reauthorizes the retained
        // painter instead of permanently blanking an unchanged chorus.
        acceptedGeneration = holderGeneration
        assertTrue(canPaint())
    }

    @Test fun songRevisionOrIndexChangeRevokesPreviouslyWhiteMeaning() {
        val context = AppleTranslationLineContext(
            "song-a", "歌", 1_000L, 2_000L, "노래", 3L,
        )
        fun canPaint(
            presentedSong: String? = "song-a",
            presentedRevision: Long = 3L,
            indexedSong: String? = "song-a",
            indexedRevision: Long = 3L,
            registered: Boolean = true,
            intact: Boolean = true,
            running: Boolean = true,
        ) = AppleTranslationPaintOwnershipPolicy.canPaint(
            running = running,
            controlledTextsIntact = intact,
            registered = registered,
            acceptedGeneration = 7L,
            holderGeneration = 7L,
            context = context,
            presentedSongId = presentedSong,
            presentedRevision = presentedRevision,
            indexedSongId = indexedSong,
            indexedRevision = indexedRevision,
        )
        assertTrue(canPaint())
        assertFalse(canPaint(presentedSong = "song-b"))
        assertFalse(canPaint(presentedRevision = 4L))
        assertFalse(canPaint(indexedSong = "song-b"))
        assertFalse(canPaint(indexedRevision = 4L))
        assertFalse(canPaint(registered = false))
        assertFalse(canPaint(intact = false))
        assertFalse(canPaint(running = false))
        assertFalse(AppleTranslationPaintOwnershipPolicy.canPaint(
            running = true,
            controlledTextsIntact = true,
            registered = true,
            acceptedGeneration = 0L,
            holderGeneration = null,
            context = context,
            presentedSongId = "song-a",
            presentedRevision = 3L,
            indexedSongId = "song-a",
            indexedRevision = 3L,
        ))
    }
}
