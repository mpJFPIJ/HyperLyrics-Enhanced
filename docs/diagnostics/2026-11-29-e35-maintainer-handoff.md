# E-35 maintainer handoff — source audit ongoing, final gate pending

**Status as of 2026-11-29 (UTC):** The target's source work is **not
validated on the user's device**. The final A–K executable gate is still
deferred by agreement. Do not infer test success, fixed pixels, release
performance or safe native shader mutation from the commits listed below.

## Stable working context

- Repository: HyperLyrics Enhanced, branch
  `fix/e7-mask-cache-20261129`. This checkpoint follows E-34 commit
  `966adddf`; before E-11 the source checkpoint was E-10 `2e5f36ae`.
- App/host: Apple Music **6.5.3**, Galaxy Buddy3 **Android 16**,
  **rootless NPatch**. User chooses owner/maintainer-level design decisions.
- Original Apple APK SHA-256 (rechecked locally, read-only):
  `398631dfc1536cd47d22df180e66eabd6b2b4d7f3f33617c7313ea8b301f8878`.
- Original user video `1000034205.mp4` SHA-256 (rechecked locally):
  `d8657e170560520e7e57496b30f5e3dff6fb2156c5d92b620e48be6e0def2a7a`.
- Retained original ~130s reference crop `e130.xC6Io9/t02.png` depicts a
  native Japanese row with a dim upper and bright lower horizontal split.
  These are pre-change pixels. A gradient/clip is only a hypothesis, not
  a proven cause in a newly built APK.
- Never export lyric text, song IDs, native cache keys, original gradient
  coordinates/colors/stops or credentials through diagnostic IPC.

## Changes already represented in the branch

| Range | What is source-proven or added | What remains unverified |
| --- | --- | --- |
| E-1–E-3 | Ink-envelope spacing, fallback ownership, RecyclerView/native word identity and relayout/scroll invalidation fixes in Kotlin source | Actual source/reading clipping and holder reuse on Android 16 |
| E-4–E-6 | Wrapped-line mask geometry probes, native relayout origin/invalidations, shared Flex alpha and double-alpha avoidance | Platform drawing and fade behavior of patched Apple 6.5.3 |
| E-7–E-10 | Cache keys, immutable constructor geometry, mutable draw Rect and same-host mask lifecycle hypotheses | Native mask state at the user's problematic moment |
| E-11, E-14–E-15 | Read-only original four-DEX gradient writers, saveLayer `Q` Paint, color/stop animation provenance | Runtime Paint alpha/matrix and actual shader application |
| E-12–E-13, E-16, E-21 | Read-only shader/Rect overlap and true viewport-visible original mask edges; excludes unrendered P-only masks | Causal pixel alpha/white seam from native shader vs other layers |
| E-17, E-22–E-23 | Explicit sampling gaps, original-video brightness counts, RELEASE probe short-circuit and redundant View-tree suppression | DEBUG capture completeness and released-device impact |
| E-18–E-19, E-24–E-27, E-29, E-31–E-32 | Offline privacy-safe trace parser; fail closed on missing/duplicate/contradictory stage, cache/row mismatch, incomplete immutable coverage; fine-grained positive stored-state candidates and full positive Java capture range | A genuine single-process, same-build/callback rootless capture |
| E-20, E-30, E-33 | A–K toolchain/CI/signing preflight, runnable gate document and tag-filtered rootless log collection protocol | SDK37 provisioning, Sudachi download, signing identity, host/device access |
| E-25, E-28, E-34 | IPC schema drift tests, one shared posted callback capture ID for five mask stages, authenticated receiver source-wiring tests | All new authored tests; Android UID propagation on real NPatch |

E-11 through E-34 are **24 committed stages** relative to E-10. Their
reviewed source changes added **18 Kotlin `@Test` methods** and **25 Python
unittest methods** (including the offline schema contract). They were
authored but deliberately **not executed**, and the branch was clean at
this checkpoint. There was no push, PR, merge or GitHub workflow trigger.

## Decision constraints to retain

1. The original 6.5.3 native mask uses a `saveLayer`/DST_IN gradient path,
   but opaque default colors, mask layer eligibility and stop positions
   make Rect overlap alone insufficient evidence of actual clipping.
2. `comparable=1` in the offline analyzer means a *source-consistent* set
   of all five observed E stages sharing one E-28 callback capture in one
   process, not a GPU framebuffer or definitive mask diagnosis.
3. A stage with `compComplete=0`, `maskRectComplete=0`, missing sample or
   invalid counters is **inconclusive**; positive counts remain candidate
   signals only. Avoid designing a native mask/shader replacement before
   same-build visual evidence isolates it.
4. RELEASE builds do not emit rootless UI geometry IPC. The final capture
   must use an identifiable DEBUG variant while separately checking
   release-equivalent behavior and signature/updatability.
5. Gradle/Android SDK/JVM tests, standalone Python unittest, lint, CI,
   APK build/sign/install and device comparison belong to the **single
   final A–K gate**. Read-only source/DEX inspection and `git diff --check`
   have been allowed; these are not test passes.

## Fastest reliable resumption

1. Read `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md` for the
   detailed E chronology and exact proof/limitation statements.
2. Read `docs/diagnostics/2026-11-29-e30-final-ak-gate-runbook.md` for
   the one-shot validation sequence, including CI skip/SDK37/Sudachi and
   rootless log collection. Do not dispatch a stable-version development
   branch and mistake `skip=true` for a green build.
3. Reconfirm the HEAD revision, a clean source state and the availability
   of the exact installed/patched host and repeatable signing identity.
4. At the authorized gate, run **all** new/existing tests and build
   commands from the same pinned commit, then compare actual before/after
   pixels and E-stage traces in a single Apple process lifetime. If any
   gate fails, label it blocked/failed; do not merge partial unrelated
   run successes into one green verdict.

This handoff is a continuity checkpoint, not a replacement for the source
ledger or the user's final Android screen verification.

## E-49 continuation checkpoint: after E-36–E-48

This addendum supplements the **historical** E-35/E-34 table above.
At the start of E-49, the branch `fix/e7-mask-cache-20261129` pointed
to E-48 commit `fb8cb9c4`, containing **38 E-11–E-48 commits** since
E-10 `2e5f36ae`; `git status --porcelain` was empty. The authored,
still **unexecuted** new test sources now contain **25 added Kotlin
`@Test` methods** relative to E-10 and **45 Python `def test_` methods**
in `scripts/tests/test_audit_apple_mask_trace.py`. Those source counts
are not pass/fail test results.

| Continuation | Scoped change | Unresolved evidence |
| --- | --- | --- |
| E-36–E-41 | Separate DEBUG ordinary/wrapped mask-gate budgets, lazy RELEASE allocation, native Layout readiness, one-pass shape, sanitized `probeClass`, posted callback reclassification | No live one-line/wrapped device samples or proof that host pixels changed |
| E-42, E-46–E-48 | Effective E-10/E-4/E-7/E-12 offline count invariants, source-proven cache symmetric-difference parity, all-expected-field trace completeness, full-inventory edge-coverage requirement | Python/Kotlin tests still only authored; trace parser cannot establish pixels |
| E-43, E-45 | Original four-DEX direct shader/matrix and Canvas audits: `LinearGradient.<init>` and `Paint.setShader` in `dispatchDraw`, plus `Canvas.saveLayer`, `drawRect`, `restoreToCount`; zero direct `Shader.setLocalMatrix` or Canvas transform calls from the audited host/mask classes | Ancestor Canvas state, indirect calls, runtime Paint, animated gradient and GPU frame unresolved |
| E-44 | Opt-in `--require-both` rejects trace groups lacking fully comparable ordinary **and** wrapped captures in the **same build** | Still requires a verified single process, same-patch signatures and actual screenshots |

Read the main E ledger for exact bounded numeric schemas and the revised
E-30 runbook for `--require-both`. E-43 and E-45 original DEX walks
reported `bad_methods=0` across `classes.dex` through `classes4.dex`.
They are **read-only static inspections**, not an Android test run.
The host's native 6.5.3 mask/shader remains **untouched** pending
same-build rootless NPatch evidence. No Gradle, JVM unit tests, Python
unittest, lint, CI, APK signing or Android-device validation occurred.
No push, merge or PR was requested or performed.

## E-61 continuation checkpoint: E-50–E-60

At the start of this documentation checkpoint, the same branch pointed
to E-60 commit `ed350e48`, with **50 E-11–E-60 commits** after E-10
`2e5f36ae` and no pending `git status --short` output. Counted from
source text, there are now **25 added Kotlin `@Test` methods** and
**55 Python `def test_` methods** in the offline correlator suite.
They are **authored, not executed**; those numbers must not be
reported as passing tests.

| Stages | Evidence or safeguard | Still not established |
| --- | --- | --- |
| E-50, E-53 | Four original DEX entries: direct Paint constructor, `setXfermode`, `setShader` calls; broad inherited/subclass-typed `setLocalMatrix` and direct Matrix search still has no direct match from the host/mask classes | Incoming Canvas transform, indirect Paint mutation, runtime GPU alpha |
| E-51–E-52 | Failed reflective mask-cache reads become unknown rather than false cross-stage disagreements; partial sanitized-field payloads receive a fixed reason | Process isolation or exact screen-frame synchronization |
| E-54–E-56 | Unexecuted source contract checks the five actual Kotlin diagnostic `details()` string literals, stage field allowlists and 0/1 Boolean values | Gradle compilation, source-test passes, device rendering |
| E-57–E-58 | A–K runbook includes complete two-cohort and original shader caller coverage plus device-frame interpretation table | Actual controlled rootless NPatch reproduction |
| E-59–E-60 | Completed masks require the native TOP layer and respect Kotlin's 24-entry sample cap; E-58's impossible “complete but inactive E-10” wording corrected | Original mask clipping causality or an Apple shader fix |

The source branches above remain unbuilt/uninstalled. Keep all future
Gradle/JVM/Python test, lint, CI, signing, APK and Android 16 frame checks
together under the **single selected-revision A–K gate** in
`docs/diagnostics/2026-11-29-e30-final-ak-gate-runbook.md`. The main
E ledger is authoritative for individual stage proof boundaries.

## F–K source continuation: after E-61

**Scope correction:** The user's A–K labels are the *symptom categories*, not
an instruction to run the final testing gate after E. E-61 closed only the
E-stage source checkpoint. F, G, H, I, J and K were then reviewed before
the planned single executable/device gate. The new F/J/K commits are source
changes and diagnostics, **not proof of device repair**.

| Category / commits | Current source result | Remaining proof |
| --- | --- | --- |
| F-1 `d1a6ef2b` | Translation-only overlay now accumulates safe additive native/ancestor translations, uses scrolled holder content coordinates for its clip and invalidation bounds, and rounds fractional diagnostic ink | 6.5.3 native translation motion/scale and same-build cropped pixel |
| F-2 `0437e5dd` | Pulse foreground readiness now uses the same visibility, attachment, dimensions and actual Layout line-count predicate as the copied fragments | Mid-frame native reflow and fallback compositing |
| F-3 `32663114` | A bounded per-fragment pre-draw watcher invalidates copied meaning on native relayout, translation, owner and ancestor fade; clip Rect is reused rather than allocated per paint | Actual frame cost and host Fade/RenderNode behavior |
| F-4 (next checkpoint) | Posted one-shot meaning, Hangul-reading and soft-wrap clip samples refuse to report after the drawable has lost paint/geometry ownership or the root has detached | Same-build sample coverage and exact holder rebind ordering |
| G–H source audit | Accepted seek wakes fallback reading and meaning through the real player clock and existing generation rules; no guessed offset or fabricated syllable window | Same-frame Japanese↔reading after seek/pause/repeat, actual Exo samples |
| I source audit | One meaning scheduler, live-only fast reading pulses and release-excluded diagnostic paths retained; per-fragment observer cost called out | Real-device frame timeline, GC and release-equivalent result |
| I-1 (next checkpoint) | One-shot foreground clip diagnostic geometry/post work now short-circuits in RELEASE for reading, meaning and soft-wrap copies | Real first-frame cost on the user's Android 16 device |
| J-1 `21d4c19c` | An otherwise-ready offscreen next focus gets one callback at the previous row's 4-second follow cooldown expiry, scoped to exact pending owner | Native scroll actually moves to the intended focus row |
| J-2 `f3b6a752` | A transiently unverified native focus gets only the existing finite retries, with no guessed active adapter row | Timely host focus resolution on device |
| K-1 `fcafe7b5` | Privacy-safe rootless owner flags and takeover counts distinguish native alpha reappearance from an intentional foreground/native transition | Consecutive actual frames showing a flash or two simultaneously painted layers |
| K-2 `d61071e8`, `3cdf9743` | Controlled Korean meaning requires exact object identity **and** a mandatory immutable character snapshot; a mutated Spannable cannot silently reuse the previous row's paint owner | Host in-place mutable text incidence and per-frame comparison overhead |

Eleven more pure Kotlin regression `@Test` methods were authored after E-61,
bringing source additions since E-10 to **36 Kotlin tests**, alongside the
existing **55 Python tests**. None of these newly authored tests was run.
Details, ruling boundaries and test scenarios live in the 2026-11-29
F, G–I, J and K diagnostic ledgers. Do not misreport these source counts as
green suite outcomes, or treat a successful `git diff --check` as compilation.

**Final gate prerequisites unchanged:** immutable commit, JDK21/SDK37 and
Sudachi provisioning, one consolidated offline parser/JVM/lint/APK/ABI/
signature pass, then exact host, device and NPatch debug trace plus pixel
reproduction. No push, PR or merge was performed in F–K.

## Post F–K independent reviews and source contracts

- F/K review corrected the combined Korean-meaning viewport fixture's
  impossible `30px` additional loss assertion to the actual `10px` and
  routed `translation_painter_active/inactive` through the holder-root IPC.
  A Python source contract guards the previously omitted root argument.
- J-3 similarly routed *pre-dispatch* `native_follow_offscreen_candidate`
  observations through a real RecyclerView root, with safe counts, known
  focus and remaining cooldown. Its expensive local row sorting and clock
  getter now run only at sparse DEBUG samples. Aggregate J/K rootless
  events no longer request a redundant 120-view DEBUG hierarchy survey.
- E-62 independently checked the E-11–E-61 trace/probe architecture and
  found E-8's missing exact Flex-mask owner assertion. Foreign-owner
  cached masks now make immutable coverage unknown, never apparently
  complete; other E producers already applied this identity condition.

Three further Kotlin tests and three Python tests are **authored, not
executed**, beyond the F–K table's prior counts. The pending A–K gate
must discover all `scripts/tests/test_*.py`, run all Android/JVM tests,
and confirm the exact DEBUG rootless owner and offscreen events on device.

**F-5/E-63 conditional transform guard:** A copied holder-overlay Layout
cannot follow nested native scale/rotation. Reading and Korean meaning now
withhold paint takeover unless the descendant transform is representable by
additive translation, then leave the real native painter in charge. Existing
pre-draw watchers also request a single prompt owner-refresh on transform
support loss, using each component's existing scheduler. This adds two new
Kotlin `@Test` methods plus an additional case in the existing meaning
fragment test, and three Python source-wiring methods. All remain unexecuted;
transient same-frame handoff still requires device
inspection. The original symptom video did not prove nonlinear animation.

**E-64 soft-wrap follow-up:** The third holder-overlay draw path now also
rejects nonlinear native transforms, instead of painting dislocated
synthetic Hangul lines. Its existing watcher is armed before a supported
first paint when necessary and invalidates once transform support returns.
One further Python source-wiring case was authored, not run. Extra reserved
line spacing may be blank while the native source is being transformed.

**J-4/E-65 rootless diagnostic safety review:** The successful native
follow-scroll request used a local-only log despite the visible/unconfirmed
result stages already passing their real RecyclerView root. Route this
request through a numeric, lazy rootless event with no RELEASE Exo getter or
host method-name evaluation. Separately, an optional DEBUG sample's host
View traversal, opaque mask extraction, logger or IPC encoder previously
could propagate an exception into Apple's hook callback. The trace
producer now discards failed samples without forwarding exception text;
sampling counters may still consume that sparse slot. These changes add
two Python source contracts for E-65 and one for J-4; they are authored,
not run, and do not validate live capture or pixel results.

**A–K workflow source preflight:** The GitHub Android job previously
requested platform 34 while compiling SDK 37 and omitted the standalone
Python trace/privacy suite. The workflow source now requests platform 37
explicitly and discovers all offline Python contracts on eligible jobs,
retaining build-tools 34 for its pinned `apksigner` commands. Two CI
source-contract methods were authored but not executed. A development
`workflow_dispatch` with `skip=true` still executes neither set, and SDK
37 installation on the actual hosted runner remains unverified.

**H-1 restore visibility:** The numeric
`scroll_restore_duplicate_suppressed` diagnostic also lacked its actual
RecyclerView/ViewGroup root and could not reach the rootless capture app.
It now uses the same lazy, authenticated numeric trace path without
changing the underlying scroll decision. A new Python call-site contract
remains unexecuted.

**G-2 accepted-seek trace:** The historically requested
`linewide_seek_wake` had neither an IPC View root nor allowlisted
`tracked`/`woken` counts. It now borrows an already-attached weak reading
as the authenticated DEBUG sender and encodes those counts; if there is
no attached reading, only private local logging is possible. A Kotlin
privacy regression and Python source-capture contract remain unexecuted.

**I-2 weak island cover ownership:** An additional long-lived SystemUI
memory leak was found beyond the lyric-only path. A `WeakHashMap`'s
small-cover state held both its weak host key and a child View whose
parent pointed back to the key, while the large-cover state directly
held its target. The bounded DEBUG background observer also captured
weak-key owners strongly. These edges are now weak/removed, and live
map-entry owners are used for explicit restoration. Three structural
JVM tests were authored but not executed. See
`2026-11-29-i-island-cover-weak-lifecycle.md`; neither actual GC nor
MIUI host behavior has been measured. Source reviewer found no confirmed
regression; the single A–K executable/device gate is still deferred.

**I-3 classloader retention:** Three island width/reflection caches had
weak `Class` keys but `Method`/`Constructor` values that could retain
their declaring class and prevent collection. All three use a shared
synchronized weak-value descriptor cache, with three new JUnit tests
for live reuse and weak-value recomputation. An independent source
review found no confirmed regression; occasional post-GC reflective
resolutions could add UI-thread work and must be measured in the final
device gate. The strict TDD RED/GREEN runs and all other executable
validation remain **deferred**, not passed. The I ledger records the
source proof and tradeoff.

**I-4 media renderer pool:** The shared notification/island background
renderer was a strong value in `WeakHashMap<ClassLoader, Renderer>` but
directly retained that classloader and its loaded Monet reflective API.
It now holds those two references weakly while keeping the heavy live
renderer/bitmap cache, lazily resolving Monet only from a still-live
loader. An independent source review found no confirmed important
regression; two new structural JVM tests remain unexecuted. Post-GC
palette reflection latency, actual plugin-loader reclamation, bitmap
disposal and in-flight render/close races require the final device gate.

**I-5 notification cover View-state ownership:** `viewStates` had weak
native album-container View keys but `CoverViewState` values directly held
both the container and its parent-attached image child. The state now
stores the image weakly and accepts live Views only during apply/restore;
image replacement first restores the retired child's native outlines.
One structural JVM source test was authored but not executed. The
independent source review found no confirmed behavior regression;
transitive captures in host-supplied `ViewOutlineProvider` instances and
actual View reclamation require device evidence. The separate reflection
`nativeApis` classloader cycle is addressed in I-6 below.

**I-6 notification cover reflection:** The same hook's NativeApi cache
had weak loader keys but strongly retained Method/Field descriptors
pointing back to those loaders. It now uses a synchronized weak-loader,
weak-value cache with lazy recreation, maintaining live hook calls and
failure logging. Three generic cache tests were authored and remain
unexecuted; after-GC callback reflection cost and actual loader
reclamation are final-gate checks. Other AOD and ambient caches still
need separate source review. Independent read-only I-6 review found no
confirmed compile or behavior defect.

**I-7 expanded island media elements:** A weak-key album-state map
still held its exact View key and entire expanded element tree through
a strong state value. It now stores weak state values, with each live
native album holding its own restorable state as an attach listener.
An independent review caught and guided a fix for the already-detached
album/player visibility-guard retention edge and a generic reflection
test assertion error. Two new source tests remain unexecuted; cover
restoration, album-owner lifetime and GC require the single final gate.

**I-8 native gradient cover:** The island icon's weak-key gradient
state cache used a strong state that retained its own key and the icon
tree. It now holds the state weakly while the live native icon anchors
the restoration state. Temporary pre-draw observers are removed using
the exact previously registered observer and only rearmed after an
attached icon resumes an unfinished gradient layout. Two structural
JVM checks remain unexecuted; native geometry/frame/GC verification
remains at the deferred gate.

**I-9 fake transition preflight:** The expanded-background controller
could clear native fake artwork before confirming that extension View
and rendered presentation existed, then return false without restoring
it. The mutating preparation now runs after both prerequisites, inside
the presentation release scope. Independent review additionally found
and corrected the nullable native-background snapshot fallback that
could restore a recycled module bitmap on a new identity. One Python
source-order contract remains unexecuted. The separate fake-state and
nested binder-state weak-map retention cycles required resource-lifetime
design, addressed later by I-13 and I-16, not a naive weak conversion.

**I-10 ambient reflection:** Two further notification media ambient
and card-theme descriptor caches reused the weak-loader/strong-value
retention pattern. Both now use I-6's weak descriptor values; native
creation diagnostics remain miss-only and known-missing APIs are still
suppressed. Two structural tests remain unexecuted, and actual GC,
ambient rendering and after-GC reflection costs remain device-gate items.
Independent I-10 review found no confirmed source regression.

**I-11 AOD stateless reflection:** Native AOD and AOD plugin descriptor
caches now store weak values under weak loader keys; successful AOD
plugin hook installation registers its already-resolved descriptor with
a new weak `remember` operation. Two AOD field checks and one generic
cache test remain unexecuted. Crucially, the separate `dozeRefreshApis`
weak-key/strong-value cycle remains **open**: its Doze API owns captured
host state and a naive weak-value conversion could drop live frame
refresh after GC. That needs further design and the final device gate.
Independent I-11 source review found no confirmed compile or behavior
regression in the two stateless cache conversions.

**I-12 expanded light theme:** The native expanded owner weak-key
`themeStates` map strongly retained that same owner via its state value.
It now holds state values weakly while the live native owner anchors its
restoration state; restore removes the listener. Source reviewer found
no confirmed regression. Two structural tests remain unexecuted and
native rebind/GC/light-theme appearance require the final gate.

**I-13 expanded background targets:** Nested binder target states also
referred back to their weak expanded-View map keys while holding
drawables and media holders. The nested map now stores weak values,
anchored to the actual live target until explicit native restore; all
readers and asynchronous request-generation paths were source-reviewed.
Two structural tests remain unexecuted. Independent review reported no
confirmed regression. The fake transition's separate bitmap-leased
`fakeStates` cycle was addressed afterward by I-16.

**I-14 notification inactive rebind:** The old custom artwork could
remain when background styling became inactive. Independent review
caught that simply restoring it in the post-native `onBind` callback
would overwrite the next song's fresh native art. Restoration and
SeekBar reset now occur **before** both native BIND `chain.proceed()`
branches, with render generation cancellation, stale snapshot clearing
and failure isolation. Post-bind inactive callbacks only clear flags.
Two Python source-order checks are authored/unexecuted; native old/new
artwork sequencing needs the final A–K device gate.

**I-15 expanded same-owner child rebind:** The I-12 light-theme
state could reuse old expanded child and mini-bar references when the
owner View stayed live but its native child changed. Apply now checks
both child/mini-bar identities before state reuse, detaches stale owner
listeners, restores old mini-bar tint, and captures fresh state.
Restore prefers the owner's newly resolved native child and refuses
to invoke native restore for an obsolete detached child. New source
contracts are authored/unexecuted; host View replacement and visual
restoration remain final-gate checks. A native background-update call
on the new child can also re-resolve its tracked owner and apply the
new state immediately, without needing a second binder callback.

**I-16 fake transition bitmap lease:** The prior weak expanded-View
key/strong FakeState value retained its own key, hierarchy and leased
bitmap. Fake state is now a weak value keyed and View-listener-owned by
the real drawable-bearing transition root. A generic `WeakLeaseLedger`
tracks presentation reference counts across explicit replacement,
queued GC discovery and full shutdown without a strong owner cycle.
Same-root child/occluder/geometry replacement preserves first native
snapshots; old presentation leases release only after new background
painting. If native restore fails and the root still shows the module
drawable, failed state/lease remains for safe later cleanup rather
than early recycling. New JVM and Python source contracts remain
unexecuted; bitmap/GC/native callback behavior requires A–K gate.

**I-17 notification renderer error ownership:** Owned source bitmaps
now recycle through a full render `finally`, while optional cached-copy
insertion failures cannot discard a successful rendered result. Cache
read-copy failure falls back to a normal render; failed write copies
do not enter LruCache, and Drawable paint/bounds exceptions recycle the
temporary drawing buffer. New source contracts are unexecuted. Other
render helpers' temporary allocations were addressed separately in
I-18; native GPU behavior still needs the final A–K device gate.

**I-18 intermediate renderer ownership:** Scoped recycle-on-exit now
protects cover mosaic/scaled tiles, blur outputs, linear/radial result
buffers and alias-aware centerCrop intermediates. Hardware GPU blur
now closes reader/node/renderer objects across partial construction,
ends interrupted RenderNode recordings, and recycles the temporary
hardware-wrapped Bitmap after copying its pixels. Source contracts
remain unexecuted; native/GPU memory and successful frame parity
require the single A–K device gate.

**I-19 optional expanded fake-presentation copy:** The background
worker previously aborted a valid live render if its separate fake
presentation Bitmap copy failed, potentially leaking the rendered
bitmap, leaving pending state and exposing previous-song fake artwork.
Copy failure now falls back to live-only painting and retires the old
latest fake presentation after request validation; active fake owners
retain I-16 leases until restoration. Stale results recycle nullable
copies without retiring a newer generation's presentation. New source
contracts are unexecuted, with device fault injection in the A–K gate.

**I-20 request/commit artwork:** Both notification and expanded
background controllers had pending-token fast paths that treated a
previously painted custom background as the result of a newly queued
render. Failed B artwork could be skipped indefinitely while A stayed
visible. Separate requested and applied artwork/token guards now allow
retry after failure while deduping truly pending work. Notification
native artwork-update flags invalidate committed Icon identity; failed
renderer/classloader lookup or executor submission clears pending for
retry. New source contracts remain unexecuted; host retry/GC and
same-instance artwork mutation behavior need the final A–K gate.

**I-21 notification recycled holder:** Native media binds can replace
the holder, its background View, or its native Drawable without
changing the controller or Icon identity. Such binds now invalidate
pending/committed render state before artwork skip checks, and take a
fresh baseline of a genuinely native-repainted background. Recovery
restores old art only while an exact module-installed settled/animated
Drawable remains on the old View, so post-native callbacks cannot
clobber fresh native artwork. Previous holder SeekBar colors are
restored via a weak View reference, independently of the current
controller holder. Source contracts are unexecuted; A–K must validate
real holder reuse, native repaint, transition settlement and null binds.

**I-22 detached View result delivery:** Both notification and
expanded media render completions used View-attached post queues, so
a detached/unreattached View could retain rendered Bitmap closures and
leave its current request pending forever. Worker completion and
failure resets now use a SystemUI main Handler; stale generation
callbacks recycle their output, rejected result posts recycle all
producer-owned Bitmap variants, and expanded zero-size layout retry
still waits for the View attach cycle. Source contracts unexecuted;
real detached callback timing and recovery remain final-gate checks.

**I-23 multi-View cleanup failure isolation:** Notification and
expanded background release loops now treat each View restoration
independently, allowing later backgrounds/SeekBars/fake transitions to
recover after an earlier host setter throws. Expanded fake bitmap
leases are **not** globally freed if any fake restore fails/throws.
Inactive notification preference refresh also keeps the native
refresh writer reachable after a tint/background setter exception,
and preserves module drawable ownership when it is still visible.
Source regression contracts are authored but unexecuted; native
failure injection is required in the final A–K gate.

**I-24 notification UI apply failure:** When host ImageView/text/
SeekBar setters fail partway through a successful render callback,
the pending request now finishes and the committed token is
invalidated for retry. Partial background ownership is recognized by
the exact displayed BitmapDrawable or nested transition layer, so
live Bitmaps are not recycled and module recovery state is retained.
Undelivered Bitmaps are reclaimed. Source contracts are unexecuted;
native setter fault injection remains an A–K gate requirement.

**I-25 expanded live/fake UI apply failure:** Expanded native
background preparation, View setters, foreground tinting and fake
presentation publication now share a generation-aware exception
boundary. Partial `FixedViewportBitmapDrawable`/transition ownership
is discovered from the actual visible View before recycling; if no
new bitmap was attached, previous target drawable references recover.
Unpublished fake copies are released on every exit, while potentially
leased latest copies remain conservatively owned. Source contracts
are unexecuted, with native fault/GC checks deferred to A–K.

**I-26 native media geometry restore:** Notification module Drawable
identity remains the strict gate for native recovery. Once eligible,
original drawable, scale type, padding, clip-to-outline and invalidate
are each attempted independently, so a throwing setter cannot skip
later restoration; the first error is still reported to callers.
Source contracts are unexecuted, with native property-failure
injection deferred to the final A–K gate.

**I-27 AOD Doze loader retention:** The Doze refresh API's reflection
descriptors could retain their own weak ClassLoader map key. The API
descriptor lookup is now weak valued while live mutable frame refresh
state is strongly owned only by a weak native DozeServiceHost key; API
itself weakly holds that Host. Constructor capture, reload snapshot,
live host replacement and tick lookup all follow this owner. A weak
set distinguishes installed Doze loaders (exact Host required) from
unrelated plugin loaders (legacy any-host fallback), with four
authored/unexecuted pure selector JVM cases. The direct cache cycle is
removed, but a transitive loader →
host-static-field → live Host cycle is not ruled out by source alone.
Source contracts unexecuted; source memory reasoning does not replace GC,
plugin reload or real screen-off tick testing in A–K.

**I-28 AOD pre-native binder cleanup:** Previously one failed native
action View visibility restore or overlay cleanup could suppress the
SystemUI bind/detach `chain.proceed()`. A pure best-effort restore helper
retire-snapshots all old action ownership first and independently tries
each setter. The native hook isolates its own cleanup exceptions while
leaving host exceptions untouched. Two new JVM behavior tests remain
unexecuted; native setter fault injection is deferred to A–K.

**I-29 AOD overlay cleanup isolation:** AOD lock-screen/plugin overlay
teardown now independently attempts listener/lifetime disposal,
WakeLock release, height restoration and root detachment. One native
setter failure no longer prevents subsequent resource cleanup or
`releaseAll` cache/Doze/poll retirement. State ownership clears only
when a root is actually detached. Pure JVM behavior tests are
unexecuted; a host that refuses View removal still needs device-level
recovery evidence.

**I-30 notification Ambient Flow release:** Theme restoration per
controller, native flow disposal per state, background/material peer
cleanup, and each reflection cache retirement now each receive their
own failure-isolated cleanup attempt. Native animation pause failure
no longer bypasses the View removal attempt, and attached Views do not
get falsely marked released. Three source contracts are authored but
unexecuted; Android fault-injection and hot reload remain A–K items.
Full release clears controller ownership first, so a native parent
rejecting removal does not yet have a guaranteed future retry owner.

**I-31 pending notification flow fade:** A paused Ambient Flow overlay
now remains owned by its controller's pending-fade lease until the
actual View removal, including if the fade callback was canceled.
Rebind, detach and global release first drain that lease; stale
completion cannot clear a newer lease. A still-parented old overlay
blocks replacement to avoid overlapping native views. Three source
contracts are unexecuted; Android cancel/detach/failure races belong
to the final A–K gate.

**I-32 native notification callback forwarding:** Both enabled and
disabled media-card DETACH paths now independently attempt module View
cleanup, background release and theme restoration without allowing a
single module exception to skip the native SystemUI detach callback.
Pre-native BIND restoration and diagnostic failure logging are similarly
isolated. Three source contracts remain unexecuted; the A–K gate must
prove original native callback counts and exception propagation.

**I-33 AOD reentrant overlay cleanup:** Lock-screen and classic AOD
overlay removers now clear the host state only if it still owns the
very same overlay whose root just detached. A host callback that
reinstalls an overlay during the old teardown can no longer lose
ownership of the replacement. Two source checks unexecuted; requires
real reentrant native View callbacks in A–K.

**I-34 native SeekBar draw liveness:** The Ambient Flow progress color
hook now swallows only optional module paint/drawable setter faults,
not native `chain.proceed()` exceptions. Per-owner weak diagnostics
dedupe failures, while a two-second weak cooldown avoids costly frame-
by-frame exceptions without permanently disabling transient recovery.
Two source contracts and two retry-policy tests remain unexecuted;
native draw count and paint-setter injection belong to A–K.

**I-35 island transition weak ownership:** Short and separated native
island morph registries no longer store strongly held transition values
under View weak keys. Active transition liveness remains anchored by
View-owned render/cancel callbacks, and stale finish can retire only
its own registry entry. Two pure tests and two source contracts remain
unexecuted; forced GC and real animation continuity require A–K.

**I-36 short-island morph teardown:** Short glyph transition finish
now independently retires animator/pre-draw/watchdog resources and
per-slot drawing/cancel callbacks even after one native cleanup throws.
A main-Handler watchdog still runs if the native View detaches before
layout, and stable callback identity protects reentrant replacements.
Two pure tests/two structural checks are unexecuted; A–K must inject
observer removal failure and inspect real animation completion.

**I-37 separated-island morph teardown:** The full-island split lyric
transition now receives the same independently guarded finish steps,
detach-independent main-Handler deadline and callback identity
protection as I-36 short-island morphs. Two new source contracts remain
unexecuted; native split-View interruption/reentry belongs to A–K.

**I-38 rotating island cover:** The `ValueAnimator` no longer strongly
captures its ImageView weak-map key; it cancels when the weak target
vanishes. Per-View detach/global cleanup and native rotation reset are
best effort and no longer skip other resources after a failure. Two
structural contracts unexecuted; native rotation/GC probes belong to A–K.

**I-39 notification media cover rotation:** The old target-holding
`ObjectAnimator` under a weak ImageView key is now a 20-second
`ValueAnimator` applying rotation through a weak target. Detach and
global resource cleanup are failure-isolated, with the previous
pause/resume and no-reset-on-window-detach contract intact. Two
source contracts unexecuted; native frame parity and GC remain A–K.

**I-40 expanded background Method cache:** Reflected
`ExpandedBackgroundMethods` values are now weakly held under their
weak dynamic-island ClassLoader keys, removing a descriptor-to-loader
retention cycle while keeping synchronized lazy recreation. One source
contract unexecuted; plugin loader GC, reflection rebuild cost and
native material restore all remain A–K checks.

**I-41 expanded Ambient Flow release:** Per-binder theme/element/Flow,
per-View restore and per-cache cleanup now run independently of earlier
native exceptions; the pure release helper also attempts state clear
and worker shutdown after independent action failures. Three new pure
fault-injection tests and a source contract are unexecuted. A rejected
main-Looper dispatch still cannot guarantee off-thread View cleanup;
native multi-binder and hot-reload tests belong to A–K.

## I-48 continuation checkpoint: I-42–I-47 committed, source-only

The `fix/e7-mask-cache-20261129` branch now includes six additional
source-reviewed commits after I-41 (`96461e03`):

| Stage | Commit | Scope / explicitly unverified result |
| --- | --- | --- |
| I-42 | `7caac21e` | Expanded background release failure isolation, View-generation stale teardown guard and fake bitmap lease safety; overlapping release and real Android bitmap lifetime unverified |
| I-43 | `76f0e416` | Notification media background shutdown serialized with native bind/SeekBar ownership and main-thread reentrancy gate; later genuine host refresh after a skipped reentrant callback unverified |
| I-44 | `52915c2e` | Notification cover native layout, style, rotation and cache release independent attempts; actual native cover visual restore unverified |
| I-45 | `86df29cb` | Media renderer pool, bitmap cache eviction and profile cache close failure isolation; real Bitmap recycle exception/GC unverified |
| I-46 | `1c712479` | Gradient/native album holder rollback failure aggregation and View-anchored weak retry state; partial layout setter failure/retry unverified |
| I-47 | `b4234257` | Weak lease queue/bulk callback failure continuation and at-most-once release contract; concurrent bitmap refcount behavior unverified |

The I-42–I-47 commits contain **19 additional source-authored Kotlin
`@Test` methods** (6 + 4 + 2 + 2 + 2 + 3), including structural contracts.
These are file/source counts, **not passed tests**. Independent review
found no remaining confirmed source blockers after fixes. The branch
remains unbuilt, uninstalled and untested by agreement; no Gradle/JVM,
Python unittest, lint, CI, APK or device execution was done in these
stages. No push, pull request or merge was performed.

The final A–K runbook now includes I-42–I-47 error/reentrancy/GC
scenarios in addition to E-stage Apple 6.5.3 mask geometry and trace
capture. A weak-lease token collected *after* the last drain may wait
for a later drain; a native Bitmap.recycle callback that throws may
leave that allocation unrecycled. Do not infer leak elimination or
pixel correctness from source changes alone. The native Apple mask/
shader remains untouched pending a controlled same-build device frame
plus sanitized single-process DEBUG capture.

## I-55 continuation checkpoint: I-49–I-54 committed, source-only

The same branch now has six further source-reviewed lifecycle commits:

| Stage | Commit | Scope / specifically deferred verification |
| --- | --- | --- |
| I-49 | `6a13e6b0` | Island wave color native two-field partial-write ownership, listener/worker/Handler release continuation and main-thread reload requirement; actual native color rollback/Lottie repaint unverified |
| I-50 | `c6dde7dc` | Embedded small/big cover detach-before-Bitmap-release, weak retry owner preservation, pending big Drawable no-reattach, and source-switch artwork disposal; real native detach/recycle unverified |
| I-51 | `f418f739` | Reentrant native small/big cover invalidation snapshots and progress glow per-View invalidation failure containment; real rendering/frame exceptions unverified |
| I-52 | `0d93f4e4` | Big embedded cover registers source/Drawable before native background setter, atomic install/retire handshake and untransferred Bitmap exception cleanup; host setter before/after-throw behavior unverified |
| I-53 | `4c44bcce` | Small embedded child registers source/weak View before native addView with in-flight retirement guard; partial native attachment and reentrant disposal unverified |
| I-54 | `5ae3562d` | Reconcile abandoned native ImageView visibility on same-host source replacement, distinguishing attached cover ownership from detached cleanup retry records; real source switching/FPS unverified |

These commits add **16 source-authored Kotlin `@Test` methods**
(3 + 3 + 3 + 2 + 2 + 3). They are **unexecuted**, not test passes. The
reviewer raised and we fixed partial native color-write loss of rollback
ownership, guaranteed-failing structural assertions, untransferred bitmap
leaks, reentrant owner snapshot ordering, partially recycled Drawable
reattachment, native install-before-register gaps, and hidden original
icons after detached cleanup failures. Those reviews establish only
source-level plausibility; Kotlin compilation and OEM behavior remain
unknown until the authorized A–K gate.

The future gate runbook at
`docs/diagnostics/2026-11-29-e30-final-ak-gate-runbook.md` now lists
specific I-49–I-54 fault-injection and device-frame cases. In particular,
do not interpret an `installationInProgress`/`retirementPending` marker as
proof the Android host accepted a Drawable, or a retained weak state as
proof its cover remains visible. No Gradle, Kotlin unit tests, Python,
lint, APK, CI, device operation, push, PR or merge was performed in
I-49–I-55. The Apple Music 6.5.3 native shader/mask was not changed.

## I-57 continuation checkpoint: I-56 watchdog/listener lifecycle

`78993a1f` (**I-56**) adds atomic song-listener registration/removal and
handles mode-watchdog posting rejection without a permanently stuck
scheduled flag. The retired module marks its watchdog terminal under the
same monitor that reserves/posts callbacks. Even if native Handler work
was already in flight, the Runnable, `refresh` and song-change callbacks
check retirement before touching media/native state. An initial
`postDelayed` exception is logged at the arm boundary and does not escape
the plugin hook's pre-`try` listener setup.

I-56 adds **3 more source-authored Kotlin `@Test` methods**, not run.
The I-49–I-56 continuation therefore consists of **19 new authored,
unexecuted Kotlin tests** across seven code stages (I-49–I-54, I-56),
plus documentation-only I-55 and I-57. The future A–K runbook now
includes rejected Handler posts, concurrent listener registration and
post-after-cancel/retired-generation fault injection. No execution of
Gradle/JUnit, offline Python, lint, APK builds, CI or devices occurred;
no push, PR, merge or verified Apple pixel result should be inferred.

## I-66 continuation checkpoint: I-58–I-65 native artwork lifecycle

On branch `fix/e7-mask-cache-20261129`, eight more source-only code
stages were locally committed after I-57:

| Stage | Code commit | Source change / deferred verification |
| --- | --- | --- |
| I-58 | `04f76e2e` | Embedded cover captures old Drawable bounds before allocation and releases untransferred Bitmap after draw/restore errors; OEM setter exceptions and native bitmap release unverified |
| I-59 | `b5006849` | Delayed cache cover capture reuses nullable result rollback and discards transparent temporary artwork; pixel appearance/device fallback unverified |
| I-60 | `84c078de` | Scalar island background color sampling independently restores bounds and releases 32×32 temporary Bitmap on success or failure; native color/render unverified |
| I-61 | `9a63c280` | Native private `drawable` Field cache uses weak runtime Class keys plus weak Field values and negative marker, avoiding strong retired-loader ownership and same-name mismatch; actual GC/lookup cost unverified |
| I-62 | `9793ab36` | Cached native artwork publication distinguishes ownership from after-commit logging/observer errors, and discards only unaccepted owned samples; concurrent cache replacement needed further work |
| I-63 | `5e1e2357` | Small/big embedded bitmap replacement checks if the new artwork was adopted before disposing on native failure; actual before/after-assign exceptions unverified |
| I-64 | `7801ca9f` | Hardware Bitmap visibility probe does one bounded software copy instead of recursive copies after repeated getPixel errors; device hardware bitmap path unverified |
| I-65 | `ccb79a6f` | Cache writer records a same-lock insertion receipt, overriding a later false identity probe after concurrent replacement; actual concurrent cache/observer lifetime unverified |

These eight code stages author **41 new Kotlin JUnit test methods**
(5 + 2 + 4 + 4 + 8 + 6 + 7 + 5). This is a count of written source,
**not passed tests**. Along with I-49–I-56's 19 methods, the current
continuation has **60 new unexecuted methods**. Independent read-only
source review covered I-58–I-64 and detected I-62's conditional
post-publication Bitmap recycle race; I-65 addressed it by recording
insertion under the cache lock, and an additional read-only source
review found no concrete blocker. Neither review executes Kotlin or
proves device semantics.

The I-stage lifecycle log at
`docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md` and the
future single final A–K gate runbook now detail restore, blank-artwork,
native exception, GC/classloader, cache publication and bitmap adoption
fault scenarios. No Gradle/JVM/Python test, lint, APK build, CI, signed
install, device run, push, PR or merge occurred in I-58–I-66. The
Apple Music 6.5.3 shader/mask implementation remains unchanged pending
the one authorized rootless NPatch same-process capture and frame
comparison. The A–K gate is **not** being started by this checkpoint;
additional source stages may continue independently.

## I-72 continuation checkpoint: I-67–I-71 native artwork recovery

After the I-66 document checkpoint, five more source-only code stages
were committed on the same `fix/e7-mask-cache-20261129` branch:

| Stage | Commit | Source scope / not-yet-executed evidence |
| --- | --- | --- |
| I-67 | `8bbeca58` | Guard and clone native Drawable's initial bounds before color cache lookup and bitmap allocation; native getter/mutable bounds fallback unverified |
| I-68 | `b116c2c1` | Catch weak-key and native action exceptions in delayed artwork Handler callback, with reporter errors isolated and request retries preserved; real Handler behavior unverified |
| I-69 | `82dd7ccb` | Handle `View.postDelayed` false/throw per delay independently, preserving later posts and weak request owner; detached host scheduling unverified |
| I-70 | `7d57fbc6` | Guard real/fake island ImageView and Drawable usability getters so exceptional visibility probing permits current-song cached art fallback; native image fidelity unverified |
| I-71 | `abac748e` | Treat current-song cache lookup, native ImageView binding and DEBUG diagnostics as separate best-effort stages without recycling borrowed cache Bitmap; live before/after-setter behavior unverified |

These five stages add **21 new, source-authored and unexecuted Kotlin
JUnit methods** (2 + 4 + 5 + 4 + 6). From I-58–I-71, the running
continuation thus contains **62 new unexecuted tests** across thirteen
code stages (41 in I-58–I-65, 21 here). Including I-49–I-56, this
continuation has **81 new unexecuted methods**. None is a test pass.

Independent read-only source review of I-67–I-70 found no confirmed
compile blocker or guaranteed-failing structural assertion. A focused
review of I-71 found no confirmed blocker either. Its minor caveat:
`tryRecoverCurrentArtwork` intentionally returns false on throwing
cache lookup/native setter without logging the exception, so an
external fault-injection trace is required to distinguish that from
a normal missing-cache case. Device evidence remains mandatory.

The future A–K runbook now covers initial bounds getter faults,
delayed capture callback and posting failures, source-artwork
usability exceptions and cache-setter adoption before/after throw.
No Gradle/JUnit/Python test, lint, CI, APK build/sign/install, patched
Apple process, upload, push, PR or merge was run in I-67–I-72.
Apple Music 6.5.3 native shader/mask continues unchanged. This is a
source checkpoint, **not** the final A–K execution or a claim that
the original A–K visual/scroll/sync defects are fixed on device.

## I-84 continuation checkpoint: I-73–I-83 identity, palette and wave retry

After I-72, eleven additional code stages were locally committed on
`fix/e7-mask-cache-20261129`:

| Stage | Commit | Source change / deliberately deferred device evidence |
| --- | --- | --- |
| I-73 | `c959d96a` | Pin native island View artwork identity to full MediaSession cache key **and** title, so same-title different tracks fail closed; real track overlaps unverified |
| I-74 | `a36daf04` | Only copy sibling real/fake icon identity if all observed identities agree; overlapping native view binds unverified |
| I-75 | `0c59f21b` | Handle malformed/throwing native Bundle package string getter as unknown media; MIUI unparcel faults unverified |
| I-76 | `93cf081a` | Isolate DEBUG artwork state getter/logger failures from native cover styling; rootless DEBUG host exceptions unverified |
| I-77 | `b945aa62` | Isolate optional expanded ambient palette handoff from core cover style invocation; native sampler faults unverified |
| I-78 | `af524c3d` | Protect remaining DEBUG entry/exit album hook diagnostics; device logs unverified |
| I-79 | `57f70fab` | Source Drawable bounds snapshot before shared sampler allocation; discard owned sample on draw/restore failure; real ownership unverified |
| I-80 | `3cbdd7c4` | Transfer expanded icon palette Bitmap only after executor accepts it; worker `finally` releases, rejection rolls back; thread scheduling unverified |
| I-81 | `ba97dbd9` | Apply same ownership pattern to binder custom-flow/palette workers; native color display unverified |
| I-82 | `f7f265f3` | Keep music-wave input retryable after missing/throwing sample or fingerprint failure; native callbacks unverified |
| I-83 | `5b420905` | Re-arm current wave input after executor rejection without erasing newer token/request; shutdown race unverified |

These stages author **55 new Kotlin JUnit `@Test` methods**:
I-73 6, I-74 6, I-75 5, I-76 5, I-77 6, I-78 2,
I-79 6, I-80 6, I-81 2, I-82 6, I-83 5.
Together with the **81 previously authored in I-49–I-71**, the running
continuation now contains **136 new, unexecuted methods**, not 136
passing tests. No executable gate was started.

An independent read-only source review found no confirmed Kotlin
compiler blocker or guaranteed-failing new assertion in I-73–I-81.
The I-82 reviewer independently found the executor-rejection poisoned
input token, prompting I-83's request/token/input-guarded retry fix.
An independent focused I-83 review found its five JUnit cases/source
anchors compatible with the new predicate and no confirmed compile
blocker. The review still noted that guard evaluation and subsequent
token writes are not one atomic transaction, so truly concurrent
non-main-thread wave callbacks require runtime tracing. Source reviews
do not establish device behavior.

The stage log at `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`
and the single future gate runbook at
`docs/diagnostics/2026-11-29-e30-final-ak-gate-runbook.md`
include per-stage fault-injection targets. **None** of Gradle/JVM/Python,
lint, APK build/sign/install, CI, device capture, Apple Music process,
remote push/PR/merge was run in I-73–I-84. Source diff whitespace
checks and local commits were performed. No Apple Music 6.5.3 shader,
native mask, wrapped-lyric pixels or original A–K geometry behavior
has been declared fixed without the authorized rootless device evidence.
The unified A–K gate remains future work, not the next automatic step.

## I-91 continuation checkpoint: I-86–I-90 wave delivery and media sampling

Since the I-85 review note, five additional source-only implementation
stages were added on the same `fix/e7-mask-cache-20261129` branch:

| Stage | Commit | Source change / deferred device verification |
| --- | --- | --- |
| I-86 | `e4e4d569` (shared with I-87) | Worker-to-main `Handler.post` false/throw now records request/fingerprint/input in atomic mailbox; later main scheduler re-arms only if still current; host Handler acceptance/cancellation unverified |
| I-87 | `e4e4d569` (shared with I-86) | Wave worker extraction, failure log and owned sample release contained, so nullable result can reach I-86 UI handoff; actual recycler/worker faults unverified |
| I-88 | `5f56f770` | Scaled sample config/copy ownership guard ensures independent ARGB copy or directly usable source, with temporary cleanup; pixel appearance unverified |
| I-89 | `12f684c2` | BitmapDrawable and Drawable intrinsic metadata getter faults fail closed before raster allocation; OEM getters unverified |
| I-90 | `9ead2b5e` | Shared Bitmap source liveness and dimensions read once inside guarded snapshot, preserving sample cap; hardware Bitmap concurrency unverified |

These stages author **34 more Kotlin JUnit `@Test` methods**:
I-86 9, I-87 6, I-88 7, I-89 6, I-90 6.
Added to the **136** previously authored through I-83, this
continuation now has **170 new, unexecuted methods** across I-49–I-90.
They are source-only regression intentions, not RED/GREEN passes.

Independent read-only source review found no confirmed Kotlin compile
blocker or guaranteed-failing new source/behavior assertion in any
of I-86–I-90. Reviewers explicitly cautioned that a rejected result
post only re-arms on the **next** actual input callback, an accepted
post later cancelled is not detected, and a native Bitmap recycle
failure cannot guarantee resource reclamation. I-86's mailbox has no
timer and never retains Views or Bitmaps; its purpose is to avoid a
cross-thread stale-input overwrite during the next main-thread event.

The source lifecycle log and future A–K runbook were updated for each
new case. There were no JUnit/Gradle/Python/lint/build/APK/CI/device
commands, Apple process patching, pushes, PRs or merges in I-86–I-91.
`git diff --cached --check` and local commits verified only source
whitespace/history, not runtime correctness. The exact Apple Music
6.5.3 native mask/shader and the user's original A–K lyric visual,
highlight, scroll and sync issues remain subject to the eventual
single authorized rootless same-process gate. Do not prematurely
declare a final inspection or the original defects fixed.

## I-99 continuation checkpoint: I-92–I-98 wave state and late-callback audit

Since I-91 (`362c1117`), six source implementation commits were added
on `fix/e7-mask-cache-20261129` and one read-only review stage was
recorded. They are **not** executable-test or Android-device results.

| Stage | Commit | Source outcome / boundary |
| --- | --- | --- |
| I-92 | review-only, recorded with I-93 | The only locally cancelled main Handler wave callbacks occur during hot-reload retirement after request/pending invalidation. No new watchdog/timer was justified; external cancellation remains an A–K question |
| I-93 | `2c22aab2` | Bitmap generation and dimension getters are guarded before computing the existing input key; throwing/nonpositive metadata cannot falsely claim pending work |
| I-94 | `8d2ee665` | `isRecycled` getter faults at four wave-artwork ingress/fallback checks now preserve existing replay/deferred-media decisions |
| I-95 | `44b43f58` | Exceptional temporary Bitmap recycle in desired/pending/cache shortcuts cannot veto already available palette reuse |
| I-96 | `176d678a` | Retired artwork ingress, its posted callback, and common scheduler reject old-generation work before restarting the executor |
| I-97 | `c8292aff` | Synchronous palette scheduling returns acceptance, so sample/worker rejection can trigger the **existing** finite song-change recheck; acceptance is not later UI delivery |
| I-98 | `3ae005cd` | Desired/cache reuse B invalidates an unrelated pending palette request A before applying B, preventing old A callbacks from overwriting B on the main thread |

**Additional authored, unexecuted Kotlin JUnit methods:** I-93 **7**,
I-94 **5**, I-95 **5**, I-96 **2**, I-97 **5**, I-98 **6**: **30**.
With the previous **170**, the I-49–I-98 continuation ledger now holds
**200 new authored/unexecuted `@Test` methods**, not a green suite.
No new Python test methods are claimed in these stages.

Independent **read-only** reviews for I-92–I-97 found no source-confirmed
Critical/Important new blocker. The I-97 review independently discovered
the inherited A-pending/B-reuse stale-color race; the I-98 review then
confirmed the new request/pending retirement and integration source
tests address that exact main-thread ordering. Review caveats remain:
worker/Looper scheduling and Bitmap release require device observation,
accepted-but-cancelled unrelated Handler posts cannot be inferred from
source alone, and truly off-main scheduling lacks a shared atomic state
transaction. No reviewer executed tests.

The future single A–K gate runbook now covers Bitmap getter exceptions,
worker acceptance, hot reload, cached-color supersession and native
palette replay. These are **source changes awaiting validation**: no
Gradle/JUnit/Python/lint/build/sign/install, CI, rootless NPatch capture,
same-process Apple Music comparison, remote push/PR/merge was performed.
Apple Music 6.5.3 native mask/shader is unchanged. User-visible original
A–K Japanese reading, highlight/clip, overlap, scrolling, timing and
flicker symptoms remain unverified on-device. **I-99 is a continuation
checkpoint, not the user's final A–K test gate.**

## I-101 continuation checkpoint: rejected-cover fallback admission

After I-99 (`3b391362`), I-100 local commit `5a1bbb2b` moved the
renderer-ingress `lastArtworkRef` update to **after** active wave
coloring accepts the cover's title/artist/album mismatch check.
Feature-disabled callbacks retain the old weak-capture behavior and
title-mismatch callbacks keep their existing deferred recheck. Five
additional Kotlin JUnit `@Test` methods are **authored, unexecuted**.
This brings the I-49–I-100 continuation count to **205 new authored,
unexecuted Kotlin JUnit methods**, not 205 passing tests.

An independent read-only I-100 review found no confirmed Kotlin/source
assertion blocker, but explicitly identified an older residual race:
`lastArtworkRef` can *already* point to previously accepted A when
lyrics transition to B, and a preference refresh may still reuse A if
MediaSession has not yet caught up. Native `SetLottieColorHook` also
has a separately sourced bitmap fallback. The I-100 fix addresses
**new rejected artwork replacing the weak reference**, not all
cross-song fallback provenance. Do not widen the fallback identity
policy without independent track/session evidence and tests; capture
the A→B preference-refresh ordering at the deferred A–K device gate.

No Gradle/JUnit/Python/lint/build/CI, APK/sign/install, original Apple
native mask mutation, device capture, remote push, PR or merge occurred.
I-101 is a source and review checkpoint, **not** the executable A–K
gate or proof of user-visible glitch repair.
