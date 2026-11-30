# I-43 implementation plan

1. Author generation policy and source-wiring tests for two overlapping
   cleanup snapshots and main-thread-only native restoration.
2. Stop worker promptly; queue the entire snapshot/clear/native restore as
   one independently guarded main-thread `Runnable`. Drain queued cleanup
   before subsequent bind capture; use weak generation checks.
3. Source-review native restore identity and SeekBar reset boundaries.
4. Update diagnostics, request independent review, run only static diff
   checks and commit. All executable validation remains at A–K gate.
