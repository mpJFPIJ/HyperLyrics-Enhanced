# E-13 Native Mask Draw-Gate / Dirty-Candidate Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent E-4's source-glyph/mask-edge diagnostic from counting bottom-only or dirty native cached rectangles that Apple's 6.5.3 `dispatchDraw` could not have drawn in that state.

**Architecture:** Source audit shows `getAllMasks()` can enumerate P-only cached masks, but `dispatchDraw` bypasses its layer when O is empty. Centralize the exact native layer-entry gate in a pure policy and use it across E-4, E-10 and E-12. Filter dirty native masks in the earlier E-4 edge-candidate projection, while keeping `maskCount` as true cache population so incomplete coverage cannot masquerade as a negative result. Do not alter the Apple renderer.

**Tech Stack:** Kotlin, original pinned DEX, synthetic regression sources and privacy-safe existing diagnostic stages.

**Spec:** `docs/superpowers/specs/2026-11-28-e-native-ink-clipping-design.md`

## Global Constraints

- Treat `getAllMasks()` as a cache inventory, not an unconditional list of drawn masks.
- A TOP cache must be nonempty, host visible and width/height positive for the native layer; unknown reflection yields incomplete evidence.
- `j=true` means a cached Rect may be out of date; exclude it from edge candidates, rather than calling native refresh.
- No new per-frame traversal, new IPC event, native cache/paint mutation or reflection beyond the existing debug-only callback.
- Keep the 24-mask cap and all existing E-4 source-ink / per-visual-line coverage semantics.
- Continue deferring all Gradle, JUnit, lint, CI, APK builds and device checks until the final A–K gate.

## Approaches

1. **Selected:** centralize entry eligibility and filter the E-4 cached candidate set, preserving the distinct E-10/E-12 diagnostics for visual correlation.
2. Delete E-4 edge metrics and rely only on E-12: loses direct source-glyph intersection evidence.
3. Force O/P regeneration when empty or dirty: an unverified rendering change, rejected.

## Review Focus

1. The source's `getAllMasks()` returns P-only entries even though the actual canvas-layer gate is controlled by O.
2. Do not count a dirty cached Rect as a known glyph-edge crossing; pending rebuild may move that edge.
3. Unknown O reflection must prevent a complete negative coverage verdict even if getAllMasks appears empty.
4. An empty/invalid Rect is skipped by the native draw branch and cannot create an edge crossing; still count it as a cache entry.
5. E-10/E-12 should use the exact same gate as E-4; no change to existing event field names or privacy allowances.

---

### Task 1: Pure draw eligibility and candidate selection

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleUiProbeSamplingPolicy.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleUiProbeSamplingPolicyTest.kt`

**Interfaces:**
- `AppleNativeMaskLayerDrawGatePolicy.eligible(notGone,width,height,topEntries)` reflects `dispatchDraw`'s exact precondition.
- `AppleNativeMaskEdgeCandidate(rect,dirty)` is only a local bounded temporary; `AppleNativeMaskEdgeCandidatePolicy.drawableRects(...)` filters dirty/empty/inactive candidates.

- [x] Author tests for O-only and P-only states, invisible/zero geometry and dirty/empty active cached rectangles.
- [x] Implement pure gate and candidate filter; make E-10/E-12 use the common gate.
- [x] Defer running all tests under the user's explicit final gate.

### Task 2: Correct E-4 source edge observation

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt`
- Modify: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- Use `SparseArray O` count only for eligibility; preserve actual `getAllMasks()` entry count in `nativeMaskEntries`.
- Extract only clean, actual-area rectangles for E-4 shaped/nominal edge intersection. Report incomplete coverage if TOP state cannot be read, dirty rectangles were excluded, or P-only entries were not drawn.

- [x] Integrate the common gate within the existing one-shot `linewide_host_gradient_mask` stage, with no native writes.
- [x] Document the real false-positive mechanism and final A–K regression case.
- [x] Run static diff check and commit as unexecuted candidate, with no device fix claim.
