# I-38 implementation plan

1. Author source tests for a weak animation target and fault-isolated
   View cleanup.
2. Change the ValueAnimator update closure to retrieve a weak ImageView
   and cancel itself on a collected target.
3. Guard animator release and global owner cleanup independently.
4. Update maintainer diagnostics/runbook and request read-only review.
5. Commit I-38; all executables stay in the deferred A–K gate.
