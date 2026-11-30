package io.github.proify.lyricon.amprovider.xposed.hooks

/** Native lyric presentation and audio queue metadata change on independent
 * callbacks. A slow Exo getter must observe BOTH sides of the transition. */
internal data class ApplePlaybackSongIdentitySnapshot(
    val lyricsSongId: String?,
    val metadataSongId: String?,
)

internal object ApplePlaybackSongIdentityPolicy {
    /** Physical audio/seek belongs to the queue item if one is available;
     * presentation can lag the queue while a new lyric ViewModel settles. */
    fun playbackSongId(snapshot: ApplePlaybackSongIdentitySnapshot): String? =
        snapshot.metadataSongId ?: snapshot.lyricsSongId

    /** A resolved ID can stay equal across a metadata-source transition.
     * Comparing both snapshots closes that otherwise invisible slow-read race. */
    fun sameObservedIdentity(
        started: ApplePlaybackSongIdentitySnapshot,
        current: ApplePlaybackSongIdentitySnapshot,
    ): Boolean = started == current

    /** Physical seek IPC must survive the lyric ViewModel's independent
     * transition. With no queue identity, fall back to both snapshots; a
     * presentation-only change is then the only evidence of a song switch. */
    fun samePhysicalIdentity(
        started: ApplePlaybackSongIdentitySnapshot,
        current: ApplePlaybackSongIdentitySnapshot,
    ): Boolean = if (started.metadataSongId != null && current.metadataSongId != null)
        started.metadataSongId == current.metadataSongId else started == current

    /** Never wake a known different native lyric on a B seek. A valid content
     * ID may also be an alias of the ADAM lyric ID: in that case skip only
     * the optional immediate wake, not the real audio seek or normal polls. */
    fun trustedPresentationWakeSongId(snapshot: ApplePlaybackSongIdentitySnapshot): String? =
        snapshot.lyricsSongId?.takeIf {
            snapshot.metadataSongId == null || snapshot.metadataSongId == it
        }

    /** Main-thread delivery may lag physical seek acceptance by a song
     * switch. Recheck both the current lyric and the authoritative queue;
     * never wake an old row solely because its holder has not yet recycled. */
    fun mayDeliverPostedPresentationWake(
        requestedSongId: String?, now: ApplePlaybackSongIdentitySnapshot,
    ): Boolean = requestedSongId != null && now.lyricsSongId == requestedSongId &&
        (now.metadataSongId == null || now.metadataSongId == requestedSongId)
}
