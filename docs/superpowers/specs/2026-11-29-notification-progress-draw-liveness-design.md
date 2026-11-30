# I-34 — native SeekBar draw must survive module color setter failures

## Failure path

`NotificationMediaAmbientFlowHooker.ProgressDrawHook` invokes
`NotificationMediaBackgroundController.applySeekBarColor` before
`chain.proceed()`. The module writes private native `Paint` and
`Drawable.colorFilter` properties, either of which may throw on an
incompatible SystemUI variant. An uncaught exception suppresses the
host's native progress draw. The hook executes per draw; logging every
failed frame would also flood diagnostics.

## Design

- Guard only the optional module color operation, not `chain.proceed()`.
  Always return or propagate the native draw result/exception unchanged.
- Record at most one failure diagnostic per weakly tracked SeekBar
  owner to avoid repeated per-frame noise. Keep weak keys and Boolean
  values so diagnostics do not extend native View lifetime.
- A permanently incompatible setter would still allocate exceptions
  every draw. Throttle optional recolor retries for failing owners to
  one attempt every two seconds using a second weak-key timestamp map;
  retry after cooldown so transient host initialization can recover.
- Clear the weak diagnostic set on module release, independently from
  other cache teardown; clear the retry map too. Preserve successful
  native color behavior without a per-frame clock call when healthy.
- Add source contracts and a pure retry-policy test; final A–K gate injects throwing paint/drawable
  setters and checks native draw callback count and log cardinality.
