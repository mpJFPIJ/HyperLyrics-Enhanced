# G–I — seek/highlight, sync and frame-work source audit

Date: 2026-11-29. Static inspection only. This does not close the user's device symptoms.

## G — accepted seek and highlight activation

**Source path verified:** Apple's `EXO_SEEK_METHOD` after-hook accepts a completed seek only if the callback player matches `playbackPositionSource.player` and the target belongs to the current song. `ApplePlaybackClockEventGate` serializes accepted clock provenance and the bridge's explicit `seekTo`. The song-scoped `onAcceptedSeek` callback posts to the main handler, rechecks current song, and invokes *both* `lineWidePronunciationRow.refreshVisibleForAcceptedSeek` and `translationLineHighlight.refreshForAcceptedSeek` under the current translation revision. ReadingView cancels its old poll and requests an immediate pulse, with a short-lived 60-ms resampling floor, only for attached and visible same-song/same-revision rows. Meaning reuses its shared presentation-wide timer and its existing owner check. Neither component directly assigns the clicked target to individual syllables.

**What this does not prove:** Whether the host's Japanese native word gradient has advanced to the same accepted Exo timestamp in the same rendered frame; whether a clicked row temporarily reports `getGlobalVisibleRect=false` during its reflow; whether a getter returns a pre-seek nonzero sample after completion; and whether a rapid sequence of taps produces a one-frame source/reading disagreement. Those require same-build player events and frame-correlated host evidence. Do not fabricate a seek target as a measured player sample merely to force paint alignment.

**Final gate fixtures:** forward/back and rapid back-to-back taps while playing, paused seek to zero, paused nonzero seek with temporarily unreadable getter, immediate resume, and a repeated-chorus seek where two rows have the same Japanese text but distinct native windows. Capture current Exo getter, native word window and painting owner, fallback reading progress and meaning focus within the same song/revision. The existing test suite has pure seek wake, clock generation and event-order tests; new F tests remain unexecuted.

### G-2 — Accepted seek wake count could not cross the NPatch boundary

The original `linewide_seek_wake tracked=… woken=…` event had two
independent transport gaps: it supplied no live `View` root to send the
authenticated rootless broadcast, and `tracked`/`woken` were not on the
numeric privacy allowlist. Despite older guidance to capture this stage,
the separate Enhanced app could never receive its meaningful counters.

The reading registry is already a weak-key collection. On an accepted seek
in DEBUG, borrow its first *attached* ReadingView only as a one-shot IPC
sender, without storing a strong reference; add `tracked` and `woken` as
numeric allowlisted fields and omit a redundant View-tree scan. With no
attached ReadingView there is still no safe sender: the source-only local
DEBUG log records `tracked=0`, but the rootless app cannot distinguish
zero readings from an absent event. Do not report that absence as proof
of no wake. One Kotlin privacy regression and one Python source contract
were authored but not executed; the visual seek/clock behavior is unchanged.

## H — apparent timing drift versus actual clock drift

**Source path verified:** The Hangul fallback's `syncTimedHighlight` samples the provider playback clock, chooses a real occurrence-window variant and only lights provably owned timed glyphs. A native source word can still use Apple's internal gradient and directly timed word windows; a whole-line Hangul fallback cannot manufacture intermediate syllable boundaries. Accepted seeks and measured Exo clock samples carry ordered, player- and song-scoped provenance. The fallback scheduler uses `timelineAdvancing` rather than a guessed wall clock while paused/buffering.

**Still unknown:** A 16-ms paint pulse does not guarantee 16-ms frame/clock simultaneity with Apple's native renderer. A silent previous-build recording cannot separate approximate whole-line progression, stale holder animation or an actually drifting Exo sample. Applying a global timing offset or interpolating missing syllables without trusted native boundaries would be a new correctness defect, so no timing-value change is authorized by this evidence.

## I — frame pacing and allocations

**Source path verified:** Meaning refresh is one shared 100-ms visible/400-ms inactive runnable for all registered translation pulses. Ordinary reading fast paint uses 16-ms cadence only while the live Exo timeline advances over a verified timed unit; paused/buffering uses a slower 120-ms check and offscreen uses 400 ms. Per-draw word alpha collection and `Layout.draw` work remain on the main thread. F-3 added one existing `OnPreDraw` motion/ancestor-alpha watcher per native meaning fragment, *not* an extra independent timer, and replaced the meaning foreground's per-fragment `Rect()` allocation with one reusable field.

**Risk and evidence gate:** The new per-fragment watcher can add work in long wrapped Korean meanings, while native mask traversal, text layout and word-style updates can dominate elsewhere. Only a same-build Android frame timeline/GC trace can justify changes to 16/60/100/120/400-ms cadence or claim the jank is gone. Separate DEBUG probes from release overhead and avoid expensive per-frame diagnostics in a release candidate.

### I-1 — Skip one-shot foreground clip diagnostics in RELEASE

**Source-only overhead:** Unlike the separate E-stage mask probe, three foreground clip samplers still traversed font/line metrics, transformed ancestor chains and posted a runnable for their first draw even in RELEASE, although `AppleLyricUiRuntimeProbe.recordLazy` returns immediately in that variant. This is needless first-frame work during holder churn, not evidence of a measured dropped frame. One shared `AppleOverlayClipSamplePolicy` now short-circuits the expensive one-shot diagnostic branches in non-DEBUG builds for Hangul reading, Korean meaning and native soft-wrap overlays. The actual `Canvas.clipRect`, `Canvas.translate` and lyric drawing remain unchanged. A pure `DEBUG × alreadySampled` fixture records this release-only performance contract, authored but unexecuted.

### H-1 — Duplicate native scroll-restore suppression was local-log only

The pending native viewport restore's `scroll_restore_duplicate_suppressed`
event omitted its `recycler` root, even though that ViewGroup is already
owned by the restore listener. The rootless NPatch app therefore could not
observe a legitimate refusal to dispatch a redundant scroll request, which
may look like a stuck lyric after presentation/fragment restoration.

Route it through sparse `recordLazy(stage, recycler)` with only numeric
`attempt`, `position` and `visibleCount`. The raw native offset and adapter
details remain in local DEBUG logs, not the IPC. This aggregate-only stage
also skips a redundant 120-view DEBUG tree survey and avoids RELEASE
diagnostic formatting. One Python call-site contract was authored, not
executed. The code intentionally leaves restore and scroll ownership
policy unchanged; a suppressed request is not itself evidence of a bad
restore decision.

## Source-only decision

No further G/H timing rewrite is justified before host/device evidence. Continue to J's native-follow state-machine analysis and K's translation-flash ownership review. All Gradle/JUnit/Python/lint/build/device checks remain deferred to the single final A–K gate by the owner's instruction.
