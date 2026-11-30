# E-24 Cross-Stage Cache-Population Consistency Plan

**Goal:** Avoid declaring a sanitized mask trace group comparable when its E-4/E-7/E-8/E-10/E-12 records disagree about the same host's TOP/BOTTOM cache population or total getAllMasks count.

**Architecture:** Extend the existing offline E-18 correlator's strict per-stage field schema to read the already-allowlisted cache-population counts. Define an exact pure consistency predicate: all four O/P pairs agree and E-4 `nativeMaskEntries == O + P`. Missing counts are unknown, not zero. A mismatch emits a fixed `cross_stage_cache_disagreement` signal and makes `comparable=0`. No raw cache keys or geometry leave the device.

**Constraints:** No new Android probes, native painter writes, runtime tests, APK builds or device capture. The record grouping still assumes a single app process; it cannot prove hardware-frame synchronization.

## Tasks

- [x] Author unexecuted synthetic tests for matching pairs, missing counts and cross-stage/total mismatches.
- [x] Implement the consistency check and strengthen the `comparable` predicate.
- [x] Document the grouping implications and updated test count.
- [x] Static review and commit.
