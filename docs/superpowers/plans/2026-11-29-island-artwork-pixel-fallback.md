# I-64 Bounded Artwork Pixel Fallback Plan

> **For agentic workers:** Follow superpowers:executing-plans; runtime gate A–K remains deferred.

**Goal:** A failing hardware/software pixel read cannot recursively allocate copies or throw from artwork-usability detection.

**Spec:** `docs/superpowers/specs/2026-11-29-island-artwork-pixel-fallback-design.md`

### Task 1 — Write test contracts

- [x] Primary false does not allocate; failure uses at most one fallback copy (authored, unexecuted).
- [x] Copy creation/sample failure returns false; copied resource always attempts release (authored, unexecuted).
- [x] Copy release exception does not mask the sampled result (authored, unexecuted).
- [x] Pixel grid maintains original alpha sampling coordinates and source no longer recurses (authored, unexecuted).

### Task 2 — Implement one-copy fallback

- [x] Add pure sample/recovery functions; transfer no Bitmap ownership on success.
- [x] Wire `hasVisibleArtworkPixels` to bounded helper without changing non-exception sampling.

### Task 3 — Source review and checkpoint

- [x] Update diagnostics and final A–K hardware-bitmap failure cases.
- [x] `git diff --check` and local commit only; no executable tests/build/lint/Python/CI/device/push.
