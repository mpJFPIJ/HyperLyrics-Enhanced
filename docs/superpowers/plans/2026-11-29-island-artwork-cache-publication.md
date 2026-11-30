# I-62 Native Artwork Cache Publication Plan

> **For agentic workers:** Use superpowers:executing-plans; do not perform executable verification before the authorized A–K final gate.

**Goal:** Temporary native artwork is disposed if not published, but never recycled after ownership was accepted by the cache.

**Spec:** `docs/superpowers/specs/2026-11-29-island-artwork-cache-publication-design.md`

### Task 1 — Author failure contracts before editing production

- [x] Accepted publication completes request and keeps both owned and borrowed sample intact (authored, unexecuted).
- [x] Rejected/throwing publication discards owned sample and keeps retry possible (authored, unexecuted).
- [x] Borrowed sample and callback/recycle/logger exception behavior remain safe (authored, unexecuted).
- [x] Source integration isolates post-commit effects and checks cached Bitmap identity after native exception (authored, unexecuted).

### Task 2 — Make the ownership boundary explicit

- [x] Add pure capture publication helper and call it from delayed native cache callback.
- [x] Treat cache-commit exceptions according to exact bitmap identity under cache lock.
- [x] Contain post-commit diagnostic and observer errors separately.

### Task 3 — Source-only review and local commit

- [x] Add deferred A–K scenarios and caveats to stage/runbook.
- [x] Source check, `git diff --check`, local commit; no runtime tests, build or publishing.
