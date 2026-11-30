package com.juren233.hyperlyricsenhanced.root.island

/** Keep a bitmap that a live cover may already have adopted on native failure. */
internal fun transferArtworkOrDiscardIfUnadopted(
    transfer: () -> Unit,
    adopted: () -> Boolean,
    discard: () -> Unit,
) {
    try {
        transfer()
    } catch (failure: Throwable) {
        val alreadyAdopted = runCatching(adopted).getOrElse { probeFailure ->
            if (probeFailure !== failure) runCatching { failure.addSuppressed(probeFailure) }
            // Failing closed: uncertain ownership is not permission to recycle.
            true
        }
        if (!alreadyAdopted) {
            runCatching(discard).onFailure { discardFailure ->
                if (discardFailure !== failure) runCatching { failure.addSuppressed(discardFailure) }
            }
        }
        throw failure
    }
}
