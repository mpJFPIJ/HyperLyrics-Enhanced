# I-52 Embedded Big Cover Install Ownership Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Any partially installed big-island background remains owned and recoverable, without recycling a Drawable's Bitmap while the native View may still display it.

**Architecture:** Construct/store `BigState` with its original background and source before setter invocation; locally guard constructor and untransferred-artwork rebind errors.

**Tech Stack:** Kotlin, Android `Drawable` / `View.background`, JUnit4 source tests.

**Spec:** `docs/superpowers/specs/2026-11-29-embedded-big-cover-install-design.md`

## Global constraints

- Write contracts first, then implementation; tests and Gradle are not executed until the user-authorized consolidated final gate.
- Source review, `git diff --check` and commit only; no push/PR/merge.

### Task 1: Source contracts

**Files:**
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedBigCoverInstallOwnershipTest.kt`

- [x] Simulate native setter failure with owner ledger already recorded; check that retry still sees it.
- [x] Guard real source ordering: registry before setter, source attached to state before native call, constructor and pre-transfer rebind failures handled without detached-Drawable recycle.

### Task 2: Production transaction

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`

- [x] Register a newly constructed big owner before native setter and preserve it after setter exception.
- [x] Dispose only known-untransferred sampled artwork when constructor or existing-owner pre-transfer rebind fails.
- [x] Review with source-only reviewer and inspect static diff (no tests/builds).
- [x] Commit verified-source I-52 and note deferred A–K gate explicitly.
