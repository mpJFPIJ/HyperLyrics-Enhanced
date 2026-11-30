# I-97 wave scheduling outcome drives deferred media recheck — design

## Source-confirmed issue

`refreshColorsFromMediaSession` documents `true` as a successfully
scheduled cover refresh, but it currently ignores the `Unit` result of
`scheduleOptimizedColors`. That callee may return early on invalid native
metadata, sampling/fingerprinting failure, retired ownership or worker
queue rejection. In the song-change path, the caller then returns `true`
and suppresses the existing bounded deferred cover recheck, even though
no new color computation was accepted.

## Approach

**Selected:** change the scheduler's return type to Boolean. Return true
for reuse of an active pending/desired/cache token or successfully
accepted worker task, false for retired/invalid/unavailable/rejected
schedule. Pass that result through `refreshColorsFromMediaSession` and
its existing `deferredRetryFailure(allowDeferredRetry)` decision.

Alternative pre-checking sampler availability in media refresh would
duplicate Bitmap copying/fingerprinting, risk ownership leaks, and
still miss executor rejection. A separate retry mechanism is unnecessary.

## Constraints

- Preserve same-input dedupe and exact worker/token lifetimes.
- Unchanged two bounded media rechecks (2s, 4s); no new timers.
- A token already desired, pending or cached counts as a satisfied
  scheduling outcome. Rendering is not proven successful by this Boolean.
- Do not treat asynchronous Handler result-posting as synchronous success.
- Author regression contracts first; no runnable tests until final A–K.
