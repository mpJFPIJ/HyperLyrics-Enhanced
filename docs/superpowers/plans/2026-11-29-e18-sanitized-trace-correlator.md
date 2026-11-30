# E-18 Privacy-Safe E-Stage Trace Correlator Plan

**Goal:** Make final A–K review of E-4/E-7/E-8/E-10/E-12 mask evidence repeatable while avoiding two recurrent inference errors: treating missing/dirty metrics as zero and merging different process runs or sample generations into one supposed frame.

**Architecture:** A stdlib-only offline CLI reads one already-sanitized rootless diagnostic text file from **one app process**. Accept only the five known mask stages, numeric build/sample fields and allowlisted numeric aggregates; never echo input text. Group by exact `(build,sample)` and report only completeness/inconsistency/candidate flags. Duplicate events invalidate the group. No implicit sample-time synchronization or device claim.

**Constraints:** Does not read original APK, call Android APIs, install APK or execute A–K tests. Python regression sources are authored first but **not run** under the final-only gate. Do not persist a raw trace, song ID or user lyrics to the repository.

## Tasks

- [x] Author synthetic unexecuted `unittest` cases for positive, absent, incomplete, duplicate and mismatched-sample records.
- [x] Implement a bounded, stdlib-only parser/classifier with read-only CLI and no raw-text pass-through.
- [x] Document output semantics and final A–K one-process-file requirement.
- [x] Statically review diff, run only `git diff --check`, commit as unexecuted helper.
