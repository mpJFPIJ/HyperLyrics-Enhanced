# A–D cross-boundary correction implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove the proven A/C false Kana-to-Kanji word-clock attribution, preserve safe source-verified alignment, and re-audit B/D interactions without inventing unsupported visual rows.

**Architecture:** Source-proven phonetic ranges—not unique Hangul substrings—are the boundary of native cell ownership. Mixed-Han no-span sound routes fall back intact, while all-Kana exact transcription and complete provided spans retain native timing. Revisit B/D source-only diagnostics and report host-only gates separately.

**Tech Stack:** Kotlin, Android/Xposed, Apple Music 6.5.3, JUnit 4 sources, git source checks.

**Spec:** `docs/superpowers/specs/2026-11-28-a-d-cross-boundary-correction-design.md`

## Global Constraints

- No intermediate Gradle/test execution/lint/CI/APK/device test before A–K final gate.
- Never claim observed RED/GREEN, compilation, runtime or pixel parity now.
- Preserve Japanese main word text/clock, Korean meaning ownership, and rootless count-only logs.
- No split by source character count, Hangul syllable count, width or unique substring alone.

## Review Focus

1. Halfwidth particles and omitted fullwidth Kana must not borrow neighboring Kanji syllables — Task 1/2 fixtures.
2. With incomplete supplied phonetic spans, a false extra Kana clock must not be promoted — Task 2 fixtures.
3. Verified full-Kana/complete dictionary cases still map native words — Task 1/2 fixtures.
4. Holder/song/adapter/revision changes never revalidate a stale reading or meaning — Task 3 source audit.
5. D reuse and internal-wrap geometry must stay diagnostic-only and bounded — Task 3 source audit.

---

### Task 1: Native C source-to-sound ownership

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/aitrans/AppleNativeReadingProjection.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/aitrans/AppleNativeReadingProjectionTest.kt`

**Interfaces:**
- Consumes: `SourceReadingSpan`, `JapaneseToHangul.fromKana`, `projectAnchored`.
- Produces: unchanged `projectForNativeKaraoke(...): Result?`, now rejecting unverified mixed-Han Kana anchors.

- [x] **Step 1:** Author rejecting cases for `愛/ﾊ/花→아이와하나`, `愛/の/野原→아이노하라`, and a mixed-Han no-span word set that previously falsely won a Kana match.
- [x] **Step 2:** Keep exact positive all-Kana transcription (`ｶﾞ/ﾊﾛｰ`, `ダ/ー/リン`) and complete source-verified `溺れ/死にそう` spans; adjust older unspanned mixed-Han positive expectations to the new honest contract.
- [x] **Step 3:** Gate unspanned Kana anchors on all-source Kana + whole-line independent sound equality; retain caller-supplied spans for anchored residual handling.
- [x] **Step 4:** Static source and `git diff --check` inspection; defer executable RED/GREEN to final gate.

### Task 2: A timed fallback word ownership

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleTimedPronunciationHighlightPolicy.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleTimedPronunciationHighlightPolicyTest.kt`

**Interfaces:**
- Consumes: existing exact `literalKanaSounds`, validated provider `locateSounds`, `AppleTimedSourceWord`.
- Produces: unchanged `units(...): List<AppleTimedReadingUnit>` with no promoted unsupported Kana clock.

- [x] **Step 1:** Author halfwidth and omitted-particle regression fixtures; no-span mixed-Han yields coarse lifetime or no owned Kana word rather than fabricated native clocks.
- [x] **Step 2:** Author partial/complete-provider positive and missing intervening Kanji negative fixtures.
- [x] **Step 3:** Restrict literal Kana recovery with provider spans to full source/sound interval coverage and suppress no-span mixed-Han partial matching; retain original supplied span timing and line-window behavior.
- [x] **Step 4:** Static source and `git diff --check` inspection; defer executable RED/GREEN to final gate.

### Task 3: B/D and cross-module final source audit

**Files:**
- Inspect: `AppleNativeTranslationHighlight.kt`, `AppleLyricsSupplementPronunciationSupport.kt`, `AppleInterleavedReadingPolicy.kt`, `AppleLineWidePronunciationRow.kt`, associated policy tests.
- Create: `docs/diagnostics/2026-11-28-a-d-integrated-correction-audit.md`

**Interfaces:**
- Consumes: Tasks 1–2 source proof contracts.
- Produces: severity-classified source findings, explicit deferred runtime gates, and focused follow-up patches only for additional source-proven defects.

- [x] **Step 1:** Trace native projection→renderer and source spans→timed fallback, seek/reuse and translation focus; identify any newly unsafe interface.
- [x] **Step 2:** Add regression source first and patch confirmed additional source-demonstrated defects; constrain D's silent-row change to exact whole-Kana proof.
- [x] **Step 3:** Check `git diff --check`, `git status`, source privacy and focused test fixture expectations; no Gradle or device invocation.
- [x] **Step 4:** Record which A/B/C/D conditions remain unverified in final A–K integration rather than claiming completion.

## Source-only execution result

The authored code/test changes and a follow-up independent read-only review
are recorded in `docs/diagnostics/2026-11-28-a-d-integrated-correction-audit.md`.
This closes **plan authoring and static inspection tasks only**, not the
end-to-end A–D correctness or final A–K test/device acceptance gates.
