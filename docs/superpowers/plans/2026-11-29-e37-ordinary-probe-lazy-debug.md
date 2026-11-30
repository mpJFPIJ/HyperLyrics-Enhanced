# E-37: keep ordinary mask-gate allocation out of RELEASE

## Finding

E-36 added an `AppleNativeGradientMaskProbeGate()` field for every
foreground owner. Even though `sampleNativeGradientMaskAfterDraw()` exits
at its first DEBUG guard in RELEASE (E-22), the new object was allocated
when the foreground was constructed. The visual renderer did not change,
but the release allocation budget was not precisely unchanged.

## Source-only correction

1. Author a source regression that requires the ordinary gate to start
   `null` and its first allocation to occur *after* the DEBUG guard.
2. Allocate/cache the second gate only on the first DEBUG diagnostic call;
   keep the old wrapped gate and every rendering operation unchanged.
3. Do not compile/run unit tests, Gradle, APKs or device checks until the
   consolidated A–K gate. An allocation reduction established by source
   does not prove an FPS change.
