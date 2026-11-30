# Metadata artwork retry identity design (2026-11-30)

## Intent

Recover native album artwork that arrives after the song metadata without accidentally
accepting a cover from another song. This repairs the source-level failure observed
when media titles contain newline/leading whitespace (I-102 artwork recovery).

## Existing behavior and root cause

`MetadataSource.syncToGlobalData()` takes the first nonblank, trimmed title line
for `currentSongIdentifier` and stores that normalized title for the retry.
`scheduleBitmapRetry()` compares the *unnormalized* title from the new callback
to the normalized title, erroneously rejecting the same track. Conversely,
matching only titles cannot distinguish different artists/albums/durations.

## Chosen approach

Use the existing `MediaSongIdentity.build` composite key in both metadata sync
and retry. Extract the existing title canonicalization into a single pure helper,
and check the retry against an immutable expected key captured when scheduled.
Retain the current 5 × 500 ms retry budget, cover processing, and refresh policy.

Alternatives considered:

- Normalize and compare titles only: smallest diff but still accepts cover for
  a different recording with the same title.
- Compare the full identity including media/session token: stronger against
  session replacement but token semantics are not part of the application's
  established track identity; avoid changing selection policy in this fix.

## Expected behaviors

- A title containing line breaks or surrounding whitespace is recognized as
  the same title after canonicalization, so delayed artwork may be applied.
- Artist, album, duration, package, or canonical title mismatch makes retry
  reject the stale artwork.
- Null or blank title falls back to `Playing~` exactly as metadata sync does.
- Callback/poll metadata sync and retry compute identical composite keys.

## Constraints and non-goals

- No new dependencies or user-facing preference changes.
- Do not change notification rendering, cropping, animation, or cache logic.
- Offline source-level tests are guardrails, not an Android device validation;
  Kotlin JVM tests are authored even if this environment cannot execute Gradle.
