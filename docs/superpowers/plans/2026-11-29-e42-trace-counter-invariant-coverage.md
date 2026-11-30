# E-42: complete the offline count-invariant input contract

## Source-level gap

The E-27 `_consistent` code checked E-10 `maskRectMismatch <=
maskRectCleanCompared` and `maskRectEmpty <= maskRectCleanCompared`, but
`SAFE_METRICS` did not actually parse the `maskRectCleanCompared` or
`maskRectEmpty` counters. These values were already in the E-10
`DiagnosticPrivacyPolicy` numeric IPC priority, so the checks became
vacuous whenever they were needed.

## TDD source work

1. Extend E-10's offline safe metric subset with the already-transmitted
   clean/empty counts; E-25's Kotlin priority cross-language contract
   guards those names without touching Android code.
2. Author synthetic tests that contradict clean-vs-mismatch counts,
   E-4's drawable Rect vs cached mask inventory, E-7's unpaired-key count
   vs both populations, and E-12's mutually disjoint drawable/dirty/
   missing-shader/malformed-stop categories vs total mask population.
3. Add only the source-derived upper bounds above. Missing fields remain
   unknown, and an invalid stage contributes no visual candidate.
4. Run these cases only in the final A–K gate, with the same real one-process
   DEBUG build and stage schema used for the captured video.

No renderer, native mask, rootless transport, SDK setup or physical device
was changed or verified. The consistency checks catch impossible traces,
not the cause of any actual clipping.
