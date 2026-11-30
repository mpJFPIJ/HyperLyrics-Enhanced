# I-73: Pin island artwork continuity to the complete media identity

## Intent

Keep a reused real/fake SystemUI island image from accepting an artwork cache entry for a different track that happens to share its title. This is a source-level preventative guard, **not** a claim of reproduced native-frame failure.

## Evidence

- `resolveArtworkIdentity` records only `packageName` and `title` in `artworkIdentityByView`, whereas `currentArtworkCaptureToken` also returns the complete `cacheKey`.
- `currentCachedArtwork` checks only the stored title against the current MediaSession title, then looks up the current token's cache key. Two songs with matching titles and different keys can therefore pass the view's stale identity check.
- Fake/real transition paths reuse view identities via `putIfAbsent`, so a stale view identity is possible during a view/track transition. Actual occurrence requires device evidence.

## Approaches

1. **Chosen:** Record the token's `cacheKey` alongside the title and require both to match on cache fallback. Small change, preserves continuity for an unchanged song and existing title normalization. Adds one field to `ArtworkIdentity` and one required lookup argument.
2. Reject every fallback when native image pixels are missing. Prevents misbinding but regresses the intended empty-frame recovery.
3. Compare artist and album text instead. Less authoritative than the existing cache key, which accounts for media ID and duration.

## Goals and boundaries

- Fallback only when active MediaSession token title **and full key** match the view's recorded token.
- Preserve native image priority, bitmap ownership, cache expiry, capture scheduling and lyric-title mismatch checks.
- Fail closed on missing/blank identity; do not modify Apple Music 6.5.3 native shader/mask behavior.
- Author regression tests first; user explicitly postpones **all test/build/lint/device execution** until the single A–K gate. No RED/GREEN success claim now.

## Unproven areas

The cache-key fallback itself intentionally tolerates lyric lines replacing the media title in some metadata scenarios. It is not universally collision-free without a media ID. Live frame ordering, native drawables and MediaSession timing still require the A–K device gate.
