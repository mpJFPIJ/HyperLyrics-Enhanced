# E-39: one bounded read of native source line counts in DEBUG probe

## Observed duplication

E-38's new readiness fingerprint and E-17's old wrapping fingerprint
independently walked bound Japanese `TextView.layout` objects, and the
E-36 classifier walked them again to compute the maximum line count.
These walks occurred during the DEBUG foreground paint probe. They were
safe for privacy but created redundant main-thread inspection and could
observe slightly different layout generations within one diagnostic.

## Source-only TDD change

1. Author a pure test verifying a three-item source is read **exactly once
   per item** while providing max line count and complete-layout readiness;
   pin pending and empty populations too. Do not execute until A–K.
2. Consolidate that scan into `AppleNativeGradientMaskSamplingPolicy`
   and feed its immutable result to both the cheap shape and target
   classifier. Avoid a temporary source line-count list.
3. Keep the prior max-line helper behavior for normal nonnegative Android
   Layout counts, E-36 budgets, E-28 callback joining and all privacy fields.
   No shader, rendering code or RELEASE path changes.

This is a source-level elimination of repeated diagnostic reads, not a
measured frame-time or memory result. A–K must check the code and target
device before any performance or correctness claims.
