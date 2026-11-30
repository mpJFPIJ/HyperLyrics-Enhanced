# I-37 implementation plan

1. Write separated morph source contracts for main-handler watchdog,
   independent cleanup, and stable callback identity.
2. Introduce stable View callback instances and replace the sequential
   `finish` routine with I-36's independent action runner.
3. Keep `applying` deferral, track snapshots, original render math and
   native host exception policy unchanged.
4. Append A–K coverage and review/commit without any test execution.
