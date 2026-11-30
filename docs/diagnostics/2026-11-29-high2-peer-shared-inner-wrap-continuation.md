# High 2: peer-shared native inner wraps, atomic Flex-row placement — 2026-11-29

## Finding

The previous isolated-inner-wrap revision kept all Japanese native
TextViews intact, but `AppleInterleavedReadingPolicy.plan()` still
returned `null` for **every** internally wrapped source cell sharing an
actual measured Flex row with another source child. Its caller then
displayed the entire selected Hangul after the **last** Japanese source
cell, even when a complete and exact pronunciation could be verified
for several separate *whole Flex rows*.

The missing insertion point **between the inner `TextView.Layout` lines**
is not the same as the insertion point **after all children of the
complete Flex row**. The latter exists in the existing native flexbox.

## Scope of the correction

The planner now keeps a wrapped source cell with source peers eligible
for **atomic full-Flex-row** readings. It still derives measured row
membership from the native child rectangles and chooses the *last
source child of the full row* for every inserted ReadingView, never the
first wrapped child. The unchanged phonetic proof must reproduce the
entire selected Hangul; unknown mixed Kanji segments and nonadditive
Kana boundaries cannot be invented.

An earlier wrapped cell sharing a row with `う` can therefore yield one
whole reading `아이우` immediately after both source peers and a separate
`에` after the next measured Flex row, when the full source is `あいうえ`.
The Japanese native TextViews, their click targets, shader/opacity and
word clocks are not cloned or rewritten. The binder checks that *no
trailing non-source native child overlaps the entire measured Flex row
that contains a wrapped source cell*: a taller sibling's bottom is the
boundary, not merely the wrapped TextView's bottom. The planner also
rejects a silent wrapped `ー` run, standalone voicing mark or mixed
voicing/prolongation marks (`゙ー`) borrowing another word's sound on
the same row. A source cell's eligibility needs a nonmodifier base;
the complete *row* has the verified sound, not each individual child.

**Important limit:** This is one Hangul group per verified native *Flex
row*, even when a source TextView physically uses two `Layout` lines.
It does NOT put separate Hangul between those internal lines. Shared-row
multi-TextView line-spacing/overlay treatment needs matching-device
line/baseline and clipping evidence; expanding it speculatively would
reflow Apple's original lyric geometry.

## Verification

- Kotlin JUnit behavior cases were changed/added for terminal and earlier
  peer-shared wrapped rows, two independently wrapped peer groups,
  silent `ー`, standalone/mixed Kana voicing-mark peers, and a trailing native
  child overlapping a **taller non-wrapped source peer**. A non-overlapping
  native child beginning at that row's bottom remains eligible.
- The focused new offline source-path guard was **RED** with the prior
  unconditional peer veto and **GREEN** after its removal. It checks
  source structure only; it does not execute Kotlin.
- `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q`:
  **127 passed** (offline scripts/source checks, not Android rendering).
- `git diff --check`: passed.
- `./gradlew :app:testDebugUnitTest --offline --no-daemon` failed before
  compilation: wrapper tries to download Gradle 9.5.0 and receives
  `java.net.SocketException: Network is unreachable`. No Kotlin JUnit
  behavior has run.
- The independent review identified two Important safety boundaries in the
  first revision: silent wrapped cells sharing an audible peer, and taller
  same-row peers intersecting trailing native children. Both were corrected
  test-first. An additional mixed-`゙ー` escape from the first two checks
  was also caught and replaced by a single nonmodifier-base guard. Kotlin
  behavior remains unexecuted.

## Still needed for the user's acceptance criteria

1. For each measured TextView *internal* line, a verified independent
   phonetic segment and a safe coordinated insertion/paint slot under
   multiple native sibling TextViews. The current candidate cannot
   assert per-internal-line 1:1 placement.
2. A same-build Apple Music 6.5.3 + NPatch screenshot and actual native
   `linewide_multiwrap_geometry`/fallback traces to show which branch is
   responsible for the user's 4-Japanese-then-4-Hangul frame. Host XML
   defaults to `singleLine=true`, so that old frame is **not** proof of
   internal TextView soft-wraps.
3. Actual matching-build Japanese-versus-Hangul karaoke timing, scrolling,
   clipping and RecyclerView reuse. Missing per-word native clocks are
   never guessed by row-placement logic.

**Status:** source candidate only; no built/tested APK, no device approval,
no remote push/merge.
