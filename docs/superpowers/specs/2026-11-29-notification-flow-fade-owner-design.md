# I-31 — Deferred notification ambient fade retains a cleanup owner

## Problem

`removeFlowGracefully` intentionally clears `AmbientFlowControllerState.view`
as soon as a pause begins and relies on `ViewPropertyAnimator.withEndAction`
to later stop and remove the old native flow View. On Android, canceling
the animation can skip its end action. `ControllerHook.DETACH`,
`releaseAll`, and subsequent `ensureView` only consult `state.view`,
which is already null. A cancellation or host detach during the fade can
therefore strand an injected View with no module-owned cleanup handle.

## Decision

Introduce one small `PendingFlowFade(view, nativeApi)` lease per
controller state. When fade begins, transfer ownership from `state.view`
to that lease before clearing the active state. The fade end action
removes its own leased View and clears only the identical lease. Its
cleanup entry is guarded against synchronous end-action reentrancy if
canceling an animator dispatches nested host callbacks.
`disposeState`, controller detach, global release and `ensureView`
first drain any pending lease. The real `stopAndRemoveFlowView` routine
attempts animation cancel, native pause, parent removal and alpha reset
independently, preserving its existing order.

Failed `removeView` retains the lease while the controller state remains
reachable. A full release still clears controller maps before cleanup,
so a parent that refuses removal has no guaranteed future retry; log
this as an explicit limitation and verify on the device gate.

## Non-goals

No change to fade duration, wake-lock timeout, feature policy, color
extraction, custom/native renderer selection, or Apple native shader.
Executable tests and Android frame evidence remain deferred to A–K.
