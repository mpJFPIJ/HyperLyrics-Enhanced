package com.juren233.hyperlyricsenhanced.service.source

/** A missing cover is not a new song. Only an actual cover recovery should
 * refresh the media presentation while the metadata identity stays fixed. */
internal object MediaSongRefreshPolicy {
    fun needsNewSongPresentation(
        currentIdentifier: String,
        previousIdentifier: String,
        existingCoverPresent: Boolean,
        nativeCoverAvailable: Boolean,
    ): Boolean = currentIdentifier != previousIdentifier ||
        (!existingCoverPresent && nativeCoverAvailable)
}
