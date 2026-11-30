# I-38 — island album rotation animator must not pin its weak ImageView key

## Failure path

`IslandAlbumCoverRotationController.states` is a singleton weak-key
`WeakHashMap<ImageView, RotationState>`, but each state owns a
`ValueAnimator` whose update listener captures `view` strongly.
That animator therefore retains the weak map's ImageView key. Under
normal detach, the controller cancels the animator; if a listener
callback or cancellation throws, this singleton cycle can retain
a retired native island View and its host hierarchy. Additionally,
`cleanup()` loops states sequentially and can skip all later owners
if one detach/cancel fails.

## Design

- Capture the ImageView only through a `WeakReference` in the
  animator update listener. If its target is collected, cancel the
  now-useless animator and clear the matching state reference.
- Preserve duration, rotation interpolation, hidden-frame optimization,
  centered pivot, attach/detach and playback policy.
- Retire `state.animator` before canceling. Independently attempt
  listener removal, animator cancellation and native rotation reset,
  isolating their diagnostics. Make global cleanup continue per View
  even after an earlier host failure.
- Do not introduce a singleton strong collection of native Views.

## Verification

Add source contracts and extend final A–K device gate with forced GC,
detach during animation, throwing native rotation setters, canceled
ValueAnimator and repeated attach/detach. Runtime tests remain deferred.
