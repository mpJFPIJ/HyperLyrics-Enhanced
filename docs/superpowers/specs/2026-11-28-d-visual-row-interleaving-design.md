# D — Native visual-row / Hangul interleaving: evidence-constrained design

## User-visible problem

The old #234 video (roughly 45–60 seconds) shows several Japanese visual rows
followed by multiple Hangul rows, rather than a Japanese row immediately
followed by its own Hangul pronunciation. The old video has no live
source-to-sound token map, holder tree or measured host Flexbox coordinates.
It does not establish that the current candidate took one particular path.

## Source-backed mechanism

`AppleLineWidePronunciationRow.bind()` calls
`AppleInterleavedReadingPolicy.plan()`. When the projector cannot prove exact
Japanese→Hangul row ownership, `rows == null` inserts one full-width
`ReadingView` after the final native Japanese source child. That view itself
may wrap into multiple Hangul lines. This yields exactly the *shape* of the
reported Japanese-block/Hangul-block symptom. It is also a deliberate safety
gate: guessing syllable boundaries across two unknown Kanji words would
recreate the C defect.

The native Android host is Apple Music 6.5.3's gradient Flexbox; internally
wrapped native TextViews are not identical to distinct Flex rows. No
unmeasured source line should be divided by Japanese glyph count or width.

## Candidate approaches and decision

1. **Automatic Kana substring anchors in the full Hangul reading:** rejected
   after independent review. Even a globally unique sound in the selected
   Korean sentence need not belong to the Japanese Kana that could produce
   it. Example `問 | う | 歌`, `토 우타`: `う→우` appears once but is part of
   `歌`'s `우타`; assigning it to `う` makes the Hangul visually wrong. The
   stronger-looking restriction to `の`/`に` also fails if the pronunciation
   omits the particle and `野原`/`虹` begins with the same syllable. Halfwidth
   particles, Unicode separators and source-vs-layout eligibility introduced
   further risks. The initial WIP `2ab4787` is **superseded**, and all of
   its synthesized-anchor source and success tests are removed in the
   corrective commit. The analysis remains here as a recorded rejected
   hypothesis, not an installed feature.
2. **Keep exact provider/native source-indexed phonetic evidence** (selected
   for rendering). Existing complete spans, independently transcribed
   all-Kana lines and already verified single-row Han residuals may still
   interleave. An unverified mixed Kanji/Kana sound must remain line-wide.
   Recovering *all* instances requires trustworthy source-indexed phonetic
   data or measured same-build evidence, not mere global sound uniqueness.
3. **Improve D's diagnostic continuity across reused holders** (selected
   source-only change now). An established full-reading block can be reused
   after native layout settles. Previously `canReuse` returned before the
   only `linewide_fallback_geometry` event. Resample its existing numeric
   fallback gate on committed, compatible reuse **when the source-only
   geometry actually changed**. Keep the existing fresh-insertion event.

## Requirements for the bounded probe correction

- Do not alter any native word, Japanese timing, pronunciation source,
  Hangul cell ownership, per-syllable timecode, mask, view order or scroll
  behavior; preserve A/B/C decisions.
- Share one post-commit fallback observation routine between fresh insertion
  and compatible reuse. A failed `addView`/rejected holder is not committed.
- Only a fallback committed into the holder hierarchy qualifies; its
  attachment to the screen still requires device confirmation. Successfully projected Flex
  readings and installed inline soft-wrap overlays are **not** classified as
  grouped fallbacks. A requested inline overlay that failed installation is
  still a real grouped fallback and must be classified as such.
- Keep one lightweight per-ReadingView signature containing measured native
  Flex source dimensions/row membership/font identity **and** native word
  Layout line counts and **bounded representative** line-end offsets, native
  word widths, source cell heights and the live `geometryPending` flag.
  At most 64 native words and three line ends per word enter the detailed
  offset sample. Two equal bind generations do not duplicate an expensive
  observation; a layout request that clears without moving rectangles still
  becomes a distinct settled sample. The bounded signature is a diagnostic
  trigger, not a proof that all omitted inner line offsets are identical.
- Use existing `linewide_fallback_geometry` / `linewide_internal_wrap_fallback`
  names and numeric fields. Rootless diagnostics must not emit source text,
  Hangul, song IDs, tokens, raw view identities or credentials.
- Do not run Gradle, JVM tests, CI, APK builds or device tests until the
  user's final integrated A–K verification gate.

## Verification and D closure boundary

Inspect static dataflow after implementation; author a small JVM source
regression for the probe eligibility/dedup policy. Without running it,
**do not claim RED→GREEN or build pass**. The source change only makes a
missing observation available: it does not itself change D's rendered
Japanese/Hangul arrangement.

D can be declared visually solved only after a same-candidate NPatch device
replay records the actual `fallbackGate`, provider phonetic span coverage,
native Flex/inner-TextView geometry, committed Hangul rows and screenshots
under long-line wrapping, seek, scroll, font/width changes and recycling.
If source-indexed sound is absent, the remaining grouped fallback is an
honest unresolved D limitation, not permission to guess phonemes.
