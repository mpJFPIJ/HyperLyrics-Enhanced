/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package com.juren233.hyperlyricsenhanced.root.island

/** Never infer a current song from the arbitrary traversal order of native sibling Views. */
internal fun selectSharedArtworkIdentity(
    identities: Iterable<ArtworkIdentity?>,
): ArtworkIdentity? {
    var candidate: ArtworkIdentity? = null
    for (identity in identities) {
        if (identity == null) continue
        if (candidate != null && candidate != identity) return null
        candidate = identity
    }
    return candidate
}
