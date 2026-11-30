# I-21 implementation plan

1. Inspect background/SeekBar original snapshots and native post-bind
   callback ordering.
2. Author source contracts for holder identity invalidation and
   module-owned-only restoration, unexecuted.
3. Track settled/transition drawables and weak native holder/SeekBar
   identities; cancel old requests and recapture only genuinely new
   native View backgrounds.
4. Independently review, update the A–K device matrix and commit;
   no builds or tests until the final consolidated gate.
