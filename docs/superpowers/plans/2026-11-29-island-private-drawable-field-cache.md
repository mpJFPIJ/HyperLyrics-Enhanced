# I-61 Native Private Drawable Field Cache Plan

> **For agentic workers:** Use superpowers:executing-plans with user-deferred executable verification.

**Goal:** Only the live runtime Class determines its native private `drawable` Field; an old Field cannot root or impersonate a new classloader.

**Spec:** `docs/superpowers/specs/2026-11-29-island-private-drawable-field-cache-design.md`

### Task 1 — Source-author tests first

- [x] Different Classes sharing a simple name independently resolve Fields (authored, unexecuted).
- [x] Weak key/value registry stores no strong reflective key-cycle and re-resolves after weak value clear (authored, unexecuted).
- [x] Missing field is cached without retaining any Class/Field (authored, unexecuted).
- [x] Source integration uses identity-based cache, not a class-name key (authored, unexecuted).

### Task 2 — Implement identity-based native Field cache

- [x] Create synchronized `WeakClassFieldCache` keyed by Class, with weak `Field` result and empty marker.
- [x] Switch background sampler to reuse it without changing the superclass lookup or native fallback.

### Task 3 — Review and local checkpoint

- [x] Update A–K classloader reuse/GC diagnostic and source-only stage log.
- [x] Static inspection/`git diff --check` and local commit only; no executable tests or publishing.
