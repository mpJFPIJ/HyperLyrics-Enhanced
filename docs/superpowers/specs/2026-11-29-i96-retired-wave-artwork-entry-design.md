# I-96 retired wave artwork entry fencing — design

## Source evidence

`releaseForReload()` marks `watchdogRetired`, clears pending work,
removes queued handler callbacks and shuts down the color executor.
`refresh` and song-change callbacks already call `isWaveRetired` before
work, but the public `onMediaArtworkUpdated` entry has no retirement
guard. It can enqueue work after release; `scheduleOptimizedColors` will
currently recreate any shut-down executor before checking input tokens.
The outer callback can also be posted before release and executed later.

## Decision and alternatives

Add an early retirement check to `onMediaArtworkUpdated`, repeat it inside
its main-thread dispatch, and add a final guard at the head of
`scheduleOptimizedColors` to protect all callers from worker resurrection.
No fresh asynchronous mechanism, additional bitmap allocation or reload
state machine is needed. Using only the ingress guard would miss a posted
callback that crossed retirement; worker-only checks would still retain
unnecessary metadata and listener work.

## Contract and limitations

- No post-retirement artwork scheduling or executor restart for the retired
  wave-color object. Live-generation callbacks are unaffected.
- The new module generation has independent singleton lifecycle; do not
  reset retired state on the old object.
- No full Android runtime/JUnit runs until the single user-selected A–K
  gate. The code's race is bounded by source ownership checks, not proven
  by actual NPatch callback scheduling.
