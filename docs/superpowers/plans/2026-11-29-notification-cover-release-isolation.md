# I-44 implementation plan

1. Author a failure-injection test confirming subsequent controller/rotation
   cleanup proceeds despite native setter and logger errors, and source
   contract for release action grouping.
2. Replace the two release loops with independently guarded actions while
   preserving on-main scheduling and original ThreadLocal finalization.
3. Review for state loss, native setter reentrancy and cache lifetime.
4. Update maintenance ledger, static diff checks, independent source review,
   commit I-44. Do not run executables before final A–K gate.
