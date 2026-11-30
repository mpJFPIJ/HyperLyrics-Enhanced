# AOD overlay cleanup isolation implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** A failed AOD overlay cleanup operation must not skip later resource releases or global cache retirement.

**Architecture:** Run independent resource cleanup lambdas through a pure error-isolating helper; preserve existing step order and clear overlay ownership only after View detachment. ReleaseAll isolates each overlay owner.

**Tech Stack:** Kotlin, Android SystemUI View/WakeLock hooks, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-11-29-aod-overlay-cleanup-isolation-design.md`

## Global Constraints

- Do not modify native host visual algorithms or hook ordering.
- Tests/build/lint/device checks remain deferred to the final consolidated A–K gate.
- A source-reviewed commit is not a verified runtime success.

## Review Focus

- Failed lifetime disposal still attempts WakeLock release and View removal.
- A stale pre-draw ViewTreeObserver does not prevent root detach.
- Native height restoration failure does not retain a WakeLock.
- A failed plugin overlay does not skip remaining state cleanup.
- An attached root is not falsely marked removed when ViewGroup removal fails.

### Task 1: Fault-isolated overlay teardown

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/BestEffortCleanup.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/BestEffortCleanupTest.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/NotificationMediaAodLyricHooker.kt`

**Interfaces:**
- Produces: `BestEffortCleanup.run(actions: List<() -> Unit>, onFailure: (Throwable) -> Unit)`
- Consumes: `ControllerState.overlay`, `AodPluginState.overlay`, AOD global caches.

- [ ] **Step 1:** Author pure JVM tests that force a middle cleanup and error logger to throw; assert later steps still execute.
- [ ] **Step 2:** At the final A–K gate, observe the tests fail before implementation. *(Deferred by user.)*
- [ ] **Step 3:** Implement the cleanup runner and use it in both AOD overlay removal paths and releaseAll per-owner iteration.
- [ ] **Step 4:** At the final A–K gate, run JVM suites and native View/WakeLock failure injection. *(Deferred by user.)*
- [ ] **Step 5:** Obtain independent read-only source review, update diagnostics and commit.
