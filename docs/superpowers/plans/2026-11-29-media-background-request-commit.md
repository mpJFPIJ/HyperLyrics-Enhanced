# I-20 implementation plan

1. Trace request/pending/applied token use in notification and expanded
   controllers, including failure and reload paths.
2. Author source contracts for separate pending/applied gates and
   artwork identity, unexecuted.
3. Add committed artwork fields, host dirty-flag invalidation and
   early scheduling-failure pending recovery in both controllers.
4. Request independent source review, update A–K scenarios and commit;
   do not run tests/builds before the consolidated gate.
