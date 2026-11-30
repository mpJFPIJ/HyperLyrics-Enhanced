# Expanded Island Cover State Lifecycle Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Keep a native expanded album's restoration state while it is alive without pinning retired album View graphs from a singleton cache.

**Architecture:** weak map key/weak state value; state anchored by a listener on the owner View; independent native player guard lifecycle.

**Tech Stack:** Kotlin Android View, `WeakHashMap`, `WeakReference`, JUnit4 source reflection.

**Spec:** `docs/superpowers/specs/2026-11-29-expanded-cover-state-lifecycle-design.md`

## Task 1: Source test and implementation

- [x] Author a structural test for weak map state values and listener anchoring.
- [ ] **DEFERRED:** RED-phase execution under user's one-shot A–K gate.
- [x] Change map to weak state values, retain strong ownership on album while active.
- [x] Inspect default/circle/rotating/hidden and source/device visibility restore paths by readback.
- [x] Independent source review, identified and fixed two issues, then re-reviewed with no further confirmed issue; gate ledger written.
- [x] Prepare source checkpoint for commit.
- [ ] **DEFERRED:** execute test/build/device GC and styling checks.
