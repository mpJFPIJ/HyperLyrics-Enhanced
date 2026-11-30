package com.juren233.hyperlyricsenhanced.root.island

/**
 * A cached sample is borrowed, even when a native setter adopts it and throws.
 * Neither lookup, installation nor diagnostic failure grants recycle ownership.
 */
internal fun <T : Any> tryRecoverCurrentArtwork(
    lookup: () -> T?,
    install: (T) -> Unit,
    diagnostic: (T) -> Unit = {},
): Boolean {
    val artwork = runCatching(lookup).getOrNull() ?: return false
    if (runCatching { install(artwork) }.isFailure) return false
    runCatching { diagnostic(artwork) }
    return true
}
