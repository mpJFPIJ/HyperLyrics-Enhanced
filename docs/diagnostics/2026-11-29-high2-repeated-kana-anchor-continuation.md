# High 2 continuation: repeated Kana anchors and visual-row placement — 2026-11-29

## Proven source-level rejection

`AppleInterleavedReadingPolicy.recoverIsolatedHanGaps()` previously
classified any Hangul anchor that also appeared later in the sentence as
ambiguous, regardless of **how many source-backed ordered anchors** existed.
Consequently, a selected, source-authenticated pronunciation like
`愛/の/恋/の/夢` → `아이/노/코이/노/유메` could be rejected before the native
Flex row classifier ran. The UI then used its one-full-reading-after-last-cell
fallback even though two exact `の → 노` anchors and the order of the full
reading locate every unknown Han residual on its own measured row.

## Bounded correction

`uniqueOrderedAnchorOffsets()` first groups adjacent exact-source anchors
into indivisible sound phrases. A phrase that starts at Japanese source
offset zero is pinned to Hangul offset zero. Other phrases are checked
against their earliest legal placements forwards and latest placements
backwards. Only matching placements for **every movable group** can pass.
This accepts two uniquely ordered `の` anchors without pretending an
arbitrary lone interior `の` knows which one of two `노` syllables it owns.
It also preserves the previously supported `の野 → 노노` leading anchor and
contiguous `の/に` token boundaries even when matching syllables recur.

All original safeguards remain after the proof: exact raw source substring,
valid code-point boundaries, complete source-to-sound coverage, Kana portion
reproduction, nonempty Han residual, and one **actual measured Flex row** per
recovered gap. No Japanese character ratio or Korean syllable timestamp is
fabricated. The existing internal-native-TextView-wrap restrictions are not
relaxed.

## Evidence and limits

- Added Kotlin regressions: five separate native `愛/の/恋/の/夢` rows with
  unique movable-anchor alignment; leading `の野 → 노노` and contiguous
  source-backed `の/に` anchors retaining their fixed prefix; and one
  interior `の` with two possible placements (`愛の恋` → `아이노노코이`)
  remaining rejected.
- The focused offline source-path regression was **RED before the change**
  (unconditional repeated-substring gate) and **GREEN after the change**.
- Independent review found an important regression in the first revision:
  globally searching for the latest `노` incorrectly rejected a fixed
  source-start `の`. The grouped/pinned-source refinement is a separate
  test-first correction, not a new guessed phonetic rule.
- `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q`:
  **123 passed**.
- `git diff --check`: no whitespace errors.
- `./gradlew :app:testDebugUnitTest --offline --no-daemon`: **blocked** at
  Gradle 9.5.0 distribution download with `java.net.SocketException: Network
  is unreachable`. The Kotlin behavior regressions were **not executed**.
- No matching-build Android render capture exists. This source-level change
  cannot certify that real Apple Music 6.5.3 Flex child geometry matches the
  test fixture, that the host accepts all row insertions, or that every
  Japanese/Hangul karaoke pixel is synchronized.

## Unresolved High 2 limits

1. Unknown Kanji fragments without source-exact sound anchors remain
   indivisible. Even with unique sounds, a split is refused without the raw
   Japanese token identity and physical-row proof.
2. A multi-child internally soft-wrapped source TextView still lacks a safe
   insertion point between its native `Layout` lines.
3. Correct Hangul placement **does not** create missing native per-word
   clocks; line-only intervals cannot guarantee 1:1 word highlighting.
4. Live verification remains needed with a matching NPatch/Apple Music
   6.5.3 build, including `linewide_fallback_geometry`, actual native word
   offsets, `linewide_timing_coverage`, track seek/pause, and recycled rows.

**Release status:** no build or device approval; no push or merge.
