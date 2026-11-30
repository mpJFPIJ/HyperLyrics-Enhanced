# J — Native lyrics automatic-follow conditional dead end

Date: 2026-11-29. Source-level correction; Android/CI/device verification deferred to the one final A–K gate.

## J-1: The next live row can miss the previous row's cooldown

**Proven control-flow gap:** `maybeRecoverAppleLyricsNativeFollow` waits 750 ms to give Apple its normal auto-follow chance. If the active native focus row is still offscreen and the host is idle, the sole remaining reason `AppleLyricsFollowRecoveryPolicy.shouldRecover` can refuse an otherwise valid recovery is the four-second cooldown after a prior row's attempted scroll. The old method returned with its pending row still live but without scheduling another event. Existing finite transient retries cover reflection/SETTLING/empty-viewport or missing LayoutManager, **not the cooldown branch**. A new native active row can arrive while the previous recovery is under four seconds old, and Apple's adapter need not emit another layout or active-list event after the settled check.

Example (monotonic elapsed milliseconds): previous row's successful dispatch at 1,000; next row active at 1,500; its normal settled check at 2,250; recovery refused until 5,000. A previously unhandled 2,750-ms silence could leave the row offscreen indefinitely.

**Correction:** Centralize the four-second cooldown threshold in `AppleLyricsFollowRecoveryPolicy.cooldownRemainingMs`, preserving the conservative reject-on-backward-time behavior. Add one `cooldownRecheckQueued/delivered` token to the exact `AppleLyricsFollowRecheck` owner. Only for an attached/idle/non-browsed, still-playing, undispatched and offscreen *verified* native focus, queue one callback at the cooldown deadline. When it fires, recheck pending identity and run the entire existing recovery path again. A changed song, adapter, revision, active set, manual drag or visible target cancels dispatch through the established guards; a successful reflected scroll still gets at most one visual confirmation, not an automatic chase.

**Regression authored, not executed:** second-row 2,750-ms cooldown wait, duplicate suppression across repeated layout callbacks, fresh focus after expiry, retired owner, and already dispatched owner. Existing manual-drag, overlap-focus and no-visible-child tests remain the safety contract.

**Limits:** No proof the old recorded video occurred in this condition. A host that does not honor the reflected scroll invocation can still leave the requested row invisible; the existing `native_follow_dispatch_unconfirmed` signal distinguishes a call from an actual visible result. Real follow correctness, frame impact and drag behavior need NPatch/Apple Music 6.5.3 device reproduction.

## J-2: Temporarily unresolved native focus must get the existing bounded check

`currentNativeFocusedAdapterPosition` deliberately returns null for native active-row overlap without a verified Exo window, and for a singleton row contradicted by a known timing window. Before J-2, `maybeRecoverAppleLyricsNativeFollow` returned immediately at `targetPosition == null` after the first settle sample; none of its existing transient rechecks were scheduled. A clock getter can settle after the active-row callback without causing another RecyclerView event. Reuse the existing 100/200/400/500-ms, maximum-four, maximum-2.5-second transient retry sequence for this *undecided* focus state. Each retry still recomputes a verified target; if none appears, it never dispatches a speculative scroll. A new policy fixture captures temporary overlap and explicitly rejects guessing the largest active adapter row.

## J-3: A pre-dispatch offscreen state was invisible to rootless capture

The existing `native_follow_offscreen_candidate` call omitted the `root` parameter. It was visible only in Apple Music's private DEBUG log, whereas NPatch's separate Enhanced app needs a holder/View root to send an authenticated broadcast. This matters precisely when the no-follow symptom occurs **before** any scroll dispatch, so the separate `native_follow_dispatch_unconfirmed` event is never emitted. The native follow state machine remains unchanged.

Pass the actual RecyclerView to a sparse `recordLazy` event and preserve only `activeCount`, `visibleCount`, `verifiedRowKnown`, and actual remaining `cooldown_ms` over rootless transport. Raw active/visible adapter sets and playback timestamps remain outside the IPC allowlist. Moving sorted position-list formatting and the player getter into the DEBUG-only lazy closure also avoids unnecessary work on every RELEASE recovery check. As J and K now have a root for aggregate-only trace events, skip their redundant 120-descendant DEBUG view-tree surveys. New JVM source/transport and Python call-site regressions are authored but unexecuted; only the final same-build device replay can show which condition caused a visible stall.

## J-4: Successful scroll requests also need rootless visibility

The separate `native_follow_recovery_requested` event still used `record`
without a RecyclerView root. This was a second blind spot: a non-null
reflected scroll method was locally logged, but the investigator's installed
NPatch app could see neither the attempted request nor reliably correlate
it with a subsequent `dispatch_visible` / `dispatch_unconfirmed` result.

Route the request through sparse `recordLazy(stage, recyclerView)` and send
only the allowlisted numeric `position`, `activeCount`, `visibleCount` and
`verifiedRowKnown`. The obfuscated method name and current Exo clock are
neither needed for correlation nor computed for RELEASE diagnostics. Exempt
this aggregate-only stage from the DEBUG 120-descendant walk. The source
contract includes a J-4 call-site check; it has not been executed. A
successful reflected invocation remains only a *request*, never proof
that Apple actually moved or displayed a row.
