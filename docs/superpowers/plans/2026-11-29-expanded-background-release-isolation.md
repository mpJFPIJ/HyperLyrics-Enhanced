# I-42 implementation plan

1. Add pure regression tests for independent invalidation/restore, logger
   failure, fake lease safety and retry retention; add wiring contract.
2. Implement the minimal source-only cleanup runner and route controller
   `releaseAll()` through it, protecting worker and presentation teardown.
3. Inspect source diff, request independent source review and correct findings.
4. Update maintenance checkpoint, commit I-42 only after `git diff --check`.
   Do not execute tests, Gradle, Python unittest, lint, build, CI or device gate.
