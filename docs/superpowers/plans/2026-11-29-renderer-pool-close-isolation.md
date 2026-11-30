# I-45 implementation plan

1. Add source contracts and a failure-injection runner test that models
   throwing renderer and logger while a second renderer still closes.
2. Isolate per-renderer teardown in the pool and internal bitmap/profile
   cache evictions within each renderer; prevent bitmap recycle callback
   failures from aborting a whole eviction.
3. Source review, update I ledger, run diff checks and commit I-45.
   No executables until the final A–K verification gate.
