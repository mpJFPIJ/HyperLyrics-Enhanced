# Pre-build correctness pass — 2026-11-30

## Intent

Prepare source for the **next** Android build without running Gradle or installing an APK now. Address the independently audited failures with conservative changes. An offline test passing is not proof of Android or SystemUI behavior.

## Invariants and design

1. Translation focus without a playback clock may be derived only from a *single* active native row, not from a sole available translated painter among multiple native rows. Clock-based arbitration is unchanged.
2. Online LRC annotations matching an exact source timestamp take priority over approximate matches by earlier sources. Annotations can be consumed at most once; approximate matching remains bounded at 1,000 ms.
3. The lyric ticker must never retain an outdated `List<LrcLine>` across a same-song lyrics replacement or continue dispatching after lyrics become unavailable. Progress ticking remains independent.
4. Service state transitions, fetch completion checks, scheduler mutations and notifications must be serialized on Main. Network/parser work executes on IO and completed results must use the latest accepted playback state, never a fetch-start playback snapshot.
5. When no consumers have subscribed yet, the most recent media snapshot/song epoch must not be lost. Pending obsolete song output must still be rejected by the epoch gate.

## Boundaries

Preserve existing fetch selection and progress UX unless a proven defect requires a change; do not conflate no-match and transport failure without evidence the source API can distinguish them. No public API, cache migration or build artifacts in this phase. Add Kotlin JUnit regression scenarios and offline source-contract checks; document device-gated validation explicitly.
