# E-28: label all five native mask observations with one callback capture

## Problem and constraints

The E-18 correlator groups by `build` and `sample`, but the existing
`recordLazy` assigned `sample` from a counter independent for every stage.
Normally the five E stages run sequentially in one posted callback, so their
ordinals match. If an earlier stage exits exceptionally, subsequent stage
ordinals can diverge: a later unrelated callback might then reuse an older
stage number and pass the offline equality check.

Preserve all visual/render methods, Android IPC keys, release short-circuit,
and sparse logging budget. Do not add lyric/row IDs to trace output. Defer
execution to the existing final A–K gate.

## TDD source changes

1. Author pure `emittedSample` policy tests for divergent stage counters,
   legacy unbatched stages and invalid capture IDs; add a source-wiring test
   that all five host-mask `recordLazy` calls receive one posted ID.
2. Generate a single positive, process-local monotonically incrementing
   `maskCapture` at the owner-validated posted callback, after the one-shot
   gate marks submitted.
3. Preserve per-stage sparse **work selection**, but emit the same callback
   capture as the `sample` field for all five mask stages. Non-mask stages
   retain their existing stage ordinals. Do not alter the sanitized transport
   schema or reconstruct runtime identifiers.
4. A–K: run tests and check that the five emitted stages of an actual DEBUG
   callback share a capture number, while partial/error callbacks stay
   incomplete and distinct callbacks do not join.

## Limits

A capture label proves only source callback co-membership within the same
process; it is not a pixel timestamp, atomic GPU frame, or provenance proof
for logs concatenated from multiple process lifetimes. The offline tool
still requires a one-process, privacy-sanitized input file.
