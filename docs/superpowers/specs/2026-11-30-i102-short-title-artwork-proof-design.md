# I102 artwork admission: short-title ambiguity

## Intent and constraints

Do not let a previous MediaSession cover color leak into the current lyric track when a short title is merely a substring of unrelated metadata. Preserve exact normalized title matches and the established longer-title suffix/spacing tolerance. Keep the existing song-generation guards and all native painting untouched. This is a source-level safety improvement, not a claim of device correctness.

## Approaches

1. **Exact-only title proof:** safest, but rejects common `Title (Live)` and other suffix variants.
2. **Length-gated fuzzy proof (chosen for this autonomous continuation):** exact matches remain valid at any length; substring proof requires both normalized sides to contain at least four characters. Short ambiguous titles fail closed until a stronger metadata sample arrives. This still cannot prove that long common substrings name the same track.
3. **Token/punctuation-aware matching:** better for Roman-language titles, but changes Japanese and normalized-whitespace behavior and needs host metadata fixtures before adoption.

## Tests and boundaries

- Add pure policy cases for a single-character false match in previous song title and for a short album substring, exact short title/album identity, and long suffix/spacing acceptance.
- Add an offline source contract for the defensive length gate because the Android JUnit runner is unavailable here.
- No Android build or observed I102 visual repair can be asserted from these checks.
