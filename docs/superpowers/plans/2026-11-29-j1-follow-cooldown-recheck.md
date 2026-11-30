# J-1 Native Follow Cooldown Recheck

**Goal:** Prevent a live, offscreen native focus row from becoming permanently stuck when its first settled follow check runs inside the previous row's four-second recovery cooldown and no further RecyclerView callback arrives.

**Source evidence:** `maybeRecoverAppleLyricsNativeFollow` calls `AppleLyricsFollowRecoveryPolicy.shouldRecover` after its 750-ms settle delay. An otherwise valid native target can be refused solely because `nowMs - state.lastFollowRecoveryAtMs < 4_000L`; the method returns without scheduling another callback. The existing transient retries only cover reflection failures, SETTLING, empty child lists and missing LayoutManager. An unchanged active row may then generate no next layout/scroll/active-lines event.

**Behavior contract:** Maintain native host-first scrolling, exact song/adapter/revision/active-row identity, verified focus, drag suppression and one dispatch attempt per pending owner. Schedule at most one *targeted*, main-thread cooldown-expiry callback for the same pending instance, and re-evaluate all ownership, visibility and playback guards when it fires. No repeated periodic timers or blind scroll during pause/browse. If the pending owner is replaced/cleared, the callback is inert.

**Implementation sequence:**

1. Author pure regressions in `AppleLyricsFollowRecoveryPolicyTest.kt`: previous dispatch at 1,000ms, next row's settled check at 2,250ms, 2,750ms remaining cooldown, duplicate suppression and no late retry after delivered/dispatched/replaced owner. Do not execute by owner's request.
2. Add a one-shot cooldown recheck gate to `AppleLyricsFollowRecheckPolicy`, with explicit queued/delivered state on `AppleLyricsFollowRecheck` and a deterministic delay derived from the same `AppleLyricsFollowRecoveryPolicy` four-second bound.
3. In `AppleLyricsBlurHooks`, queue that callback only for a still-live, playing, undispatched, offscreen, verified target blocked solely by cooldown. Callback checks pending identity and calls the existing `maybeRecoverAppleLyricsNativeFollow`; that method rechecks every live guard before dispatch.
4. Static inspect, `git diff --check`, record this as a source-confirmed conditional J defect but not a user-video proof, then commit. Runtime/build tests remain at the sole A–K gate.

**Ruling:** User's final-only validation constraint overrides run-now RED/GREEN instructions; authored tests remain unexecuted.
