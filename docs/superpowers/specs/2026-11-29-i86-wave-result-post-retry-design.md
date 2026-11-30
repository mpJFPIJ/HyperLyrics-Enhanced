# I-86: Re-arm wave input after main-thread result post rejection

## Source-confirmed cause

`IslandMusicWaveColorHooker` computes colors in `colorExecutor`, then calls `runOnMain { ... }` to clear `pendingToken`, cache the result and update the native wave. `runOnMain` ignores the Boolean returned by `mainHandler.post`; a rejected post does not execute its callback, so `pendingToken` remains non-null and the next same-Bitmap call skips scheduling. This is the same stuck-input shape as I-83, at the later worker→UI boundary. Actual Handler rejection on the host remains unobserved.

## Approaches

1. **Chosen:** The worker checks `mainHandler.post` explicitly. On false/throw it records the rejected request+token+input in a single-thread-safe mailbox. The next main-thread image event consumes that record and uses I-83's exact stale-request predicate before clearing the handled markers. This keeps mutable render state on the main thread.
2. Clear tokens directly from worker: races with main-thread song change and can erase newer state.
3. Treat `post` success as guaranteed: repeats the confirmed source gap.

## Constraints

- Keep existing UI result callback, palette cache, native rebind and input token format unchanged.
- A stale rejected post must not clear newer request/input state.
- Delivery mailbox must not own Bitmap, View or native host references.
- Never mark an accepted post failed; the helper handles false/throw, not later cancellation.
- All tests are authored but executable validation deferred by user until final A–K gate.
