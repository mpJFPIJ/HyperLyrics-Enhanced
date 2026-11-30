package com.juren233.hyperlyricsenhanced.root.island

/** A failed OEM visibility query means cached-artwork recovery may proceed. */
internal fun nativeArtworkProbeOrFalse(probe: () -> Boolean): Boolean =
    runCatching(probe).getOrDefault(false)
