# I-60 Island Color Sample Rollback Plan

> **For agentic workers:** Execute with superpowers:executing-plans, respecting the source-only A–K boundary.

**Goal:** A color sample always attempts restoration and temporary bitmap disposal, including successful returns.

**Spec:** `docs/superpowers/specs/2026-11-29-island-color-sample-rollback-design.md`

### Task 1: Author tests first

- [x] Assert success invokes sample, restore and dispose in order (authored, unexecuted).
- [x] Assert failed restore and dispose cannot mask fallback/skip steps (authored, unexecuted).
- [x] Source-check bounds snapshot ordering and integration (authored, unexecuted).

### Task 2: Implement bounded sample lifecycle

- [x] Add pure scalar-sample helper distinct from owned-artwork transfer.
- [x] Use it for 32×32 native background sampling; original bounds before Bitmap allocation.
- [x] Keep all original color filters, TTL and fallback behavior.

### Task 3: Review and checkpoint

- [x] Document unexecuted tests and A–K OEM failure cases.
- [x] Static diff review, `git diff --check`, local commit only.
