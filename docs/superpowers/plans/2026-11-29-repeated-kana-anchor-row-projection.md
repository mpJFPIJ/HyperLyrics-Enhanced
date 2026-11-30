# Repeated Kana Anchor Row Projection Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans for this one-task plan; TDD first, then one final code review.

**Goal:** Place Hangul immediately below native Flex rows when repeated source-authenticated Kana anchors have exactly one ordered sound alignment.

**Architecture:** Keep `recoverIsolatedHanGaps` and all existing sound/geometry checks. Group source-adjacent tokens and pin a source-start group to the reading start; use forward/backward offsets to prove uniqueness for movable groups. No native timestamp changes.

**Tech Stack:** Kotlin Android, JUnit; offline Python source regression.

**Spec:** `docs/superpowers/specs/2026-11-29-repeated-kana-anchor-row-projection-design.md`

## Global Constraints

- Apple Music 6.5.3 and NPatch behavior preserved; no speculative phonetic segments or clocks.
- Work in existing `fix/e7-mask-cache-20261129` branch; no push/merge.
- If Kotlin tooling remains unavailable, explicitly record the limitation.

## Review Focus

- Repeated `の` uniquely aligned: keep individual measured Hangul rows.
- Source-start `の` or source-adjacent `の/に`: retain their forced sound boundary even if the sound repeats later.
- Lone repeated Kana anchor ambiguous: reject pooled substring borrowing.
- Unknown Han sound crossing physical source rows: reject projection.
- Complete raw source identity missing: no source-owned phonetic row.
- Partial genuine native word clocks: never add timestamps for unproven Han.

---

### Task 1: Prove unique ordered repeated anchors

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleInterleavedReadingPolicy.kt` (`recoverIsolatedHanGaps`)
- Modify: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleInterleavedReadingPolicyTest.kt`
- Create: `scripts/tests/test_apple_repeated_anchor_contract.py`
- Create: `docs/diagnostics/2026-11-29-high2-repeated-kana-anchor-continuation.md`

**Interfaces:** The existing `hasPotentialRowProjection(sourceText,pronunciation,spans)` and `plan(sourceText,pronunciation,cells,spans)` stay unchanged.

- [ ] **Step 1: Write the failing behavior tests.** `愛の恋の夢` with two raw-source `の` anchors and unique `아이노코이노유메` sound order must produce five Hangul rows. `愛の恋` with one raw `の` anchor and `아이노노코이` must still reject ambiguity. Keep negative two-row Han-gap case. Source-path offline guard detects retained global repeated-substring rejection.
- [ ] **Step 2: Observe RED.** Run focused Python unittest; existing unconditional repeated-anchor rejection must fail. Kotlin test runner may be unavailable; record the exact blocker.
- [ ] **Step 3: Implement minimal helper.** `uniqueOrderedAnchorOffsets(fullSound: String, sourceAnchors: List<ApplePronunciationSourceToken>, anchorSounds: List<String>): List<Int>?` first groups adjacent source tokens, pins a leading group to sound offset zero, then uses earliest forward and latest backward nonoverlapping group placements; return null on disagreements. Reuse the expanded token offsets in `recoverIsolatedHanGaps`, preserving gap and geometry checks.
- [ ] **Step 4: Observe GREEN and regressions.** Focused Python, full `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q`, `git diff --check`; attempt Kotlin runner but never treat offline Python as Kotlin behavioral proof.
- [ ] **Step 5: Document outcome and commit.** Include unresolved source-phonetic ambiguity, build/test limitation; commit locally only.
