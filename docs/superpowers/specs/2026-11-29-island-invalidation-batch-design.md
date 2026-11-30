# I-51 — island view invalidation batch isolation

## Source-confirmed failure modes

- `EmbeddedIslandAlbumCoverController.invalidateAllCovers()` iterates
  `smallStates.values` and `bigStates.keys` **while holding** their locks
  and calls `View.invalidate()` for each. Native invalidation may synchronously
  trigger a callback that mutates the weak registry, and one throwing View
  prevents remaining small/big Views from being invalidated. The callback is
  also run from the 8-second playback buffering grace Handler Runnable.
- `IslandProgressGlowHooker.clearAllMediaProgress()` snapshots its weak
  registry and clears it before `views.forEach(View::invalidate)`. A failure
  from one View skips invalidation of the remaining retired progress glow
  hosts, though their tracking entries are already gone.

## Decision

Keep weak registries and existing refresh policies. Snapshot both cover owner
groups before any native invalidation (and before releasing either lock), then
attempt every actual `invalidate()` independently through the existing
`RuntimeResourceCleanup`. Cover playback refresh is an event/Handler callback:
it must best-effort log an aggregate error without throwing back into the
SystemUI main queue. Progress glow terminal cleanup should propagate its
aggregate failure after all Views are attempted, matching the existing
`SystemUiHotReload` fail-closed retirement policy.

## Constraints and verification

- No change to cover/grace timing, draw geometry, progression, Apple's native
  mask/shader, or per-View ownership state.
- Never retain a View beyond the current stack frame for a diagnostic.
- HookLogger failure during error reporting must not prevent the next
  refresh or crash the main Handler callback.
- Source-authored JUnit contracts only; defer Gradle/test/lint/build/CI/APK
  and device execution to the single user-authorized A–K final gate.
