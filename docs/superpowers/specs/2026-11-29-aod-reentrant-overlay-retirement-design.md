# I-33 — AOD teardown cannot retire a replacement overlay

## Proven risk

The two AOD overlay removers snapshot `val overlay = state.overlay`,
then call host methods including player-height restoration,
`ViewTreeObserver.removeOnPreDrawListener`, and `ViewGroup.removeView`.
Any of these can synchronously reenter module binding and install a
new overlay into the same state. Existing teardown finishes with
`if (overlay.root.parent == null) state.overlay = null`, which can
erase the **new** overlay's ownership after the old root detaches.

## Design

- Retire state ownership only when it still refers to the exact
  snapshot overlay and that overlay's root is genuinely parentless.
- Preserve existing cleanup order, fault isolation, and no-strong
  pre-draw retention from I-29.
- Add structural regression tests for both lock-screen and classic
  plugin removal. Reentrant SystemUI setters remain an Android-device
  fault-injection check at the consolidated A–K gate.
