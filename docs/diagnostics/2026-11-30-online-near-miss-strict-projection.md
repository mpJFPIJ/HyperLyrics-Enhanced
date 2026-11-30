# Online provisional lyric isolation — 2026-11-30

## Finding

The detailed targeter returns low-score near misses as `FetchOutcome.lines`
*and* `FetchOutcome.nearMiss` for callers with a separate verification gate.
The generic `fetchBestLyric` projected only `.lines`, silently dropping the
provisional marker. Generic app and Salt fallback clients could therefore
display and even durably cache a different artist's lyrics, e.g. an exact
title+duration match scoring 65 below the normal pass threshold of 85.

## Correction

`FetchOutcome.verifiedLinesOrNull()` makes the trust boundary explicit:
return lines only when no nearMiss marker is present. Generic
`fetchBestLyric` calls this method. The detailed `fetchBestLyricWithNearMiss`
API, source scoring and special Apple overlap validation remain unchanged.

## Verification

- Focused Python guard originally failed on direct `).lines`, then passed
  after the correction (2/2).
- Full offline Python suite: **287 tests passed**; compileall and patch
  whitespace checks succeeded.
- JUnit behavior tests for verified/provisional/empty outcome were added but
  not run because the Android/Kotlin toolchain is unavailable. **No build was
  attempted**, as instructed for this batch.

## Trade-off and acceptance

A correct low-confidence candidate cannot reach the generic client without
its own identity proof; this intentional false negative is safer than a
persistently wrong lyric cache entry. Final device/Android and provider
integration verification remains pending, as do A–K native pixel checks.
