# E-30: final A–K single-gate execution runbook (NOT EXECUTED)

> **Subsequent execution update:** The first actual gate attempt occurred
> on 2026-11-29 and is documented in
> `docs/diagnostics/2026-11-29-ak-final-gate-attempt.md`.
> Offline Python contracts passed **107/107** after test-source repairs,
> but Android/Gradle and real-device gates are **BLOCKED** by unavailable
> toolchain/network/device. The original "NOT EXECUTED" title describes
> this runbook's historical authoring status, not today's gate result.

**Target:** the owner-selected source state on branch
`fix/e7-mask-cache-20261129`, Apple Music **6.5.3**, Galaxy Buddy3
**Android 16**, rootless **NPatch**. The reference video and source APK
are *inputs*, not evidence that the new APK has fixed a screen.

**Hard boundary:** This document records a future **single final** A–K gate.
No Gradle invocation, JVM/Python test, lint, CI run, APK build/sign/install,
or Android-device comparison was performed while authoring it. Do not
publish or push merely to start a speculative build. The private signing
identity and device access must be provided through the intended workflow;
do not repurpose credentials or replace a previously installed signature.

## Entry conditions and source snapshot

- Freeze a chosen revision, record its full `git rev-parse HEAD`, `git status
  --porcelain`, patch list, and the exact source tree used for every command.
- Check `git diff --check` and the final baseline diff. A clean worktree
  alone is not a compilation or device result.
- Check a JDK **21**, Gradle wrapper **9.5.0**, AGP **9.2.1**, Kotlin **2.3.21**,
  Android compile/target **SDK 37**, min SDK **33**, and arm64-v8a. These
  values are read from this repository, not an assertion that the local
  runner has installed them.
- Provision the pinned Sudachi core dictionary through the project's
  `prepareSudachiDictionary` task, which depends on a CloudFront endpoint.
  A network restriction is a **build-environment blocker**, not a source
  test failure. Do not invent/cache an unrelated dictionary to get green.

## A–K in one consolidated run

| Gate | Check | Exit criteria / required evidence |
| --- | --- | --- |
| **A** | Immutable revision and environment | Full commit SHA, clean/diff state, JDK/Gradle/AGP/SDK identities recorded |
| **B** | Source static contracts | Original 6.5.3 four-DEX shader/layer/matrix/Canvas/Paint caller notes retained (E11/E14/E43/E45/E50/E53); no unverified native `Q` Paint/alpha inference |
| **C** | Offline trace/parser and IPC contracts | `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -v`, including E18–E56 joining, schema/actual Kotlin producer, source-count, ordinary/wrapped and incomplete-field cases, and K's rootless paint-owner call sites; exit code/report saved |
| **D** | Android unit tests | `./gradlew --no-daemon --max-workers=2 :app:testDebugUnitTest` and XML report; all E–I cases, including unexecuted I-49–I-71 source contracts, must be discovered |
| **E** | Android static lint | `./gradlew --no-daemon --max-workers=2 :app:lintDebug :app:lintRelease`, reports retained, no failure waived without cause |
| **F** | Same-source artifact builds | `./gradlew --no-daemon --max-workers=2 :app:assembleDebug :app:assembleRelease` with pinned revision/run metadata; inspect both outputs, not hypothetical paths |
| **G** | Provider release ABI | `python3 scripts/verify_official_provider_abi.py <actual-release-apk>`; record tool version and exit status |
| **H** | Signing and artifact integrity | Validate APK ZIP entries, SHA-256, `apksigner verify --verbose --print-certs`; same intended repeatable certificate as the app already installed; an ephemeral debug key is *not* silently updatable |
| **I** | Device/host identity | Record the exact patched Apple Music 6.5.3 APK, NPatch settings, device/build/version, installed module hash and selected artifact hash; confirm DEBUG diagnostic transport before interpreting empty logs |
| **J** | Reproduction plus before/after frames | One Apple-process lifetime, same capture/build/sample group; `--require-both` must find complete ordinary **and** wrapped samples within that build; masked glyph/reading geometry, active/idle fades, seek, scroll/holder reuse; compare paired pixel frames with privacy-safe trace only |
| **K** | Release decision | State pass/fail/blocked per gate and explicitly separate source fixes from device verification. No ‘fixed’ or fps/alpha claim based only on candidate counters |

If a command fails, save its exact command line, status and redacted report
then stop that gate; do not assume later gates passed. Any changed code
after a failure invalidates the selected revision and demands a **new full
consolidated gate**, not a partial green result patched together from runs.

## CI/version and signature pitfalls from the current repository

1. `.github/workflows/android-release.yml` now explicitly requests
   `platforms;android-37` to match `app/build.gradle.kts`'s `compileSdk=37`;
   `build-tools;34.0.0` remains pinned for the workflow's APK signature
   commands. The SDK 37 hosted download has **not** been exercised; an
   unavailable SDK/channel must be reported as environment setup, not a
   Kotlin bug. Do not assume static alignment means CI succeeded.
2. The release job's **first version gate** skips non-PR non-main stable
   development branches. Historically, even `workflow_dispatch` on a `fix/`
   ref appeared green without running unit tests or APK builds. The
   2026-11-30 source continuation adds a separately guarded, read-only
   `diagnostic` job for manual **non-main** refs; main/PR runs still use
   the existing release job. This change has not yet run on GitHub.
   Verify the actual selected job and test XML; a diagnostic APK carries
   only the runner's temporary debug key and is not a drop-in update.
3. Repeatable personal-update signing exists only for eligible same-repo
   PR jobs when `HLE_SIGNING_BUNDLE` is available and validated. Without it,
   the workflow publishes a **temporary not-updatable debug APK**. Do not
   mistake an unsigned/ephemeral build for a drop-in replacement.
4. The GitHub workflow now invokes the same `scripts/tests/test_*.py`
   offline suite before its Android tests/lint/build on eligible jobs.
   Its execution has **not** been observed here. Gate C must still be
   recorded within the selected same-revision A–K evidence bundle;
   `skip=true` performs neither Python nor Android verification.
5. A source-only Kotlin unit test is not a platform-backed Android drawing
   test. In particular, the `Canvas.saveLayer` Paint assumption, shader
   stops/alpha, and same-frame clipping require the actual patched host.
6. E-43/E-45/E-50/E-53's original four-DEX audits found native direct
   gradient, Canvas saveLayer/drawRect/restore, mask Paint initialization,
   xfer mode and shader installation, without direct local-matrix/Canvas
   transforms or Paint.setAlpha calls from the audited host/mask classes.
   An inherited Canvas, indirect call or framework Paint mutation can still
   affect actual pixels. The static absence is **not** a device pass.

## Capture requirements and interpretations

- E-28 numbers five host-mask stages with one **posted callback capture**;
  missing/duplicate/contradictory stages must remain `comparable=0`.
- E-47 additionally rejects a nominal five-stage callback if any expected
  sanitized numeric field is absent. Check all stage payloads before using
  E-44's strict same-build cohort gate.
- E-40 labels E-7's sanitized numeric `probeClass` as `probe=ordinary`
  (0) or `probe=wrapped` (1). Capture **both** classes before claiming
  coverage of both the one-line and wrapped/multirow source cases. E-44's
  optional strict correlator flag requires a fully comparable sample in
  **each class for the same numeric build**; it does not validate images.
- E-18's trace parser cannot authenticate process boundaries in a text file.
  Clear/redact between process lifetimes and document the source process.
- E-4 ink-edge cells, E-8 immutable drift, E-10 dirty/mismatch, E-12 alpha
  overlap and E-29 incomplete-state signals are **candidates** until paired
  with a same-build, same-callback frame.
- The original video has only a qualitative before-reference: the
  unmodified captured pixel distributions cannot be treated as a calibrated
  display measure for a new build.
- I-2/I-3 additionally require an actual SystemUI island lifecycle pass:
  repeatedly attach/retire small and large media islands, rotate through
  artwork and return to the prior app, then compare bounded memory/bitmap
  retention and post-GC frame time against the pinned baseline. The new
  weak-owner reflection tests are structural, not evidence of reclaimed
  MIUI Views or smooth cache-miss rendering. Record environment/process
  identity; don't equate a single `dumpsys meminfo` fluctuation with proof.
- I-4 checks the separate shared notification/island background renderer
  pool under a plugin-loader recycle and artwork refresh. Distinguish
  ordinary cached-artwork hits from the first Monet palette resolution
  after GC; confirm that a retired classloader does not stay reachable
  solely through this pool, without inferring GPU/native bitmap lifetime
  from a Kotlin field-inspection test.
- I-5 checks native notification album-cover container/image replacement,
  detach/reattach, circle and rotating-circle transitions, and full
  restore-to-stock outlines. Compare live versus retired View reachability
  after collection; its structural JVM test cannot establish transitive
  host `ViewOutlineProvider` closures or actual GC behavior.
- I-6 checks a recycled notification plugin ClassLoader under repeated
  cover callbacks and reloads. Track the first NativeApi reflection
  resolution after GC, its UI-thread frame duration and failure/null
  behavior; a weak-value field test alone is not memory proof.
- I-7 checks expanded island album-cover circle/rotation/hidden and
  native-restoration branches with both live and initially detached
  album containers. In particular, an already-detached native album
  must not be held by a still-attached player's visibility guard; when
  the album reattaches, hiding source/device controls must resume.
- I-8 checks a native island icon's gradient state during fake/real
  transitions, image detach/reattach and layout pre-draw observer swaps.
  Verify that original icon geometry, text shadows and embedded-artwork
  recovery remain correct, and that stale observer listeners do not
  hold a retired native image after GC.
- I-9 checks fake expanded background transitions with no latest
  rendered presentation, a missing extension background View, and a
  legitimately null original native background. Those cases must leave
  the native fake artwork intact or restore the true original; do not
  use a previously recycled module bitmap as the native fallback.
- I-10 measures ambient native-music background and notification card
  theme reflection cache hits/misses after GC. Check that theme apply/
  restore and normal ambient binding continue working across loader
  replacement and that no repeated creation logging happens on hits.
- I-11 checks native AOD and optional AOD plugin reflection recreation
  after GC and hot reload, including absence of duplicate installed
  hooks. Separately confirm that captured DozeServiceHost still accepts
  frame ticks across actual host/plugin lifecycle; this Doze cache has
  **not** been converted to weak values and is an open leak/lifecycle
  review target.
- I-12 checks expanded island light-theme apply/reapply/restore with a
  live owner and retired/replaced expanded children. Confirm original
  native background and mini-bar tint restoration as well as old-owner
  reclamation; a weak-value reflection test is not proof of GC.
- I-13 checks expanded background binder target replacement, native
  restore and worker completion after target retirement. Confirm that
  stale asynchronous bitmaps are still recycled and live expanded
  Views keep their background and mini-bar tint until explicit restore,
  without retaining obsolete holders after collection.
- I-14 checks notification background style toggled off immediately
  before a new native `bindMediaData`. Confirm old custom artwork/tints
  restore **before** the native new-song bind, never afterward; native
  painting remains the final writer even if pre-bind recovery throws.
- I-15 checks expanded native owner reuse with a different expanded
  child and/or mini bar: light-theme reapply must follow the current
  child, original tint snapshots must not cross into the replacement,
  old attach listeners must be removed, and dark-theme restoration
  must never invoke `updateBackgroundBg` for a detached stale child.
  Trigger **only** the native background-update callback after the child
  swap (before any binder-theme refresh) to verify immediate reapply.
- I-16 stresses fake transition background View replacement under the
  same transition root, repeated album bitmap churn, and genuine fake
  root GC. Confirm old native occluders/bounds recover, no module
  bitmap is recycled while visible, lease release is exactly once on
  explicit restore/GC/shutdown, and root cycles no longer prevent
  reclamation. Inject or simulate a failing host background setter:
  leave the displayed bitmap leased until a safe successful restore.
- I-17 injects renderer source bitmap, drawable paint, bounds-restore,
  cache-copy read and cache-copy write failures. Confirm original
  Drawable bounds and bitmap recycle counts; a cache-only failure must
  still deliver the rendered image and not poison an LruCache entry.
  Measure real GPU memory and native temporary-bitmap behavior.
- I-18 exercises each of the five notification background rendering
  styles under intermediate Bitmap allocation/shader/draw/GPU failure,
  including hardware image wrapping and RenderNode recording failure.
  Compare pixel parity for successful runs, verify alias-safe recycle
  counts and no leaked ImageReader/RenderNode/HardwareRenderer handles.
- I-19 forces the expanded live-render to fake-transition presentation
  copy to fail/null during a new song. The live expanded background
  must still render, `renderPending` must clear, the old song's latest
  fake presentation must retire (while already active fake leases stay
  safe), and stale worker results must recycle both bitmap variants.
- I-20 forces artwork A to remain custom-painted while B render fails
  on notification and expanded cards, then repeats B's native bind.
  Ensure B can retry, pending duplicates do not flood the executor,
  committed A never masquerades as B, host-reused Icon instances with
  `isArtWorkUpdate=true` invalidate the prior committed match, and
  classloader/renderer/rejected-executor failures clear pending state.
  Also bind A again while B is still pending and ensure B's stale
  callback is invalidated before it can overwrite the reverted A.
- I-21 reuses one notification media controller with a replacement
  holder, changed `mediaBg` and/or changed SeekBar but the same song,
  Icon and style. Ensure request generation invalidates stale worker
  callbacks, new View painting is not skipped, old SeekBar native
  tints/filters recover, and native pre-painted art is not overwritten
  by old custom restoration. Repeat with a fresh native drawable on the
  *same* mediaBg, with null media data, and both active/settled
  transition drawables, including after delayed crossfade settlement.
- I-22 detaches a notification media background ImageView and an
  expanded island background View while their workers are rendering,
  without reattaching the old Views. Confirm result callbacks execute
  on the main handler, release stale rendered/fake-presentation Bitmap
  allocations and reset pending state rather than waiting forever for
  an obsolete View attach. Then rebind/re-attach with the identical
  artwork token and confirm rendering can resume normally. Test
  zero-size layout retry only after actual attachment/measurement.
- I-23 injects one throwing native background/SeekBar setter during
  multi-card shutdown while other media Views are still active.
  Confirm the other Views and SeekBars are independently restored,
  expanded fake-state failure does not free any still-visible bitmap
  lease, and a failed notification inactive preference refresh still
  invokes native refresh and retains ownership of a displayed custom
  Drawable if native repaint also fails.
- I-24 injects a throwing notification ImageView `setImageDrawable`
  before and just after it installs a new BitmapDrawable or
  TransitionDrawable; also throw in title/icon/SeekBar foreground
  setters. Confirm `renderPending` clears, retries are permitted,
  generated bitmaps are recycled only when not in use by a displayed
  drawable, and native restoration still recognizes a partially
  installed module image. Repeat during song change and a stale
  generation callback to ensure current state is not reset.
- I-25 injects expanded target `prepareCustomBackground`, View
  `setBackground`, foreground/mini-bar tint and fake latest-presentation
  failures. Confirm pending resets, unpainted live Bitmaps are recycled,
  already visible fixed-viewport/transition Bitmaps remain alive,
  previous target references roll back if native installation fails,
  and fake presentation copies are released only when not handed to
  latest presentation/active leases. Also trigger a synchronous native
  rebind from a setter to ensure old render metadata cannot replace
  the newer target generation.
- I-26 injects a throwing notification native image restore setter,
  then separately scale-type, padding, outline and invalidate setters.
  Confirm subsequent native geometry properties are still attempted,
  the first error is reported, and an already host-native-repainted
  ImageView is **not** modified by late module recovery.
- I-27 stresses native DozeServiceHost constructor captures with two
  successive Host instances for the same ClassLoader, weak-host GC,
  plugin reload snapshot/restore, and exact-loader vs fallback frame
  tick lookup. With loader A installed but no captured Host, and loader
  B having a live Host, an explicit A tick must **not** invoke B's
  API; an unrelated plugin-only loader P or unspecified-loader tick
  **may** use B. Verify no older Host keeps
  the newest API alive by
  accident, retired plugin ClassLoaders can collect, the newest live
  Host remains tickable across forced GC, and visible AOD lyric frame
  updates do not regress after module hot reload.
- I-28 forces an AOD action View visibility setter to throw while
  `bindMediaData` or `detach` is restoring previous module hidden
  actions. Verify other action Views still receive their original
  visibilities, old ownership does not leak into a new holder, and
  native `chain.proceed()` still executes exactly once. Separately
  inject an overlay-removal exception before native detach and verify
  the host's detach callback still executes normally.
- I-29 injects independent AOD overlay lifetime disposal, pre-draw
  listener, WakeLock release, native player-height restore and parent
  `removeView` failures during lock-screen/plugin detach and global
  release. Verify every later independent cleanup gets an attempt,
  callbacks remain retired, no WakeLock is left held after a peer
  failure, and one broken overlay does not skip Doze cache/poll cleanup.
  If `removeView` fails and the root stays parented, record the
  unresolved overlay rather than treating it as successfully removed.
- I-30 injects theme restore failures in one of several notification
  media controllers, native ambient animation pause failures and a
  failing background/material sibling release. Verify every remaining
  controller still gets theme restoration, every flow View receives a
  detach attempt, caches retire, the screen-off keepalive is canceled,
  and hot reload can recreate the native descriptors. A failed host
  `removeView` must not be reported as detached by the module state.
- I-31 cancel a notification Ambient Flow fade after the module has
  cleared active state, then detach the controller and independently
  test rebind during fade. Verify the pending View is still stopped and
  removed exactly once, no second native flow View overlaps an attached
  failed-removal View, and a stale completion cannot clear the newer
  lease. Repeat with throwing wake-lock acquisition, native pause,
  parent removal and animator startup. Correlate native frame activity
  after removal; cleanup attempts alone do not prove frame-loop stop.
- I-32 inject notification media native View-removal, background-state
  release and reflective theme-restore exceptions *before* the
  controller's `detach` callback in both enabled/disabled states.
  Verify `chain.proceed()` executes once, native exceptions still
  propagate unchanged, and no module logger failure masks the result.
  Repeat BIND with a failing background-restore setter and logger.
- I-33 synchronously create a replacement AOD overlay while disposing
  the previous lock-screen or classic plugin overlay (height restore,
  observer removal or `ViewGroup.removeView` callback). Verify the old
  remover never clears the new `state.overlay` and the replacement is
  still cleaned on its own detach. Record the actual parent state.
- I-34 throw from native SeekBar `Paint`/`Drawable.colorFilter`
  modification during the optional notification media recolor hook.
  Verify repeated frames still reach the original native draw once
  each, native exceptions preserve their semantics, and the module
  emits at most one failure report per weakly tracked native owner.
  Confirm repeated optional setter attempts are at least two seconds
  apart after failure, and a transient setter error eventually retries.
- I-35 force GC during an active short-island and separated lyric morph
  while the native View remains attached, confirming animations still
  finish smoothly through View-owned callbacks. Then detach before
  initial pre-draw, force GC after the host is unreachable and confirm
  the weak registry cannot retain the old native View/loader tree.
  Repeated transition replacements must not remove newer map entries.
- I-36 detach the short-island lyric View between transition binding
  and first pre-draw, then wait for the main-Handler watchdog. Inject
  exceptions from animator cancellation, registered observer removal
  and diagnostic logging. Confirm both View slots' own callbacks are
  released independently, lyric content resumes, and a reentrant new
  transition's callbacks remain intact through old finish.
- I-37 repeat I-36 fault injection for split/full-island separated
  lyric morphs, including `finishRequestedWhileApplying`, both left/
  right native View callbacks, observer registration changes, and
  reentrant replacement. Confirm both registry entries retire only
  their own transition and both split slots resume native content.
- I-38 spin an island album cover, then detach its native ImageView and
  force GC while observing animator callbacks and old View reachability.
  Inject an exception from `ValueAnimator.cancel` or native
  `rotation` reset for one of multiple covers; verify independent
  listener cleanup, no perpetual orphaned animation, and unchanged
  20-second/360-degree visible rotation behavior after reattach.
- I-39 repeat the weak-rotation/GC and cancel-failure injection on
  notification media-card ImageViews. Compare the original 20-second
  360-degree ObjectAnimator behavior with the new ValueAnimator-driven
  rotation at pause/resume, nonresetting window detach and full cleanup;
  confirm smooth pixels, no stale target retention and independent
  resource releases for multiple media holders.
- I-40 replace the dynamic-island plugin ClassLoader while keeping an
  expanded media background API instance otherwise reachable. Force
  GC and verify old loader collectability, then exercise native
  expanded-background material fallback, glass theme and mini-bar
  lookup after descriptor cache recreation. Record reflection
  rebuilding overhead separately from stable warmed calls.
- I-41 inject exceptions from one expanded-media binder's reflective
  theme restoration, element reset or custom Flow disposal while at
  least one other binder and material View are active. Verify the later
  binders and individual cache clears all receive attempts and worker
  shutdown still occurs. Reproduce a failed dispatch separately: do
  not run native View removal on a background thread to fake success;
  report the undelivered cleanup as a blocker to device completion.
- I-42 trigger a background-thread expanded-media release while native
  backgrounds and fake-transition bitmaps are live; inject a throwing
  View setter and diagnostic logger, then bind a new state and trigger
  a second overlapping release before the first main cleanup runs.
  Assert no old real target generation restores over the replacement,
  no old fake transition overwrites the newer displayed drawable and
  no new presentation bitmap is recycled by global lease teardown.
  Force GC after the final drain to measure whether stale weak lease
  tokens are retained until the next bounded cleanup opportunity.
- I-43 repeat off-main notification media background shutdown with at
  least two cards and two colored SeekBars. Inject one failing native
  setter and a synchronous reentrant bind from another setter. Confirm
  all remaining restorations receive attempts on main, fresh binds
  capture genuine native original tints, and no detached/stale media
  payload is replayed. Check hot-reload loader registration survives
  old queued cleanup, while the progress draw path never runs the
  entire teardown synchronously; an intentional reentrant bind skip
  requires a later genuine host bind to restore module styling.
- I-44 fail one notification cover layout reload and one cover style
  native restore, including a throwing error logger. Verify later
  layout/cover controllers, media rotation cancellation, weak View
  caches and native API cache all receive their cleanup attempts;
  verify the native-layout recursion ThreadLocal is reset.
- I-45 inject a bitmap cache eviction/recycle failure in one renderer
  while at least one other loader-backed renderer is live. Verify
  bitmap and profile caches are independently evicted per renderer,
  subsequent renderers are closed and no live copied bitmap is
  recycled early. Collect actual cache/GC evidence; callback failure
  may leave the specific native allocation unrecycled.
- I-46 force one gradient native layout/visibility setter to throw
  during multi-cover release. Confirm other gradient covers and album
  holders still restore, then retry the failed cover while its View
  still strongly owns the attach-listener state. The pre-draw observer
  must be quiet while the failed state remains recoverable. Confirm
  terminal cleanup attempts embedded cover/cache retirement and the
  hot-reload coordinator reports the aggregated rollback failure.
- I-47 inject release callback failures for explicit, queued-GC and
  bulk weak-lease teardown. Confirm every queued/snapshotted token is
  attempted once, later tokens still decrement their presentation
  reference counts and queued/bulk cleanup reports an aggregate only
  after all available tokens are attempted. An explicit single-token
  release propagates its own callback failure directly. An owner
  already removed from the token set
  must not release twice even after its weak reference is enqueued.
- I-49 in an isolated rootless SystemUI test, inject a reflective wave
  color write that succeeds for the first static field then throws on
  the second. Confirm override restoration ownership was recorded before
  either write, native original colors are still available, a later
  rollback retries both fields, and the real Lottie callbacks repaint.
  Independently inject listener unregister, one Lottie invalidate and
  worker shutdown failures; the subsequent cleanup attempts must still
  run and report uncertainty. Off-main terminal reload must be rejected
  before Handler cancellation can erase its own UI restoration.
- I-50 fail a small embedded cover `FrameLayout.removeView` before and
  after actual detachment, then retry the same owner. Assert no bitmap
  recycling while the child remains attached (including reparenting to
  an unexpected native parent). Repeat with big background restore
  failure and with main bitmap recycled but one transition texture
  release throwing: pending large Drawable must not be reinstalled or
  treated as current by a matching fingerprint. Verify unrelated owners,
  source visibility records and buffering-grace timer still get release
  opportunities, and untransferred artwork from a failed host switch is
  disposed. Reenter with a new big owner during small removal; the new
  owner must survive the old retirement batch.
- I-51 make the first of several embedded small/big and progress glow
  Views throw from native `invalidate()`, while one callback mutates the
  weak owner registry. Verify sibling Views still receive attempts and
  no concurrent-modification failure skips the other registry. A broken
  playback grace-expiry invalidate or error logger must not crash its
  Handler callback; progress glow terminal cleanup must instead report
  an aggregate failure after trying all retired Views.
- I-52 inject a new big cover native background setter throwing both
  **before** and **after** assigning the Drawable. Confirm `BigState`,
  original background, source identity and owned main bitmap remain
  recoverable; no eager recycle can blank a still-attached Drawable.
  Repeat with an original-background getter/Drawable constructor error
  (only untransferred artwork may be recycled), and with a reentrant
  same-source retirement from inside the native setter. Check the
  `installationInProgress`/`retirementPending` handshake prevents early
  recycle, leaves a retryable state, and never holds the map monitor
  across native assignment. Repeat cross-thread only as a controlled
  fault-injection case, not as a normal UI-thread assumption.
- I-53 inject a small cover `FrameLayout.addView` that throws before
  insertion and after the native child is actually attached. Confirm the
  pre-registered weak `SmallState` tracks either outcome, no incoming
  Bitmap is transferred until the actual parent matches, and later
  restoration can remove an attached orphan. Reenter `restoreForSource`
  during addView: terminal retry must retain the child while the native
  add is in flight; a **later cleanup/retry** must detach and release
  only after installation is over. Check original playback artwork and
  no duplicate blank children.
- I-54 reuse the **same** small frame and big background target with a
  different native source ImageView, while the old source remains alive.
  Confirm old original visibility is restored and new source is hidden.
  With two active owners of one source, neither wrongly unmasks it.
  Fail `cover.release` *after* small detach/big background restoration:
  the retained cleanup-only state must not keep a now-uncovered native
  icon invisible. During active-source hide setter, synchronously retire
  its cover and verify the final reconciliation restores the icon.
  Native parent/background getter failures must conservatively retain
  ownership uncertainty. Measure the extra weak-registry scan/paint cost
  during rapid song changes and animation frames before any FPS claim.
- I-56 concurrently initialize the same module's island-wave hooks from
  more than one plugin ClassLoader; verify exactly one bridge song-change
  listener is registered and a throwing `addSongChangedListener` does not
  leave a ghost installed flag. Inject a failing listener removal and
  repeat cleanup to confirm retry ownership remains. Make the mode
  watchdog's `Handler.postDelayed` return false and separately throw:
  `watchdogScheduled` must reset, initial hook registration must not
  propagate logger/post exceptions, and the next eligible event must
  schedule the unchanged 1-second / window-limited check. Race an
  off-main arm with main-thread hot-reload callback cancellation; no
  old-generation Runnable or song-change callback may fetch media or
  repaint native wave colors after retirement. Preserve song-change
  retry timing and avoid a duplicate callback per media event.
- I-58 inject an embedded native album `Drawable` whose `getBounds`
  throws before temporary bitmap allocation, whose `draw` fails after
  its bounds change, and whose `setBounds` refuses the final restoration
  even when the rendered bitmap was valid. Confirm no sample is handed
  to the embedded cover unless the source was restored. Exercise a
  throwing bitmap recycle and failing diagnostic logger without letting
  those secondary exceptions mask the original null-fallback. Compare
  subsequent source icon bounds and bitmap allocation/release after
  repeated song changes; a persistently rejecting OEM bounds setter
  cannot be forcefully repaired by this code.
- I-59 repeat native getter/setter/draw failure injection through the
  *delayed island cover-cache capture* path rather than only the
  embedded-cover path. Include a drawable whose drawing succeeds but
  produces zero sampled visible ink: its newly allocated Bitmap must
  be discarded, while a source `BitmapDrawable` is never recycled by
  the capture helper. Reinspect original bounds, cached image and
  later song requests after each failure.
- I-60 inject native `Drawable.setBounds` restore failure while
  resolving island-capsule background color and an independently
  throwing 32×32 Bitmap recycle. Confirm both restoration and release
  were attempted, no scalar color is accepted after failed cleanup,
  and later theme-color fallback remains valid. Verify ordinary
  successful sampling **also** releases every temporary bitmap; this
  differs from owned artwork transfer in I-58/I-59.
- I-61 hot-reload the SystemUI/NPatch island background ClassLoader
  while native background classes retain their prior fully qualified
  names. The cached private `drawable` Field must be resolved from
  each **actual** Class; a Field from the retired loader must never
  be used against a new host instance. After GC compare weak Class/
  Field reclamation, fresh lookup cost, background fallback and
  gradient-paint frames, without inferring native unload from JVM
  reflection structure alone.
- I-62 force a native artwork-cache write to throw **before** the
  Bitmap is stored and separately after the exact Bitmap was stored
  during trim/maintenance. Only the unaccepted owned sample may be
  recycled; a cache-owned sample must remain readable. Inject DEBUG
  logging, artwork-observer post, request-completion and bitmap recycle
  failures independently; verify notification is still attempted after
  logging errors and later retry callbacks remain valid after rejection.
  Include borrowed source BitmapDrawable artwork, rapid song switching,
  cache entry eviction and main-Handler rejection. Do not infer these
  properties merely from a Boolean source policy test.
- I-63 replace an existing small embedded child bitmap and an existing
  big embedded Drawable bitmap while forcing the *old* bitmap recycle
  to throw before new assignment. The unadopted new sample should be
  released. Repeat with an exception from native `invalidate` or big
  transition-cache disposal **after** new assignment: the still-live
  cover must retain the incoming bitmap for later retirement. Exercise
  an adoption-check failure and a second recycle exception, preserving
  the original failure rather than recycling an uncertain owner. Capture
  visible frames, source-visibility restoration and retry lifecycle.
- I-64 feed island native-cover visibility checks with hardware-backed
  Bitmap objects that reject direct `getPixel`, then inject a failing
  `Bitmap.copy`, copied-bitmap pixel read and recycle. The fallback may
  allocate **one copy maximum**, must never recurse into repeated
  copies, and must return a Boolean without crashing the native island
  callback. Verify original 4×4 alpha sample coordinates, zero-copy
  normal behavior, actual artwork continuity and UI frame time.
- I-65 force native artwork cache maintenance to throw immediately
  after a successful map insertion, then schedule a second consumer
  that acquires the Bitmap and replaces/evicts the map entry before
  the exception handler reacquires `artworkLock`. The inserted receipt
  must prevent a recycle even when the current entry differs. Inject
  an ownership-probe exception separately; prefer uncertain retention
  over recycling a potentially displayed bitmap. Verify independent
  pre-insertion rejection still disposes a truly unaccepted owned
  sample, and compare transient memory pressure/GC without inventing
  successful device results from source-only policy tests.
- I-67 inject a native background `Drawable.getBounds()` failure at
  the **start** of color sampling, before any 32×32 allocation. The
  private-drawable failure should yield null and permit the next
  native background/solid-color fallback, not crash island geometry.
  Also mutate the source bounds during native draw and confirm the
  sample-cache size signature uses the original copied bounds.
- I-68 make a delayed native artwork capture's metadata, Drawable
  getter and weak-key registry lookup throw before publication. The
  SystemUI Handler must retain control, log only best effort and leave
  the request eligible for its next queued retry. A throwing logger
  must not escape, and stale-generation callbacks must not run or
  report failures. Verify the original delayed cadence, source weak
  lifetime and post-failure cache result on the device.
- I-69 make each native `View.postDelayed` reject with `false` and
  independently throw during the one request's delay loop. Even after
  an earlier error, all later configured delays must still be
  attempted; no false return counts as accepted. A throwing DEBUG
  diagnostic or warning logger must be contained. Repeat with a
  detached/reattached host and a new artwork event, and verify no
  stale token, duplicate completion, leaked View owner or UI stall.
- I-70 during real/fake island artwork binding, inject failures from
  `ImageView.drawable`, non-bitmap intrinsic size and BitmapDrawable
  pixel/bitmap getters. Cache recovery must remain reachable for a
  matching current song, while a valid native image must never be
  overwritten merely because a diagnostic or unrelated callback failed.
  Compare source visibility, album identity, and frame continuity.
- I-71 during the next current-song cached-artwork lookup, make the
  MediaSession token query throw. Then separately make native
  `ImageView.setImageBitmap` throw before and after adopting the
  **borrowed** cached Bitmap. Continue the island bind without
  recycling it. A DEBUG diagnostic failure after setter success
  must not change the result or skip remaining native geometry.
  Since the source helper reports exceptional lookup/setter as false,
  use external device fault injection or independently enabled
  sanitized diagnostics to distinguish that from a normal cache miss;
  a silent false alone is not a success or reason to skip retries.
- Fix the Apple-native mask/shader only after the A–K trace plus image
  shows it is the cause; avoid modifying the opaque host with an unverified
  conjecture.

## E-33: rootless DEBUG capture recipe (future gate only)

The inspected transport sends an allowlisted `safe_trace` broadcast from
the patched Apple process into the separate Enhanced application's exported
`AppleUiTraceReceiver`. For Android SDK 34+, the receiver requires Apple's
actual sender UID and a byte-for-byte canonical sanitized payload. It then
calls `LogManager.i("AppleUiTrace", "[HLE_UX_TRACE] ...")`; this goes to
Android logcat **and** the application's bounded debug log file. The sender,
receiver and `LogManager.i` all require a **DEBUG** build. Therefore a
release-only install or a missing receiver is an *instrumentation blocker*.

At Gate I/J, with the explicitly selected DEBUG module and exact Apple
6.5.3 host installed, an operator may capture only that known tag:

```bash
adb shell pidof com.apple.android.music
adb logcat -v threadtime -s AppleUiTrace:I '*:S' > ONE_PROCESS_SAFE_TRACE.txt
```

Run the second command while starting the controlled reproduction, terminate
it when the target interval is complete, then re-check the host PID(s).
Preserve the exact capture window; retained logcat history or multiple
Apple processes can include older or parallel samples with reused
process-local E-28 capture counters. If the session cannot be isolated to
one Apple process lifetime, **discard it for comparability** and retry
without clearing unrelated device logs. Rootless NPatch does not grant
access to `/data/adb/lspd/log`; do not ask for root-only log paths.

Only the `AppleUiTrace` receiver tag is in scope. Do not use an unfiltered
system log, a full application private log, or a raw Xposed log as input to
the offline analyzer. Confirm the resulting file contains exclusively
bounded `[HLE_UX_TRACE]` numeric stages; remove device metadata/prefixes
if they unnecessarily identify the user (the parser accepts usual logcat
prefixes). Stop if song text, credentials or unknown free-text fields
appear. Then, within Gate C/J, run the same chosen source revision's

```bash
python3 scripts/audit_apple_mask_trace.py ONE_PROCESS_SAFE_TRACE.txt
python3 scripts/audit_apple_mask_trace.py ONE_PROCESS_SAFE_TRACE.txt --require-both
```

Inspect each `build=`, `sample=`, `probe=`, `missing=`, `duplicate=`,
`inconsistent=`, `comparable=` and `signals=` result. A zero CLI exit
status means **analysis executed**, not that every capture is comparable
or the visual defect is fixed. The optional `--require-both` call exits 1
unless one build has at least one completely comparable ordinary sample
and one completely comparable wrapped sample; `cohort_build=` totals are
content-free. The flag cannot establish that the input really came from
one process, nor that both cohorts occurred in the same frame. It must not
be used to bypass the device-frame checks. Cross-reference the device image/video
from the same build and capture, and retain only privacy-safe summaries
in the evidence bundle.

## E-58: interpret native mask candidates against real frames

These conclusions apply **only after** Gate I confirms the exact module,
Apple 6.5.3 host and one-process sanitized trace; Gate J still needs
real same-build images/video. The E-stage callback is posted after a draw
and is not a synchronized GPU pixel readback.

| Observed evidence | Justified interpretation | Next action |
| --- | --- | --- |
| Native upper/lower glyph split visible, `maskLayerActive=0` with `maskRectComplete=0` in the same-build E-10 callback window | The host was ineligible for its native saveLayer mask branch **at that callback**, not necessarily at the captured GPU frame | Inspect ancestor clipping, other text shading and frame/callback timing |
| `maskGeometryComplete=1`, `maskEdgeInkCells=0`, and the full E-4 mask Rect inventory matches | No eligible stored mask **Rect boundary** crossed the shaped single-line glyph bounds in that callback | Do not infer opaque pixels; inspect internal shader alpha, Canvas clips and other layers |
| `maskLineGeometryComplete=1` but shaped ink coverage is incomplete | Nominal Layout line rectangles were surveyed, not actual glyph ink | Treat a zero edge count as weaker geometry evidence; capture a shape-eligible sample |
| `compTranslucentPairs>0` in a valid E-12 snapshot, with visible edge overlap | Multiple drawable Rects have overlapping geometry and nonopaque stored stops somewhere; actual shader X/alpha at the affected pixels is unknown | Correlate with actual native frame and Paint/gradient state before proposing a fix |
| `maskRectDirty>0`, a required stage missing/inconsistent, or `missing_safe_stage_fields` | Cached state or capture provenance is incomplete; no comparable GPU conclusion follows | Reproduce and collect a fresh, bounded process-isolated trace |
| Comparable ordinary and wrapped samples exist in one build but the original visible defect cannot be reproduced | Instrumentation/cohort coverage succeeded, **not** defect resolution | Record a blocked reproduction; do not close E or modify native shaders speculatively |

Only a repeatable frame-level comparison that isolates the actual
interfering layer can justify changing the opaque host mask behavior.
Count-based candidates, direct DEX callsites and absence of a reproduced
defect are individually insufficient.

## I-73: identical-title album-art transitions (future gate only)

The I-73 source guard adds the MediaSession artwork `cacheKey` to each
island view's cached identity, alongside its normalized title check.
Exercise A→B song transitions with identical display titles but differing
MediaSession IDs, artists and durations; force an empty native image on
the reused real and fake island Views and check that stale identities
cannot install B's cache onto A's view. Separately verify that a stable
track can still recover its missing native art. A provider that reuses an
ID for distinct songs, a changing ID while an otherwise unchanged track
plays, and a lyric-line-title mutation require separate notes. Pure
identity tests were authored but **not executed**; device timing and
actual album-art appearance are not yet verified.

## I-74: real/fake island identity disagreement (future gate only)

During a rapid A→B track update and simultaneous fake/real transition,
check the `island_fix_icon` and `island_small_icon` identity handoff in
both directions. If sibling identities differ by title, package or
complete media cache key, I-74 intentionally refuses to copy a guessed
identity onto a previously unbound target. A later actual View bind
should restore it without an old-cover flash. Verify no systematic
blank-cover regression when only one sibling is bound. The six new
identity-consensus JUnit tests are **not executed**, and native frame
timing has not been observed.

## I-75: malformed or unparcelable island extras (future gate only)

Check native/isolated test injection of missing, blank and throwing
`Bundle.getString("miui.pkg.name")` behavior after `getExtras` succeeds.
The media probe should return no `MediaIslandInfo` and avoid crashing
SystemUI or cancelling independent native rendering. A valid package
plus media PendingIntent must still be recognized. Five JVM tests are
**authored but not executed**; malformed real MIUI parcel behavior and
whether host hooks continue normally require the final device gate.

## I-76: DEBUG artwork diagnostic failures (future gate only)

In the same DEBUG build used to capture E-stage traces, inject failures
from `ImageView.drawable`, `BitmapDrawable.bitmap`, Bitmap dimensions,
View state and `HookLogger.d` while the real/fake island applies its
album style. I-76 should preserve capture scheduling, rotation detach
and gradient/circle application without crashing the SystemUI hook.
Check that successful logs still deduplicate and warning failures do
not escape. The five new JVM tests are **unexecuted** and cannot prove
actual host behavior until A–K.

## I-77: optional expanded palette handoff failure (future gate only)

While `SetIconHook` finishes the native icon call, inject throwing
native drawable getters, `constantState` reads, icon-color sampler and
palette executor scheduling failures. Confirm they do not prevent the
island's own art capture, geometry, rotation or gradient style from
proceeding. A working palette callback should still see the original
unmodified Drawable before the album style transforms the icon. Six
Kotlin JUnit checks are **unexecuted**, and actual rootless SystemUI
fault isolation is pending device capture.

## I-78: native SetIconHook DEBUG entry and exit logs (future gate only)

In addition to I-76's artwork details logger, force the pre-`applyStyle`
DEBUG entry log and the post-style DEBUG summary/gradient-state probe to
fail. Confirm successful native album styling is never skipped or
misreported as failed solely because those observations throw. The two
new source integration JUnit checks are **unexecuted** and do not
replace rootless host-frame verification.

## I-79: shared media Drawable sampling ownership (future gate only)

Fault-inject source Drawable `bounds` getter/setter, Canvas draw,
Bitmap.createBitmap and Bitmap.recycle on the shared
`MediaArtworkSampler.sample(drawable)` codepath. A bounds getter fault
must occur before allocation; allocation failure must leave source
bounds untouched; draw/restore failure must release the owned sample
without returning it. Successful captures must transfer a live bitmap
and restore the original native Drawable bounds. Six JVM tests are
**unexecuted**, and no actual native heap/visual outcomes have been
measured.

## I-80: async ambient palette sample transfer (future gate only)

Force an exception from DEBUG scheduling log after
`MediaArtworkSampler.sample` returns owned artwork, then separately
reject `colorExecutor.execute`, throw during palette extraction and
throw from its error logger. The pre-accepted sample must be disposed
by the submitting thread; a sample accepted into the executor must
be disposed once by that worker's `finally`, not by the submitter.
The optional palette may fail, but I-77 must allow native cover style
continuation. Six new JUnit checks are **unexecuted** and do not prove
live executor handoff/recycle timing.

## I-81: binder expanded palette and custom-flow worker ownership

Force stale binder/request conditions, throwing binder state access,
palette extraction, `MediaFlowArtwork.prepare`, warning logger,
pre-submit request setup and executor rejection for both
`scheduleCoverColors` and `scheduleCustomFlowColors`.
Worker-accepted input Bitmap must be disposed via `finally` before
or when UI work posts, and unaccepted samples by the submitter;
successful `MediaFlowArtwork` pixel-array textures must remain live.
Two new source integration tests are **unexecuted**, with I-80's pure
owned-sample tests providing the existing behavior policy coverage.

## I-82: music-wave transient sample acquisition retry

Force transient `MediaArtworkSampler.sample(bitmap)` null/throw and
fingerprint/getPixel faults with an unchanged native Bitmap token.
After a failed acquisition, the next song/artwork event for the same
input must retry rather than treating that input as handled. A failed
fingerprint must dispose its sample; successful sample+token recording
must preserve desired/pending/cache shortcuts and resulting native
wave colors. Six JVM checks are **unexecuted**; actual callback
frequency/animation continuity remains a device gate observation.

## I-83: music-wave rejected executor submission (future gate only)

After a successful sample/fingerprint, force `colorExecutor.execute`
to reject while the request still owns the current `pendingToken` and
`inputToken`. The rejected sample must be disposed, both markers
rearmed, and a later identical native Bitmap event must submit again.
Then force overlap where an earlier enqueue rejects after a new request
or input has been recorded: the rejection must **not** erase newer
state. Five new Kotlin JUnit checks are **unexecuted**; actual
wave/Lottie color synchronization awaits the single device gate.

The independent I-83 source reviewer also identified a conditional
concurrency caveat: request/token/input checks and their following
state clears are separate operations. The production path is expected
to serialize scheduling on the native/main callback, but A–K should
confirm actual thread ownership before treating an injected concurrent
rejection as fully protected. No device trace has established that
ownership yet.

## I-86: wave worker result post rejection (future gate only)

After successful worker palette extraction, inject a false/throw from
`mainHandler.post` *before* the UI result callback is accepted. The
worker should record only the failed request/cover/input identity;
the next main callback for the same native artwork should consume it,
reset the current pending/handled markers and retry. Verify a stale
failed result cannot clear newer song state, and cleanup invalidates
the mailbox. An accepted post subsequently cancelled by main-handler
cleanup is intentionally **not** classified as a posting rejection;
capture that separately. Nine new JUnit source/behavior tests are
**unexecuted**; no host-thread/scheduling/device observation exists.

## I-87: wave worker extraction/log/recycler fault containment

After a successfully queued wave job, inject failures from palette
extraction, its error logger and sample recycler. None may prevent the
worker from sending a nullable result through I-86's guarded main
handoff, which must release the matching pending token and re-arm input
on null. A stale request must release its sample without posting.
Six source-authored Kotlin JUnit checks are **unexecuted**; test this
against actual SystemUI Handler/Bitmap faults at the final A–K gate.

## I-88: shared scaled Bitmap config/conversion ownership

Force scaled Bitmap `config` access, ARGB_8888 `copy` and `recycle`
failure during `MediaArtworkSampler.sample(bitmap)` for a source larger
than 100×100 pixels. Successful accepted ARGB samples must transfer
without disposal; non-ARGB samples should copy once, discard the owned
scaled original and return the independent software copy. Getter/copy
faults must not lose the owned sample silently. The caller's original
input must remain live. Seven new JUnit checks are **unexecuted** and
real pixel quality/native ownership need device-frame validation.

## I-89: exceptional native Drawable bitmap and intrinsic getters

Inject faults in `BitmapDrawable.bitmap`, `Drawable.intrinsicWidth` and
`intrinsicHeight` during expanded ambient cover/texture sampling.
Bitmap fast-path getter failure should permit safe drawable raster
fallback; unusable dimensions should terminate before any sample
allocation. Healthy positive dimensions and bitmap sampling must stay
identical. Six source-authored JVM tests are **not executed**; device
native Drawable behavior and palette appearance are unverified.

## I-90: exceptional Bitmap liveness/size getter sampling

Fault-inject `Bitmap.isRecycled`, `width` and `height` getters at the
shared `MediaArtworkSampler.sample(bitmap)` entry, including a
BitmapDrawable fast path. Null/invalid/missing dimensions must prevent
allocation, and valid source dimensions must be read once for the
same bounded scaling. Original input Bitmap lifetime must remain
untouched. Six source-authored JVM tests are **unexecuted**;
native GPU-backed Bitmap getters/pixel fidelity need A–K device checks.

## I-92–I-93: accepted wave-result cancellation and pre-sample Bitmap metadata

- During a hot reload, compare accepted-but-removed UI result posts with
  cleanup's request invalidation and main-thread pending/input reset. Do
  not infer an active-lifetime cancellation from that retired path.
- Inject `Bitmap.generationId`, width and height getter failures before
  wave-color sampling: no main-thread escape, no claimed input token and
  no premature palette work; a later valid callback may schedule again.
- Check the exact valid input identity key and compatibility with
  I-83/I-86 same-input failure recovery. These checks remain unexecuted.

## I-94: wave artwork liveness ingress fault isolation

- Inject a throwing `Bitmap.isRecycled` getter in preferences refresh,
  render-side `onMediaArtworkUpdated`, MediaSession refresh and native
  fallback. None should escape before its existing replay/return/retry
  branch, and none should dispose caller-owned artwork.
- After one fault, a new healthy callback should be able to schedule
  the normal palette path. No live host proof is claimed yet.

## I-95: wave temporary sample disposal in reuse shortcuts

- Force an owned temporary Bitmap's recycle operation to throw in the
  desired-token, pending-token and LruCache-hit shortcuts. Verify the
  existing desired/cached colors still render and pending state is not
  replaced; track actual native Bitmap ownership separately.

## I-96: retired wave-object callback fence

- Simulate cover metadata callback arrival (a) after hot-reload teardown,
  and (b) before teardown but main-thread invocation after teardown.
  Neither may reinitialize the old generation's palette executor.
- Independently confirm the *new* module generation still initializes
  its own wave worker and watchdog; do not mistake the old instance's
  retired state for the new object's intended behavior.

## I-97: wave synchronous scheduling result and deferred retry

- On a new song with initially unavailable cover pixels/metadata, or
  a rejected color-worker submission, ensure the existing finite 2s/4s
  rechecks are scheduled when `allowDeferredRetry=true`.
- Existing desired, pending or palette-cache reuse must not schedule
  duplicate jobs or increase the retry count. Accepted work is not proof
  of later UI Handler delivery; test post failures separately under I-86.

## I-98: old pending A versus reused desired/cached palette B

- Arrange worker A in flight, then reselect an existing desired or
  LruCache palette B before A posts its UI result. Native colors must
  remain B after A arrives; verify an obsolete A callback cannot pass
  `colorRequest`/`pendingToken` ownership checks.
- Same-token pending B and no-pending cases must not spuriously advance
  generations, and new-work requests must keep their original logic.

## I-100: metadata-rejected artwork must not enter last-cover fallback

- During a lyric-song B switch, supply old MediaSession art A with
  mismatching title/artist; confirm renderer ingress rejects it without
  replacing the last accepted wave fallback. Trigger preference refresh
  before the 2s delayed recheck, confirming A cannot be reused via the
  renderer's weak-artwork fallback.
- Keep separate evidence of the native `SetLottieColorHook` fallback,
  which may obtain a different native Bitmap outside this ingress.
- Also check an A cover **accepted before** the transition to lyric B.
  Even without a new rejected-cover overwrite, `refresh()` may retain
  the old accepted weak reference until B supplies admissible media;
  determine whether song-change invalidation is needed from real host
  identity/timing evidence before changing fallback policy.
