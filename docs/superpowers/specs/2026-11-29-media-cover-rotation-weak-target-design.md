# I-39 — notification media cover rotation must not pin old native ImageViews

## Failure path

`MediaCoverRotationController.states` stores `RotationState` values
under weak `ImageView` keys, but each state owns an indefinitely
repeating `ObjectAnimator.ofFloat(view, View.ROTATION, ...)`.
`ObjectAnimator` holds its target View strongly. The weak-key map
therefore retains its own key while animation is active, making
retired host ImageViews and their parent hierarchies reachable if
native detach/cancellation fails.

## Decision

Use a `ValueAnimator.ofFloat(startRotation, startRotation+360f)` with
the same 20-second linear RESTART/INFINITE timing, applying each angle
to a **weakly retrieved** ImageView. If the target is collected, retire
the matching animator, remove the update listener and cancel. Keep
pause/resume, reattach from the current angle, playback gating and
no-reset-on-window-detach behavior unchanged.

Independently attempt animator listener removal/cancellation and
optional rotation reset. Isolate each owner during global cleanup and
each listener removal during detach, so one throwing native setter
cannot abort later resources. No global strong View collection.

## Verification

Structural lifecycle tests ensure weak target ownership, original
timing/rotation semantics, and per-View cleanup. All runtime checks
remain in the final A–K gate: frame continuity, pause/resume, rapid
reattach, forced GC and native rotation/cancel fault injection.
