# I-36 — short-island glyph morph teardown must complete after host failures

## Problem

I-35 removed the singleton weak-map value-retention cycle, but
`IslandShortLyricTransition.Transition.finish()` still sets
`closed = true` and then sequentially cancels an animator, removes
pre-draw listeners, unregisters the watchdog, logs diagnostics,
clears both slots' drawing/cancel callbacks, resumes lyric content,
and drops its registry entry. A throwing host observer/listener/logger
operation skips later stages. Because the transition is now closed,
another `finish()` call cannot retry. In addition, scheduling its
watchdog through `right.postDelayed` can defer the watchdog if the
View detaches at the wrong moment.

## Design

- Use a pure per-operation teardown runner that catches each independent
  cleanup failure and protects itself from a throwing failure logger.
- Post/remove the bounded watchdog through the main `Handler`, not
  through the View's attachment-sensitive posting mechanism.
- Give each View-owned draw/cancel callback a stable identity and clear
  it only if that View still owns this transition's exact callback.
  This prevents a stale finish from overwriting callbacks installed by
  a reentrant replacement transition.
- Retire the registry entry early with I-35's `removeIfSame`. Snapshot
  animator/observer handles then release each independently. Keep
  animation policy, artwork frame math and current duration unchanged.

## Verification

Pure cleanup-runner tests and source lifecycle contracts are authored;
actual throwing native observer/draw callback injections, View detach
before first pre-draw, and visual morph completion remain deferred to
the consolidated A–K device gate.
