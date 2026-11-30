# Repeated Kana anchor row projection — design

## Intent

Reduce pooled Hangul-after-all-Japanese fallback in Apple Music 6.5.3 when
the selected complete Hangul pronunciation and source-authenticated partial
Kana tokens prove unique visual-row boundaries. Preserve source-line order,
actual native word clocks, and fail-closed treatment of unknown Han readings.

## Root cause / scope

`AppleInterleavedReadingPolicy.recoverIsolatedHanGaps` rejects any token whose
Hangul sound occurs again later in the selected reading, even if an ordered
sequence of exact source tokens has exactly one full alignment. For
`愛/の/恋/の/夢` → `아이/노/코이/노/유메`, both `の` sounds are repeated but
the pair has unique earliest and latest nonoverlapping positions. The current
conservative check pools all Hangul after the last native cell.

This design changes only row eligibility/recovery, not phonetic generation,
native word timestamps, renderer layout, or the guarded handling of internal
TextView soft wraps.

## Approaches

1. **Status quo:** reject every repeated sound. Cheap and safe, but discards
   uniquely ordered exact-source anchors in ordinary Japanese lyrics.
2. **Selected:** treat source-adjacent authenticated tokens as one continuous
   sound group, and pin the leading group to sound offset zero when it begins
   at source offset zero. For genuinely movable groups, compare ordered
   earliest and latest placements and accept only when they coincide. Keep
   the existing isolated-Han-gap verification and measured-row gates.
3. **Search all phonetic placements:** admit more cases by exploring possible
   anchors and semantic gaps. Higher hot-path cost; a Han residual can be
   phonetically opaque, so a single plausible search result is not independent
   sound proof.

## Contract

- Accept repeated anchor sounds only when all source-constrained sound groups
  have a unique ordered placement in the selected Hangul line. A token at
  the beginning of the source cannot relocate to a repeated sound later.
- Require raw source text identity, complete source/sound reconstruction,
  standalone verified Kana fragments and one visual row per Han gap exactly
  as before.
- Reject a lone repeated `の` anchor with multiple legal placements,
  separated multi-row Han gaps, empty sound, stale/missing source identity,
  and unknown two-Han row splits.
- Preserve separate source-placement and native-word timing evidence. This
  project does not manufacture a timestamp for a recovered Han gap.
- Keep all operations bounded by source token count and selected reading
  length; no recursion or repeated holder tree scans.

## Constraints and verification

Android/Kotlin production uses existing policies and tests, with no new
dependencies. Work remains on isolated fix branch; do not push or merge.
Use Kotlin behavior cases plus offline source-path regression as a weaker
check. Gradle 9.5 download has previously failed; do not claim a runnable
Android build without an actual successful run.
