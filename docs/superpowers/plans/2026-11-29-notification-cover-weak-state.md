# Notification Media Cover Weak State Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent a weak-key notification album-cover cache from retaining its own View key while preserving outline/rotation restoration.

**Architecture:** The cached state holds its original image child weakly and its visual defaults by value; callers supply the current album container and resolve the tracked child on restoration. Replaced children get their old rotation detached before a new snapshot is stored.

**Tech Stack:** Kotlin Android View/ViewOutlineProvider, `WeakReference`, JUnit4 reflection contracts.

**Spec:** `docs/superpowers/specs/2026-11-29-notification-cover-weak-state-design.md`

## Global Constraints

- No changes to native cover style mode, source-visibility preference, layout inflation, or album draw behavior.
- Keep the live host restoration order and existing SystemUI hot-reload boundary.
- The single final A–K executable gate prohibits intermediate test/Gradle/lint/CI runs and RED/GREEN claims.

## Review Focus

1. Parent View key cannot be strongly retained by the value (Task 1 structural ownership test).
2. Child image cannot indirectly pin the parent through its `View.parent` pointer (Task 1 weak child field).
3. Image child replacement under the same album parent should not reuse stale outlines or rotation (Task 1 rebind source review; final device gate).
4. Default style/disabled restoration should recover saved album and image outlines (Task 1 paths; final device gate).
5. Original `ViewOutlineProvider` might refer back to a View; state field remains opaque and requires host inspection (Task 1 risk ledger).

---

### Task 1: Separate state snapshots from View ownership

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/NotificationMediaCoverStyleHooker.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/NotificationMediaCoverWeakStateTest.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`

**Interfaces:**
- Preserve style switching, `restoreStyle(controller: Any)`, `releaseAll()`.
- Change private `CoverViewState.applyCircle(albumView: View, albumImage: ImageView)` and `restoreOutlines(albumView: View)` to act only on live inputs/weak child.

- [x] Write a unit structural contract rejecting direct strong Views in the state.
- [ ] **DEFERRED:** Red-phase test execution (user's one-shot gate), no claim of strict TDD pass.
- [x] Remove View strong fields, handle child replacement and restore by current entry key.
- [ ] Source-only readback/diff check and independent review.
- [ ] **DEFERRED:** Full A–K test/build/device gate including return-to-default, hidden/circle/rotation and recycled host.
- [ ] Commit source checkpoint with outstanding device evidence explicit.
