# I-13: Expanded background target state weak-key retention

## Confirmed defect

`IslandExpandedMediaBackgroundController.BinderState.targets` is a
`WeakHashMap<View, TargetState>` keyed by a native expanded View.
`TargetState.target.expandedView` is that exact weak key, while the state
also retains the expanded owner, custom background, mini bar, holders,
artwork and drawable. A long-lived binder can therefore pin an obsolete
native target even after its View is replaced, unless an explicit
rebind/restore callback removes the entry. The map's weak key does not
provide the intended safety.

## Ownership design

Store weak `TargetState` values in the binder's nested map. Keep a
live target state anchored on the native `expandedView` itself via an
attach-state listener; remove the listener in the existing
`restoreTarget` path. This allows a still-live target to preserve its
render request generation, original mini bar tint and custom drawable
after GC, but lets the entire retired View↔state cycle collect if the
host no longer references it. Actual bitmap drawables remain owned by
their currently attached View, and transient render/executor callbacks
may hold a target strongly only until their work completes.

Every nested target iteration and lookup must unwrap the weak value;
entry removal must still invalidate pending render requests and restore
native backgrounds for live targets. Do not alter token/fingerprint
semantics, fake-transition `LatestPresentation` reference counting, or
foreground styling. `fakeStates` remains a **separate open** retention
path with explicit presentation lease/recycle obligations; weak-values
alone are unsafe there.

Source reflection tests are structural only; real binder replacement,
View lifecycle, dropped renderer callbacks, bitmap reclamation and UI
smoothness belong in the single deferred A–K executable/device gate.
