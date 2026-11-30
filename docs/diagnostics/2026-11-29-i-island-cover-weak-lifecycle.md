# I-2 — weak-owner retention on SystemUI island artwork

## Source-confirmed retention and narrow correction

The SystemUI island artwork controller uses weak keys for both small
`FrameLayout` hosts and large background `View` targets. Before I-2:

- `SmallState.host` referenced its `FrameLayout` key directly, and
  `SmallState.cover` referenced a child `View` whose `parent` strongly
  referenced that same host. Either edge defeated weak-key collection.
- `BigState.target` directly referenced its large-target key.
- The DEBUG `backgroundDiagnosticListeners` map held a callback whose
  closure captured its target/source/host Views as strong references.

I-2 removes both direct owner fields, makes the small child overlay a
`WeakReference`, and obtains live hosts/targets from map entries during
explicit removal, restore and invalidation. A live host recreates the
small cover if the previous child is gone or has been detached, releasing
the old owned bitmap when still reachable. The bounded DEBUG callback
now resolves weak owners on each frame and unregisters if any disappears.

`EmbeddedIslandCoverWeakOwnerTest` adds three JVM reflection checks to
reject direct `View` fields in `SmallState`, `BigState`, and
`DiagnosticOwners`. These are **source-authored, unexecuted** checks.
They do not prove that arbitrary host `Drawable` implementations or
`ViewTreeObserver` graphs lack transitive references, nor that the live
MIUI host and owned-bitmaps are reclaimed on the user's device.

An independent source review found no confirmed compile or behavior
regression in this narrow fix. Full JVM/Android tests, actual GC/frame
measurements, and APK checks remain in the **one final A–K gate**.
No new native text/gradient behavior was changed by I-2.

## I-3 — reflective Class-key caches retaining their own keys

Three additional island caches were using `WeakHashMap<Class<*>,
List<Method>/ResultApi>` even though each method/constructor descriptor
strongly retains its declaring Class. This key→value→key loop prevented
the weak table from releasing older host classes and classloaders:

- `IslandDynamicWidthLimiter.resultApis` (native width safety cap);
- `IslandFullIslandDynamicWidth.resultApis` (paired full-island widths);
- `IslandOverlapDiagnostics.resultMethods` (DEBUG native-width trace).

The shared `WeakClassValueCache` now stores
`WeakHashMap<Class<*>, WeakReference<V>>` under one monitor. It reuses a
still-live reflection bundle and resolves a new one if the weak value
was reclaimed. The original getter/constructor signatures and fallback
`runCatching` paths were not changed. Cache misses after GC can now
incur occasional reflection work on the UI thread; measuring that cost
requires the deferred device gate. The new JVM regression checks reuse,
the weak storage edge, and clear-then-recompute behavior; none ran yet.

**I-3 ruling:** The strict test-driven RED/GREEN execution steps cannot
be completed while the user's single A–K executable gate is deferred.
The test source was authored first and implementation reviewed statically;
both actual test results and the memory/performance outcome remain
unverified until the gate. Source readiness must not be called TDD pass.

## I-4 — renderer pool's weak loader key was re-owned by its value

The notification/island artwork `MediaBackgroundRendererPool` has
`WeakHashMap<ClassLoader, NotificationMediaBackgroundRenderer>`. Its
renderer previously stored that exact classloader directly and its
`MonetApi` value held constructors/fields from classes defined by the
same loader. This is a source-confirmed weak-key retention cycle, with
additional expensive rendered bitmaps in the cached renderer.

The narrow source change preserves the strong renderer/bitmap cache
while the loader is genuinely live, but stores the loader and reflective
Monet API using weak references. If a still-live loader's Monet handle
was collected, it is lazily resolved again under `cacheLock`; if the
loader is gone, the palette lookup returns no result instead of using
an invented host class. `close()` clears both weak handles and its
existing bitmap/profile caches. First construction still performs the
original Monet resolution, so original incompatibility fail-closed
behavior is preserved.

The two new reflection-based JVM structural checks reject a direct
strong `ClassLoader` field or strong Monet metadata field. These checks
are **unexecuted** and cannot establish actual loader collection,
native bitmap release timing or post-GC rendering throughput. Verify
those in the final device/GC gate; re-resolution costs are a potential
performance tradeoff, not a measured improvement or regression.

## I-5 — notification media album View state retaining its weak key

`NotificationMediaCoverStyleHooker.viewStates` is a `WeakHashMap<View,
CoverViewState>` keyed by a host album container. Previously the
`CoverViewState` value held both that exact parent `albumView` and its
`albumImage` child strongly. A child View's parent pointer supplies a
second path back to the weak key, so retired media art could remain in
memory even if the host stopped using that notification controller.

The state now holds only the original album image through a
`WeakReference`, while callers supply the live album parent from the
actual host or map entry. Outline and rotation restoration still use
the saved properties when the original child exists. A host that
replaces the child under the same parent first stops its prior rotation
and restores the old outline before recording the replacement's
properties, rather than incorrectly treating two images as one state.

One new JVM reflection contract rejects direct `View`-typed fields in
the cached state. It is **authored, not executed**. It does not prove
that arbitrary original `ViewOutlineProvider` implementations cannot
indirectly reference their owners. Hidden/round/rotating/default style
transitions and retired-child GC require the final SystemUI device gate.

## I-6 — notification NativeApi reflection retaining ClassLoader

The adjacent `NotificationMediaCoverStyleHooker.nativeApis` used a weak
`ClassLoader` key but retained a strong `NativeApi` value. Its many
`Method` and `Field` handles resolve to host classes and hence back to
the same loader. A shared synchronized `WeakClassLoaderValueCache`
now stores a `WeakReference<NativeApi>` behind the weak loader key, and
resolves a fresh descriptor on demand after GC without reinstalling
native hooks. `releaseAll()` still clears the cache. Failures retain
the existing hook warning and null return.

Three new JVM source tests cover live descriptor reuse, a descriptor
that directly references its own loader nevertheless being stored weakly,
and deterministic re-resolution after explicitly clearing the weak value.
All are **unexecuted** until the final A–K gate. Frequent callback
reflection after GC and actual plugin-loader reclamation are **not**
proven. The AOD/ambient reflection caches are distinct audit targets.

## I-7 — expanded native album state and visibility guard

`IslandExpandedMediaElementController.states` contained strong
`ElementState` values keyed by weak native album Views. Each state kept
`IslandExpandedMediaElements` (including the exact key, its image child,
and the player) strongly, defeating key collection after host retirement.
The map now stores weak state values. A currently owned album View keeps
its own state through an attach-state listener, removed during full
restoration. The state remains strongly live while its album exists,
without being rooted by the singleton map.

The independent reviewer found a second retention path while the album
is **already detached** but its player remains attached: installing the
optional source/device-visibility pre-draw listener on that player would
re-root the old album. `shouldInstallVisibilityGuard` now requires an
attached album as well as a hidden-control preference. A later genuine
album attach can rearm the guard. The test covers both weak-value cache
storage and the already-detached guard policy; both are **unexecuted**.
Screen transitions, non-default restoration, album subtree replacement,
and actual GC must still be exercised in the final A–K device gate.

## I-8 — gradient-cover state and registered pre-draw observer

The native island gradient artwork map used `WeakHashMap<ImageView,
GradientCoverState>`, but its strong state value retained the exact
`fixIcon` weak key, surrounding icon/module Views, original background
drawables and text shadows. The map now stores weak values, while the
native image retains its live state through its own attach listener;
state restoration unregisters that listener. All source readers of the
map dereference the weak state instead of treating it as permanently
present, preserving live calls and allowing retired-image collection.

Source review also exposed a second lifetime risk: on a window swap,
`removePreDrawObserver()` previously obtained a *new*
`root.viewTreeObserver` rather than the observer on which it had
registered. The state now stores a weak handle to the exact registered
observer and removes its listener on owner detach. An incomplete layout
wait resumes on image reattach **only** while gradient style remains
selected; an initially detached image waits for a real attach before
registering with a ViewTreeObserver. The two structural JVM tests are
source-only and **unexecuted**; old/new native host observer identity,
actual gradient restoration and collection need the final device gate.

## I-9 — fake expanded-background preflight and null snapshot

`IslandExpandedMediaBackgroundController.applyFakeTransition` mutated
native fake backgrounds via `prepareCustomBackground` **before**
verifying that an extension background View and a rendered presentation
were available. When either prerequisite was absent, the function
returned `false` but the caller did not restore the native background,
making a missing transition image possible. It now checks both
prerequisites before any background mutation and performs preparation
within the `try/finally` that releases its presentation lease.

An independent source reviewer caught an adjacent existing case:
using `state?.originalTransitionBackground ?: transitionRoot.background`
mistook a legitimately saved `null` original for a missing state. On a
new presentation this could save a prior module-owned drawable as the
"native" background, later restoring it after its bitmap had been
recycled. The code now distinguishes **no prior state** from **prior
state with null original**, and snapshots before the native preparation
step. One Python source-order contract was authored and remains
**unexecuted**. Crossfade/native fake transition pixels require the
final A–K device gate.

**Separately triaged after I-9:** `fakeStates` and the nested expanded
`BinderState.targets` each used weak View keys but held strong owner
Views in state values. These retention cycles were **not** fixed by the
I-9 background preflight; I-13 and I-16 address their respective
View ownership and bitmap-lease lifetimes, subject to the final gate.
before safe code modification. A weak-value-only swap could orphan
`LatestPresentation.referenceCount`, preventing retired bitmaps from
being recycled. Do not claim this area leak-free.

## I-10 — notification ambient and card-theme reflection caches

`NotificationMediaAmbientFlowHooker.nativeApis` and `themeApis` both
used weak `ClassLoader` keys but held strong reflective `NativeMusicBgApi`
and `CardThemeApi` values. Their `Method`/`Field` descriptors point back
to declaring plugin classes and the loader, keeping the weak key live.
Both now reuse I-6's synchronized weak-key/weak-value
`WeakClassLoaderValueCache`. Native API's creation-success diagnostic
is emitted only on a cache miss, and the existing unavailable-loader
suppression, hook installation and release cleanup remain intact.

Two new structural JVM tests guard the field cache types; they are
**authored, not run**. After-GC native reflection latency, plugin
loader reachability, ambient view behavior and theme restoration are
device-gate risks, not measured improvements.

## I-13 — nested binder expanded-background target retention

`IslandExpandedMediaBackgroundController.BinderState.targets` was a
`WeakHashMap<View, TargetState>` keyed by the expanded native View, but
`TargetState.target.expandedView` directly referenced the same key and
retained other owner Views, holders, artwork and background drawables.
The nested state map now holds weak values. The live expanded native
View anchors its render state through an attach listener, removed by
`restoreTarget`. All foreground, rebind, native background skip,
presentation-request and release iteration paths unwrap weak values;
the existing request generation checks and asynchronous bitmap recycle
paths have not been rewritten.

An independent source review found no confirmed regression. The two
new structural JVM checks are **unexecuted**; actual View reclamation,
host reparenting, stale worker callback cancellation and GPU/native
bitmap lifetime must be measured on Android in the final gate. The
separate `fakeStates` map and its distinct `LatestPresentation`
lease/refcount obligation were handled afterward by I-16.

## I-14 — inactive notification artwork native-bind ordering

`NotificationMediaBackgroundController.onBind()` previously cleared its
`customApplied` state flags when the feature had become inactive, but
did not restore module-owned artwork or SeekBar overrides. A naive
post-bind restoration would itself be wrong: the hook calls native
`bindMediaData` first, so restoring the **previous** song's drawable
afterward would overwrite the native **new** song artwork and tints.

The hook now calls `restoreBeforeNativeBind(controller)` **before**
`chain.proceed()` for both enabled and disabled BIND pathways. That
restores old module visuals, invalidates pending render generations and
clears stale capture references; the native bind then paints last. The
post-bind inactive branch only clears tokens/flags, never old visuals
over new native pixels. The prebind restoration is best-effort and
wrapped in a failure boundary to preserve native binding, with state
cleanup in `finally` if a host setter throws.

Two Python source-order contracts are **authored but unexecuted**.
Independent source review identified the ordering hazard and guided
the correction. Exact native binder callbacks, bitmap lifetime,
foreground tint, and fallback when the host omits a media background
update remain A–K device-gate checks; no screenshot result is asserted.

## I-15 — same-owner expanded light-theme child replacement

The I-12 owner-anchored `ViewThemeState` was reused whenever its native
content owner remained the same, even if that owner had rebound a new
expanded child or mini bar. The cached `target.expandedView` then
prevented light-theme reapply on the new child, reused the previous
mini-bar tint owner, and could direct native restore to an obsolete
child. The apply path now resolves the current mini bar first and
retains cached state only when **both child and mini-bar identities**
match. Otherwise it detaches the old listener, restores the prior
mini-bar tint, discards stale diagnostic mode, and attaches a fresh
native-owner state with a new tint snapshot. It does not invoke native
background restoration on an obsolete child during replacement.

On theme restoration, it prefers the owner's currently discoverable
expanded child. A saved child is eligible as a fallback only if its
ancestor chain still reaches that owner; a retired child is never sent
to the native update method. The native background-update hook also
recognizes a newly bound child under a tracked owner, so it can
replace the stale theme state on the very first callback without
waiting for a separate binder theme event. Source regression contracts are authored
but **unexecuted**. Review and on-device same-owner child swap/tint
behavior remain pending the deferred A–K gate.

## I-16 — fake transition owner cycle and Bitmap presentation lease

`fakeStates` previously had a weak expanded View key but a strong
`FakeState` value retaining that key through `target`, along with the
transition root, occluding Views and a `LatestPresentation` bitmap
lease. The map now keys by the **transition root** that actually paints
`FakeTransitionBackgroundDrawable`, with weak state values. A native
View attach listener anchors state while that root remains reachable.

The reusable `WeakLeaseLedger` accounts for the shared presentation
without retaining any fake View. Explicit restore/replacement, queued
garbage-collection discovery, and release-all remove each lease at most
once. The replacement path paints the new root background before
releasing the previous lease, preserves legitimately null native
snapshots, and detects expanded child, occluder and bounds changes.
The replacement is registered before its bitmap becomes View-visible;
if a setter throws, it keeps whichever presentation the root actually
draws leased and rolls back unpublished replacement ownership.
Restoration releases only after the root stops showing the module
drawable. If a host setter fails and the bitmap is still displayed,
the state remains discoverable and keeps its lease; shutdown suppresses
bulk release in that case rather than recycling visible pixels.

New JVM lease-ledger tests and Python source contracts are **authored
but unexecuted**. Actual GC timing, fake View detach/reparenting,
host-setter exceptions and live bitmap lifetime require A–K Android
verification. Without a timer, a collected fake state's queued lease
may be reclaimed only at the next presentation event or full cleanup;
this bounded idle-release delay is an explicit limitation.

## I-17 — notification renderer bitmap error ownership

`NotificationMediaBackgroundRenderer.renderArtwork` previously manually
recycled its source bitmap only on successful cache hit, palette miss
and completed render. An exception in fingerprinting, palette analysis,
GPU rendering or optional cache-copy insertion could bypass recycling
and discard an otherwise valid rendered result. The full source path
now uses `try/finally` with exactly-once source recycle; writing a
separate LruCache copy is best-effort, and read-side cache-copy failure
is a miss. Failed/null write copies never enter the cache; a write-copy
not retained by LruCache is recycled on insertion failure.

`Drawable.toBitmapSafe` also now recycles its locally created Bitmap
if drawable painting or original bounds restoration fails, preserving
the original Drawable bounds best-effort. Source contracts are
**authored but unexecuted**. GPU failure injection, native bitmap peak,
visual parity and other intermediate rendering bitmaps remain deferred
to A–K verification; I-17 does not claim all rendering helpers are
exception-proof.

## I-18 — intermediate render and GPU object cleanup

The I-17 source-image cleanup did not cover style-specific temporary
Bitmaps. Album mosaic tiles, transforms, corrected mosaic, blurred
copies, linear/radial result buffers and `centerCrop` scaling/crop
windows could be stranded when later drawing, shader or GPU operations
threw. Each intermediate now has scoped recycle-on-exit ownership,
with explicit guards against `Bitmap.createBitmap` aliasing its source
or original artwork. Final successful results remain caller-owned.

`hardwareBlur` now protects ImageReader/RenderNode/HardwareRenderer
construction and destruction through nested `try/finally`, ends an
in-progress RenderNode recording even after drawing fails, and recycles
the temporary hardware Bitmap wrapper after producing the independent
CPU bitmap copy. No renderer style, geometry or color algorithm was
intentionally modified. Source regression contracts are **authored
but unexecuted**; actual graphics API exception behavior, native/GPU
memory, frame parity and device feature compatibility require A–K.

## I-19 — expanded background live render survives fake-copy failure

`IslandExpandedMediaBackgroundController.applyTarget` previously copied
the rendered live background into a fake-transition presentation
*before* scheduling its UI callback. A null result or exception during
this optional copy could abandon a valid live render, strand its
bitmap, leave `renderPending` set, and retain the previous song's
latest fake-transition presentation. The copy is now best-effort and
nullable. After request-generation/style validity checks, the
original render is still applied to the live View; an absent fake copy
retires the previous latest presentation so future fake transitions
prefer native fallback. Already displayed fake roots keep their I-16
leases until explicit restoration, even after latest retirement.

Stale worker callbacks recycle both the rendered bitmap and any
optional copy without touching the latest presentation owned by a
newer generation. Source-contract coverage is **authored, unexecuted**.
Failure injection, pending reset, live background appearance and
old/new fake-transition bitmap lifetime remain A–K device checks.

## I-20 — distinguish requested from committed media background

Both `NotificationMediaBackgroundController` and the expanded island
background controller previously recorded a render token at request
time and then used that **requested** token alongside the leftover
`customApplied=true` flag to skip later binds. If old song A remained
painted while new B failed to render, future B requests could be
silently discarded forever. Each controller now has separate pending
request token/artwork and committed result token/artwork guards.
Pending duplicates are deduped only while `renderPending`, and already
applied results are reused only when their committed identities match
**and no other render is pending**. A native rebind back to A while B
is pending invalidates B's generation rather than allowing stale B to
overwrite current A later.

The notification native `isArtWorkUpdate` signal clears committed
artwork identity **and its validity flag** before skip checks, covering
host-reused mutable Icons even when artwork is null. Its explicit
preference `refresh()` token reset continues to force a repaint.
Both controllers reset pending status if renderer/classloader lookup or
executor submission fails before scheduling; stale worker callbacks
still check request generation before resetting state. New source
contracts are **authored but unexecuted**. Real A→B artwork failures,
same-instance Drawable mutations in the expanded host, native holder
recycling and callback rates require A–K device verification.

## I-21 — notification media holder reuse and native repaint

The notification controller previously treated a committed artwork
token as sufficient even when the host rebound the same controller to
a different native media holder or background ImageView. The previous
success fast path could leave the new holder unpainted; a queued worker
could also target the previous ImageView. Each active bind now checks
holder and media background identity before its artwork fast paths,
invalidates outstanding generations on replacement, and captures the
new native View baseline. A same-View native repaint also invalidates
the previous module result and refreshes its native snapshot.

Module background restoration is now guarded by identity of the exact
BitmapDrawable or active TransitionDrawable installed by the module;
because this hook executes after SystemUI native binding, it will not
overwrite a newer host-native image that has replaced our drawable.
The previous SeekBar is tracked weakly and its saved tint/filter is
restored even after the controller points to a different holder.
Null media binds, detach, native preference transitions and crossfade
settlement are covered by new **unexecuted source contracts** and
remain real-device A–K checkpoints.

## I-22 — render completion independent of View reattachment

Notification and expanded media backgrounds previously posted worker
render results and failure resets with `ImageView.post`/`View.post`.
When the View detached before the render finished and was never
reattached, the queued callback could indefinitely retain the result
Bitmap (and expanded fake-presentation copy) while `renderPending`
stayed true. All worker-result and failure callbacks now post through
the SystemUI main Handler, which runs independently of the View's
attachment state; their existing generation/style/owner checks discard
obsolete results. If delivery is refused, the producer recycles its
undelivered Bitmap(s) and clears its own still-current pending flag.
The expanded View's zero-size layout retry deliberately remains a
View-post callback to avoid an unbounded immediate retry loop.

Source contracts are **authored but unexecuted**. In-flight detachment,
same-token reattachment, cache release and callback ordering require
the final A–K device gate.

## I-23 — best-effort native View teardown isolation

Notification and expanded media controller `releaseAll()` paths
restored multiple View backgrounds sequentially without per-View
exception guards. A single throwing host setter could abort the loop
before other Views, SeekBars, or fake-transition lease cleanup had run.
Teardown now individually guards each restoration and preserves the
expanded conservative rule that a false/throwing fake-state restore
must not release all fake presentation leases. Notification inactive
preference refresh independently guards old/current SeekBar reset,
module background restore and the host native-refresh writer, so one
failure does not prevent remaining controllers from being processed.
When the module drawable remains displayed despite failed recovery,
the controller retains its module-ownership identity for a later try.

New source contracts are **authored but unexecuted**. Throwing native
View setters, single-card-vs-multi-card teardown and bitmap lifetime
are final A–K device failure-injection checks.

## I-24 — notification UI apply exception recovery

The successful notification worker callback previously installed its
rendered image and then applied host foreground tints without an
exception boundary. If a drawable, text or SeekBar setter threw,
`renderPending` could stay true indefinitely and subsequent binds
would skip the same pending request. It could also lose a Bitmap when
the drawable setter failed before ownership was recorded.

The UI callback now clears only its own generation's pending flag in
`finally`, invalidates committed metadata on failure to allow retry,
and inspects the currently displayed BitmapDrawable/TransitionDrawable
before recycling an incompletely installed result. An already painted
Bitmap remains owned by the module and retains exact drawable identity
for safe restoration; genuinely undelivered results are recycled. If
drawable ownership cannot be inspected, release is conservative.
Rendering styles and colors are unchanged. Source contracts are
**authored but unexecuted**; throwing View setters, partial transition
installation and bitmap lifecycle require final A–K device validation.

## I-25 — expanded live/fake UI apply exception recovery

The expanded media render callback also lacked an exception boundary
around native background preparation, Bitmap installation, foreground
tints and fake-presentation publication. A throwing host setter could
leave its request pending indefinitely while retaining the live
Bitmap and optional fake-presentation copy. The callback now clears
only its matching request generation in `finally`, invalidates applied
metadata on failure and recognizes a newly installed
`FixedViewportBitmapDrawable` either directly or through an active
transition before deciding whether the live Bitmap can be recycled.
If the new background was never displayed, the previous target
background/transition references are restored. Native setter
reentrancy is checked before committing result metadata.

Unpublished fake-presentation copies are cleaned after success,
error or early return. Once fake publication begins, ownership is
conservative because a failing `updateLatest` may already have
transferred the copy into a latest presentation or active lease.
Source tests are **authored but unexecuted**; host setter failure
injection and fake-lease bitmap lifetimes require A–K device checks.

## I-26 — independent notification native geometry restore

When a module-installed drawable was still displayed, notification
native recovery previously restored Drawable, scale type, padding,
outline clipping and invalidation sequentially. A throwing earlier
setter skipped later properties, and the newly restored native
Drawable could prevent a second module-identity-gated attempt.
Restoration now attempts each setter independently and rethrows the
first failure *after* trying all, preserving the caller's error
reporting. Eligibility still requires an exact module-owned Drawable
identity, so post-native-bind callbacks do not overwrite newly painted
host-native image or geometry. Source-contract checks are **authored
but unexecuted**; actual setter exceptions and visual recovery remain
final A–K device checks.

## I-27 — AOD Doze refresh ownership anchored to live native Host

The remaining AOD `dozeRefreshApis` map held `DozeRefreshApi` strongly
under weak ClassLoader keys, while the API's reflective Constructors
and tick factory referred back to that loader. Unlike the other AOD
reflection caches, the descriptor also owned the mutable weak Doze
host pointer, so a blind weak-value conversion could lose frame ticks.
The two concerns are now separate: stateless descriptors use the shared
weak-value loader cache, and a live DozeServiceHost is the weak key of
a separate host-owned binding that strongly retains its API and loader.
The API only weakly references its Host, removing the known direct
cycle. An unknown host Class with a static reference back to its Host
could still introduce an indirect retention path; device GC validation
is required before claiming loader reclamation.
Capturing a newer host replaces an earlier binding for that loader.

`snapshotForReload` and reload restoration resolve the live-host
bindings. A separate weak set remembers loaders with an installed Doze
API. Requests from such a loader require its own live Host, preventing
an A→B cross-loader tick when installed A is hostless. Requests from
unrelated AOD plugin loaders (or without a loader) retain the historical
any-host fallback. Four pure JVM selector cases are authored but
unexecuted, alongside source contracts.
Constructor hook capture failures are independently caught to preserve
native constructor success. Source contracts are **authored but
unexecuted**; real Doze host turnover,
GC, reload and screen-off frame ticks remain mandatory A–K checks.

## I-28 — AOD native binder cleanup failure isolation

The AOD media controller Hook restored previously hidden action View
visibilities and removed overlay state **before** SystemUI's native
`bindMediaData`/`detach` callback. The action restore loop previously
stopped on the first throwing View setter, left stale ownership entries
uncleared, and could suppress `chain.proceed()` altogether. A pure
`BestEffortStateRestore` utility now snapshots and retires the old
action map before running any native View setter. Each restore and even
its failure logger is isolated, so later actions still receive their
restore attempt and reentrant host code cannot inherit old entries.
The hook independently guards module action and overlay cleanup but
still forwards native exceptions as before.

Two pure JVM behavioral tests are **authored but unexecuted**, along
with A–K native bind/detach failure-injection requirements. Individual
overlay subresource cleanup after a throwing remover remains a separate
follow-up; this pass ensures native binder liveness.

## I-29 — AOD overlay resource teardown failure isolation

AOD lock-screen and plugin overlay removal previously used unguarded
sequences of listener/lifetime disposal, draw WakeLock release, native
height restoration and root ViewGroup detachment. An early exception
could skip the WakeLock and View removal. The pure `BestEffortCleanup`
runner now attempts each independent operation even when a setter or
failure logger throws. Both overlay removers retain `state.overlay`
until the root actually has no parent; an attached root is not falsely
declared removed. `releaseAll` isolates each controller and plugin
overlay cleanup before clearing all AOD, Doze and poll state.
The classic AOD pre-draw registration now records the exact observer
used at mount, invalidates its callback before cleanup, and lets the
listener access the overlay only through a `WeakReference`. A failed
listener removal therefore neither runs stale positioning nor strongly
pins the detached overlay tree through a live observer.

Two JVM behavioral tests and an extended source lifecycle contract are
**authored but unexecuted**. Host View
remove failure, WakeLock release and stale pre-draw listener injection
remain mandatory final-device A–K checks. If a host removal throws and
the native parent remains attached after controller detach, a future
explicit recovery owner is not guaranteed; source-level fault
isolation does not prove visual teardown on every native host.

## I-30 — notification Ambient Flow release isolation

`NotificationMediaAmbientFlowHooker.releaseAll()` previously cleared its
controller maps before unguarded theme restoration, per-flow disposal
and native reflection-cache retirement. A throwing native theme setter
could abort all remaining controllers, flow Views and cache cleanup.
The peer background/material cleanup and color-executor shutdown also
preceded scheduling without independent guards. These operations now
use the I-29 best-effort runner and an ordered per-owner action list.

`disposeState()` also independently attempts native animation pause and
View removal, retaining live state only when the View remains attached.
State retirement also checks that the same View is still current after
reentrant host calls. During full `releaseAll` the owner map was already
cleared, so an attached View that refuses detachment has no guaranteed
future retry owner; source containment is not a teardown guarantee.
Three new source lifecycle tests are **authored but unexecuted**; native
theme/pause failures, callback cancellation, multiple-owner teardown
and actual View attachment require A–K device confirmation.

## I-31 — notification Ambient Flow pending fade ownership

`removeFlowGracefully` previously cleared the only active View handle
before waiting on `ViewPropertyAnimator.withEndAction` to stop/remove
the fading overlay. Animation cancellation need not execute that end
action, and subsequent `removeView`, global release or `ensureView`
then had no View to dispose. This could strand a native ambient overlay.

The controller state now owns one `PendingFlowFade` lease while the
fade runs; attach/rebind, detach and release drain it before dropping
ownership. The callback retires only its own matching lease. Native
pause, animation cancellation, root removal and alpha restore are
best-effort independent cleanup actions, with a synchronous fallback
if fade startup throws. A still-parented old View prevents creation of
a replacement in the same host slot. The single-lease rule avoids an
unbounded queue of stale native frame views.

Three source lifecycle tests are **authored but unexecuted**. Device
verification must forcibly cancel fade mid-flight, detach during fade,
rapidly pause/resume, inject native stop/remove failures and confirm no
old/new view overlap. If a native parent refuses removal during global
release, retry ownership is still not guaranteed after owner-map clear.

## I-32 — native notification callback liveness under module cleanup failure

Both feature-enabled and feature-disabled `ControllerHook.DETACH`
branches previously called injected overlay cleanup, background
teardown and reflective card-theme restoration without error guards
before the host's `chain.proceed()`. A throwing native setter could
therefore suppress SystemUI's native detach entirely. The shared
pre-native cleanup now uses per-operation best effort and leaves
`chain.proceed()` outside the guard, preserving the original native
exception and return behavior. Pre-native BIND background restoration
also uses an isolated failure logger, while diagnostic and theme
preparation logs no longer replace a native callback or its return.

Three new structural JVM tests are **authored but unexecuted**.
Inject View-removal, material-background and reflective theme failures
with both feature states, then assert the underlying SystemUI callback
still executes exactly once in the final A–K gate.

## I-33 — AOD reentrant overlay identity at cleanup

The I-29 AOD best-effort removers inspected a snapshot overlay and
cleared `state.overlay` once its root became parentless. A synchronous
host callback during listener removal, height restoration or View
removal can replace the overlay before that final clear; the old
cleanup could then forget the newly mounted overlay. Both lock-screen
and classic plugin removal now verify `state.overlay === overlay`
before retiring ownership, while still requiring actual root detachment.
Two additional source contracts are **authored but unexecuted**. Inject
reentrant replacement from native host setters during the final A–K
gate and ensure the new overlay still receives its own future cleanup.

## I-34 — native SeekBar draw liveness under optional color failure

The notification Ambient Flow `ProgressDrawHook` previously called
`applySeekBarColor` before `chain.proceed()` without protection.
The optional implementation mutates private native `Paint` and
`Drawable.colorFilter` objects, so a vendor setter exception could
prevent SystemUI's original progress drawing. The module's color
application is now guarded independently while native draw results
and exceptions pass through unchanged. Failures are diagnosed at most
once per weakly tracked owner rather than flooding a per-frame log;
failed owners additionally back off optional recolor for two seconds
before retrying, avoiding per-frame exception allocation while allowing
recovery from transient paint readiness. Both weak maps clear on release.

Two source contracts and two pure retry-policy tests are **authored but
unexecuted**. Final A–K must
inject paint/drawable setter faults and check that native progress
draw still executes and logs stay bounded under repeated frames.

## I-35 — island glyph transition registry weak owner values

Both short-island and separated lyric transitions previously used a
singleton `WeakHashMap<View, Transition>`, but each value strongly held
the left/right View including its weak key. An interrupted or throwing
finish path could therefore pin retired host View trees indefinitely.
The new pure `WeakTransitionRegistry<K,V>` weakly holds **both** View
keys and transition values. Live View-owned `cancelLayoutRoleTransition`
and `layoutRoleDrawing` callbacks keep active animations reachable;
once Views are gone, a global map entry alone cannot keep them alive.
`removeIfSame` also prevents an old completion from deleting a newer
registry entry for a reused View.

Two pure registry tests and two source ownership contracts are
**authored but unexecuted**. A–K device checks must force GC while
the morph runs, detach the View before its first pre-draw and confirm
no premature animation loss or retained old host View trees.
Uncaught per-resource `finish()` cleanup exceptions remain a separate
follow-up; weak registry entries limit their global retention damage.

## I-36 — short-island lyric morph finish failure isolation

The short-island glyph morph previously set its transition `closed`
flag before sequential cleanup. A failed `ValueAnimator`,
`ViewTreeObserver` or DEBUG log call could skip removal of later draw/
cancel callbacks, content unpause, watchdog cancellation, or registry
retirement. The new pure `IslandTransitionCleanup` independently runs
each teardown action and isolates its failure logger. The transition
releases its weak registry index first, snapshots resource handles and
clears stable callback identities only if the View still owns them;
it will not erase reentrant replacement callbacks. Its deadline is
now scheduled directly on the main `Handler`, so View detachment does
not postpone the watchdog behind a pending View attach.

Two pure cleanup tests and two source contracts are **authored but
unexecuted**. The separated morph still has its original unguarded
finish path, to be handled independently. Device gate: detach before
initial pre-draw, make observer removal throw, verify both View slots
resume and callback state does not leak across replacements.

## I-37 — separated-island lyric morph finish failure isolation

The separated variant had the same sequential `finish()` failure
path and a View-posted watchdog. It now uses the I-36 pure
per-operation cleanup runner and main-Handler watchdog, while still
deferring finish until `applying` completes. Both weak registry entries
retire only if they still reference this transition. Stable left/right
draw/cancel callback identities are cleared only when still owned by
the old transition, so reentrant replacements survive. Native animator
cancellation, pre-draw removal, diagnostics, per-slot lyric resume and
invalidation each get their own cleanup attempt.

Two additional source lifecycle contracts are **authored but
unexecuted**. A–K must inject native observer and callback setter
failures, detach before the first pre-draw, and check both split slots
continue drawing after an old transition closes. Any throwing native
setter remains best effort, not proven completely restored.

## I-38 — rotating island cover weak target and cleanup isolation

`IslandAlbumCoverRotationController.states` previously stored
`RotationState` under an ImageView weak key, but the state-owned
infinite `ValueAnimator` captured the same ImageView strongly in its
per-frame update listener. The weak map could therefore retain a
retired native View after missed detach/cancel cleanup. The update
listener now reads only a weak View reference and stops its own
animation if the target has been collected. Normal pivot, visibility
skip and rotation timing behavior remain unchanged.

Detach and global cleanup independently attempt listener removal,
animator update-listener removal, cancellation and native rotation
reset even if one host setter fails. Global playback transitions also
isolate each View. Two source lifecycle contracts are **authored but
unexecuted**; forced GC during rotation, null-target cancellation,
native setter injection and repeated attach/detach require A–K.

## I-39 — notification media cover rotation weak target

`MediaCoverRotationController` also used a weak ImageView-keyed state
map whose strong `ObjectAnimator` value held the same View through its
native target property. The value-to-key chain meant the map could
retain a detached media-card hierarchy when a cancel/detach path was
missed. A `ValueAnimator` now interpolates the same 360-degree,
20-second linear infinite rotation and writes to the ImageView only
after retrieving a `WeakReference`. If the View disappears it cancels
its matching animator; pause, resume, and nonreset-on-window-detach
semantics are unchanged.

Animator update-listener removal, cancel, optional native rotation
reset and each global cleanup owner are independently attempted.
Two structural lifecycle tests are **authored but unexecuted**. A–K
must validate pixel motion parity, rapid pause/resume/rebind, forced
GC and canceled-animation setter failures on real SystemUI media cards.

## I-40 — expanded background reflection cache weak values

The expanded-island native background API had an instance-local
`WeakHashMap<ClassLoader, ExpandedBackgroundMethods>`, but each value
held reflective Methods from the loader's classes. A live API could
therefore strongly pin a retired plugin loader through a weak-key/
strong-value cycle. The cache now uses weak references for both the
ClassLoader key and reflected descriptor value, rebuilding native
background Method metadata on a collected-value miss while retaining
synchronized access. Active use retains a strong local descriptor for
the duration of the current native invocation.

One new structural source contract is **authored but unexecuted**.
After-GC reflection reconstruction cost, loader replacement and
expanded background material restore require final A–K Android tests.

## I-41 — expanded media Ambient Flow release failure isolation

Expanded-island Ambient Flow release previously ran native background
teardown, per-binder theme/element/flow restoration, per-View material
restore and singleton cache clearing in unguarded sequences. A single
throwing native setter could prevent later binders or cache retirement.
Its pure ordering helper also skipped `clearStates` after a failed
`cleanupViews`, or worker shutdown after a failed dispatcher.

The new pure `AmbientFlowCleanup` now attempts every independent
release action and swallows a failing error logger. The release helper
preserves original request invalidation, main-thread dispatch and
shutdown order, but isolates each operation. Main-thread release
builds per-binder, per-theme-View, per-fake-Flow and per-cache actions.
Sibling expanded native background shutdown no longer blocks this
module's cleanup path. Weak playback-grace binder identity/timestamp
bookkeeping is also retired so reload starts with fresh grace state.

Three pure failure-injection cases and one source lifecycle contract
are **authored but unexecuted**. If a main-thread dispatch itself is
rejected, worker shutdown is attempted but native View restoration
cannot safely run on the calling background thread; this is an
explicit remaining delivery blocker. A–K must inject native setter
failure across multiple binders and hot reload while confirming all
later independent cleanup attempts.

## I-42 — expanded native background teardown and overlapping releases

`IslandExpandedMediaBackgroundController.releaseAll` previously allowed a
throwing worker shutdown, bitmap retirement, target restoration or error
logger to abort the remaining native cleanup. Its fake-transition bitmap
ledger also had an overlapping-release hazard: release A could queue UI
cleanup, release B could install and then clear a newer fake owner, and A's
global `fakeLeases.releaseAll` could recycle B's still-displayed bitmap.

The new pure `ExpandedBackgroundReleaseCleanup` independently attempts
per-target restoration and each fake state, isolates logger exceptions,
and retains failed fake states weakly for a later restore. Successful fake
restoration releases its exact lease; shutdown only drains already-collected
leases and never bulk-releases the global token set. Fake UI restoration
requires the old drawable to remain displayed; otherwise it removes only
the obsolete old listener/lease. Real expanded-target cleanup uses a
monotonic generation recorded with a weak View key, so overlapping releases
that have both cleared their active binder maps cannot replay an older
target's native setters over a newer owner.

Target-map iteration and native UI restoration remain on the main thread.
Clearing the synchronized active binder map before worker shutdown rejects
stale render commits even while the posted cleanup is pending. New pure
failure-injection, identity/generation and source-wiring tests are **authored,
unexecuted**. This source change does not prove native setter recovery,
main-dispatch delivery, Android bitmap safety or screen pixels. A–K must
exercise rapid reload/rebind, overlapping shutdowns and failed fake
background setters on the user's patched SystemUI host.

## I-43 — notification native background release on main and per-owner generation

`NotificationMediaBackgroundController.releaseAll` directly restored
native `ImageView` and `SeekBar` properties from whichever thread called
it. Ambient Flow teardown may call it off-main. Its worker shutdown and
per-card/SeekBar error logging could also abort subsequent cleanup.

Now release stops the worker promptly, then queues the **entire**
controller/SeekBar state snapshot, map retirement and native View restoration
as one main-thread transaction. New binds, native-bind pre-restoration,
refresh and detach hooks drain pending releases before capturing native
originals. This prevents the next bind from recording
still-applied module colors as native. Clearing active state on main
invalidates old renderer identity checks before native restoration.
Since a host setter may synchronously reenter module hooks, a release-active
barrier drops reentrant binds/refresh that might otherwise replay stale media
after a detach; a subsequent genuine native bind can restore module state.
The SeekBar
draw hook simply bypasses optional recoloring while teardown is queued,
avoiding an entire release pass inside one native draw frame. Loader
availability caches are cleared immediately at release request, so a later
hot-reload registration is not erased by the queued native View cleanup.
The shared notification `BestEffortCleanup` runner independently
attempts each card and SeekBar restoration even if native reflection or
the diagnostic logger throws. Controller and SeekBar creation assign
monotonic generations stored behind weak owner keys; two overlapping
releases cannot replay old restoration after a newer owner is created,
even if both active registries have since been cleared. Existing
drawable identity checks still protect native art replacement.

Four new source-authored tests cover generation ownership, isolated
native failures and main-thread wiring. They are **not executed**.
Main-looper posting failure cannot safely be repaired from a worker;
the final A–K device gate must validate rapid background release/rebind,
multiple cards, SeekBar tint restoration and actual native UI thread
delivery. No pixel/runtime improvement is claimed yet.

## I-44 — notification cover layout and rotation release isolation

`NotificationMediaCoverStyleHooker.releaseAll` previously restored native
layout controllers and custom cover styles in unguarded loops. A throwing
native View setter or its failure logger could abort the queued main-thread
cleanup before `MediaCoverRotationController.cleanup()`, active controller
retirement, cover state removal and native reflection-cache clearing.

The release runnable now supplies an independent best-effort action for
each layout controller and custom cover controller, then separate rotation,
owner-set, View-state and API-cache retirement actions. The layout hook's
`restoringNativeLayout` ThreadLocal is removed in `finally` even if native
layout reflection fails; the runner isolates diagnostic logger errors.
Main-thread dispatch and original style/visibility restoration semantics
are unchanged.

Two source-authored tests check failure continuation and production wiring;
they are **unexecuted**. Native View setter failures, multi-controller
hot reload, native album visibility and cover rotation restoration still
require the final A–K device gate. This stage does not attempt to prove
that a native setter refusing restoration becomes recoverable.

## I-45 — renderer pool and bitmap cache close failure isolation

`MediaBackgroundRendererPool.releaseAll` used a direct `forEach(close)`
after clearing its weak-loader registry. If one renderer threw while
evicting bitmaps, all later renderer caches could survive a terminal
reload. Within `NotificationMediaBackgroundRenderer.close`, a throwing
bitmap-eviction callback also skipped the independent artwork profile
cache eviction.

The pool now attempts each renderer closure using the notification
best-effort runner, with a failure logger that cannot abort the next
renderer. Individual renderer `close()` marks itself closed, releases
loader/Monet reflection handles and independently evicts bitmap and
profile caches. The `LruCache.entryRemoved` bitmap recycle callback
catches recycle exceptions locally so another cache entry can still be
processed. No song, artwork key or bitmap pixel content is logged.

Two source-authored regression tests are **not executed**. Actual native
Bitmap recycle exceptions, cache eviction completion, closed-renderer
behavior and reclaimed loader/bitmap memory require final A–K tests.

## I-46 — island gradient and native holder rollback isolation

`IslandAlbumCoverStyleHooker.restoreAllGradientCovers` restored weak
gradient cover states in one unguarded `forEach`. A single native layout,
translation, shadow or visibility setter exception skipped subsequent
gradients and prevented its registry from retiring successful states.
`IslandAlbumCoverStyleHooker.releaseAll` then skipped native album holder
restoration after a gradient exception, and `cleanup()` could skip
callback/rotation/cache/embedded-controller retirement after an early error.

The existing `RuntimeResourceCleanup` error aggregator now independently
attempts each gradient, island rotation, native holder and cleanup phase.
Successful gradient states are removed only if the same owner remains
current; failed weak owners are retained through the next release attempt.
Pre-draw layout callbacks are first suspended without detaching the native
icon's attach listener; the listener remains a strong retry owner until
every throwing visual setter succeeds, then is detached. Single-cover
restoration also delays its weak-entry removal until successful rollback.
The terminal cleanup still clears residual weak tables. The native-layout
recursion ThreadLocal is reset in `finally` for every aggregate result.
Unlike the older swallowed per-holder errors, uncertain native rollback
now surfaces as an aggregate teardown failure to the hot-reload coordinator
*after* all remaining owners and caches have been attempted. That is an
intentional fail-closed policy, not proof of successful native restoration.

Two source-authored regression tests are **unexecuted**. The final A–K
gate must exercise exceptions in multiple gradient Views, repeated restore
after partial setter failure, hot-reload failure containment and actual
native album/embedded-cover visual restoration.

## I-47 — weak lease ledger per-token callback failure containment

`WeakLeaseLedger` is the shared resource accounting mechanism for
expanded-island fake-transition bitmap presentations. Its `drain()`
previously aborted on the first throwing release callback, leaving
later collected owners queued. Its `releaseAll()` first removed every
token from its table but skipped remaining release callbacks after
one exception, leaking their presentation reference counts.

Both batch operations now attempt every token through the existing
`RuntimeResourceCleanup` failure aggregator and report an aggregate error
only after the available queue/snapshot has been processed. Explicit
single-token `release()` still removes its token before invoking the
callback, so partial native bitmap release cannot cause a second
decrement through a retry. Existing weak ownership and synchronization
boundaries remain unchanged.

Three added JUnit fault-injection cases are **authored but unexecuted**.
The final A–K gate must cover simulated recycle failures, overlapping
release/GC queues and actual renderer bitmap refcount behavior; aggregate
exceptions are evidence of incomplete cleanup, not success claims.

## I-49 — music-wave color native rollback and terminal release isolation

`IslandMusicWaveColorHooker.releaseForReload()` previously stopped at the
first throwing listener unregistration or native color restoration, skipping
later Handler and executor shutdown. `cleanup()` could likewise discard its
weak Lottie owners and native color/accessor handles only after an unguarded
restore, with no explicit policy for the partially restored case. A failed
native color write now keeps `overrideApplied` true and retains the native
original-color snapshot, reflective accessor and weak View/holder registry
for a later rollback attempt. A failed song-listener removal likewise keeps
the registration flag until a successful removal.

Per-phase `RuntimeResourceCleanup` attempts now isolate listener removal,
watchdog retirement, color cleanup, queued Handler cancellation and worker
shutdown. The UI cleanup attempts native rollback before conditionally
discarding restoration ownership; independent artwork reference clearance
still runs after a failure. Rebinding failures cannot be compounded by a
throwing logger, and a throwing Lottie `invalidate()` cannot prevent other
tracked Views from receiving their invalidation attempt. Aggregated failures
are surfaced to the synchronous hot-reload coordinator after all relevant
phases are attempted, not misreported as successful restoration.

Two native gradient fields are set through separate reflective writes. A
source-review finding showed that claiming override ownership only after
both writes succeeded would lose the original-color snapshot after a
partially completed write. The hook now claims rollback ownership *before*
the first native write, and `releaseForReload` rejects off-main invocation
so Handler cancellation cannot silently erase a queued restoration. The
source contract checks both details.

Three JUnit contracts are **authored, unexecuted**. Actual main-thread ordering,
partially failing static-field writes, listener unregister failure, native Lottie
exceptions, worker races and actual visual rollback remain deferred to the
consolidated A–K final gate; this is only a source-level containment change.

## I-50 — embedded island cover detach-before-bitmap-release

`EmbeddedIslandAlbumCoverController` previously released all small/large
overlays through unguarded weak-map iteration. A native child-removal or
background-setter failure skipped later covers, source visibility rollback
and the playback buffering-grace callback reset. Retiring another host for
the same source had the same all-or-nothing behavior. Crucially, any retry
path must not recycle a Bitmap still referenced by an attached embedded
cover View or installed background Drawable.

`retireSmallState` now validates the cover's parent, detaches it from its
known `FrameLayout` and verifies detachment **before** recycling its owned
bitmap. A cover moved under an unexpected parent fails closed and retains
its state rather than recycling while attached. `retireBigState` restores
the original background if this controller still owns the target, verifies
the installed background is no longer its Drawable and only then releases
its artwork and transition bitmaps. Both weak-map records are removed only
after the release completes. A failed first owner cannot skip other small
or big owners; per-source visibility restoration and terminal timer reset
also have independent failure boundaries.

The review found an additional ownership boundary: a newly captured
`EmbeddedIslandArtwork` Bitmap can be owned by the controller **before** a
host switch, but is not yet adopted by either cover. If retirement of an
old host fails, the new untransferred Bitmap is now recycled before the
failure is rethrown, with any secondary recycle error attached as a
suppressed exception. This avoids leaking newly allocated artwork on every
failed native source-switch attempt without recycling artwork already
adopted by a cover.

Source review also identified synchronous native reentrancy: child removal
can install a new big cover while the old small cover is being retired.
The controller now snapshots **both** owner groups before any native
detach/setter call, so that new owner is not accidentally retired in the
same batch. Original visibility is restored only when no cover still owns
that source, with a post-setter owner recheck before its rollback record is
discarded.

A partially failed large Drawable retirement can recycle the primary
image before one of its transition textures throws. That retained
`BigState` is now marked `retirementPending`; new `applyBig` calls retry
its retirement **before** they may bind a cover. If retry fails, the new
untransferred artwork is recycled and no partially retired Drawable is
reinstalled or silently treated as current just because a fingerprint
matches.

The same parent safety now holds in the next `applySmall`: a stale child
owned by a former or foreign parent is retired through the checked helper
before installing a new one. In particular, the old blind `release()` of
an uninstalled record cannot recycle an image while that View is still
attached somewhere else.

Three source-authored JUnit tests are **not executed**. OEM native
detach/setter races, externally reparented children, partial bitmap
recycle failures and small-to-big switching require final A–K device and
fault-injection verification. Background ownership is checked through
Android's current `View.background` result, not a device renderer proof.

## I-51 — island playback cover and progress glow invalidation batches

`EmbeddedIslandAlbumCoverController.invalidateAllCovers()` used to walk
small and big weak registries while holding their locks, invoking native
`View.invalidate()` in each iteration. A reentrant native callback could
change the registry mid-iteration; one throwing View would also skip
later views. This operation runs both on playback changes and when the
buffering-grace Handler timer expires, so an uncaught exception could
disrupt the SystemUI main callback. The controller now snapshots both
owner groups before making any native invalidation calls, attempts every
View independently through `RuntimeResourceCleanup` and best-effort logs
an aggregate diagnostic rather than throwing from the event callback.

`IslandProgressGlowHooker.clearAllMediaProgress` already removed weak
state before invalidating known native Views, but stopped at the first
throwing invalidation. It now attempts every snapshotted View and reports
the aggregate after the batch, allowing the hot-reload coordinator to
surface uncertain terminal cleanup without skipping sibling progress
hosts.

Three source-authored JUnit contracts are **not executed**. OEM invalidate
exceptions, nested native invalidation callbacks, UI frame recovery and
the actual buffering grace transition remain A–K final gate scenarios.

## I-52 — big embedded cover native background installation ownership

`EmbeddedIslandAlbumCoverController.applyBig()` previously constructed a
Drawable with potentially owned artwork and assigned it to a native View
before recording a `BigState`. If that native background setter threw
(including after an actual assignment), the Drawable could become
untracked while a bitmap was still attached to the host. This differs
from terminal rollback: the **new installation** also needs to own the
retry record before the first native setter.

Big-cover creation now records its original background, weak source,
fingerprint and new Drawable in `bigStates` **before** assigning the native
background. A throwing constructor or original-background getter instead
recycles the known-untransferred incoming artwork. An existing owner's
background getter, rebind or early diagnostic failure likewise discards
only the new sample that no existing cover has adopted. The native setter
failure is propagated while its already-adopted Drawable and rollback
record are retained, never eagerly recycled on an uncertain attachment.

Native callbacks can also retire or replace that BigState while the
background setter is active. Before further rebind work and again after
native/diagnostic callbacks, the owner is rechecked by identity and
`retirementPending`; a displaced owner is not reattached or updated.
The prior owner's weak source is changed only after a successful background
bind, preserving source ownership on a failed retry.

The native setter could also synchronously attempt retirement *before*
completing its own background assignment. The owner now marks
`installationInProgress` around that setter. Reentrant retirement retains
the owner and raises a recoverable teardown error instead of recycling a
Drawable that the still-active setter might attach afterward. The marker
is cleared in `finally`, allowing a later explicit retirement attempt.
The in-flight flag acquisition and retirement-pending transition share
the weak-map lock, avoiding a cross-thread check-then-set window around
the native setter.

Two source-authored JUnit tests are **unexecuted**. Host background setters
throwing before/after attachment, reentrant callbacks, drawable constructor
errors, partial bitmap ownership and render consistency remain in the
deferred A–K final gate.

## I-53 — small embedded cover child installation ownership

`EmbeddedIslandAlbumCoverController.applySmall()` previously called native
`FrameLayout.addView` before registering its `SmallState`. A native setter
that attached the child and then threw could leave an untracked embedded
View behind. Meanwhile the incoming artwork sample was still untransferred,
so recycling only that Bitmap on exception was safe but did not remove the
newly attached child. A synchronous native child callback could also try
to retire an object during the attachment transaction.

The controller now reserves a weak child/source `SmallState` with
`installationInProgress=true` **before** the native addView operation,
performs addView outside its registry monitor, then clears the marker in
`finally`. `retireSmallState` atomically records `retirementPending` and
refuses to detach or recycle a still-installing child. If native callbacks
retire or reparent the child, the caller checks the exact current state,
pending flag and parent before any artwork transfer. A refused attach
still has a known cleanup owner and discards only its untransferred sample;
subsequent calls retry retirement rather than reusing a pending child.

Two source-authored JUnit cases are **unexecuted**. Exceptions before or
after child attachment, native source-switch reentrancy, stale parent
ownership and UI drawing after a failed attach await the A–K final gate.

## I-54 — embedded native source visibility after same-host replacement

The embedded small/big cover controllers can reuse one live native host
for a different source `ImageView`. They then update the state's weak
source reference to the new View, but the old source's native visibility
entry remained in `originalVisibility` while the old View stayed hidden.
Only an independent `restoreForSource(oldView)` call or terminal cleanup
could restore it; a successful same-host replacement alone did not.

After a successful cover apply, the controller now reconciles other weak
source visibility entries. Each previous View is restored through the
existing `restoreSourceVisibilityIfUnowned` predicate, so a source that
another live small/big cover still owns remains hidden. Every eligible
native restoration is attempted even if another setter throws; a failed
record is retained and aggregate diagnostic logging cannot interrupt the
UI event callback. The prior-source sweep runs in `finally` around the
new source's hide operation, covering native setter failure as well.

The predicate now distinguishes a retry-only weak record from an actually
displayed small child or big background. An already-detached cover whose
Bitmap recycling failed cannot continue hiding the native source;
installation still in progress counts as potentially visible. When a
native parent/background getter throws, visibility restoration stays
conservative and retains its retry record. The current source is also
rechecked after its hide setter, since that setter may synchronously
retire its cover before returning.

Three JUnit tests are **authored but unexecuted**. Same-host music-source
replacement, concurrent cover owners, source visibility failure and native
View reentrancy need final A–K device verification.

## I-56 — music-wave listener registration and watchdog post ownership

`IslandMusicWaveColorHooker.ensureMediaTriggers()` previously used an
unlocked volatile check-then-add sequence, setting `mediaTriggersInstalled`
before calling `LyriconDataBridge.addSongChangedListener`. Concurrent
module hook initialization could register the same callback twice, while
a throwing bridge add would leave an installed flag with no listener.
Terminal removal did not share a lock with registration either.

Registration and removal now share `mediaTriggerLock`, with installed
ownership updated **only after** the respective bridge operation
succeeds. A retired module generation does not re-register the listener.
The 1-second mode watchdog now uses one reservation helper: it marks a
callback scheduled, attempts `Handler.postDelayed`, and clears that flag
on a rejected or throwing post so later events can retry. The watchdog
Runnable's rescheduling and error logging cannot propagate a second
diagnostic exception into the Android main Handler queue. Window and
cadence policy remain unchanged.

Source review caught a post-after-cancel race: an off-main arm can race
the hot-reload Handler clear. Posting and reservation now occur under the
watchdog lock, while terminal release marks that same state retired
before cancellation. Both the watchdog Runnable and the song-change
callbacks check retired generation state before native/media work; an
initial `Handler.postDelayed` exception is caught and logged at the arm
boundary, rather than escaping the pre-`try` hook initialization path.

Three source-authored Kotlin JUnit tests are **not executed**. Parallel
plugin-loader initialization, listener failure, Handler shutdown/reject,
watchdog recovery after transient post failure, mode changes and device
UI smoothness remain the consolidated A–K gate's responsibility.

## I-58 — temporary embedded artwork capture rollback

Non-bitmap native album `Drawable` rasterization allocated an owned
`Bitmap` **before** accessing its original bounds; a throwing native
`getBounds` then abandoned that allocation. After drawing, the source
restoration in `.also` happened before failure-path recycling. A failing
`setBounds` could therefore abandon the temporary bitmap even if the
draw succeeded, as well as escape the prior null-fallback policy.

The old bounds are now snapshotted before temporary allocation. A shared
capture transaction attempts original-bounds restoration whether or not
rendering succeeds; it returns artwork to the installing cover only if
both render and restore succeed. All failed transactions try to recycle
their still-owned temporary bitmap and best-effort log any restoration
or recycling exception without letting a diagnostic error escape. The
non-owned `BitmapDrawable` fast path, dimensions, color fingerprint and
caller transfer/retirement policy remain unchanged.

Five JUnit methods are **authored, not executed**. They model successful
transfer, drawing failure, setter failure after successful drawing,
combined setter/draw/recycle/logger failures, and source ordering.
An OEM Drawable that refuses to restore its own bounds cannot be repaired
by this transaction; the module rejects the sampled cover instead.
Allocator/lifetime behavior, actual OEM bounds semantics and artwork
appearance must be verified in the final A–K gate. No runtime testing,
build, lint, CI, push or merge was performed in I-58.

## I-59 — native artwork-cache Drawable capture rollback

The delayed native cover cache also rasterizes non-`BitmapDrawable`
artwork in `Drawable?.toCaptureBitmap`. It contained the same bounds
getter-after-allocation and setter-before-recycle exception windows as
I-58. It additionally returns `null` for a legitimately transparent
capture, which must recycle its freshly allocated Bitmap even if the
draw operation itself did not throw.

I-58's platform-independent capture transaction now accepts nullable
captures and disposes their temporary bitmap when the result is null.
The cache-capture path snapshots bounds before allocation and invokes
the same helper for draw, nonempty-pixel check, bounds restore and
failure recycle. The original zero-copy `BitmapDrawable` path,
pixel-detection rule and delayed capture request cadence stay intact.

Two added Kotlin JUnit source contracts (one direct null-capture case,
one native integration ordering check) are **unexecuted**. Actual
native `Drawable` getter/setter failure, repeated transparent samples,
song-change cache accuracy and recycled-bitmap ownership need final
A–K validation. The adjacent cache **publication** transaction has a
separate exception boundary and remains under ongoing source audit.

## I-60 — background-color scalar sampling restoration and disposal

`IslandBackgroundColorSampler.sampleDrawableNow` uses a 32×32 temporary
Bitmap to read opaque drawable pixels for the island capsule color.
Its `finally` attempted source bounds restoration **before** recycling;
a throwing native setter skipped recycling and escaped the color-null
fallback. It also allocated the bitmap before copying original bounds.

Scalar color results are unlike transferable artwork: even a successful
color sample must recycle its temporary Bitmap. A dedicated pure Kotlin
`sampleRestoringSource` therefore attempts sampling, bounds restore,
and bitmap release independently; a cleanup failure discards the color
and is best-effort logged without preventing release. A cloned bounds
snapshot is now taken before allocation. All previously selected pixel
filters, color fallbacks, 5-second TTL and draw size stay unchanged.

Four JUnit tests (success, failed bounds restore, combined sample/
restore/recycle/logger failures, source integration) are **authored,
unexecuted**. The A–K gate must inject native exceptions while drawing
theme backgrounds, check subsequent native drawable geometry, sample
GC/recycle behavior and actual gradient color; source review alone is
not evidence of an OEM rendering success.

## I-61 — native private Drawable Field cache class identity and ownership

The island background resolver cached native reflection `Field?`
descriptors under a process-wide `HashMap<String, Field?>` indexed by
class name. A positive Field descriptor strongly retains its declaring
Class, and thus the prior plugin loader. After reload, two runtime
Classes with the same fully qualified name could resolve the **old**
Field and fail `Field.get` against a new instance. A negative name-keyed
cache could also incorrectly suppress reflection on a new Class.

The cache now uses exact runtime Class keys in `WeakClassFieldCache`,
with weak keys and **weak Field values** to break the key→value→
declaring-Class cycle. It caches missing-field lookups with a marker
that references no Class, and re-resolves a cleared successful weak
Field without changing the superclass search or private accessibility.
Four Kotlin JUnit tests are **authored, unexecuted**: distinct same-
simple-name classes, weak descriptor storage/re-resolution, negative
lookup caching and the sampler's actual source integration.

Final A–K must measure live SystemUI/NPatch classloader retirement and
first-lookup frame time after GC, and switch between plugin builds that
define equal full class names under different loader identities.
Same-simple-name unit tests do not themselves simulate a hot-swapped
classloader; actual loader GC and native background color are unproven.

## I-62 — delayed native artwork cache publication and ownership

After a native cover's optional owned bitmap was captured, the delayed
callback passed it to `MediaMetadataHelper.cacheCapturedArtwork` and
recycled only if the method returned false normally. If metadata/
cache-native code threw before publication, the bitmap could escape
without an owner. Conversely, if the cache accepted the same bitmap
but DEBUG logging or the artwork-resolved notification subsequently
threw, treating that exception as failure would **wrongly recycle a
cache-owned bitmap**.

`publishOwnedCapture` now centralizes the request's publish→complete or
reject→discard boundary, isolating publication, request-completion,
recycle and diagnostic errors. Only owned, explicitly unaccepted
captures are recycled. The media cache now checks the **exact Bitmap
identity under `artworkLock`** after an exceptional `cacheArtwork`
mutation to distinguish a retained publication from a rejected sample.
DEBUG logging and subsequent observer notification are separately
contained after acceptance; either failure can no longer turn a
committed cache entry into a false rejection or block the other.

Eight JUnit tests are **authored and unexecuted** for acceptance,
rejection, borrowed data, throwing publication/cleanup/logger, throwing
request completion and actual source integration. Static reasoning does
not prove that simultaneous replacement/eviction, a failing host
`Bitmap.recycle`, or UI notification after `Handler.post` rejection
behaves correctly in the live plugin. Include these in the A–K gate;
no executable work or remote publishing occurred in I-62.

## I-63 — embedded small/big cover incoming bitmap replacement ownership

Replacing an embedded cover first disposes its prior owned bitmap,
then assigns the incoming sample and invalidates native View/Drawable
render state. Both small and big controller callers previously invoked
`updateArtwork` without exception cleanup for the incoming owned
sample. An old-bitmap `recycle()` failure *before* assignment could
abandon the new temporary allocation. But an `invalidate` or transition
cleanup error *after* assignment is not permission to recycle the new
bitmap: the still-live cover now owns it.

Both cover classes expose a read-only exact bitmap-reference/owned-flag
`hasAdoptedArtwork` predicate. `transferArtworkOrDiscardIfUnadopted`
wraps only the replacement call, checks adoption on a failure, disposes
the unadopted sample, and rethrows the original failure with any recycle
error suppressed. If the adoption probe itself fails, ownership stays
conservative and no recycle is attempted. Success retains the original
hot-path behavior. Initial child/background installation, retirement
and native shader geometry were not modified.

Six Kotlin JUnit source-authored tests are **unexecuted**, including
pre/post adoption exceptions and both real controller call paths.
The final A–K gate must inject old-owned-bitmap recycle failures,
post-assignment native View invalidation and transition-cache errors,
then verify no visible cover draws a recycled sample and retry ownership
remains correct. No executable tests, builds, CI, device activity or
remote publication occurred in I-63.

## I-64 — bounded hardware Bitmap visibility probe

Native island cover continuity checks `hasVisibleArtworkPixels` before
deciding whether an existing image needs cached-artwork fallback. A
hardware Bitmap can reject `getPixel`, causing a software copy. The
previous fallback called `hasVisibleArtworkPixels(copy)` recursively:
if that copy also failed to expose pixels, it could create an unbounded
chain of new copies. Copy creation and release exceptions could also
escape a Boolean-only source-artwork gate.

The unchanged sparse 4×4 alpha grid now lives in pure
`hasVisibleSampledPixels`. A separate `primaryThenCopiedSample` tries
the native backing once, then at most **one** ARGB_8888 software copy
and the same pixel sampler. It always attempts copy release and treats
copy/allocation/read exceptions as no visible artwork. Non-exception
false/true results still avoid any copy; the bitmap-drawable zero-copy
cache policy and renderer pixels are unchanged.

Seven JUnit tests are **authored and unexecuted** for true/false,
one-copy fallback, copy allocation/sample/recycle faults, pixel grid
coordinates and non-recursive integration. A real hardware Bitmap,
opaque/transparent cover behavior after song change and render-time
costs remain for the single final A–K gate. No executable checks or
remote publication occurred during I-64.

## I-65 — concurrent artwork cache insertion receipt

Independent read-only review of I-58–I-64 found no guaranteed Kotlin
compile failure or always-failing authored JUnit assertion, but found
an I-62 cache ownership race. After the cache inserted an owned bitmap
and then threw during trim/maintenance, the I-62 handler checked only
the **current** map entry. Another thread could already have received
that bitmap and replaced the entry before this check. A false probe
would then instruct the native capture callback to recycle a still-
displayed Bitmap. A throwing probe was also incorrectly treated as
safe rejection.

The private cache writer now signals `onInserted` immediately after the
bitmap is inserted **while holding `artworkLock`**. The native capture
call uses this local Boolean receipt first when recovering from a
write exception; once inserted, a later map replacement cannot revoke
evidence that another consumer may own the bitmap. Without a receipt,
the old exact-reference probe remains; if the probe itself fails, the
sample is conservatively treated as possibly transferred. Other
cache writers use the optional callback's no-op default.

Five pure Kotlin/JUnit and source contracts are **authored but not
executed**. The final A–K gate needs concurrent map replacement,
observer acquisition between release and probe, failure after map
insertion, a throwing identity lookup and cache eviction stress. The
conservative uncertain-probe path may leave a temporary Bitmap to GC
instead of immediately calling recycle; that tradeoff avoids forced
recycling of possibly visible artwork. No runtime tests, CI, device
or remote publishing occurred in I-65.

## I-67 — native background Drawable initial bounds read isolation

I-60 handled 32×32 sampling/restore/recycle after the bitmap existed,
but `IslandBackgroundColorSampler.sampledColor` still read the native
`drawable.bounds` getter directly. A custom OEM Drawable getter failure
could escape the nullable `drawableColor` path and prevent the island
color resolver's normal fallback to an alternative background or solid
color. The returned Rect is mutable; a native draw that changes its
bounds could also make the cached width/height disagree with the
originally sampled size.

The caller now clones the initial bounds in a guarded `Rect(drawable.bounds)`
before cache access or bitmap allocation, returning null on getter
failure. The copied local Rect is used for the empty check, TTL cache
dimensions, sample invocation and stored signature. The 5-second TTL,
pixel filter and color preference order did not change.

Two source JUnit assertions were **authored, not run**. They protect
the fallback guard and single-snapshot wiring but cannot emulate an
actual native Drawable's getter/observer side effects. The final A–K
gate must inject getter failure and bounds changes during drawing and
verify fallback color, no UI crash, and stable cache signatures.

## I-68 — native artwork delayed Handler callback exception boundary

`NativeArtworkCaptureRequests.callback` used weak host ownership and a
current-generation token guard, but called its native capture action
directly on a delayed SystemUI main Handler Runnable. I-62 contained
errors only *after* `CapturedBitmap` publication had started. Earlier
host Drawable access, album metadata lookup, intrinsic sizing and the
request WeakHashMap lookup could still throw and escape the Handler
queue, preventing subsequent scheduled attempts from recovering.

The existing generic callback wrapper now accepts an optional
`onFailure` reporter and wraps the request check plus action in one
`runCatching`; the reporter itself is best effort. The native artwork
callsite supplies `HookLogger.w` without capturing a strong View.
It does **not** complete a failed request, change the ABA-safe token,
or alter delay/capture policy. A later current callback remains
eligible for retry; stale generations remain blocked.

Four pure JVM `NativeArtworkCaptureRequestsTest` cases are **authored,
not executed**: native action error with later success, logger failure,
stale token suppression and throwing weak-key identity lookup. The
final A–K gate must inject these under the real SystemUI Handler and
check live callback timing, JNI/Bitmap safety and new-generation
recovery. No tests/builds/lint/CI/device or publishing were performed.

## I-69 — delayed native artwork View.postDelayed rejection isolation

I-68 covered failures *when* a delayed capture Runnable executes, but
`scheduleNativeArtworkCapture` still ignored the Boolean return from
`View.postDelayed` and allowed a throwing native post to escape its
`CAPTURE_DELAYS_MS` loop. A detached or misbehaving host might reject
the first attempt; one throwing post would prevent every later delay
from being scheduled and could propagate through the original island
hook before any capture took place.

Each delay now constructs the same weak-host/ABA-safe callback and
calls `attemptNativeArtworkPost`. Successful posts remain unchanged;
rejected posts are optionally DEBUG logged, and throwing posts are
best-effort warned. Both diagnostics are independently contained, so
the loop attempts all configured delays. No new timers, cancellation,
request-completion transition or synchronous retry was added. A
subsequent host artwork event can still create a fresh request.

Five Kotlin JUnit tests are **authored and unexecuted** for success,
false rejection, post exception, a failing reporter with later delay
success and the source integration. The A–K gate must inspect actual
View.postDelayed behavior across native detach/attach and Handler
shutdown, preserved delays and song-change recovery; a pure policy
test does not prove SystemUI scheduling semantics.

## I-70 — native image usability probe cannot block cache fallback

Real, fake and geometry island bind paths all call
`ensureArtworkContinuity` before choosing whether to recover the
current song's cached art. The first native `ImageView.drawable`
access and the shared `hasUsableArtworkPixels` check were unguarded:
throwing OEM intrinsic-size/bitmap getters could escape before the
cache fallback ran. The delayed capture wrapper in I-68 cannot
protect these direct bind-time calls.

The shared `nativeArtworkProbeOrFalse` treats an exceptional preliminary
visibility query as no usable native pixels. Both the outer View
getter and inner `Drawable`/`BitmapDrawable` branch are protected.
Positive native visibility still bypasses cache recovery; a negative
or throwing probe continues through the original title-checked
`currentCachedArtwork` lookup and unchanged `setImageBitmap` path.
This is exception isolation, not proof that arbitrary OEM Drawable
images are semantically blank.

Four pure/structural Kotlin JUnit tests are **authored and unexecuted**.
The final A–K gate should force native ImageView, intrinsic-dimension,
Bitmap getter and pixel probe errors during fake/real rebind and song
switch, then check correct cache identity, native source recovery,
and no spurious replacement of valid host artwork.

## I-71 — best-effort cached artwork lookup and native rebind

I-70 guarded the preliminary native visibility query, but the follow-up
`ensureArtworkContinuity` cache lookup and `ImageView.setImageBitmap`
still ran unguarded. The current-song cache lookup traverses
MediaSession token logic that can throw; the native setter may fail
before or *after* assigning the borrowed cache Bitmap. DEBUG size
diagnostics could also throw after a successful setter. Any of these
exceptions could abort an island gradient/geometry bind instead of
allowing its other native paths to continue.

`tryRecoverCurrentArtwork` now handles nullable or throwing lookup,
returning false without native binding; it also reports a failing
setter as unsuccessful without **ever recycling the borrowed Bitmap**,
because assignment may already have happened. Once the setter returns
normally, diagnostic failure is isolated and the recovery result stays
true. The original cache token/title check, underlying shared Bitmap,
native setter, debug string and callsites stay the same.

Six pure/source Kotlin JUnit tests are **authored, unexecuted** for
empty lookup, throwing metadata, before/after native assignment,
debug logging and the actual song-identity source integration.
The A–K gate must inject these failures on the live rootless host,
including an already-adopted native image, and verify album identity,
source image visibility and uninterrupted geometry/scroll behavior.

## I-11 — AOD lyric and AOD plugin stateless reflection caches

`NotificationMediaAodLyricHooker.nativeApis` and `aodPluginApis`
repeated the weak-loader key → strong reflective-descriptor value →
same loader cycle. Both now use the shared synchronized
`WeakClassLoaderValueCache`. AOD plugin hooks still resolve the actual
host Class first and install the same methods; once installation fully
succeeds, the already-resolved descriptor is inserted weakly with
`remember(loader, api)` instead of spending a second reflective pass.

Two AOD structural JVM cache-field checks and a new generic cache
`remember` test are **authored, unexecuted**. After-GC re-resolution,
optional AOD plugin unsupported-host behavior and actual AOD display
remain final-device-gate checks.

**Resolved in I-27 at source level, not device-verified:** the Doze
mutable refresh state is now retained by weak native Host instance
keys instead of loader keys. Real GC and frame ticks are still pending.

## I-73 — current-song cache fallback pinned to the full media token

During gradient/real/fake island transitions, `artworkIdentityByView`
kept only a package and song title. However `MediaMetadataHelper` uses a
strictly richer artwork cache key (usually media ID; otherwise artist,
album, duration and/or title). The old `currentCachedArtwork` check only
compared the stale view title against the current MediaSession title
before reading the *current* cache entry. Distinct tracks with identical
titles could thus satisfy the wrong view identity and rebind the current
track artwork onto that stale view. This is a **source-confirmed missing
guard**, not a device-reproduced rendering bug.

`ArtworkIdentity` now includes the originating token's complete `cacheKey`.
Cache continuity requires both that exact current key and the previously
normalized title equality before borrowing artwork. Unchanged-track
fallback, weak view ownership, native image priority and Bitmap lifetime
stay intact. Six new Kotlin JUnit tests (five value-level, one callsite
contract) are **authored, unexecuted**. Title collisions when providers
reuse media IDs or omit distinguishing album metadata remain possible;
actual frame ordering requires the final A–K device gate.

## I-74 — reject conflicting identity handoffs across sibling island Views

Both `applyFakeTransitionCover` and `syncRealTransitionCover` formerly
copied the **first** non-null `artworkIdentityByView` value among sibling
icons into a selected View when it had no identity. As individual icon
binds and song updates occur separately, sibling entries can represent
different tracks. Their enumeration order is not an authority for the
current song. This is a source-confirmed ambiguous handoff, with the
actual problematic native ordering still unmeasured.

The shared `selectSharedArtworkIdentity` now returns a candidate only
when every known sibling identity agrees on package, title and the I-73
cache key. Both paths take the snapshot and `putIfAbsent` under the same
existing weak-map monitor; they never override an identity already
bound to the chosen View. Empty/conflicting groups fail closed and may
temporarily miss continuity until an actual new image bind occurs.

Six JUnit checks are **authored, unexecuted** (five value-level, one
actual-callsites contract). A–K must exercise overlapping native song
and fake/real transition events, including same-title tracks and
conflicting `island_fix_icon`/`island_small_icon` identities. No device
visual outcome is asserted.

## I-75 — malformed native media package extras fail closed

`IslandProbeUtils.extractMediaIslandInfo` protected `getExtras` reflection
and PendingIntent unparcel checks but read the intervening native Bundle
`miui.pkg.name` string without exception handling. A malformed/lazy
unparcel error could escape during package resolution, causing the
entire after-native style bind to abort at its outer exception boundary.

The package getter now runs through `safeMediaIslandPackageName`, which
returns null for a thrown getter, null/empty or whitespace-only string,
and otherwise preserves the exact package. An unknown package fails
closed, while the existing PendingIntent requirement is unchanged.
Five pure/source JUnit checks are **authored, unexecuted**. The native
host-specific occurrence and consequences for unaffected callback
paths remain unproven until the single final A–K gate.

## I-76 — DEBUG album-art observations cannot abort native style binding

`applyStyle` invokes `logArtworkBindingState` after I-70's protected
native-artwork validity check, but before capture scheduling, rotation
detach and gradient/circle configuration. The diagnostic itself fetched
`ImageView.drawable`, `BitmapDrawable.bitmap`, bitmap dimensions and
View properties without protection. A throwing OEM getter or DEBUG
logger could therefore abort the remainder of a hook's post-native
styling only in the build needed for rootless diagnosis.

`runIslandArtworkDiagnostic` now catches errors across the whole
diagnostic (including signature deduplication and logger), and contains
secondary failures of its warning reporter. A successful observation
keeps the same deduplication, format and order. None of the actual style
operations are caught or changed by this helper. Five JUnit checks are
**authored, unexecuted** (four behavior-level, one callsite contract).
The A–K gate must force OEM image getter and logger failures in DEBUG,
then confirm later style and artwork-capture work continues.

## I-77 — optional expanded-island ambient palette cannot gate album style

The `SetIconHook` after-native callback sends the untouched icon Drawable
to `onIslandAlbumIconUpdated` **before** `applyStyle`. That optional
expanded-island palette path reads native Drawable `constantState` and
samples artwork before its own executor exception guard. A throwing
source getter or palette callback exited the shared outer hook block,
skipping the actual album-cover style and capture path.

`tryDispatchAmbientArtwork` now contains both source reading and
optional palette dispatch, with independent protection for warning
reporting. Successful palette fast paths receive the same nullable
Drawable before style application; `applyStyle` remains outside this
boundary so real styling errors are not hidden. Six JVM tests are
**authored, unexecuted**, covering identity, null, both failure sites,
reporter errors and the actual hook source. The final A–K device gate
must force failed native color sampling and confirm the cover still
binds while expanded-island palette recovery is best-effort.

## I-78 — remaining DEBUG entry/exit observations isolated

The same `SetIconHook` emitted a DEBUG entry log before the optional
ambient callback and actual `applyStyle`, and `applyStyle` emitted a
DEBUG completion summary after changing the native View. Both were
inside an outer hook catch, but outside I-76's diagnostic-only guard.
A failing logger could therefore prevent the first call's actual style
work, or falsely label a successfully styled View as failed afterward.

Both DEBUG blocks now reuse I-76 `runIslandArtworkDiagnostic`, preserving
their message content and conditional gating. Warning reporting is also
best-effort. `applyStyle` itself remains under the original hook error
boundary, not inside this diagnostic helper. Two source integration
JUnit checks are **authored, unexecuted**; real DEBUG logger fault
injection and source-frame confirmation remain in A–K.

## I-79 — shared Drawable sampler bounds and bitmap ownership rollback

`MediaArtworkSampler.sample(drawable)` allocated a 100×100-capped owned
Bitmap **before** reading the native `drawable.bounds`, so a throwing
bounds getter leaked an already allocated sample. A failure while
restoring bounds in its `finally` likewise replaced the successful
return with an exception while leaking the sample. The draw-error
catch could not handle that late restoration failure.

The sampler now snapshots the source Rect before allocation and uses
`captureOwnedMediaSample` to allocate, draw, restore and release. Only a
successful draw **and** restore transfer the temporary sample to the
caller; failed allocation changes no bounds, and failed draw/restore
discards the bitmap. A throwing disposal is also contained. Successful
capture dimensions/behavior remain unchanged. Six Kotlin JUnit checks
are **authored, unexecuted** (five transaction behaviors plus one source
integration check). OEM bounds mutation, bitmap lifetime and expanded
island palette quality require A–K device verification.

## I-80 — expanded icon palette Bitmap transfer and worker release

The independent source reviewer spotted a resource gap in the optional
expanded ambient palette fast path: an owned artwork sample was created
before DEBUG scheduling diagnostics. If that logger threw, I-77's hook
guard continued native island styling but could not recycle the sample
inside the palette receiver. In the worker, a throwing error reporter
could also bypass the subsequent Bitmap.recycle call.

`submitOwnedMediaSample` now covers the whole pre-submit setup/DEBUG
logger and `colorExecutor.execute` acceptance, discarding owned art if
submission fails and tolerating failures of its recycler/reporter. Once
the executor accepts the sample, its worker releases that same Bitmap
inside `finally`, regardless of palette extraction or diagnostic errors.
The original request token, successful palette application and native
cover styling remain unchanged. Six Kotlin JUnit checks are **authored,
unexecuted** (five ownership cases plus actual callsite contract).
Threadpool acceptance races, disposal faults and visual palette behavior
still require the final A–K gate.

## I-81 — binder palette and custom-flow samples obey the same ownership rule

`scheduleCoverColors` and `scheduleCustomFlowColors` also handed owned
samples to `colorExecutor`, but recycled in scattered early-success,
normal and exception branches. Native binder-state faults or a failing
extraction/preparation error logger could exit the worker before its
recycle call. Their submission setup also sat partly outside the
executor rejection catch.

Both callsites now reuse I-80's `submitOwnedMediaSample`, covering
pre-submit setup and queue rejection, and use worker `finally` to
release samples even on stale binder/request early return or exceptions.
Successful binder token order, posted UI colors and prepared custom-flow
pixel-array ownership are unchanged; the prepared artwork does not
retain the Bitmap input. Two new JUnit source-integration checks are
**authored, unexecuted** (and the five I-80 pure helper checks exercise
the shared policy). Native concurrent worker behavior and real palette
frames remain final A–K gate evidence requirements.

## I-82 — wave-color input remains retryable after failed sampling

`IslandMusicWaveColorHooker` previously assigned its `inputToken` before
`MediaArtworkSampler.sample(bitmap)` could return null, and before
fingerprinting the new sample. Its unchanged-input shortcut then treated
a failed acquisition as complete, skipping later attempts for the same
native art while potentially replaying stale colors. A throwing Bitmap
fingerprint could also leak the owned sample.

`captureWaveSampleToken` now acquires and fingerprints as one
transaction, recycling a sample only if fingerprinting fails. The
consumer records `inputToken = nextInputToken` **after** a valid sampled
token exists. It then follows the same desired/pending/cache/worker
branches as before. A transient null/throwing sample leaves the input
retryable at the next callback. Six new JUnit checks are **authored,
unexecuted** (five behavior-level, one actual scheduling-callsite).
Repeated host callbacks and live music-wave appearance require the
future A–K gate; source behavior alone does not prove device recovery.

## I-83 — wave-color executor rejection cannot poison input deduplication

The I-82 reviewer independently identified the next state-machine gap:
after valid sample/fingerprint acquisition, the wave hook records
`inputToken` and `pendingToken` before enqueue. If `colorExecutor.execute`
rejects a task (for example a shutdown race), its failure branch only
cleared `pendingToken`, leaving the same-input fast path to suppress all
later retries for that artwork. This is a confirmed source-level
retry omission, not a captured device failure.

The rejection handler now safely disposes its owned sample, checks the
current request and pending token, and retracts the recorded input
**only if** it still matches the rejected request's `nextInputToken`.
A newer request/track identity is not cleared by an old rejection;
the existing pending cleanup remains independent. Five Kotlin JUnit
checks are **authored, unexecuted** (four pure predicate cases, one
actual queue-failure source integration). Fault-inject rejected enqueue
and subsequent same-Bitmap retry during the final A–K gate.

## I-86 — wave worker main-thread result rejection remains retryable

After the I-83 worker enqueue path, actual palette extraction eventually
calls `runOnMain` to cache colors and clear `pendingToken`. That helper
ignored the Boolean from `Handler.post`. If a worker-to-main result
post was rejected, its callback never cleared pending state, causing
the next identical Bitmap input to return as if a request were still
in flight. This is a source-confirmed missing rejection branch, not a
captured SystemUI Handler failure.

The worker now uses `postWaveResultOrRecord` around the result UI post.
On false/throw it places only request ID, fingerprint token and input
token in an `AtomicReference` mailbox. The next main-thread input event
consumes that marker before input deduplication and re-arms the markers
only if they still match I-83's current-request identity predicate.
No background task directly mutates pending/native style state and no
View/Bitmap enters the mailbox. Cleanup clears it. Nine Kotlin JUnit
methods are **authored, unexecuted** (posting, mailbox and actual source
integration). Accepted callbacks that are later cancelled, host
thread ownership and visible wave recovery still require A–K.

An independent read-only I-86 source review found no confirmed
Kotlin/structural-test blocker. It specifically noted that a worker
exception *before* `postWaveResultOrRecord` could bypass the mailbox;
I-87 separately hardens the worker extraction/cleanup path.

## I-87 — wave worker extraction failures cannot suppress UI completion

The background wave palette worker previously called `HookLogger.e`
directly in its extraction-error catch and `sample.recycle()` directly
in its `finally`. If either errored, the worker never reached the I-86
result-delivery handler and its main-thread pending-state cleanup.
An early stale-request exit also recycled without exception containment.

`processOwnedWaveSample` now treats extraction, optional error reporter,
and owned sample release as independently bounded operations. It always
attempts release before returning either the palette or null. The
existing worker posts that nullable result through I-86's guarded UI
handoff; stale-request disposal is also guarded. Six Kotlin JUnit checks
are **authored, unexecuted**, including normal transfer, extraction and
diagnostic failure, recycler failure, and actual callsite ordering.
Actual Bitmap release and native wave colors remain A–K device checks.

## I-88 — scaled media Bitmap format inspection/copy retains ownership

The >100×100 shared Bitmap sampler owned a new `scaled` sample, then
read its `config` with an unguarded native getter. An error there lost
the sample without cleanup. For non-ARGB_8888 output, the protected
copy was followed by an unprotected `scaled.recycle()` in `.also`, so
a release fault could override even a successful converted result.

`normalizeOwnedScaledArtwork` now checks accepted config best-effort,
returns a directly usable scaled Bitmap without disposal, or attempts
one independent ARGB copy then releases the owned scaled original.
Copy/config faults fall back safely; recycler faults do not override
an independent copied return. It rejects any converter that returns
the same source reference when a new copy is required. Seven Kotlin
JUnit checks are **authored, unexecuted** (six ownership cases plus
actual sampler integration). The original caller-owned input Bitmap
is never disposed by this conversion path. Device pixel fidelity and
actual OEM bitmap config/recycler behavior remain A–K tests.

## I-89 — native Drawable metadata getters fail closed before raster allocation

The shared Drawable sample path guarded initial bounds and temporary
Bitmap ownership since I-79, but still directly read the fast-path
`BitmapDrawable.bitmap` and two intrinsic dimension getters. An
exceptional OEM getter could escape to expanded-island ambient callers
before any owned sample was allocated, skipping their ordinary result
fallback/continuation.

`safeMediaDrawableRead` now guards BitmapDrawable bitmap retrieval; on
getter failure the sampler may continue through its existing intrinsic
drawable raster fallback. `positiveMediaDrawableDimension` protects
both width and height and returns null for throws or nonpositive values,
before Bitmap allocation. Healthy bitmap and size fast paths are
unchanged. Six Kotlin JUnit checks are **authored, unexecuted** (five
pure metadata outcomes and one actual callsite contract). Real native
getter behavior and cover-color quality remain final A–K device checks.

## I-90 — Bitmap source size snapshot before shared media sampling

The Bitmap overload of `MediaArtworkSampler.sample` still queried
`isRecycled`, width and height without exception containment, then
re-read size values to compute sampling scale. A throwing OEM/hardware
Bitmap getter could thus escape from the I-89 BitmapDrawable fast path
before protected copy/scale operations. Inconsistent repeated getters
also meant scale might derive from a different size snapshot.

`validMediaBitmapSize` now reads liveness and both positive dimensions
once inside one bounded exception guard. A bad getter returns null
before allocation, and healthy dimensions are reused for the existing
100×100 pixel cap and identical scale formula. It does not dispose the
caller-owned Bitmap. Six Kotlin JUnit checks are **authored, unexecuted**
(five pure size/liveness cases and one actual sampler integration).
Native hardware Bitmap behavior and artwork quality remain final A–K
device-frame checks.

## I-92 — posted wave callback cancellation source boundary (review only)

The I-86 result mailbox records `Handler.post` rejection/exception, but
an **accepted** post can in principle be removed before execution. The
review of the currently owned `mainHandler` found only one local
`removeCallbacksAndMessages(null)` call, in `releaseForReload()`. That
path calls `cleanup()` first: it advances `colorRequest`, clears the
rejected-result mailbox, and restores/reset pending/input tokens on the
main thread. The entire hook is then retired. No source-confirmed local
active-lifetime callback cancellation was found. An unconditional timer or
worker-side mutation would create another lifecycle and threading owner
without evidence. **No production code changed in I-92.** External host
Looper teardown and actual Android Handler ordering remain unverified
until the final A–K gate.

## I-93 — guard native Bitmap identity before wave scheduling

`scheduleOptimizedColors` previously interpolated `Bitmap.generationId`,
`width` and `height` directly into its dedupe input token **before** the
I-90 safe sampler was invoked. Exceptional OEM Bitmap metadata could
therefore escape the scheduler and abort a valid preference/media refresh
without attempting a sample. `waveBitmapInputToken` now guards each
metadata getter, rejects nonpositive dimensions, preserves the exact
healthy key shape, and returns null before touching pending/input tokens.
Subsequent independent callbacks can attempt the same cover again.
Seven Kotlin JUnit checks are **authored, not executed**. Actual getter
fault injection, native rollback and frame parity remain final A–K work.

## I-94 — guard artwork liveness at all wave ingress points

The shared sampler's I-90 guard does not protect upstream callers:
`refresh()` inspected its fallback Bitmap's `isRecycled` directly;
`onMediaArtworkUpdated()` and `refreshColorsFromMediaSession()` did the
same for new media covers; the native color callback's fallback also
queried that getter directly. An exceptional native liveness getter
could abort refresh before its existing desired-color replay, or bypass
the song-change `deferredRetryFailure` branch.

`isWaveBitmapNotRecycled` contains that getter and fails closed. All
four ingress checks now use it, preserving the existing desired-color
fallback, metadata rejection/deferred retries, and native Bitmap
ownership. Five Kotlin JUnit checks are **authored, unexecuted**.
Real-world getter behavior, UI frames and Android hot reload remain
final A–K verification tasks.

## I-95 — shortcut sample recycle failure cannot interrupt color replay

`scheduleOptimizedColors` captures and owns a small temporary Bitmap
before checking desired, pending and cached palette tokens. Each of
those three fast paths called `sample.recycle()` directly. An exception
from the native recycler would abort the desired/cached color replay,
despite no further need for that temporary sample, and could escape
through a main-thread refresh callback. The worker and error paths
already treated disposal as best effort.

`discardWaveSampleSafely` now isolates disposal exceptions at all three
shortcuts while retaining exactly the previous reuse and early return
branches. Five Kotlin JUnit checks were **authored, unexecuted**.
The native recycle fault, bitmap release and actual resulting Lottie
colors still require final A–K Android checks.

## I-96 — retired wave owner cannot be resurrected by late artwork

`releaseForReload()` retires the local wave watchdog, invalidates color
requests, removes the handler's callbacks and shuts down the palette
worker. Existing `refresh` and song-change entry paths checked
`isWaveRetired`, but `onMediaArtworkUpdated` lacked that guard and could
post a new task into a retired object. The common palette scheduler
explicitly recreates a shut-down executor, so a late callback could
resurrect resources after synchronous teardown. A callback accepted
before release could also run after retirement.

The public artwork ingress now checks retirement before metadata and
again in its main-thread closure; the common scheduler also checks
before possibly recreating the executor. This is a retired-object fence,
**not** a reset of the new module generation's independent lifecycle.
Two Kotlin source-wiring JUnit checks are **authored, unexecuted**.
Actual callback ordering and classloader retirement require final
A–K device validation.

## I-97 — wave queue acceptance controls existing song-change recheck

`refreshColorsFromMediaSession()` previously returned `true` after
calling `scheduleOptimizedColors()` regardless of whether sampling
produced a fingerprint or `ExecutorService.execute` accepted work. That
disagreed with the function's documented successful-schedule contract:
in song-change mode, the false-positive `true` suppressed the existing
two finite deferred media rechecks after a transient sample/queue error.

The scheduler now returns Boolean: `true` for a current same-input
pending/desired/cache reuse or accepted worker task; `false` for retired
owner, invalid native metadata, failed sampling/fingerprinting or
rejected worker submission. Media-session refresh now returns through
the **existing** `deferredRetryFailure(allowDeferredRetry)` when false.
No timer or retry budget was added. A `true` outcome means synchronous
reuse/acceptance, not proof that later Handler delivery or rendering
completed. Five source-wiring JUnit methods were **authored, unexecuted**.
Actual work rejection, timer ordering and frame correction await A–K.

## I-98 — reused cover B retires unrelated pending wave cover A

Independent I-97 review found a concrete stale-result ordering bug.
With a worker for palette A still pending, `scheduleOptimizedColors`
could immediately reuse an already-desired or cached palette B without
changing `colorRequest`/`pendingToken=A`. A's later UI callback checks
only that generation and pending token, so it could still apply A on top
of the newer B — a source-level path to wrong-color return/flicker.

`shouldRetirePendingWaveOnReuse` now recognizes only non-null pending
tokens that differ from the reused token. The desired and cache-hit
shortcuts both call `retireSupersededPendingOnReuse` before applying B;
it advances the current request generation and clears the old pending
token. Same-token pending work and the no-pending case are unaffected;
the ordinary new-worker path already invalidates older generations.
Six JUnit pure-policy/source-wiring checks were **authored, unexecuted**.
Real SystemUI worker ordering, cache completeness and visible-frame
behavior require final A–K testing.

## I-99 — source checkpoint, not executable final gate

I-92–I-98 produce six local implementation commits and one review-only
stage, with 30 more authored/unexecuted Kotlin `@Test` methods. Running
I-49–I-98 source additions reach 200 authored/unexecuted JUnit methods.
Independent review found no new blocker after I-98; the I-97 review's
important stale A/B overwrite finding was addressed in I-98. This is
not evidence of passing JVM checks, no rootless frame has been captured,
and final A–K remains deferred by the user's explicit instruction.

## I-100 — rejected MediaSession cover cannot poison weak fallback

`onMediaArtworkUpdated` formerly published its renderer-supplied Bitmap
to `lastArtworkRef` **before** testing whether the MediaSession track
metadata matched the current lyric song. The mismatch branch rightly
skipped coloring and requested a delayed cover recheck, but left the
rejected old A cover as the last fallback. If preference `refresh()` ran
while the media source still disagreed, its own fallback could now
recolor the new lyric song B using precisely that rejected A cover.

For enabled wave coloring, the weak reference now changes **only after**
the title/artist/album admission passes, matching the existing direct
MediaSession refresh ordering. Feature-disabled ingress retains its
previous weak-capture behavior, and both title mismatch retry and
current Bitmap ownership rules remain unchanged. Five JUnit methods
are **authored, unexecuted**. The native callback's own fallback source
still has separate provenance and must be distinguished in final
A–K live traces; no device color fix is claimed.

## I-101 — I-100 reviewer boundary and cumulative checkpoint

Independent read-only review found I-100's enabled-path weak reference
admission and five JUnit source anchors consistent. It also identified
the important **remaining** already-accepted-A fallback across a lyric
B switch: a later `refresh()` may reuse A before B's MediaSession cover
arrives. Native color-callback bitmap provenance is separate. These
are evidence-gated next investigations, not claimed fixes. Source
authorship count since I-49 now totals 205 unexecuted JUnit methods.

## I-12 — expanded island light-theme owner retention

`IslandExpandedMediaAmbientFlowHooker.themeStates` used weak native
`target.owner` View keys with strong `ViewThemeState` values, but each
state's `target` held that exact owner and its expanded subtree. The
singleton therefore kept otherwise retired expanded island Views alive.
The map now holds weak state values, and the native owner View itself
strongly owns the live restoration snapshot through an attach listener.
`restoreTrackedTheme` removes that listener before restoring the
original mini-bar tint and native background. Both apply and light
theme reapply resolve only still-live weak values.

Two structural JUnit tests are **unexecuted**. Independent source
review found no confirmed regression. Same-owner child replacement is
handled separately by I-15; actual GC, native theme restoration and
GPU appearance remain A–K device-gate tasks.
