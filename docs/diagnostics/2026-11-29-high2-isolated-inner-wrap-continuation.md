# High 2 continuation: isolated native TextView inner wraps — 2026-11-29

## Root cause and user-visible symptom

`AppleInterleavedReadingPolicy.plan()` rejected **every** internally
wrapped native TextView except the sole terminal Flex source cell. A
nonterminal Japanese cell with two `TextView.Layout` lines could occupy
one measured Flex row all by itself, yet the policy refused every verified
reading row and the UI fell back to one complete Hangul block after the
last native cell. This discarded a real *whole-child* insertion boundary.

The limitation inside the Japanese TextView is different: Android cannot
insert a Flexbox ReadingView between two `Layout` lines inside the same
native child. This change does **not** create such a boundary.

## Narrow fix

The wrapped-cell guard now checks **all** source cells with
`nativeLineCount > 1` against the same measured Flex row classifier used
by placement. A wrapped cell is eligible only when it has no other
native source cell on that row and contains real phonetic source content.
The UI binder also checks trailing non-source native children (e.g., a
translation) against **every** wrapped source cell, not only the final
Japanese source cell. Any overlapping trailing child blocks interleaving.

After complete pronunciation projection, every wrapped cell must own a
verified **audible** reading row and at least two audible rows must exist
overall. Kana long marks such as `ー` have a source offset but no
independent syllable; neither a silent prefix nor a silent suffix can
falsely justify a sole wrapped pronunciation row.

For eligible cases, the complete, independently verified Hangul reading
is inserted immediately **after the entire Japanese cell** and before
the next measured Flex row. All existing complete source↔pronunciation
proof, Kana equivalence, source-exact token checks, geometry-settlement,
host view preservation and rebind gates remain in place. Any wrapped cell
sharing its Flex row with another child continues to reject the projection.

## Tests and evidence

- Kotlin behavior cases now expect atomic Hangul rows after an isolated
  nonterminal wrapped Kana cell (`あい/う`), an equivalent source-backed
  Kanji/Kana example (`駄目/は`), and two separately wrapped isolated cells
  (`あい/うえ`). They also preserve same-Flex-row peers, an earlier wrapped
  peer case, and punctuation-only rejection cases.
- An added binder-policy regression refuses trailing overlapping native
  siblings even when the last source cell is unwrapped, and permits measured
  non-overlapping tails. Other planner regressions refuse a lone spoken
  wrapped row disguised by Kana `ー` or punctuation-only rows; separately,
  they reject a silent internally wrapped `ー・ー` row between two fully
  verified spoken Kana rows.
- `scripts/tests/test_apple_isolated_wrapped_cell_contract.py` first
  **failed** on the previous terminal-only guard and then passed after
  the peer-aware gate. It is a structural source-path guard, **not** a
  Kotlin or Android behavior test.
- `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q`:
  **125 passed** (offline source-level only).
- `git diff --check`: **passed**.
- `./gradlew :app:testDebugUnitTest --offline --no-daemon`: **not run to
  Kotlin compilation**. The Gradle wrapper attempted to download
  Gradle 9.5.0 and failed with `java.net.SocketException: Network is
  unreachable`.
- Independent code review found two important boundary errors in the first
  revision: earlier wraps could overlap trailing native translation/host
  cells, and a silent Kana long-mark row was mistaken for a second spoken
  row. Both received test-first guards and the re-review found no remaining
  Critical or Important issues. This is static review, not device proof.

## Known remaining limits

1. No per-internal-`Layout`-line Hangul placement when one native TextView
   wraps internally. The new row is deliberately atomic at child level.
2. A wrapped source child sharing a Flex row with another native child
   still falls back until exact native layout/overlay proof exists.
3. Missing native word timestamps are not supplied or guessed by this
   row-placement change. Hangul highlighting still needs trusted clocks.
4. The device host can remeasure or reject inserted rows; matching-build
   Apple Music 6.5.3 + NPatch observation, scroll/rebind, seek/pause,
   visual clipping and karaoke alignment remain unverified.

**Release status:** source-only candidate; no Kotlin build, device
approval, push or merge.
