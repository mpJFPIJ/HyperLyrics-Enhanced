# I-63 Embedded Cover Artwork Replacement Plan

> **For agentic workers:** Implement with superpowers:executing-plans, deferring executable verification to the authorized A–K gate.

**Goal:** A failed small/big embedded cover artwork update disposes only an unadopted incoming owned Bitmap.

**Spec:** `docs/superpowers/specs/2026-11-29-embedded-cover-artwork-replacement-design.md`

### Task 1 — Author failure-contract tests first

- [x] Before-adoption failure discards, post-adoption failure preserves new owner (authored, unexecuted).
- [x] Probe failure preserves uncertain ownership; disposal failure is suppressed under the primary error (authored, unexecuted).
- [x] Success path does not probe or dispose (authored, unexecuted).
- [x] Source checks for both small/big controller transfer sites and cover identity probes (authored, unexecuted).

### Task 2 — Implement narrow handoff guard

- [x] Pure ownership-aware transfer helper with independent error paths.
- [x] Read-only bitmap/owned-state adoption checks in small View and big Drawable.
- [x] Wrap only `updateArtwork` in controller; no impact on successful updates.

### Task 3 — Source review and local commit

- [x] Add deferred A–K before/after-native-update fault cases and ownership constraints.
- [x] `git diff --check` and source-only commit; no tests/build/lint/Python/CI/device/push.
