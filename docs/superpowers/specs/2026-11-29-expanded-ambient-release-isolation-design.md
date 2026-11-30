# I-41 — expanded-island Ambient Flow release failure isolation

## Problem

`IslandExpandedMediaAmbientFlowHooker.releaseAll` first runs native
background release without guarding it, then queues a single runnable
which sequentially restores card theme, media elements and custom
Flow per binder, per-View material themes, fake Flow views, and caches.
Any throwing native reflection call can abort the entire runnable.
The pure `releaseAmbientFlowResources` lifecycle helper also calls
`cleanupViews(); clearStates()` in sequence; failed View cleanup
skips state retirement, and a dispatch/invalidation exception skips
worker shutdown. This harms hot reload and old View resource release.

## Decision

- Add a pure `AmbientFlowCleanup` runner that attempts every independent
  action and isolates failures from the failure logger itself.
- Preserve the release helper's ordering: invalidate requests before
  dispatch, main-thread cleanup before state clear, and worker shutdown
  after dispatch. On failures, attempt the remaining steps regardless.
- Build an ordered per-binder/per-View action list in the main-thread
  cleanup runnable. Restore themes, elements and Flow independently;
  clear each map, including weak playback-grace binder bookkeeping,
  even if earlier native restore failed.
- Guard sibling native background release so it cannot block the
  island's own release path. Do not execute View removal off the main
  thread if dispatch itself fails; that limitation remains explicit.

## Verification

Extend pure helper tests for throwing cleanup, dispatch/invalidation,
and error logger. Add source contracts for per-binder actions and
individual state cleanup. All executables remain deferred to A–K,
including native setter failure, multiple binders and hot reload.
