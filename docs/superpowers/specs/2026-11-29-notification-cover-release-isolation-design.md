# I-44 — notification cover style release failure isolation

## Source-backed issue

`NotificationMediaCoverStyleHooker.releaseAll()` restores native layout
controllers and cover styles in two unguarded loops. An exception from
`restoreStyle`, or even from the layout error logger, aborts the main-thread
runnable before it stops remaining cover rotation animators or clears native
style/loader caches. This can leave detached media card Views and animations
rooted after hot reload.

## Decision

- Use the existing `BestEffortCleanup` runner for one independent action per
  native layout controller, cover controller, rotation cleanup and state/cache
  table. Preserve the existing main-thread dispatch and native layout
  recursion ThreadLocal removal, including if a native call fails.
- Catch logger failures without suppressing subsequent actions.
- Preserve current detach/restore semantics and explicit host generation
  behavior; do not add speculative native layout mutations.

## Verification

Author a source-wiring and pure failure-injection test, then perform only
source review and diff checks. Executable tests, Gradle, APK and device
measurements remain deferred to the final A–K gate.
