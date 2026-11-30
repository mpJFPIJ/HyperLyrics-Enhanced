# I-81 Binder Ambient Sample Lifecycle Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ensure binder-level palette and custom-flow samples are released after all submission/worker failure branches.

**Architecture:** Apply I-80's owned-sample submission boundary at both binder sites. Move worker disposal into `finally` around validity checks and synchronous color preparation; original UI posting follows successful extraction and sample release.

**Tech Stack:** Kotlin, Android Bitmap, ambient color executor, existing JUnit tests.

**Spec:** `docs/superpowers/specs/2026-11-29-i81-ambient-binder-sample-lifecycle-design.md`

## Global Constraints

- All test/build/lint/device work deferred by user to final A–K gate.
- Preserve original token invalidation and output palette/texture ownership.

## Review Focus

- Stale binder/request exits release sample.
- Palette extraction/logger exception releases sample.
- Custom-flow preparation/logger exception releases sample.
- Pre-submit token update/queue rejection discards sample.
- Successful async callback never accesses a prematurely recycled Bitmap.

---

### Task 1: Guard binder-level palette sampling

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/island/IslandExpandedAmbientFlowTheme.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/OwnedMediaSampleSubmissionTest.kt`

**Interfaces:**
- Consumes: `submitOwnedMediaSample` from I-80.

- [ ] Author source test for queue acceptance, stale-request `finally`, and release before UI posting.
- [ ] RED execution deferred to A–K.
- [ ] Apply helper to `scheduleCoverColors`; protect worker cleanup.
- [ ] GREEN execution deferred to A–K.

### Task 2: Guard binder-level custom-flow sampling

**Files:**
- Modify: same Kotlin source as Task 1.
- Test: same JUnit file.

**Interfaces:**
- Consumes: `submitOwnedMediaSample` from I-80.

- [ ] Author integration test for custom-flow worker and recycler.
- [ ] RED execution deferred to A–K.
- [ ] Apply the same ownership pattern to `scheduleCustomFlowColors` without changing prepared texture lifecycle.
- [ ] GREEN execution deferred to A–K.
- [ ] Source-review, update runbook, commit.
