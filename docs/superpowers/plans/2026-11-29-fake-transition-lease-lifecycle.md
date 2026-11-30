# I-16 implementation plan

1. Trace every fake-state lookup, replacement, restore and full cleanup;
   preserve `LatestPresentation` acquisition/release invariants.
2. Author JVM ledger and source-order regression tests, unexecuted.
3. Add a generic weak-reference lease ledger with idempotent explicit,
   queued and all-resource releases.
4. Anchor weak fake states to their drawable-owning transition root,
   preserve native snapshots across child replacement, and update every
   fake-state reader.
5. Drain orphan leases at presentation lifecycle points and after
   release-all native restoration.
6. Request independent source review, address concrete findings, add
   A–K device-gate scenarios, and commit without running tests/builds.
