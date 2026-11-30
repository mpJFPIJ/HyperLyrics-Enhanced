# I-76 Artwork Diagnostic Isolation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep malformed OEM/DEBUG drawable diagnostics from blocking island art capture or style updates.

**Architecture:** Wrap the whole existing DEBUG diagnostic body in a pure best-effort isolation helper. Catch reporter failures as well, without swallowing exceptions from actual style operations.

**Tech Stack:** Kotlin, Xposed/SystemUI, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i76-artwork-diagnostic-isolation-design.md`

## Global Constraints

- User postpones every test/build/lint/device execution to one final A–K gate; source tests first and clearly marked unexecuted.
- Preserve native style and bitmap lifetime semantics.

## Review Focus

- Successful diagnostic runs once and reports no failure.
- Throwing drawable getter isolated.
- Exception reporter sees original throwable.
- Reporter itself throws without cancelling the caller.
- Existing DEBUG state deduplication remains intact.

---

### Task 1: Best-effort diagnostic boundary

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandArtworkDiagnosticIsolation.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverStyleHooker.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandArtworkDiagnosticIsolationTest.kt`

**Interfaces:**
- Produce: `internal fun runIslandArtworkDiagnostic(action: () -> Unit, reportFailure: (Throwable) -> Unit = {})`.

- [ ] Write value-level tests for successful, throwing, failing-reporter and sequential diagnostics, and a source integration test.
- [ ] RED test execution postponed to A–K.
- [ ] Implement the pure isolation and wrap only `logArtworkBindingState` after DEBUG gating.
- [ ] GREEN test execution postponed to A–K.
- [ ] Source-review diff, record evidence gap and commit.
