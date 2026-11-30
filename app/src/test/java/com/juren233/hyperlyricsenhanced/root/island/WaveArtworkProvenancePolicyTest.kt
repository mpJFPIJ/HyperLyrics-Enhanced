package com.juren233.hyperlyricsenhanced.root.island

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveArtworkProvenancePolicyTest {
    private fun stamp(generation: Int = 10, id: String? = "song-a", title: String? = "Song A") =
        WaveArtworkProvenancePolicy.snapshot(generation, id, title)

    @Test
    fun `accepted same-song artwork can be reused after metadata goes offline`() {
        assertTrue(WaveArtworkProvenancePolicy.canReuse(stamp(), stamp()))
    }

    @Test
    fun `previous cover is rejected even if a new song has the same title and id`() {
        assertFalse(WaveArtworkProvenancePolicy.canReuse(stamp(10), stamp(11)))
    }

    @Test
    fun `song identity mutation within a generation also rejects the old cover`() {
        assertFalse(WaveArtworkProvenancePolicy.canReuse(stamp(id = "song-a"), stamp(id = "song-b")))
        assertFalse(WaveArtworkProvenancePolicy.canReuse(stamp(title = "Song A"), stamp(title = "Song B")))
    }

    @Test
    fun `missing song identity cannot authorize a fallback`() {
        assertNull(WaveArtworkProvenancePolicy.snapshot(10, null, null))
        assertFalse(WaveArtworkProvenancePolicy.canReuse(stamp(), null))
    }

    @Test
    fun `blank fields and casing are normalized without accepting a changed generation`() {
        assertTrue(WaveArtworkProvenancePolicy.canReuse(
            stamp(id = " Song-A ", title = " Song A "),
            stamp(id = "song-a", title = "song a"),
        ))
        assertFalse(WaveArtworkProvenancePolicy.canReuse(
            stamp(10, id = " Song-A "), stamp(11, id = "song-a"),
        ))
    }

    @Test
    fun `same artist with previous song title cannot prove artwork belongs to new song`() {
        assertFalse(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = "Next Song", mediaTitle = "Previous Song", mediaAlbum = "Greatest Hits",
        ))
    }

    @Test
    fun `track title or album can prove artwork even when title is current lyric sentence`() {
        assertTrue(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = "NIGHT DANCER", mediaTitle = "Japanese lyric line", mediaAlbum = "NIGHT DANCER",
        ))
        assertTrue(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = "満ちてゆく", mediaTitle = "満ちて ゆく", mediaAlbum = "Album",
        ))
        assertFalse(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = null, mediaTitle = "Song A", mediaAlbum = "Song A",
        ))
    }

    @Test
    fun `one character song does not match stale title merely by substring`() {
        assertFalse(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = "A", mediaTitle = "BAD", mediaAlbum = "Greatest Hits",
        ))
        assertFalse(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = "愛", mediaTitle = "愛してる", mediaAlbum = "Collection",
        ))
    }

    @Test
    fun `short album prefix cannot prove another song artwork`() {
        assertFalse(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = "HEART", mediaTitle = "Other Track", mediaAlbum = "ART",
        ))
    }

    @Test
    fun `exact short match remains evidence and long suffix still matches`() {
        assertTrue(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = "愛", mediaTitle = " 愛 ", mediaAlbum = "Other Album",
        ))
        assertTrue(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = "A", mediaTitle = "Other Song", mediaAlbum = "A",
        ))
        assertTrue(WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(
            lyricTitle = "NIGHT DANCER", mediaTitle = "NIGHT DANCER (Live)", mediaAlbum = null,
        ))
    }
}
