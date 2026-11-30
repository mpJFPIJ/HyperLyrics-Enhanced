# E-46 — Symmetric-difference parity for native mask key inventories

The source `AppleNativeMaskCacheKeyPolicy.compare` counts
`unpairedMaskKeys = |top - bottom| + |bottom - top|` after proving the
individual key lists are unique. If `topCacheKeys=a` and
`bottomCacheKeys=b`, the count `u` must satisfy:

- `abs(a - b) <= u <= a + b`;
- `(a + b - u)` is even (twice the intersection size).

E-42 checks only the upper bound. The original synthetic happy-path
fixture (`a=1`, `b=2`, `u=0`) is impossible from the producer: fix the
fixture to `u=1`. Add both new source-proven guards and tests that fail
closed before cache-key conclusions, then document the correction.

The originally considered translucent pair subset invariant is **already
implemented** by `within("compTranslucentPairs", "compOverlapPairs")`;
do not duplicate it or claim it was absent.

No native/UI code, mask fix, rootless logging change, build, test run, or
device claim. Include synthetic cases in the deferred final A–K gate.
