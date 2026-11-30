# I-9: Fake expanded-island background preflight

## Confirmed defect

`IslandExpandedMediaBackgroundController.applyFakeTransition()` calls
`api.prepareCustomBackground(target)` **before** checking whether a fake
extension background View exists or an already rendered presentation can
be acquired. Preparation clears native background views. Either missing
prerequisite returns `false`, and the caller does not restore the native
background for that false path. This can leave the fake island with no
native or custom artwork during the transition.

## Decision

Check for an extension target and acquire a presentation **first**.
Only then call the mutating native-background preparation inside the
existing `try/finally` ownership block, ensuring a preparation exception
also releases the acquired presentation reference.

Capture the native extension/occluding background snapshots before
preparation; keep the original state snapshots across repeat fake binds.
In particular, an original background of `null` must remain `null` when
reusing a state; `state?.original ?: liveBackground` could instead
snapshot the old module drawable whose bitmap is about to be recycled.
The existing identity, transition bitmap and foreground-color choices
are unchanged. A no-prerequisite path must be free of background writes.

A Python source-contract test (unexecuted) protects the ordering and
releases. Actual transition screenshots and native background restore
remain part of the final A–K device gate.
