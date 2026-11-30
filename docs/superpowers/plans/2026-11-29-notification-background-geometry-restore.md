# I-26 implementation plan

1. Confirm all callers have per-View exception boundaries and native
   post-bind artwork identity is still guarded.
2. Author source contract for isolated geometry restoration, unexecuted.
3. Attempt all native image/geometry/invalidate setters independently,
   preserving the first failure for existing caller logging.
4. Independent source review, A–K device matrix, commit without tests.
