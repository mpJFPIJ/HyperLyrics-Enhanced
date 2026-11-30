# I-39 implementation plan

1. Author structural source tests for weak targeting, original
   20-second/360-degree timing and independent cleanup.
2. Change ObjectAnimator to ValueAnimator with a weak ImageView frame
   callback and self-cancel when its target disappears.
3. Guard animator and per-owner detach/global cleanup failures.
4. Update diagnostic/runbook handoff and obtain source review.
5. Commit I-39 without running tests/builds before final A–K gate.
