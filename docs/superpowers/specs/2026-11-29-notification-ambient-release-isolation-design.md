# I-30 — Notification ambient-flow release isolation

## Proven failure path

`NotificationMediaAmbientFlowHooker.releaseAll()` clears its owner maps,
but executes theme restoration, flow-view disposal, and reflection cache
retirement in one unguarded main-thread runnable. One native theme setter
throwing for a controller aborts all later disposal and cache cleanup.
Earlier in the same release entry point, an exception from executor
shutdown or a sibling module's release prevents scheduling any flow
cleanup. `disposeState` also pauses the native animation before removing
its View; a throwing native pause skips View removal.

## Design

- Reuse I-29's pure `BestEffortCleanup` to isolate the executor,
  background/material peer release and screen-off tick cancellation.
- In main-thread cleanup, snapshot owners and build ordered independent
  actions: restore theme per controller, dispose View per state, then
  clear each cache separately. No exception or logger failure may abort
  a later action.
- Inside `disposeState`, independently attempt native pause and parent
  removal. Clear the state only if the View is truly detached. Preserve
  the remaining state for a later explicit removal attempt where the
  owning controller is still registered; a full `releaseAll` has already
  cleared the owner map and cannot guarantee retries.
- Do not alter the native theme policy, animation timing, host binding,
  feature flags or current reload serialization contracts.

## Verification boundary

Add structural JVM contracts for independent worklist construction and
detach-aware state clearing; reuse I-29's behavioral cleanup runner
tests. These tests remain unexecuted until the user's final A–K gate.
That gate must include throwing native theme and animation methods,
multiple controllers, a simulated failing cleanup logger and hot reload.
If native pause throws but View removal succeeds, a detached native
frame loop may still require host-specific confirmation of termination.
