# E-32: validate same-callback native Flex-line population

## Motivation

E-24 compares O/P SparseArray mask populations across E-4/E-7/E-8/E-10/E-12
but does not compare the source Flex lines those masks are associated with.
The E-28 shared callback ensures source grouping, yet each of E-4, E-7 and
E-8 independently invokes `getFlexLines()`. If a reflection path reports
a different row count, matching mask cache populations alone do not prove
the snapshots describe an unchanged native layout.

## Source-only work

1. Author synthetic positive fixture with 4 host Flex rows, 1 TOP and 2
   BOTTOM masks, and E-4/E-7/E-8 matching row counts.
2. Author regressions for one disagreeing row count and a missing field:
   mismatch is not a complete capture; absence is unknown, never zero.
3. Consume already allowlisted IPC fields `hostFlexRows`, `flexLineKeys`,
   `liveFlexLines` in the offline correlator. The E-25 cross-language test
   verifies that each remains in its stage's bounded Kotlin priority list.
4. Require complete E-7/E-8 line reads and matching three counts before
   emitting `comparable=1`. Separate mismatch from unverified alignment.

No renderer, shader, Android IPC, native reflection calls, sampling budget
or on-device frame is changed. All tests are **written but not executed**;
the final A–K gate must run them alongside a one-process live capture.
