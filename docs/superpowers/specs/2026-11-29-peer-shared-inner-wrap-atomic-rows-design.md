# Peer-shared native inner wraps: atomic measured-Flex-row interleave

## Intent

Reduce the user-visible sequence of several Japanese rows followed by
one pooled Hangul paragraph, while retaining native Apple Music 6.5.3
Japanese word views, their shaders, click targets, and source clocks.

The current `AppleInterleavedReadingPolicy.plan()` already returns whole
reading rows after the **last native source child of each measured Flex
row**, with exact complete source→sound verification. Yet its early
`nativeLineCount > 1` rejection drops the entire interleave whenever one
internally wrapped TextView shares a Flex row with another source cell.
That peer does not remove the *boundary after the complete Flex row*.
It removes only an insertion boundary **inside** the wrapped TextView.

## Approaches

1. **Retain all-or-nothing fallback:** no new host risk, but verified
   earlier Flex rows continue to pool at the lyric's end.
2. **Chosen: insert one atomic complete reading after each measured native
   Flex row**, including rows with source peers and an internal TextView
   wrap, only if the entire row's sound is independently proven. Never
   attribute a Hangul fragment to each internal TextView `Layout` line.
   This is a bounded grouping improvement, not per-internal-line 1:1.
3. **Interleave under every internal Layout line:** needs a new coordinated
   native line-spacing/holder-overlay system across sibling TextViews,
   verified actual line baselines, alpha, clipping and recycling. Host
   XML says karaoke word TextViews default to `singleLine=true`; there is
   no same-build runtime geometry to authorize changing native sibling
   heights/positions. Defer instead of guessing or cloning source words.

## Safety and behavior

- All source cells must have settled measured bounds in monotonic Flex
  order, with at least two physical Flex rows and exact concatenated
  source identity. The peer is grouped into its **entire** Flex row.
- A wrapped source cell must contain a potential **nonmodifier spoken
  base**. Punctuation-only, `ー`/`ｰ` runs, standalone voiced marks, and
  mixed `゙ー` marks cannot claim another peer's sound. The complete
  phonetic projection proves **whole Flex-row** sound, not an independent
  Hangul pronunciation for each child. The post-projection check also
  requires at least two spoken rows.
- Whole-line Kana transcription must exactly reproduce the full Hangul;
  otherwise require complete raw-source-verified phonetic tokens or
  existing strictly anchored Han-gap recovery. Unverified row phonetics
  and non-additive cross-row Kana remain rejected.
- A trailing **non-source** native child overlapping the **entire Flex row**
  that contains an internally wrapped source cell blocks interleaving.
  The tallest peer may extend below the wrapped TextView itself; comparing
  only the wrapped child's height is unsafe. No UI view is inserted
  between native `Layout` lines.
- Each returned reading retains original readingStart/End for timing
  projection. This change does not create individual Japanese/Korean word
  clocks, alter Japanese source TextViews or manipulate native karaoke alpha.
- A native row whose multiple internal TextView lines do not visually align
  one-for-one with its whole Hangul row remains a coarse group, explicitly
  not the requested final per-visual-line fidelity. Real device proof is
  required before considering a multi-peer inline overlay.

## Verification and rollout

Write first a Kotlin regression for early and terminal peer-shared wrapped
source rows, plus two separate wrapped peer groups. Retain negative
geometry/silent/timing cases. Use an offline guard only to demonstrate
the old peer-rejection path existed; it cannot run Kotlin. Attempt Gradle
JUnit, run the full available offline suite and `git diff --check`, and
request independent read-only review. Keep local commit only; no release,
push, merge, or device correctness claim.
