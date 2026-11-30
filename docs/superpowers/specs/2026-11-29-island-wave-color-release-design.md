# I-49 — island music-wave color release fault containment

## Intent and evidence

SystemUI hot reload must stop an island-wave color override without leaving
native Lottie callbacks, a worker thread or cached artwork state behind.
`IslandMusicWaveColorHooker.releaseForReload()` currently performs listener
unregistration, `cleanup()`, Handler cancellation and worker shutdown as one
unguarded sequence. `cleanup()` itself stops its worker, restores native
colors, then clears restoration handles and weak owners in sequence. If a
native color setter throws, the later resource cleanup is skipped; blindly
clearing the handles afterward would also discard the only retry path.

## Approaches

1. **Minimal guarded teardown (selected, maintainer decision):** Keep existing
   callback and worker architecture. Use `RuntimeResourceCleanup` to attempt
   independent release actions and report aggregate uncertainty. Preserve
   native color/weak Lottie restoration ownership if the override remains
   active after an attempted rollback. This is small and consistent with
   SystemUI's hot-reload failure policy.
2. **New central lifecycle dispatcher:** Give color and artwork workers a
   shared generation-based coordinator. It may eventually help other hooks,
   but adds unverified scheduling behavior across too many owners here.
3. **Swallow all native failures:** Keeps hot reload flowing but can leave
   an active native color override with its retry handles discarded; rejected.

## Requirements and constraints

- Invalidate stale color requests before release work, and attempt callback
  unregistration, native restoration, Handler cleanup and executor shutdown
  independently. A failed error logger must not interrupt other actions.
- Restore original static colors before discarding restoration handles;
  when `overrideApplied` stays true because the native write failed, keep
  `nativeColors`, `colorAccessor` and weak Lottie owners for another attempt.
- Native color consists of two reflective field writes. Record restoration
  ownership **before the first write** so a partially applied color can be
  restored even when the second setter throws.
- Require synchronous main-thread execution for terminal `releaseForReload`;
  its subsequent Handler cancellation must never remove a posted restore.
- Attempt invalidation for all tracked Lottie Views even if one native view
  throws. Preserve normal 15-second watchdog policy and playback smoothing.
- Do not touch Apple Music 6.5.3's native mask/shader code or user content.
- **Do not execute tests, Gradle, lint, CI, APK or device actions until the
  explicitly deferred A–K consolidated gate.** Tests may be authored first;
  RED/GREEN results remain unknown, not passing.

## Review focus

Reentrant native callbacks during restoration, partial color-field writes,
off-main posted cleanup delivery, new work appearing after `shutdown`, and
old Lottie View GC remain device-gate scenarios, not source-proven fixes.
