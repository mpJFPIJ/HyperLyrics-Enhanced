# I-46 implementation plan

1. Write pure fault-injection tests and source contracts for gradient
   per-owner isolation and cross-phase cleanup despite throws.
2. Wire the existing RuntimeResourceCleanup aggregator into gradient,
   album release and companion cleanup, preserving main-thread order.
3. Inspect native state/ThreadLocal behavior, request source-only review,
   record limitations and commit after static diff checks. No executables.
