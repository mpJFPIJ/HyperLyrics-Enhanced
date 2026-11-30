# C — Japanese-to-Hangul pronunciation cell ownership implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep the sound `오보레` attached to Japanese `溺れ` and `시니소` attached to `死にそう` without invented phonetic or visual line breakpoints.

**Architecture:** Preserve Apple's original Japanese cells and their native clocks. Project phonetics onto a native cell only if original source offsets and sound offsets are independently established, and the eventual JavaCPP word key identifies exactly one native cell. Otherwise keep the full Korean reading in the existing line-wide renderer. Capture only bounded, text-free reasons for rejected native-cell ownership; do not infer the cause of the older video without a matching device trace.

**Tech Stack:** Kotlin, JavaCPP native Apple Music model reflection, Android/Xposed + rootless NPatch, JUnit4 policies, Apple Music 6.5.3 / Android 16.

**Spec:** `docs/diagnostics/2026-11-20-lyrics-cause-ledger.md` (symptom C) and `docs/diagnostics/2026-11-28-host-653-source-investigation.md` (C acceptance gate).

## Global constraints

- One letter per conversation: C only; do not change D/E visual wrap, A clock, or B meaning behavior while repairing this ownership contract.
- No Gradle task, JVM test execution, CI, lint, APK build, instrumentation or rootless-device test until the final integrated A–K validation gate requested by the user.
- A test *file* is not a passing test. RED/GREEN status, Kotlin compilation and actual Apple Music device behavior remain **unverified**.
- Never split Japanese Kanji sounds by glyph count or Hangul syllable count; ambiguous native words use a whole-line fallback.
- No raw lyric texts, title/song IDs, translation, tokens or credentials in new rootless trace payloads.

## Review focus

1. Two distinct native vector entries may have the same `(wordId, begin, end)` and would collide in a `Map`.
2. A native word may lack a key because reflection fails, leaving the Japanese source visible in the phonetic line.
3. Punctuation/whitespace native vector entries must not acquire another cell's Korean sound.
4. The vector read by the renderer can differ from the vector observed by the pronunciation getter; both stages must check ownership.
5. The older video can show a physical `TextView` wrap rather than a cross-cell sound allocation; distinguish those states on the matching final build.

## Task 1: Confirm the source/sound proof already in the baseline

- [x] Read `AppleNativeReadingProjection`, `AppleWordReadingAlignment`, `VerifiedJapaneseFragmentReading`, `ApplePronunciationPolicy`, `AppleInterleavedReadingPolicy`, and the 6.5.3 pronunciation hooks.
- [x] Inventory existing `溺れ死にそう` native-word, cross-visual-row, and kana-fragment regressions.
- [x] Identify that proportional allocation was **already removed** before this C pass.
- [ ] At the final test gate, execute the exact existing regression tests and review their output.

## Task 2: Prove unique native render-key ownership

**Source:** `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/model/AppleLyricsSupplementModels.kt`

**Tests:** `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/ApplePronunciationWordRenderMapPolicyTest.kt`

- [x] Write tests for distinct `溺れ` and `死にそう` word identities and expected `오보레`/`시니소` mapping.
- [x] Write duplicate-key, missing-key, whitespace collision, missing-content-cell and shared-clock-with-distinct-ID cases.
- [x] Introduce a pure map builder that rejects ambiguous/missing key ownership before any `Map` assignment can overwrite an earlier word.
- [ ] At the final gate, run the RED/GREEN behavior proof. The user's no-test rule explicitly postpones it.

## Task 3: Apply the same guard at both native hook boundaries

**Source:** `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLyricsSupplementPronunciationSupport.kt`

- [x] Before choosing `ALIGNED_WORDS`, verify native vector keys only after a complete sound projection is available; ambiguous keys choose `LINE_WIDE`.
- [x] Reject truncated vectors and missing JavaCPP index reads by comparing enumerated size to the reported native vector size; never use a unique **subset** as proof.
- [x] Preserve native timing availability when repeated keys belong exclusively to cells that Apple marks whitespace **and** whose raw text is actually blank; never exempt spoken content or a content/whitespace collision.
- [x] At render-context construction, verify the *current* actual native vector again and reject collisions or disappeared keys. Leave pre-existing `LEGACY_LATIN` distribution behavior unchanged.
- [x] When a previously validated Hangul vector becomes invalid at render time, recover only for the same weakly referenced **binding-context instance**, holder, adapter, position, song/revision, source priority and visible Hangul settings, with a holder-only (not source-global) line-wide fallback.
- [x] Register that late fallback **only if all native pronunciation cell keys are readable** and a scoped zero-width replacement can suppress the entire already-returned native pronunciation word vector. Otherwise retain the plan for a subsequent readable attempt and never add a duplicate Hangul row.
- [x] Distinguish real early native probes (retry) from fully populated Hangul vectors that no longer produce aligned sound segments (conditional recovery).
- [ ] Confirm the zero-width native pronunciation override is scoped to the pronunciation renderer and does not affect Japanese source glyphs on the actual 6.5.3 host.
- [x] Keep existing native source cells/clocks unchanged; add bounded numeric rejection reasons for diagnostics.
- [ ] Inspect an Apple Music 6.5.3 matching-build trace for whether either new rejection gate is reached.

## Task 4: Complete external review and final integrated acceptance

- [ ] Independent read-only code review must report no unresolved Critical/Important issues.
- [ ] At final A–K integration gate, execute relevant JUnit tests, Kotlin compilation, lint and APK build and inspect the exact results.
- [ ] On the target rootless device at approximately 60–62 s, record the chosen pronunciation source, the actual native word identities and visual row geometry for the same song/revision/holder.
- [ ] Verify `溺れ` owns all of `오보레`, `死にそう` owns `시니소`, and a narrow viewport does not visually displace the final syllable.
- [ ] Check play/pause/seek, repeated chorus, font size, rotation and RecyclerView recycle without changing unrelated A/B behavior.

## Release rule

Source safeguards can be recorded as **authored**, but C must remain **device-unverified** until the same-build rootless recording confirms both correct syllable ownership and final visible placement. Do not conflate a possible native key collision with the established cause of the historical video.
