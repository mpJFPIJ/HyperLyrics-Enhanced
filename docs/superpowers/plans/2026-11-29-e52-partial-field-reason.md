# E-52 — Explain why a five-stage capture is still incomplete

E-47 rejects samples that omit an expected sanitized numeric field,
but the normal CLI can then print `comparable=0` with no specific clue
because the `missing=` label only tracks entirely absent stages.

Add a fixed, privacy-safe `missing_safe_stage_fields` signal whenever
a uniquely present stage lacks at least one expected `SAFE_METRICS`
key. Do not echo values, unknown fields or native song information.
Keep E-47's completeness rule unchanged and pin the signal in the
existing partial-field regressions. Source-only change, tests authored
without execution, final A–K still deferred.
