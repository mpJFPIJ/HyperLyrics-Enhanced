# I-59 Native Artwork Cache Capture Rollback Plan

> **For agentic workers:** Use superpowers:executing-plans under the agreed source-only A–K deferment.

**Goal:** A blank/draw-failed/restore-failed native album cache capture never leaks its temporary owned Bitmap and never leaves bounds restore unattempted.

**Spec:** `docs/superpowers/specs/2026-11-29-native-artwork-capture-rollback-design.md`

**Tech Stack:** Kotlin/Android Bitmap and Drawable, pure Kotlin/JUnit4 capture rollback tests.

### Task 1 — Write contracts before implementation

- [x] Test a legitimate successful-null capture still restores and discards (authored, unexecuted).
- [x] Source-test both bitmap allocation order and shared rollback call in `toCaptureBitmap` (authored, unexecuted).

### Task 2 — Integrate shared nullable capture contract

- [x] Allow `captureRestoringSource` to return null as an ordinary reason to discard.
- [x] Before allocation, copy original Drawable bounds; route draw and visibility sample through helper.
- [x] Keep bitmap drawable fast path, cache request timing and pixel filter unchanged.

### Task 3 — Source-only checkpoint

- [x] Document final-gate fault injection for getter/setter/blank/draw failures.
- [x] Inspect the source, run only `git diff --check` and commit I-59 locally; no runtime tests/builds/push/PR.
