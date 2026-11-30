# A–D cross-boundary correction: source-only final review

Date: 2026-11-28. Branch: `work/lyrics-rootcause-no-build-20261128`.
Target: Apple Music 6.5.3, Galaxy Buddy3 Android 16, rootless NPatch.

## Verification boundary

This is a static source review with authored, **unexecuted** Kotlin regression
tests. As previously agreed with the user, **no Gradle command, JVM test,
lint, APK build, CI run, or Android/device replay** was executed in this A–D
pass. `git diff --check` inspects whitespace and patch structure only; it
does not prove Kotlin compilation, assertions, measured device layout, or
visible karaoke parity. The prior videos/logs do not correspond to this exact
source candidate. An all-project defect-free assertion would be unsupported.

## Cross-boundary defect discovered after the earlier A/B/C/D individual passes

The **native C reading projector** and the **fallback A timed painter** both
had a globally-unique-Korean-substring heuristic. In a mixed Han/Kana line,
substring uniqueness does **not** establish Japanese source-cell ownership.

| Source native words | Selected complete Hangul | Unsafe conclusion |
|---|---|---|
| `愛 / ﾊ / 花` | `아이와하나` | The topic particle `ﾊ` actually contributes `와`, but standalone transcription `하` can steal `花`'s first syllable |
| `愛 / の / 野原` | `아이노하라` | If the provider omits `の`, the apparent `노` may actually start `野原` |
| `問 / う / 歌` | `토우타` | The apparent `우` can belong to `歌`, not the native `う` cell |

Source changes:

1. `AppleNativeReadingProjection.projectForNativeKaraoke` no longer creates
   new unverified Kana anchors in a mixed-Han source. Without real source spans
   it requires an **entirely Kana** original and the exact whole-line Kana
   transcription. Supplied, source-matched spans still feed the existing
   boundary-checked native projectors.
2. `AppleTimedPronunciationHighlightPolicy.units` no longer promotes partial
   Kana-substring clocks in mixed-Han lines without provider phonetic spans.
   When some spans are provided, supplementary Kana sound anchors are accepted
   only if the **combined** source and sound intervals have no unverified gap.
   A sound from an unresolved Kanji gap can no longer be falsely reassigned to
   a nearby native Kana cell. Existing authenticated partial spans remain
   independently timed; unknown syllables remain unowned.
3. The existing timed fallback is deliberately honest: if no native phonetic
   ownership is provable, the complete reading can receive only the actual
   line occurrence window, not invented Japanese-word clocks. This may leave
   some formerly animated mixed-Han words using a coarse whole-line sweep;
   that is an **accuracy tradeoff**, not proof that A's 1:1 visual parity is
   complete. When a valid window does not exist the policy can return no
   timed reading units.

## Additional defects found during the repeated review

The first independent read-only review found a native Kana **silent-cell**
loss: when a host word vector separates the prolonged-vowel mark from
otherwise independently readable Kana cells, `JapaneseToHangul.fromKana`
returns no standalone phonetic syllable for that mark. The old fallback A
logic then abandoned valid neighboring native word clocks, and the auxiliary
`verifiedKanaWords` C path rejected a complete, exact all-Kana word map.

The source-only correction, guarded by exact **whole-line Kana** proof:

- `literalKanaSounds` skips only independently silent `ー` / `ｰ` native cells
  while preserving neighboring timed source words. It does not assign a clock
  to the silent mark.
- `verifiedKanaWords` substitutes the existing invisible native pronunciation
  marker (`U+200B`) for silent long marks and punctuation-only native cells.
  A blank override would otherwise risk showing Apple's original source glyph
  inside the pronunciation track. Concatenated spoken Hangul must still equal
  the full selected reading; repeated syllables are not matched by unique
  substring guesses.
- The D measured-Flex-row planner had the corresponding verified all-Kana
  case: a source row consisting solely of `ー` / `ｰ` made otherwise valid
  neighboring rows unprojectable. It can now mark that exact source row as
  **silently covered**, return no invented Hangul row for it, and interleave
  only the independently transcribed surrounding rows. This exception is not
  available to mixed Han/Kana content, arbitrary untranslated letters, or
  context-sensitive digraph/nasal/voicing splits.

## A–D audit disposition

| Area | Source-level disposition | Remaining acceptance blocker |
|---|---|---|
| **A — native Japanese ↔ Hangul timing/paint** | Proven mixed-Han false timed ownership removed; real verified native word windows retained, and standalone silent Kana cells no longer erase neighboring clocks. | Visual/pixel parity for every source word, gradient masks, pauses/repeated choruses and host real-time animation are not established on target device. Mixed-Han unspanned lines may remain coarse. |
| **B — Korean meaning focus** | Revisited late native getter ownership and lifecycle: scoped exact native line instance, song/revision, adapter/holder/position and generation gates still apply. Timed retry budget counts actual attached owned attempts. No new B source defect was demonstrated in this pass. | Need 6.5.3 late-getter callback identity, recycled-holder, seek and simultaneous-overlap device proof. Earlier B candidate was source-only and unexecuted. |
| **C — phonetic syllable/cell ownership** | False Kana substring anchors removed; complete source-matched spans, one-cell residuals and verified full-Kana secondary recovery preserved; repeated Kana silent/punctuation cells supported. Previously patched native-word key ambiguity guards remain. | Need compiled test results and matching-build actual native cell/key vector; original `溺れ / 死にそう` video has no proven same-build cell segmentation. |
| **D — Japanese/Hangul row interleaving** | Exact all-Kana silent-row edge case repaired; previous unsafe unique-Kana-in-mixed-Han experiment remains rejected; bounded committed-fallback geometry diagnostics retained. | Mixed-Han with missing provider source phonetic spans still cannot safely divide a multi-row Hangul sentence; actual Flex/inner-TextView wraps and shader ownership must be measured on-device. General D remains **open**. |

## Authored regression matrix (not executed)

- `AppleNativeReadingProjectionTest`: `愛ﾊ花`, omitted `の`/`う`,
  verified partial `君 / の / 名は`, cross-boundary positive fixtures.
- `AppleWordReadingAlignmentTest`: no unverified residual source-gap clock
  for `愛 こ` while the exact provider-verified path stays positive.
- `AppleTimedPronunciationHighlightPolicyTest`: mixed-Han no-span coarse
  fallback, partial source spans without false Kana promotion, complete
  span-delimited Kana, repeated verified Kana, halfwidth Kana particle,
  `ダーリン` and `ﾀﾞｰﾘﾝ` with a silent native long mark.
- `AppleInterleavedReadingPolicyTest`: repeated `ダ / ー / ダ` exact native
  reading with invisible silent cell; independently silent visual Flex row;
  punctuation-only native cell with repeated matching Kana words; mixed-Han
  negative guards for these exceptions; existing partial Han row tests.
- Previously authored B and D source tests remain part of the final A–K
  suite; their results have not been re-observed in this review.

## Final-only acceptance gate and explicit exclusions

1. Run a single integrated A–K compilation, JVM regression suite, lint,
   CI/APK build and artifact verification when the existing user-approved
   final gate is reached. Investigate any failing assertion/compile/lint
   result; source-only expectations above may still require corrections.
2. Reproduce on the **same APK and module commit** with the target Android
   device: source native cell key/clock counts, verified provider span counts,
   reading ownership/classification, B focus/late getter, native Flex rows,
   internal native text layouts, measured reading rows, masks and pixel-level
   focus across pause/seek/recycle/repeated choruses. Record only the existing
   bounded, content-free diagnostics; do not log lyric text or song IDs.
3. Reject any suggestion to solve unavailable source↔sound boundaries by
   character lengths, typography widths, time fractions, or globally unique
   Korean substring matches. A true universal D and word-perfect A solution
   requires matching-source verified phonetic segmentation, or proof from the
   actual native rendering contract, which this source tree cannot invent.

**Outcome:** The known source-demonstrated A/C false ownership and newly
discovered exact-Kana silent-cell/row cases have correction candidates.
Final static inspection found no further confirmed source-level A–D defect
in the reviewed paths. **A–D and the whole project are NOT certified
defect-free, fully tested, visually fixed, or device-verified.**

## Continued inspection after first handoff — additional confirmed issue

The first handoff was not a final acceptance gate. A subsequent source trace
found a further cross-module precedence defect that the initial inspection
had missed: **an optional provider's source-indexed token map could outrank
an exact whole-source, independently additive Kana reading**.

Three affected places and source-only fixes:

1. **A timed fallback:** `AppleTimedPronunciationHighlightPolicy.units()`
   entered its supplied-span branch whenever any tokens existed. A stale
   sourceText mismatch produced no valid token, and `mergeVerifiedAndLiteralKana`
   returned the empty provider result even though the independently exact
   native Kana words could own real clocks. A source-matched but wrong token
   could also keep only a misleading Hangul substring. The policy now checks
   the *entire native Kana word vector* first; only when that full proof fails
   does it consult partial/mixed-Han provider spans. Existing sound ownership
   and timestamp guards are unchanged.
2. **C native words:** The production getter previously invoked
   `AppleInterleavedReadingPolicy.verifiedKanaWords()` only when the
   provider span list was empty. A stale nonempty span list could thus disable
   an otherwise exact all-Kana word vector, including repeated Kana cells
   not usable as unique substring anchors. The newly isolated
   `ApplePronunciationPolicy.preferExactWholeKanaWords()` gives completely
   independently transcribed native Kana cells precedence and retains the
   existing provider projection for non-additive Kana and mixed Han/Kana.
   The existing native-key uniqueness and render-time ownership guards still
   apply to the selected result.
3. **D measured rows:** `AppleInterleavedReadingPolicy.plan()` tested
   `completeSourceReadingSpans()` before the exact all-Kana proof. A token map
   could be source-text matched and concatenate to the correct whole Korean
   line while claiming the wrong row boundary, for example `あ / いう` with
   `아이 / 우` instead of independently transcribed `아 / 이우`. The exact,
   *row-additive* all-Kana proof now wins first; supplied spans still serve
   mixed scripts and non-Kana cases. Unsplit contextual Kana remains rejected
   rather than given guessed per-row syllables.

New, **unexecuted** source regressions:

- `AppleTimedPronunciationHighlightPolicyTest.stale or conflicting provider
  spans cannot suppress exact whole kana clocks` (stale source and wrong
  sound placement; existing partial source-span positive also retained).
- `ApplePronunciationPolicyTest.exact whole kana source outranks misleading
  optional native phonetic spans` (per-cell exactness, non-additive boundary
  fallback, mixed-Han negative).
- `AppleInterleavedReadingPolicyTest.completeButMisleadingKanaSpansCannotOverrideIndependentVisualRowSounds`
  (full-source exactness is stronger than an incorrect supplied row split).

This second pass reinforces, rather than closes, the outstanding limitation:
the approved A–K executable gate and same-build 6.5.3 device evidence are
still required. The earlier section's “no further defect” statement describes
only the **first** inspection snapshot and must not be reused as a final
project-wide conclusion.

## Third source-only integration pass: A/B/C/D combined

After `7b64673`, another source inspection followed these actual boundaries:

1. `AppleLyricsSupplementPronunciationSupport.hookApplePronunciationWordsGetter`
   → `AppleNativeReadingProjection` →
   `ApplePronunciationPolicy.preferExactWholeKanaWords` →
   `verifiedNativeSegments` → keyed host render mapping. Full-Kana exactness
   is only a candidate proof: source-word count, raw content, sound join, and
   unique native render keys still gate the final per-word host mapping.
2. `AppleTimedPronunciationHighlightPolicy.units` →
   `AppleInterleavedReadingTimingPolicy.project` → per-row `ReadingView`
   painting. A verified silent Kana source word has no Hangul syllable and
   receives **no** invented timing; its adjacent source words keep their
   independently sourced timestamps. A new combined regression covers
   `ダ / ー / ダ` as three real source rows but only two Hangul reading rows,
   asserting both projected intervals and their original native word IDs.
3. `AppleNativeTranslationHighlight` late-getter identity and focus path was
   re-read: its owner maps use weak **identity** keys, scoped occurrence
   stamps/generation, and real attached-holder retry admission. Focus chooses
   trusted timed source rows and does not treat a transient empty native
   active set as an absolute veto. No new independently reproducible B defect
   was demonstrated by this source-only pass.
4. `AppleMeasuredFlexRowPolicy.rows` and `AppleLineWidePronunciationRow.bind`
   were inspected against reuse, settled geometry and source-word clocks.
   The remaining all-Han/mixed-Han fallback and multiple internally wrapped
   native TextViews cannot be made universally interleavable from unverified
   Hangul substring positions. The source still needs a **same-build** native
   measured-row trace and source-indexed phonetic proof for those lines.

No new production code was changed in this third pass; it adds the focused
A↔D combined regression **as source only**, pending the agreed final test
gate. This section is an inspection record, **not** a claim of runnable
test success, correct device pixels, or a defect-free entire project.

## Fourth source-only pass — independently reviewed A/B/C/D owner boundaries

After `131a944`, a broader read-only review independently traced native getter
provenance, exact Kana sound extraction, timed word splits, the line-wide source
cache, and per-View opacity. This pass **did** discover further defects that the
earlier snapshots had missed. New tests were authored before corresponding
production edits; the test executions and Gradle gate remain explicitly
**deferred to the agreed final A–K gate**.

### B — a stale holder context could be retagged as the presented song

`hookAppleLyricTextGetter` originally used `canObserveClock` to reject a
foreign song/revision for `rememberVerifiedNativeWindow`, but subsequently
passed the *same rejected* `timedContext.holder/adapterInstance/position` to
`translationLineHighlight.remember`. That second call constructed its context
with `currentAppleLyricsSongId` and a previously captured revision, then
updated the holder store and adapter occurrence index. A previous-song holder
could thus be recorded as the new song's time interval. Same-text repeated
lyrics and a coincidentally matching translation do not prove the occurrence.

Correction:

- `AppleTranslationGetterProvenancePolicy.canRemember` requires the scoped
  holder's actual song and presentation revision to match the getter's
  captured presentation, plus a real holder or adapter/position owner.
- Even valid scoped getters are rejected if the presentation changed while
  Apple getters/reflection/source-word transforms were executing. The native
  line owner registration receives the same post-reflection identity check.
- The actual meaning context uses the **captured** song and revision together,
  rather than combining a possibly new song ID with an old revision.
- An unscoped late getter can still recover only an already recorded **exact
  native line object** with matching stamp, holder root and binding generation.
  A valid holder-only binding remains supported without an adapter position.

Authored, unexecuted tests: stale song, stale same-song revision, mid-getter
song/revision change, holder-only success, valid adapter row, missing owner,
and genuine exact-instance unscoped recovery.

### C/D — a silent source cell could contain both marks and separators

For source `ダー・ーダ`, native cells `ダ / ー・ー / ダ` and selected Hangul
`다다`, the entire Japanese source independently transcribes to the exact
selected reading. A already preserves the real time windows of cells 0 and
2. However C's `verifiedKanaWords` previously rejected the middle cell
because it contained source-bearing marks and punctuation, while D's measured
row planner accepted only a cell made of *nothing but* marks. Both lost
otherwise valid exact-Kana evidence.

Correction: one shared `silentKanaSourceFragment` predicate admits a
nonempty fragment consisting only of `ー` / `ｰ` and independently non-content
separators. Its C/D callers still first require the whole-source, exact
Kana-to-Hangul proof. It **never** attributes a Hangul syllable/time to this
silent cell; C returns the pre-existing invisible marker and D marks its
source offsets silently covered. A decomposed voicing mark, Han glyph or
another spoken base remains non-silent. The tests cover repeated timed words,
invisible native pronunciation, and physical reading rows 0 and 2, with a
mixed-Han rejection.

### A — removed separators could shift a verified reading onto Han time

`splitVerifiedKana` aligned native timing words against a compact source key,
then passed **compacted native text** into the finer phonetic proof. For a
valid source-indexed token `こ う愛 → 코우아이` and native words
`こ う / 愛` (or a host word getter omitting the space, `こう / 愛`),
compacting erased the *phonetic* difference between `こ う` and `こう`:
the former produces `코 우` while the latter produces only `코`.
The earlier code could incorrectly give the `우` syllable to the `愛` word
clock, even with a complete authentic provider token.

Correction:

- Use the already verified source-content offsets to extract each word's
  **untouched fragment of the original lyric**; compact source keys remain
  restricted to locating word boundaries, not producing Korean phonetics.
- `VerifiedJapaneseFragmentReading` now admits only literal Kana and the
  actual converter-recognized separators, retaining spaces before conversion.
  Both normal and nonbreaking Unicode spaces retain the converter's state
  reset. A residual Han sound is assigned only if every literal fragment's
  independent sound plus the one residual reconstructs the selected full
  Hangul exactly.
- The resulting fine units stay attached to the actual, original native
  timestamp windows. If a boundary cannot be proved the existing coarse
  line/group fallback is used; no Hangul substring is guessed by length.

Tests distinguish the positive `こ う愛 → 코우아이` from the invalid
`こ う愛 → 코아이`, both with exact and space-omitting native word getters,
and assert the genuinely different `こう愛 → 코아이` remains supported.

### A/D — repeated chorus identity had depended on nonempty word clocks

The line-wide `rememberLineWide` source cache previously detected repeats by
different **nonempty** `timedWords` vectors. Two real occurrences of `愛`
with distinct native line windows (1000–2000 and 8000–9000 ms), but both
with empty word vectors or `AppleTimedSourceWord("愛", -1, -1)`, remained
indistinguishable. A source-only lookup could then lend the second chorus's
coarse line clock to the first; C's `hasLineWide` could also suppress a
source-matching native reading without actual holder ownership.

Correction: a changed `lineKey` or observed line begin/end now marks the
source-only cache **ambiguous for that song/revision**, even if the two word
vectors are identical, empty or invalid. This disables source-only lookup and
native-reading suppression for the ambiguous source, while retaining both
independent holder-bound payloads. Reobserving the **same** line key/window
still refreshes the safe source candidate. Tests cover empty, invalid and
reused word vectors as well as both exact holders.

### A — visible source TextViews were not proven to match word indexes

The timed reading painter used `nativeWord.sourceWordIndex` to read opacity
from `sourceWords[index]`. The source itself only checked the **joined**
visible Japanese text. Apple could supply native timing cells
`愛 / の / 花 / 見` but actual flattened `song_lyrics_word` TextViews
`愛の / 花見`; the index for `の` would then read `花見`'s opacity.
Even count-equal resegmentation would defeat an index-only check.

Correction: `AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder`
requires the real native timing word and visible TextView vectors to have the
same nonempty source-key text **at each corresponding index** and the same
count, with no unproved display transformation. Every retained timed variant
must satisfy this check. A failed check falls back to the already supported
line-level maximum native opacity, not to a different word's alpha. The
binding recomputes this predicate on holder reuse. This does not manufacture
native shader/RenderNode parity; that remains a target-device question.

### Fourth-pass regression/disposition matrix

| Defect | Evidence / changed gate | New test source | Execution |
|---|---|---|---|
| B stale meaning owner | Binder song+revision and post-getter snapshot must match | `AppleNativeTranslationHighlightPolicyTest` | **Not run** |
| C/D mixed silent Kana | Exact whole-Kana verification plus silent code-point predicate | `AppleInterleavedReadingPolicyTest` | **Not run** |
| A separator-dependent sound | Original source slices, preserved converter delimiters | `AppleTimedPronunciationHighlightPolicyTest`; `AppleInterleavedReadingPolicyTest` | **Not run** |
| A/D unclocked repeated chorus | Different line key/window revokes source-only fallback | `AppleLineWidePronunciationRowPolicyTest` | **Not run** |
| A native opacity/index mismatch | Per-word visible-vector identity proof, otherwise line fade | `AppleNativeWordOpacityBufferTest` | **Not run** |

The independent reviewer re-inspected the first four correction examples
without executing tests. The fifth conditional host-shape case has also been
changed in the working tree with a pure-policy regression. This document
does **not** claim JVM compilation, passing tests, a working APK, target
device rendering, or universal A–D completion. The remaining source
uncertainty includes host-only reentrancy and late binding events, unknown
actual View/RenderNode shader ownership, and unresolved mixed-Han phonetic
segmentation. The final combined A–K gate and same-build device playback
remain required to decide real behavior.

### 2026-11-29 independent A–D lifecycle review: weak listener key retention

An independent, read-only pass rechecked the native reading projection,
timing ownership, UTF-16/Kana boundary handling, visual row interleaving,
source-row geometry and meaning paint ownership. It did not find another
deterministic sound-span or row-clock attribution defect.

It **did** identify a retention cycle in
`AppleNativePronunciationLayoutRecheck.observe`: its listener was stored in
a `WeakHashMap<View, Subscription>` **value** yet referenced the entire
`AppleLyricsBindingDiagnosticContext` once, through
`context.presentationRevision` inside its posted callback. That context
held strong `holder`/`adapterInstance` references; a holder can lead back
to its `itemView`, keeping the supposedly weak key alive until an unrelated
future rebind. Snapshot `presentationRevision` before constructing the
listener, as all other scalar context fields were already snapshotted; the
remaining holder, adapter and root references inside the closure are weak.
One Python source-capture contract is authored but not run. A true GC
regression still needs an Android View lifecycle and target-device evidence.

The reviewer also flagged `nativeSourceGeometry` scanning every native
TextView Layout line to preserve interior wrap boundaries. This is linear
in the host's actual line count and can be unbounded for pathological
multi-thousand-line text. No truncated fingerprint is introduced yet:
sampling only first/middle/last could silently miss an interior native
reflow and leave a stale Hangul row. We retain correctness of the exact
fingerprint and record UI-thread workload as a targeted performance item
for the final device replay; a future bounded strategy must explicitly
preserve interior reflow detection.
