# I-67 Background Bounds Snapshot Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this source-only plan; the user's final A–K gate overrides all executable test steps.

**Goal:** Throwing or mutated native Drawable bounds cannot escape/background-cache-corrupt the nullable island color sampler.

**Architecture:** One copied Rect before sample cache and Bitmap allocation; use existing nullable fallback.

**Tech Stack:** Kotlin, Android `Drawable`/`Rect`, JUnit4 source contracts.

**Spec:** `docs/superpowers/specs/2026-11-29-island-background-bounds-snapshot-design.md`

## Global Constraints

- User-selected one-shot final A–K gate: no JUnit/Gradle/Python, lint/build, APK, CI or device execution now.
- Do not change Apple Music native shader or mask; no push/PR/merge.

## Review Focus

- A throwing initial bounds getter must return null and allow native fallback selection.
- A mutable bounds Rect cannot influence cached dimensions after the snapshot.
- Empty bounds still skip bitmap allocation.
- A failed 32×32 sample must not populate the cache.
- A valid native sample must preserve existing TTL and color result.

### Task 1: Author the source guard contracts

**File:** `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandBackgroundBoundsSnapshotTest.kt`

- [x] Source guard returns null on getter failure before cache/bitmap work (authored, unexecuted).
- [x] The same copied bounds value drives subsequent dimensions and sampling (authored, unexecuted).

### Task 2: Make one narrow source change

**File:** `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandBackgroundColorResolver.kt`

- [x] Replace direct `drawable.bounds` read with `runCatching { Rect(drawable.bounds) }.getOrNull() ?: return null`.
- [x] Preserve the rest of the sampling and cache policy verbatim.

### Task 3: Source review and checkpoint

**Files:** I-stage diagnostics and E-30 future A–K gate runbook.

- [x] Document native getter/mutable Rect fault case and unexecuted tests.
- [x] `git diff --check` and local commit; no runtime checks.
