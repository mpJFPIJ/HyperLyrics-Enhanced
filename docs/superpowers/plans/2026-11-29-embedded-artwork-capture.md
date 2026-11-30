# I-58 Embedded Artwork Capture Rollback Plan

> **For agentic workers:** Implement this plan using superpowers:executing-plans; source-only review is the authorized verification mode.

**Goal:** All owned temporary cover bitmaps are disposed on failed drawing/restoration and original `Drawable` bounds restoration is always attempted.

**Architecture:** Source-bounds snapshot before allocation; typed capture+restore+discard helper, `null` on any transaction failure.

**Tech Stack:** Kotlin, Android graphics, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-embedded-artwork-capture-design.md`

## Constraints

- Do not run tests, Gradle, lint, Python, builds, APK, CI or Android device validation before final A–K gate.
- No push, PR or merge; `git diff --check`, source inspection and local commit allowed.

### Task 1 — Source-author failure contracts first

**File:** `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedArtworkCaptureTest.kt`

- [x] Success returns artwork without disposal, restores original source exactly once (authored, unexecuted).
- [x] Capture failure still restores and discards (authored, unexecuted).
- [x] Restore failure discards an otherwise successful capture; combined failures still discard (authored, unexecuted).
- [x] Disposal and diagnostic failures cannot escape or skip the attempted steps (authored, unexecuted).
- [x] Source assertion ensures original bounds are snapped before bitmap allocation (authored, unexecuted).

### Task 2 — Implement narrow transaction and integration

**Files:** `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedArtworkCapture.kt`, `EmbeddedIslandAlbumCoverController.kt`

- [x] Preserve non-owned `BitmapDrawable` path and original sizing/fingerprint behavior.
- [x] Restore drawable bounds independently after every attempted capture; never hand off partial capture.
- [x] Contain temporary bitmap cleanup failure and report it best effort.

### Task 3 — Review, document, commit

**Files:** `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`, `docs/diagnostics/2026-11-29-e30-final-ak-gate-runbook.md`

- [x] Inspect ownership call sites and patch statically.
- [x] Run only `git diff --check`, record tests as unexecuted and final-device failure scenarios.
- [x] Commit local I-58 change without publishing it.
