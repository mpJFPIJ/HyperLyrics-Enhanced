# I-65 Artwork Cache Commit Evidence Plan

> **For agentic workers:** Follow superpowers:receiving-code-review and superpowers:executing-plans, source-only until user-authorized A–K gate.

**Goal:** A post-insertion cache exception can never cause the module to recycle a bitmap already visible to a concurrent consumer.

**Spec:** `docs/superpowers/specs/2026-11-29-artwork-cache-commit-evidence-design.md`

### Task 1 — Author regression contracts first

- [x] Committed receipt remains accepted even if later cache identity probe would fail (authored, unexecuted).
- [x] Uncommitted identity probe true/false and probe exception have conservative decisions (authored, unexecuted).
- [x] Source assertions require insertion receipt immediately after map assignment inside cache lock (authored, unexecuted).

### Task 2 — Capture commit evidence atomically

- [x] Add optional local `onInserted` to cache writer, without changing other callers.
- [x] On exceptional write, prioritize local receipt; treat uncertain probe as retained.

### Task 3 — Source-only review and commit

- [x] Document A–K concurrent replacement, probe exception and bitmap reuse tests.
- [x] Static diff check, local commit only; no tests/build/lint/Python/CI/device/push.
