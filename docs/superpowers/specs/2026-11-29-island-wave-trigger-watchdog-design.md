# I-56 — island-wave listener ownership and watchdog post rejection

## Confirmed source paths

`IslandMusicWaveColorHooker.ensureMediaTriggers()` tests a volatile
boolean, sets it to true, then calls `LyriconDataBridge.addSongChangedListener`.
The check/add is not atomic across classloader/hook entry threads; two
callers may add the same lambda twice. If bridge addition throws, the flag
remains true although no listener was registered. `releaseForReload`
unregisters the listener and clears the flag only after success, but
registration and removal are not coordinated by one lock.

`armModeWatchdog()` and the watchdog Runnable mark `watchdogScheduled=true`
*before* `Handler.postDelayed`; neither checks its Boolean result. If the
handler rejects posting (or throws), no callback exists but later arms
refuse to reschedule because the flag is stuck true. The Runnable's
error logger also runs unguarded from an Android Handler callback.

## Decision

- Serialize bridge add/remove with one module-local monitor. Set the
  registration flag **only after** successful add; clear it **only after**
  successful removal. Skip stale retired module generations.
- Extract one `scheduleModeWatchdog()` helper that atomically reserves its
  slot and performs posting under the watchdog lock, clearing its reservation
  on `false`/throw. Terminal release marks the same lock's state retired
  before canceling pending Handler callbacks; the Runnable and song-change
  callbacks themselves also refuse work from retired generations, even if
  an in-flight post slips through. Preserve the current deadline, window
  policy and 1-second delay. Contain post exceptions at the initial arm
  boundary (before plugin initialization can escape) and guard error
  logging within Handler callbacks.
- Keep `releaseForReload()` main-thread-only and its per-phase cleanup
  isolation as established in I-49.

## Rejected approaches

- Introduce a new global media trigger scheduler: unnecessary coupling
  between runtime modules and bridge listeners.
- Ignore `Handler.postDelayed` result: retains the known stale-flag bug.
- Re-register unconditionally from each hook callback: duplicates the
  listener and its media fetch work.

## Deferred gate

Author tests and inspect source only. No JUnit, Gradle, lint, Python,
build/APK, CI, device execution or Apple Music mask/shader changes until
the user-authorized consolidated A–K gate.
