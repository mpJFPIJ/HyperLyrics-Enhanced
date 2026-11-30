# I-68 Native Artwork Callback Exception Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans under the user-deferred one-shot A–K execution gate.

**Goal:** One failed native artwork callback cannot escape the SystemUI Handler or invalidate another legitimate delayed retry.

**Architecture:** Extend the weak-host request wrapper with a best-effort failure reporter; preserve token validity on failure.

**Tech Stack:** Kotlin, `WeakReference`, JUnit4; Android Handler callback integration.

**Spec:** `docs/superpowers/specs/2026-11-29-native-artwork-callback-exception-design.md`

## Global Constraints

- Source and unexecuted test edits only; do not run JUnit/Gradle/Python, lint/build, APK, CI or device until final A–K gate.
- Do not push/PR/merge or change Apple Music 6.5.3 native shaders.

## Review Focus

- A throwing native getter must not crash main Handler.
- A failing logger must not throw after a failed callback.
- A rejected/old-generation request must not call the action or logger.
- A failed current callback must leave a later queued retry valid.
- No strong native host capture in the listener/reporting closure.

### Task 1 — Author behavioral JUnit callbacks first

**File:** `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/NativeArtworkCaptureRequestsTest.kt`

- [x] Current action exception invokes reporter without escaping; retry remains valid (authored, unexecuted).
- [x] Reporting exception cannot escape; stale token suppresses action/report (authored, unexecuted).

### Task 2 — Narrow wrapper and callsite adaptation

**Files:** `NativeArtworkCaptureRequests.kt`, `IslandAlbumCoverArtwork.kt`

- [x] Optional `onFailure` before trailing `action` lambda preserves existing invocations.
- [x] Catch checked action and report failure best effort; don't complete on error.
- [x] Attach site-specific logging without capturing native host.

### Task 3 — Source review and checkpoint

- [x] Document deferred A–K native/diagnostic failure scenarios.
- [x] Static `git diff --check`, local commit only; no executable tests.
