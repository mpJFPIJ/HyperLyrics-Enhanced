# E-27: reject impossible source-metric relationships in offline mask traces

## Constraint

This is a source-only, offline diagnostic refinement. Do not change Apple's
mask, shader, canvas or Android runtime transport. Defer **all** execution,
including standalone Python tests, to the agreed final A–K gate.

## Source-derived contract

- E-8's `comparedTopMasks + comparedBottomMasks + incomparableMasks` equals
  `topStoredMasks + bottomStoredMasks`, and mismatches cannot exceed comparisons.
- E-10's complete Rect scan has no dirty/unresolved masks; known clean Rect
  counts equal both cache populations. Mismatches/empty Rects cannot exceed
  compared Rects.
- E-12's translucent Rects are a subset of drawable Rects, each overlapping
  pair is drawn from at most `n*(n-1)/2` distinct Rect pairs, and
  `compComplete=1` cannot coexist with shader/stop/dirty anomalies.
- E-7's orphan counts cannot exceed their cache populations.

## Implementation and deferred verification

1. Extend `SAFE_METRICS` with numeric fields needed to cross-check these
   identities; the Kotlin IPC priority lists already transmit them.
2. Detect contradictions only when their necessary source fields are present.
   Invalidate the offending stage for candidate derivation and distinguish it
   from a missing or duplicated stage. Do not echo untrusted input.
3. Author synthetic tests for impossible overlap count, impossible E-8 mask
   accounting, dirty-but-complete E-10, shader-anomalous-but-complete E-12,
   and a complete source-consistent fixture. **Do not execute yet.**
4. At A–K, run the new test suite, compare with the actual same-process DEBUG
   trace and explain any failed invariants before trusting a classification.
