# Fake Expanded Background Preflight Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Keep the native fake transition visually intact when custom artwork prerequisites are absent.

**Architecture:** read-only preflight, acquire reference, snapshot original native backgrounds, then mutate under `finally` cleanup.

**Tech Stack:** Kotlin Android Views, Drawable, LatestPresentation refcount; Python unittest source contract.

**Spec:** `docs/superpowers/specs/2026-11-29-fake-background-preflight-design.md`

## Task 1

- [x] Author source-order contract for prerequisite acquisition before side effects.
- [ ] **DEFERRED:** RED execution per user's single final A–K gate.
- [x] Move preparation after prerequisites; snapshot original native backgrounds before clearing.
- [x] Independent source review caught nullable original-background Elvis bug; corrected and re-reviewed with no additional confirmed issue, ledger recorded.
- [x] Prepare source checkpoint for commit.
- [ ] **DEFERRED:** JVM/Android/pixel/build/release verification at final gate.
