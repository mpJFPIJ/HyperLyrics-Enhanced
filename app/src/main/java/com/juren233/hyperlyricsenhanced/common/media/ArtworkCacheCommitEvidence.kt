package com.juren233.hyperlyricsenhanced.common.media

/** Once insertion is observed, later replacement cannot revoke past ownership. */
internal fun retainArtworkAfterFailedCacheWrite(
    inserted: Boolean,
    probe: () -> Boolean,
): Boolean = inserted || runCatching(probe).getOrDefault(true)
