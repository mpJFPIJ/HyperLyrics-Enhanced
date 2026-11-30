# I-52 — big embedded island cover install is an owned transaction

## Source evidence

`EmbeddedIslandAlbumCoverController.applyBig()` currently constructs a
new `EmbeddedIslandAlbumCoverDrawable`, assigns `target.background = cover`
and **only then** creates/stores `BigState` in the weak map. An OEM
background setter may throw before or after assigning the drawable. In
either case, the newly created Drawable and (if sampled) owned Bitmap can
lose the only lifecycle retry record. A later same-source switch or
terminal cleanup cannot identify that abandoned owner.

On an already-present BigState, re-binding `state.cover` can also throw
before new sampled artwork has transferred; the incoming owned Bitmap is
not released on that path. The same is true if diagnostic observer
registration fails before updateArtwork is called.

## Decision and alternatives

- **Register owner before setting native background (selected):** Create
  and store a BigState with a weak source reference while the target still
  owns its original background. Then attempt native assignment. Failed
  native assignment retains a truthful owner record for `retireBigState`
  cleanup and later retry. On a constructor failure, recycle only the
  incoming Bitmap that no drawable could adopt. For reuse errors **before**
  artwork transfer, recycle that new sample and propagate failure.
  Recheck owner identity after native callbacks before further mutations;
  a setter can synchronously retire or replace a just-registered owner.
  Existing owners change their weak source association only after the
  native background bind succeeds.
- Mark background assignment as in-flight until the setter returns. A
  reentrant retirement during that window must preserve the Drawable and
  report uncertainty, since the outer setter may still attach it later.
  Coordinate the in-flight transition and pending retirement under the
  same registry lock; native background setter itself runs outside it.
- **Eagerly dispose a Drawable when setter throws:** Rejected: setter may
  have installed the drawable before throwing, so recycling could leave
  an attached drawable with a recycled Bitmap.
- **Global mutable presentation registry:** Rejected: a local state
  transaction is sufficient and leaves normal layout and caches intact.

## Constraints

- Do not change normal image sampling, gradient, blur, view hierarchy,
  playback modes, native Apple Music shader/mask or bitmap transfer after
  `updateArtwork` begins.
- A stored state must remain removable by same-source retirement even if
  initial background assignment failed.
- No executable tests, Gradle, lint, build/APK, CI, Python or device
  actions until user-authorized consolidated A–K final gate.
