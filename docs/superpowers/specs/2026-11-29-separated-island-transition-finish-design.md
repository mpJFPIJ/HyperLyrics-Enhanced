# I-37 — separated-island lyric morph teardown symmetry

## Failure mode

`IslandSeparatedLyricTransition.Transition.finish` still closes the
transition and sequentially cancels an animator, removes pre-draw
callbacks, unregisters a View-posted watchdog, emits DEBUG geometry
diagnostics, clears both View callbacks and resumes content. An early
native observer/animator/logger exception skips later cleanup forever.
If `right.postDelayed` races with View detach, the watchdog can be
deferred until the View is reattached. I-35's weak registry prevents
global map retention but cannot restore the visible lyric slots.

## Design

- Reuse I-36's pure `IslandTransitionCleanup` and main-Looper Handler
  for independent resource cleanup and a detach-independent watchdog.
- Give both View slots stable draw and cancel callback identities,
  clearing only fields still owned by this transition. This protects
  reentrant replacement transitions while allowing old resources to
  terminate.
- Retire each weak registry entry using I-35's `removeIfSame` before
  host operations. Preserve `finishRequestedWhileApplying` and the
  original morph animation/pause policy.
- Keep follow-up native host failure recovery explicitly best effort:
  if a setter refuses state restoration, no automatic retry is proven.

## Gate

Add source contracts; I-36's pure cleanup tests cover action/logger
fault isolation. Executable tests and host animation evidence are
deferred to final A–K gate, including detach-before-first-preDraw and
reentrant replacement during an old transition's finish.
