# I-42 — expanded native background release isolation

## Observed failure path

`IslandExpandedMediaBackgroundController.releaseAll()` shuts down the renderer,
retires the latest presentation and restores all expanded targets and fake
transitions. A throwing `shutdownNow`, retirement, per-target invalidation,
native setter or even `HookLogger.e` can abort subsequent cleanup. In particular,
the cleanup runnable must not skip fake leases after a real-background error.

## Design

- Snapshot binder state and immediately clear its active lookup, making worker
  result commits stale. Read each binder's unsynchronized native-View target
  map and invalidate local target requests **only on the main thread**.
  Independently attempt renderer shutdown and presentation retirement.
- Run target invalidation and restoration as separate best-effort operations.
  A broken native View or logger must not suppress other targets or fake views.
- Track each fake restoration's boolean result. Retain a failed fake's weak
  discoverability for a later retry. Successful fake restorations release their
  exact state lease; subsequently **only drain collected leases**, regardless
  of successes. A bulk `releaseAll` can recycle a newer image from an
  overlapping release even when the newer owner map has been cleared.
- Before a queued release restores a real target, check a monotonic owner
  generation stored with a weak native View key. This survives successive
  overlapping releases that clear both old and new state registries. For a
  fake transition, inspect both current ownership and the **actual drawable
  identity**; retire only the old fake lease when its image is no longer shown.
- The actual displayed View drawable identity must also match the old snapshot;
  a cleared owner registry is not evidence that no newer background exists.
- Keep UI restoration on the main thread. Posting failure is reported but cannot
  safely be repaired by calling native View operations on the background thread.
- Do not alter normal apply/render behavior or native Apple mask/shader code.

## Verification boundary

Author pure failure-injection tests and a source-wiring contract. Defer all
execution until the agreed final A–K gate. Static review and `git diff --check`
do not prove Android recovery or pixel correctness.
