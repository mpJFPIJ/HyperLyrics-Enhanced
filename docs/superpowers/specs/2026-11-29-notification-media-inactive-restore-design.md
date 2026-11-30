# I-14: Inactive notification media background rebind restoration

## Source-confirmed failure path

`NotificationMediaBackgroundController.onBind()` previously returned
immediately when the feature was no longer active, setting only
`token=null`, `customApplied=false` and `renderPending=false`. If the
prior binding had already installed module artwork into `mediaBg`, this
path failed to restore the native drawable, padding, outline and scale
type. It also did not revoke a pending render generation or reset the
module's SeekBar tint state. A separate preference `refresh()` can
repair the state, but native binder callbacks may arrive before that
refresh, and these paths should independently fail closed.

## Decision

Independent source review identified a crucial ordering hazard: the
notification hook invokes the **native** `bindMediaData` through
`chain.proceed()` before calling `onBind`. Restoring the old snapshot
in the post-bind branch could overwrite the new song's native artwork
and SeekBar tint. Therefore the correction belongs in a separate
`restoreBeforeNativeBind` callback called **before** `chain.proceed()`
on both enabled and disabled BIND hook paths. It cancels pending
requests, restores any module drawable and SeekBar state and clears
tracking; SystemUI's fresh binding then paints last. The post-bind
inactive branch only invalidates/clears state and does not touch the
fresh native image. No new bitmap is installed when inactive.
Both pre-native calls are best-effort: failures are logged but cannot
prevent `chain.proceed()` from running. State capture/flags are cleared
in `finally` so later preference refresh cannot replay stale snapshots.

Add Python source contracts for prebind ordering on both hook paths and
no post-native stale restoration. Runtime bitmap/foreground restoration
still requires the single A–K device gate.
