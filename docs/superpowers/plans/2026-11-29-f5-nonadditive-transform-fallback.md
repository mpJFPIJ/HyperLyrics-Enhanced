# F-5 / E-63 — Do not copy a native lyric through unsupported transformations

Date: 2026-11-29. Source-only plan; the single A–K executable gate remains deferred.

## Proven conditional mismatch

The holder-overlay Drawable is outside Apple's native Flexbox. It can
reconstruct raw descendant layout and additive `translationX/Y`, but not
native scale or 3D rotation. `AppleOverlayTranslationOffset.capture()`
already returns false on such a transform, while both copied foreground
draw paths silently fall back to an untransformed origin and their paint
owners can still set native text alpha to zero. A zero-scaled native group
can therefore still leave an unmagnified, visible copied lyric.

## Safe finite correction

1. Add a conservative `transformSupported` gate to the pure reading and
   meaning paint-readiness decisions (default true for existing callers).
2. Reuse one `AppleOverlayTranslationOffset` per owner to inspect the
   descendant-to-holder path during its already scheduled paint refresh.
   When unsupported, detach the outer foreground and preserve the native
   fallback; never approximate a full Matrix or add a polling timer.
3. Refuse a copied fragment at draw time when its transform becomes
   unsupported between refreshes. Reuse the existing pre-draw motion
   watcher to request one immediate generation-checked owner refresh on a
   supported-to-unsupported transition: meaning uses the shared 0-ms
   coalesced refresh, reading posts its existing paint-layer update. There
   is no periodic per-row timer. A possible same-frame blank remains
   unproven; actual GPU/RenderNode behavior still needs device evidence.
4. Author pure fallback, one-shot transform transition and source-wiring cases.
   Do not execute tests/build/lint/device until the final A–K gate.

## Explicit limits

This does not repair Apple's native mask or prove scale/rotation occurs in
the user's old recording. It intentionally prefers Apple-native rendering
while a nonlinear transform is active, even if the native gradient itself
needs later same-build diagnosis. A future exact Canvas matrix mapping
requires device evidence and separate implementation review.
