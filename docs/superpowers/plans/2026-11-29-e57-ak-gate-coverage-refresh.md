# E-57 — Align the deferred A–K gate with E-43–E-56 source work

The E-30 single-gate runbook was written before the later DEX
caller modes, same-build two-cohort flag and stronger source/trace
regressions. Its table still describes the Python suite as E-18–E-29,
even though the command executes the larger current file.

Clarify Gate B's static source evidence, Gate C's complete current
offline test-source scope, and Gate J's strict same-build cohort
requirement. Reiterate that the original 6.5.3 Paint/Canvas/Shader
callsite absence is not GPU-frame proof and `--require-both` is
not equivalent to a passing device test.

Documentation-only. Do not start the A–K commands, CI, APK install or
native shader mutation while preparing the runbook.
