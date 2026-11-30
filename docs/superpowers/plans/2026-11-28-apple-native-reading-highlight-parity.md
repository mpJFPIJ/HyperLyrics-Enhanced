# Apple Music 6.5.3 native/reading highlight parity — scoped implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give each Hangul syllable only its **provable** original Apple word clock, without allowing an unrelated Kanji word or an unsupported whole-line interpolation to impersonate 1:1 karaoke.

**Architecture:** Preserve Apple's native Japanese renderer and the already verified native Hangul word path. Improve the fallback policy only where literal Kana words, the complete native-source vector and the selected complete Hangul sentence independently establish unique source/sound anchors. Leave unproved Kanji syllables untimed; do not invent native word boundaries. The user's no-intermediate-Gradle/CI/APK rule remains in effect.

**Tech Stack:** Kotlin, Apple Music 6.5.3, NPatch Local, JUnit, Android view/Canvas.

**Spec:** `docs/superpowers/specs/2026-11-25-lyrics-rootcause-integration-design.md`

## Global Constraints

- Japanese original, native word texts and timestamps must not change.
- No proportional Japanese-character/Hangul-syllable interpolation; do not borrow neighboring Kanji clocks.
- No intermediate Gradle, CI, APK or device install until the consolidated final gate.
- A written test is **unexecuted**, not RED/GREEN or fixed, until the agreed final test gate runs.
- A source-level mapping improvement is not a same-build rendering/gradient or seek proof.

**Source-only checkpoint (2026-11-28):** Task 1 regression sources and the
conservative Kana-anchor implementation have been authored; Task 2's
unmeasured-glyph paint fallback now also has a policy regression and a source
candidate. The partial-provider-span follow-up below has also been authored.
No task is marked complete because the RED/GREEN, lint, build and
device gates are intentionally deferred. There is no success claim for A.

## Review Focus

1. Repeated Kana sound in the selected Korean line: reject an ambiguous sound anchor.
2. Silent/omitted Japanese source material: do not time a Kana token when another source word lacks its corresponding sound.
3. Context-sensitive Kana particles, voicing, digraphs, nasals, long vowels and small-tsu endings: only accept independently complete native-word sounds.
4. Missing or nonmonotonic Apple clocks: never promote a literal sound onto a clock without a valid source-word interval.
5. Cross-row/parent-gradient source: a proven clock alone does not establish identical pixel alpha, soft-wrap positioning or paused frame timing.

---

### Task 1: Recover only independent literal Kana word clocks in mixed Kanji/Kana lyrics

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleTimedPronunciationHighlightPolicy.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleTimedPronunciationHighlightPolicyTest.kt`

**Interfaces:**
- Consumes: `AppleTimedSourceWord`, `JapaneseToHangul.fromKana`, `uniqueOffsets`, `verifiedUnits`.
- Produces: private `partialLiteralKanaSounds(source: String, reading: String, nativeWords: List<AppleTimedSourceWord>): List<LocatedSound>` used by the existing public `units(...)`.

- [ ] **Step 1:** Add JUnit cases: `みそ | の | 中から` with `미소노나카카라` gives two real native word clocks, **not** a single coarse line sweep; `愛 | の | 恋 | に | 夢` keeps only the `の` and `に` clocks; unknown Kanji reading remains unowned.
- [ ] **Step 2:** Add rejection cases: ambiguous duplicate Kana sound, missing Kanji sound, context-mismatched particle, skipped native word/source character, and missing native clock.
- [ ] **Step 3:** At the final integrated test gate only, run `./gradlew :app:testDebugUnitTest --tests '*AppleTimedPronunciationHighlightPolicyTest'` against the original implementation and record the expected failing assertions. Do not claim an observed RED before this executes.
- [ ] **Step 4:** Implement a source-complete, monotonic, unique-Hangul-anchor projector. Never infer phonetic sounds for Kanji or move a syllable between native word clocks; return only original timed Kana word units.
- [ ] **Step 5:** At the final integrated test gate, verify GREEN and run the complete suite/lint/build. This remains blocked by the user's no-intermediate-build rule.

### Task 1B: Preserve independent Kana clocks alongside partial provider spans

**Files:** Same implementation and test files as Task 1.

**Root cause:** The `phoneticSpans.isEmpty()` branch chose either literal Kana
proof **or** provider spans. A real partially anchored line can contain both.

- [ ] **Step 1:** Add a positive `愛 | の | 恋` regression with only the `愛`
  source span, requiring the verified `愛` clock **and** independent `の` clock;
  the unverified `恋` sound stays untimed.
- [ ] **Step 2:** Add negative overlapping/duplicate-clock checks, contextual
  `は` and ambiguous repeated Korean sounds, plus a full-Kana positive case
  with only one provider span. Invalid source spans must not become a reason
  to fabricate Kana ownership.
- [ ] **Step 3:** Merge source and Hangul intervals only when both remain
  disjoint and monotonically ordered; preserve the existing fully verified
  provider route and all-Kana stronger proof. Never infer Kanji timings.
- [ ] **Step 4:** Execute the focused tests only during the agreed final gate;
  source review alone cannot confirm GREEN or compilation.

### Task 1C: Reject missing source sounds after merging partial provider anchors

**Files:** `AppleTimedPronunciationHighlightPolicy.kt` and its JUnit test.

**Root cause:** Interval disjointness alone admits `愛|恋|の|夢` →
`아이노유메` with only `愛→아이` verified: the intervening `恋` has no
remaining Korean sound yet the later `の→노` could gain a native clock.

- [ ] **Step 1:** Add both residual-gap regressions: omitted Kanji between
  the provider span and Kana; extra Hangul sound between adjacent source
  cells. Keep the legitimate partial-span/Kana join as a positive fixture.
- [ ] **Step 2:** Validate source/sound gap presence for *every* segment of
  the merged interval sequence, including prefix and suffix; when invalid,
  retain original verified spans but refuse new Kana ownership.
- [ ] **Step 3:** Execute RED/GREEN and full regressions only at the final
  consolidated build gate; source-authoring is not a successful test run.

### Task 2: Recheck the actual paint and variant owners

**Files:**
- Inspect: `AppleLineWidePronunciationRow.kt`, `AppleReadingKaraokeStyle.kt`, `AppleNativeSoftWrapReadingOverlay.kt`.
- Inspect: `AppleNativeTranslationHighlight.kt`, source/word opacity and native-focus clocks.
- Test: `AppleTimedPronunciationHighlightPolicyTest.kt` and existing renderer/seek-policy tests.

- [ ] **Step 1:** Confirm no unowned glyph borrows another native word's progress after play, pause, fast seek or repeated chorus.
- [ ] **Step 2:** Confirm each fallback variant uses its own original occurrence word windows and that coarse/grouped intervals cannot be reported as true native 1:1.
- [ ] **Step 3:** Record any device-only paint/alpha/gradient limitations rather than guessing a clip or opacity fix from old video.

### Task 2B: Separate lyric occurrence lifetime from trusted word clocks

**Files:** `AppleTimedPronunciationHighlightPolicy.kt`, `AppleLineWidePronunciationRow.kt`,
`AppleNativeSoftWrapReadingOverlay.kt`, `AppleReadingKaraokeStyle.kt`, and their policy tests.

**Root cause:** A single recovered `の` word at 250–300 ms previously made
`activeVariant()` end at 300 ms even though the original native lyric line
continues through `恋` until 550 ms. The previous coarse line lasted until 550.
The unmeasured-paint helper's caller also discarded completed-word progress.

- [ ] **Step 1:** Add a sparse-unit regression retaining an independently
  trusted 100–550 ms line window, repeat-occurrence isolation and invalid
  native-vector rejection. Add the completed-word/no-glyph-geometry case.
- [ ] **Step 2:** Track native line lifetime separately from per-word clocks
  in both reading painters. Derive a repeat lifetime only if the entire native
  source vector and ordered timestamps are present. Never expand a glyph's
  own begin/end or assign a clock to unverified Kanji sounds.
- [ ] **Step 3:** Repaint close to a native line's end without continuously
  driving the unmeasured tail at 16 ms. Respect pause/offscreen sampling;
  when the inline soft-wrap overlay draws earlier rows, schedule from the
  **full line**, not only the terminal ReadingView's projected glyph units.
- [ ] **Step 3B:** Preserve exact `0` and `1` progress transitions even if the
  otherwise efficient one-percent repaint threshold would skip them. When a
  geometry rebind changes glyph ownership, update the stored fraction too.
- [ ] **Step 3C:** Make coarse fallback choose its interval from the same
  validated occurrence window as variant selection. A stale line getter must
  never override a complete, trustworthy native word vector.
- [ ] **Step 4:** Execute the JUnit, Android and device parity checks only at
  the consolidated gate. Before that, no compile, GREEN or pixel-parity claim.

### Task 3: Consolidated verification and device acceptance

**Files:**
- Review: `docs/diagnostics/2026-11-28-host-653-source-investigation.md` and this plan.

- [ ] **Step 1:** Run all A-specific regressions, then the full JVM/lint/ABI/signed-APK suite at the user-authorized final build gate.
- [ ] **Step 2:** Replay Apple Music 6.5.3 with NPatch Local on Galaxy Buddy3 for play, pause, forward/back seek, repeated lyrics, and 37–38 s/60–62 s video targets. Match source/reading word ownership and actual painted pixels.
- [ ] **Step 3:** Mark A resolved **only** when every line's timing/render parity is established; if the host provides no provable source-to-sound mapping, keep that limitation explicit rather than calling the work complete.
