# E-9 Native Mask Cache Lifecycle Audit Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Identify the Apple Music 6.5.3 cache-clear, cache-reuse, dirty-shader and partial-bind paths that can leave native lyric masks inconsistent with reflowed lines, without modifying host rendering.

**Architecture:** Independently enumerate direct method/field references across all four original DEX files, then trace the relevant method bodies. Preserve a reusable, standard-library-only read-only audit script, document exact evidence and explicitly distinguish source-proven control flow from device-unconfirmed clipping.

**Tech Stack:** Python 3 standard library, Dalvik DEX instructions, Apple Music 6.5.3, Android/Kotlin integration context.

**Spec:** `docs/superpowers/specs/2026-11-28-e-native-ink-clipping-design.md`

## Global Constraints

- Preserve the pinned Apple Music 6.5.3/NPatch target and the source-first E investigation.
- Do not call native `v()`/`w()`, mutate `O`/`P`, force invalidation, inject Xposed hooks, change shader/alpha or rearrange any host view.
- The user's final-only A–K gate forbids intermediate Gradle/unit tests/lint/CI/APK/device execution. Read-only APK/DEX parsing and `git diff --check` are allowed; no test-pass or device-fix claim.
- No user's APK or raw lyric/song identifiers, private masks, screenshots or copied DEX is added to git.
- A missing conditional bottom mask is not by itself a defect.

## Approaches

1. **Chosen:** reusable static cross-DEX audit, plus existing E-7/E-8 runtime snapshots at the final gate. Lowest execution risk; cannot prove an actual drawn seam without the matching build.
2. Runtime-hook `v()` and `w()` to trace call ordering. Higher host risk and new frequency/identity concerns, unnecessary before the existing probes provide results.
3. Force `v()`/`w()` after inserting Hangul reading. Unsafe without the native predicate, dimensions and demonstrated device evidence; rejected.

## Review Focus

1. A TOP cache hit skips the BOTTOM branch entirely: trace the exact jump target; test later bottom-request behavior at the final device gate.
2. `A.q()` calls `w()` without clearing the existing cache: document both offsets and qualify whether the same host instance is reused.
3. `onSizeChanged` and `setPadding` only set dirty shader flags: do not mistake dirty-paint regeneration for immutable constructor reconstruction.
4. Confirm complete DEX width walks, especially `array-data-payload` with a 32-bit element count, rather than trusting truncated xrefs.
5. Frame-level clipping remains unproven: specify a final-gate trace and frame correlation to distinguish cache drift from normal partial mask creation.
6. An external callback can mutate just one SparseArray: inspect direct `O`/`P` field references across **all** DEX files, not only the host class.

---

### Task 1: Reproducible host callsite audit

**Files:**
- Create: `scripts/audit_apple_lyrics_mask_lifecycle.py`

**Interfaces:**
- Consumes an original APK path and one DEX entry (`classes.dex`, `classes2.dex`, etc.).
- Produces a source-method/target-offset listing and `bad_methods` count, exiting nonzero on an incomplete instruction-width walk.

- [x] Implement a read-only Dalvik method/field xref scanner, with correct packed/sparse switch and array-data payload widths.
- [x] Inspect the supplied 6.5.3 APK's four DEX files and require `bad_methods=0` on every scan.
- [x] Inspect the referenced method bodies, including `v`, `w`, `dispatchDraw`, `onSizeChanged`, `setPadding`, `A.g0`, `A.p`, `A.q`, and the fragment callback.

### Task 2: Lifecycle evidence and acceptance gate

**Files:**
- Modify: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- Consumes Task 1 caller maps plus E-7 key populations and E-8 immutable geometry counts.
- Produces a device-unverified source finding and a targeted final A–K validation scenario.

- [x] Record the direct xref counts/offsets, `A.q()` call-without-clear and `LV2/m1` top-only cache removal paths.
- [x] Separate `mask.j` dirty-paint recalculation from `v()` cache reset and `w()` constructor values.
- [x] Explain the conditional TOP-hit/BOTTOM-creation issue and its proof boundary; no forced host mutation.
- [x] Add a final-gate scenario correlating current-key, orphan, top-only and invariant-mismatch snapshots with frames, explicitly reserving dirty-paint/`p`/`q` chronology for possible bounded final-gate debug measurement.
- [x] Static `git diff --check`; preserve as explicitly unverified WIP without running the prohibited suite.
