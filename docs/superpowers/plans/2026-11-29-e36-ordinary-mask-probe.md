# E-36: add independent DEBUG sampling for ordinary native lyric rows

## Why

The original retained t02 video crop visibly shows a Japanese karaoke
source line and its Korean reading on one display line, with a horizontal
brightness boundary. That is not proof of the native mask cause, but the
previous E-17 `shouldSample()` accepted **only** wrapped source/reading
lines or multiple native Flex rows. A genuine ordinary one-line host
(`nativeOnlyRows=1`, both Layout line counts 1) was unobservable by
E-4/E-7/E-8/E-10/E-12 even with a DEBUG build.

## Bounded, source-only changes

1. Add `targetClass` to keep the original wrapped/multirow predicate as
   first priority and separately classify a measured, nonempty ordinary
   one-line host. Unknown or empty geometry remains unsampled.
2. Add a second one-shot **per-owner** gate and an independent process-wide
   `ORDINARY_MASK` sparse sample budget. An early ordinary owner must not
   consume the wrapped/multirow Fibonacci checkpoints. Both categories
   still use E-28's unique callback capture number and the same five
   bounded, privacy-safe stage schemas.
3. Never queue the two class probes simultaneously for one owner. Mark a
   non-target shape seen until it changes, preventing repeated expensive
   classification on every frame. Abort an invalid posted owner without
   exhausting its class gate.
4. Author Kotlin tests for the two classes, unknown geometry, separated
   counter keys, independent gates and same-callback stage wiring.
   **Do not run** the tests until the consolidated A–K gate.

## Limits

This only affects DEBUG diagnostic scheduling. It does not mutate the
original Apple mask cache, native TextView, shader, alpha, reading draw
path, release performance or the visible pixels. The ordinary probe is
still sparse and one-shot: an animated bright/dim boundary may occur after
its post-draw snapshot. A missing or non-comparable event cannot rule out
a single-line native mask fault. Gate I/J must pair the captured row with
the same callback and playback phase on the actual Android 16 device.
