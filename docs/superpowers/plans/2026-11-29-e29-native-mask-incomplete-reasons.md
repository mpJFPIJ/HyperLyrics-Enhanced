# E-29: preserve positive diagnostic reasons in incomplete mask stages

## Evidence

E-10 and E-12 source-side aggregate producers already expose unresolved
Rect counts and three disjoint categories of E-12 failure: dirty entries,
clean missing-shader entries, and invalid gradient stops. The offline
correlator historically emitted only `unqualified_alpha_state` for a
non-complete E-12 stage and did not surface E-10 unresolved counts.

## Scope and plan

Keep the native instrumentation, transport schema, rendering and origin
policy unchanged. In the offline trace only:

1. Add synthetic tests for positive incomplete E-12 counts, unknown/negative
   restraint, and E-10 unresolved snapshots; do not execute until A–K.
2. Emit separate fixed-string signals for those positive, source-observed
   aggregate counts, even if a completeness flag is zero.
3. Use "stored ... candidate" wording; none of these counts proves the mask
   was drawn, contributed pixel alpha, or caused the user's seam.
4. Preserve E-27 invalid-stage exclusion before deriving any candidate.

## Final gate

Run the authored Python tests at A–K and compare outcomes to a single
process's same-callback DEBUG capture. Make no device fix claim until the
actual before/after screenshots and traced mask state agree.
