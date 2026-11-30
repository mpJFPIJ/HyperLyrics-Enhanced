# I-25 — expanded media live/fake UI failure ownership

The expanded media render callback installs a `FixedViewportBitmapDrawable`
on the native target and then invokes host foreground setters, mini-bar
tints and fake-presentation updates. A throwing host setter can leave
`renderPending=true` and strand the live render Bitmap and optional
fake-presentation copy. The helper assigns `TargetState.background`
before the native View accepts its Drawable, so ownership cannot be
inferred from this field alone.

Protect the entire UI callback with a `finally` that finishes only its
still-current request. On failure invalidate committed result metadata
to permit a new bind. Recycle the rendered Bitmap only when the native
View background demonstrably does not reference the rendered
`FixedViewportBitmapDrawable`, directly or via `TransitionDrawable`.
Restore old target background references if the new bitmap was never
attached; retain the module's native restore ownership if already
displayed. Do not recycle fake-presentation copies that `updateLatest`
already took ownership of; otherwise release them on failure. Detect
host setter reentrancy before committing target metadata.

The visual algorithms, style tokens and fake-transition lease rules
are unchanged. Source contracts are unexecuted until the one final
A–K gate, which must inject prepare/set/foreground/mini-bar/latest
failures and compare rendered bitmap lifetimes.
