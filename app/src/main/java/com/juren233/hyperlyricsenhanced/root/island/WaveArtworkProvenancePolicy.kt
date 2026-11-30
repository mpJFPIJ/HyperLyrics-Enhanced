package com.juren233.hyperlyricsenhanced.root.island

/** Immutable lyric-song identity, including the song-change generation.
 * A title or artwork hash alone cannot distinguish consecutive occurrences. */
internal data class WaveArtworkSongStamp(
    val generation: Int,
    val songId: String?,
    val title: String?,
)

internal object WaveArtworkProvenancePolicy {
    private const val MIN_FUZZY_MATCH_CHARS = 4

    /** Artist equality alone is not track proof: an artist's consecutive songs
     * can legitimately have different artwork while MediaSession lags.
     * A short title inside an unrelated title/album (e.g. A in BAD) is
     * not enough evidence to admit artwork from a potentially stale session. */
    fun hasPositiveTrackEvidence(
        lyricTitle: String?,
        mediaTitle: String?,
        mediaAlbum: String?,
    ): Boolean {
        fun key(value: String?): String = value.orEmpty().trim().lowercase()
            .filterNot(Char::isWhitespace)
        val expected = key(lyricTitle)
        if (expected.isEmpty()) return false
        return listOf(mediaTitle, mediaAlbum).any { candidate ->
            val actual = key(candidate)
            actual.isNotEmpty() && (
                actual == expected ||
                    (minOf(expected.length, actual.length) >= MIN_FUZZY_MATCH_CHARS &&
                        (expected.contains(actual) || actual.contains(expected)))
                )
        }
    }

    fun snapshot(generation: Int, songId: String?, title: String?): WaveArtworkSongStamp? {
        fun normalize(value: String?): String? = value?.trim()?.lowercase()
            ?.takeIf { it.isNotEmpty() }
        val normalizedId = normalize(songId)
        val normalizedTitle = normalize(title)
        if (normalizedId == null && normalizedTitle == null) return null
        return WaveArtworkSongStamp(generation, normalizedId, normalizedTitle)
    }

    fun canReuse(captured: WaveArtworkSongStamp?, current: WaveArtworkSongStamp?): Boolean =
        captured != null && current != null && captured == current
}
