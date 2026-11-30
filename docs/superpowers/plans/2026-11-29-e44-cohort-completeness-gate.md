# E-44 — Same-build ordinary/wrapped capture coverage check

## Context

E-36/E-40 deliberately split native-gradient diagnostics into sparse
ordinary-one-line and wrapped/multirow cohorts. The A–K runbook requires
both classes but an investigator currently must examine each sample by hand.
An `ordinary` sample from one build and a `wrapped` sample from a different
build cannot validate the same APK.

## Small offline change

1. Add a read-only aggregate over existing `TraceAssessment` results,
   counting only `complete=True` samples separately by sanitized build.
2. Keep the default CLI output/exit code unchanged. Add optional
   `--require-both` to summarize each observed build and exit nonzero
   unless at least one **same-build** pair is fully comparable.
3. Author unexecuted synthetic regressions for both classes, cross-build
   mismatch, and incomplete cohorts; document invocation in A–K.

Do not add native logging fields or collect raw lyrics. This check does not
establish frame-level visual correctness, process identity, or pixel causality.
Gradle/Python test execution remains deferred to the final consolidated gate.
