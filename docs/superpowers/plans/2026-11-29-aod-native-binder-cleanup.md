# AOD native binder cleanup implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Keep native AOD bind and detach available after an old module View setter fails.

**Architecture:** A pure restore-and-clear helper isolates each action and retires the old snapshot before invoking host setters. The binder hook independently guards AOD action and overlay cleanup before forwarding to native.

**Tech Stack:** Kotlin, Android View hooks, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-11-29-aod-native-binder-cleanup-design.md`

## Global Constraints

- Do not change native `chain.proceed()` ordering or hide native exceptions.
- All JVM, Python, Gradle and device checks remain deferred to one final A–K gate by user direction.
- Preserve source-only status; do not claim runtime verification.

## Review Focus

- A throwing old action must not prevent restoration of subsequent actions.
- Reentrant native binds must not observe a half-restored old action map.
- Detach overlay cleanup exceptions must not suppress native detach.
- The helper's error logger may itself throw without stopping restoration.
- Native hook failures must still be surfaced; only module cleanup is guarded.

### Task 1: Binder-safe AOD restore

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/BestEffortStateRestore.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/BestEffortStateRestoreTest.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/NotificationMediaAodControllerOverlay.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/NotificationMediaAodLyricHooker.kt`

**Interfaces:**
- Produces: `BestEffortStateRestore.restoreAndClear(entries, restore, onFailure): Unit`
- Consumes: `ControllerState.actionVisibilities: MutableMap<View, Int>` and native binder `chain.proceed()`.

- [ ] **Step 1:** Add JVM test where restoration of middle entry throws; assert all three visited, first and last restored, old map cleared, and one failure reported.
- [ ] **Step 2:** At final A–K gate, run the new test and observe RED before accepting implementation. *(Deferred by user.)*
- [ ] **Step 3:** Implement the pure helper and integrate it with `restoreActions` and pre-native hook exception isolation.
- [ ] **Step 4:** At final A–K gate, run JVM suite and device setter fault injection. *(Deferred by user.)*
- [ ] **Step 5:** Read-only source review, update diagnostic runbook and commit with clearly unexecuted tests.
