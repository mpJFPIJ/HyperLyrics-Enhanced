# I-95 wave sample shortcut disposal — design

## Source-confirmed failure path

`scheduleOptimizedColors` owns a newly sampled Bitmap after the
fingerprint capture. If its token is already desired, pending, or in the
color cache, it directly invokes `sample.recycle()` before its existing
reuse/return branch. An exceptional native Bitmap recycler can throw and
interrupt the desired-color replay or cached-color application, even
though the sample is only temporary and color data is already available.
The worker and failed-capture paths already contain recycler exceptions.

## Decision

Use a small exception-contained owned-sample discard helper on the three
shortcuts. This changes no identity, cache or paint decision and leaves the
exceptional native disposal itself to device validation. Alternative
global try/catch around scheduler could hide unrelated failures. Skipping
disposal leaks a temporary sample on every shortcut and is unacceptable.

## Contract

- Attempt sample discard exactly once in each shortcut.
- A thrown discard never prevents cached/desired color reuse, nor changes
  the existing pending shortcut's early return.
- Do not touch the caller-owned source Bitmap or Apple native mask.
- Tests authored first but **not executed** before the final A–K gate.
