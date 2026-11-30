# I-50 — embedded island cover retirement owns bitmap safety

## Existing behavior and failure

`EmbeddedIslandAlbumCoverController` owns small `FrameLayout` child Views,
large-island background Drawables, borrowed native source visibility and
optional diagnostic listeners. `restoreForSource`, source switching and
`cleanup` currently process maps in unguarded loops. One throwing native
`removeView`, background setter, bitmap recycle or source visibility setter
skips later owners and the terminal grace-timer reset. Releasing a cover's
owned bitmap before confirming it is no longer attached would be unsafe.

## Architecture decision

1. **Per-owner detach-then-release with retained retry records (selected):**
   Extract the small/big owner retirement steps. Detach the small cover from
   its known frame (or verify already detached); restore a big target's
   original background only if it still displays our drawable. Recycle only
   after checking the active host no longer references that cover. Remove a
   state entry only once its owned release succeeds. Aggregate failures
   across all selected owners and independent source visibility/grace phases.
2. **Eager clear followed by best-effort recycling:** Easier, but loses
   ownership if native detach fails; could recycle a bitmap still on-screen.
3. **New global bitmap lease manager:** Too broad for isolated native host
   cleanup and would alter ongoing source/cover presentation ownership.

## Scope

- Preserve normal successful rendering, blur grace interval and bitmap
  ownership semantics; do not change colors, native Apple mask/shader or
  background placement policy.
- Apply failure-continuation to whole-controller `cleanup`, per-source
  `restoreForSource`, and source-to-other-host retirement. Treat any native
  setter/detach uncertainty as a failure; retain its weak state for retry.
- If a small View was reparented elsewhere, report uncertainty and do not
  recycle its bitmap while attached to an unknown parent.
- Snapshot both small and big owners before invoking any native setter: native
  View detachment can synchronously install a new owner. Restore the native
  source visibility only if no current same-source cover remains; re-check
  after a setter in case a callback reinstalled an owner during restoration.
- A big Drawable's main Bitmap can be recycled while a later transition
  texture release throws. Mark such states as retiring before native detach;
  retry and fully remove them before allowing a later `applyBig` to reattach
  any drawable to that target.
- Diagnostic listener removal may remain separately best-effort, but must
  not block grace-timer retirement or source visibility restoration.
- Do not execute tests, Gradle, lint, builds, CI, APK or device actions
  until the user-authorized consolidated final A–K gate.

## Deferred risks

The source-level guarantees do not prove an OEM `removeView` or Drawable
setter reports the full native renderer state. On-device native exception
injection, rapid small/big host replacement, cover artwork rotations and
draw-after-detach still require the final A–K gate.
