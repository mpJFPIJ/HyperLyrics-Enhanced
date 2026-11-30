# AOD Reflection Weak-Loader Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Remove two stateless AOD reflective ClassLoader cycles while retaining Doze host state and hook setup behavior.

**Architecture:** synchronized weak descriptor bundle, explicit already-resolved weak cache insertion, no change to DozeRefreshApi.

**Tech Stack:** Kotlin ClassLoader reflection, WeakClassLoaderValueCache, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-aod-reflection-weak-loader-design.md`

## Task 1

- [x] Write tests for two AOD cache field types and explicit cache remember/reuse.
- [ ] **DEFERRED:** execute RED phase and full tests at final A–K gate.
- [x] Add `remember` to shared cache; migrate AOD native and plugin APIs without changing DozeRefreshApi.
- [x] Review native plugin hook success/unavailable branches and intentionally exclude mutable Doze host API.
- [x] Independent read-only source review found no confirmed regression; ledger recorded.
- [x] Prepare source checkpoint for commit.
- [ ] **DEFERRED:** AOD bitmap/text/Doze device and GC/frame gate.
