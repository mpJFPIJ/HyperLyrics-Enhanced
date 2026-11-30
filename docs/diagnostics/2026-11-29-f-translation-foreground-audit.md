# F — Korean meaning overlay: clipping, displaced ink and duplicate layers

Date: 2026-11-29. Work is source-only until the owner's single A–K test/build/device gate.

## Evidence boundaries

- Original silent #234 video shows Korean meaning clipping or apparent doubled layers, but cannot establish native alpha/Canvas state or identify a precise failing frame.
- Apple's host uses a separate native translation Flexbox and gradient from the pronunciation Flexbox. A repair to reading's overlay is not automatically a repair to meaning's overlay.
- No Gradle, JUnit, Python, lint, CI, APK or device checks were run during F. Newly written regression cases have **not** been executed.

## F-1 — Holder content coordinates and additive translations

**Source defect:** `AppleKoreanTranslationForeground.draw()` mapped each native TextView's raw rectangle through `offsetDescendantRectToMyCoords`, but the AOSP mapping omits native view `translationX/Y`. The drawable used the raw mapped text origin with no additive translation. A translated child or intervening parent could therefore move under a stationary copied foreground. Meanwhile, `canvas.clipRect(0,0,root.width,root.height)` and `Pulse.attachForeground` bounds `0..width/height` ignored the holder's own scroll. On a scrolled holder, part of an otherwise visible translated glyph could be additionally cut, and the newly visible holder viewport could fail to be invalidated.

**Change:** Reuse the already established `AppleOverlayTranslationOffset`, `AppleOverlayMappedTextOrigin.paintedLeft/paintedTop` and `AppleOverlayHolderViewport` policies, as in the reading foreground. Translate the copied `Layout.draw` at the fractional painted origin, clip in holder content coordinates, synchronize overlay bounds on install/reuse/draw, and round diagnostic ink bounds outward around fractional movement. Unsupported scale/rotation keeps the prior raw-origin fallback rather than guessing a transform. A Korean-meaning-specific combined fixture covers translated nested ancestors, padding, holder scroll and lost bottom ink.

**Limits:** This establishes a conditional source error and its correction; there is no evidence that the user's video occurred on a holder with the relevant nonzero translations or scroll. Host-specific overlay ordering, unsupported nonlinear transforms and real glyph rasterization must be checked in the final device gate.

**Validation ruling:** The user's explicit final-only A–K gate overrides the per-task run-now TDD procedure. F-1's test is authored but unexecuted; `git diff --check` and human static review are the only local checks permitted before that gate. Do not mark F device-fixed.

## F-2 — Incomplete foreground must preserve the native owner

**Source defect:** `Pulse.attachForeground()` treated measured size and a nonnull `Layout` as sufficient to hide every native translation TextView (`alpha=0`). The drawable's draw loop independently skipped fragments that were not attached or not shown, and required positive line count to sample ink. After a native visibility/attach transition, an apparently ready overlay could therefore paint only a subset of the meaning fragments while its pulse had hidden every native fallback.

**Change:** Introduce a shared allocation-free `canPaintMeaningFragment` predicate covering attachment, visibility, dimensions and line count. Apply it in the pulse readiness gate and the drawable draw/sampling gates. If any member is not drawable, the pulse removes the overlay and restores native visibility rather than assigning an impossible partial foreground to the whole meaning group. A pure policy regression covers individually hidden, detached, zero-sized and layout-empty fragments as well as a mixed wrapped group.

**Limit:** A fragment could still become hidden *between* the 100-ms shared pulse and the actual Canvas recording. The predicate narrows a proven mismatch but does not make Apple's asynchronous layout and alpha changes atomic. The next audit must address pre-draw motion/ownership invalidation rather than introducing another timer.

## F-3 — Cached copied meaning, fragment relayout and native ancestor fade

**Source defect:** After installing the drawable, the shared pulse called `setForegroundColor` on each refresh, but that call deliberately does not invalidate an unchanged tone. A host Flexbox can change one fragment's layout position or `translationX/Y` while active/inactive tone stays the same; the holder `ViewOverlay` is not a native child that automatically follows the nested TextView's RenderNode. Unlike the already hardened Hangul-reading foreground, the meaning overlay had no pre-draw motion watcher. The outer copied foreground also bypassed opacity animation on its native Flexbox ancestors, even though its position was inside those ancestors.

**Change:** Reuse the existing one-shot `AppleOverlayMotionFrameWatcher` for every translated native fragment, recording its actual painted content origin and shared ancestor opacity. Each watcher checks live generation/visible fragment ownership and invalidates the single shared drawable only when its own recorded origin, ancestor layer opacity, or owner state changes. Explicitly stop those listeners before pulse removal/detach. During draw, apply `AppleReadingSharedFadePath`'s ancestor alpha using a bounded Canvas layer while excluding native `TextView.alpha=0`, which belongs to the mutually exclusive paint-owner mechanism. Even a fully transparent ancestor frame registers the watcher to be repainted on a later fade-in. Pure regression fixtures cover independent middle-fragment relayout and 255→128→0→255 alpha transitions without a steady-state loop.

**Performance caution:** This adds one lightweight pre-draw observation per visible meaning fragment; it does not schedule more timers or allocate a new drawable each tick. `offsetDescendantRectToMyCoords` runs per watcher, so a large native fragment count could still add main-thread work. Inspect live counts and frame traces at the single final device/performance gate before claiming the overall I/jank goal is satisfied.

**Unknown:** Host composition/RenderNode caching and the correct visibility semantics of every translation fade are not proved by the static source or silent video. Do not call the on-device double-paint issue solved without a replay.

## F-4 — Posted clip diagnostics must not describe a recycled owner

Korean meaning, Hangul-reading and native soft-wrap foregrounds captured their one-shot numeric ink/Canvas bounds during `Drawable.draw()` and posted the final diagnostic to the holder. The posted runnable could fire after the RecyclerView detached/rebound that holder, silently describing the old text's clip with the new root's layout/view summary. The E-stage native-mask capture already gated its own posted callback by live ownership, but these three foreground clip traces did not. Reuse a shared `AppleOverlayPostedClipPolicy` check requiring the *original* drawable still to own paint, the holder still to be attached **and its painted source still visible** when the runnable executes. Soft-wrap additionally rechecks its exact source geometry. A pure regression covers all owner/attach combinations and a hidden-source case. This is a source-confirmed evidence-integrity safeguard, not a visual pixel change; discarded samples mean unknown, not no clipping.

## F-5 — Non-additive native transforms must not leave an unscaled copied meaning

`AppleOverlayTranslationOffset.capture` explicitly rejects a scaled, rotated or otherwise nonlinear descendant-to-holder transform, but the meaning foreground previously reset its fractional offset to zero and kept painting an unscaled copy while the pulse hid the real native TextView. In the extreme case of a temporarily zero-scaled native Flexbox, the copied meaning could stay visibly full size. The Pulse now requires a supported transform for **every** meaning fragment before taking over paint; otherwise it detaches the foreground and keeps Apple's native text visible. The drawable also refuses the unsupported copy if a transform changes between refreshes. A per-fragment existing pre-draw watcher now detects the support loss only once per transition and requests the already-shared **immediate** generation-checked refresh; it does not await the normal 100-ms delay. The narrow intervening frame remains an unverified non-atomic handoff. No Matrix guess, extra timer or native animation override is introduced.

The reading counterpart uses the same guard (E-63), posting its existing paint-layer update immediately on a supported-to-unsupported transition so native phonetic text can promptly reclaim ownership. Pure owner/one-shot transition cases and a source-wiring regression were authored but not run. An actual scale/rotation animation was **not observed** in the supplied recording; this is a conditional correctness safeguard, not proof it caused F.

## Follow-up F audit queue

**Review correction:** The new combined geometry fixture initially expected `30` additional lost bottom pixels from a 19-pixel ink interval. `AppleOverlayClipPolicy.addedInkLoss` correctly clamps the applied and inherited losses to the actual ink interval, yielding `10` additionally lost pixels. The test assertion and explanatory comment now use `10`. The review caught this deterministic deferred-gate failure without executing a test.

1. Re-audit owner generation/rebind and duplicate native/outer layers, particularly the gap between a detached watcher and the next shared pulse.
2. Audit native fragment transforms beyond additive translation: the fallback retains source placement on scaled/rotated native text and must remain explicitly unsupported until actual device evidence.
3. Continue to G after source-level F checks, without claiming device reproduction.
