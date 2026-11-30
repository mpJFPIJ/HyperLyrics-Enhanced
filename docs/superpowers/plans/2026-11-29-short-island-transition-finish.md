# I-36 implementation plan

1. Write pure runner behavior tests for cleanup and logger exceptions;
   write structural short-island tests for a main-Handler watchdog,
   independent cleanup and referential callback guards.
2. Add `IslandTransitionCleanup` as a local pure helper for native
   island transition cleanup.
3. Convert the short morph's View-owned callbacks to stable fields,
   then isolate its existing finish steps without changing draw math.
4. Add A–K fault injection requirements, read-only source review, and
   commit I-36. No runnable checks now.
