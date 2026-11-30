# Pre-build comprehensive correctness audit — 2026-11-30

## Scope, evidence, and constraints

User requested exhaustive source review and fixes to be available for **the next build**. This session intentionally did not run Gradle, compile Kotlin, install an APK, change hosting, or push. Multiple independent read-only source audits and two independent post-change code reviews were used. All numerical test counts in this ledger refer to offline Python tests, not Android/JVM instrumentation.

Final pre-build offline gate: `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q` — **305/305 pass**; `python3 -m compileall -q scripts` and `git diff --check` also pass. Kotlin tests remain unexecuted by request.

## Fixed from reproducible source paths

| Area | Root cause | Remediation and regression evidence |
|---|---|---|
| Timeline identity | One-sided media ID could match despite no shared title | Require nonblank matching titles when only one side has ID; negative/positive Kotlin cases and Python source guards |
| Online candidate trust | Near miss passed through generic verified-lyrics projection | Reject provisional lines in generic fetch, retain detailed candidate for Apple reconciliation |
| Lyric scheduler | Ticker captured the old lines list and survived null replacement | Read the live list on every tick and clear ticker when lyrics are removed |
| Service publication | Fetch completion wrote state from IO concurrently with new-song events | Serialize metadata, song notice, scheduler and notification commits on service Main; fetch/parser remains on IO |
| Current playback | Fetch returned with stale `isPlaying`/position snapshot | Apply results only to latest accepted same-epoch snapshot |
| Main latency | Main-only service migration put palette computation on UI thread | Offload palette extraction to Default; check epoch after suspension |
| Initial session | Non-replay flow could drop media snapshot before collector subscribed | Replay one newest media snapshot and song notice |
| Source metadata | AUTO ignored changed fallback LRC; 32-bit hash collision; stale B request could win after A→B→A | Structural nullable-string input identity, both AUTO fields, cancel mismatched fetch even when old cache is already usable |
| Online retry | Offline/timeout miss could become permanent empty result for unchanged track | Up to two delayed in-song retries, generation/song cancellation, and no-lyric placeholder while awaiting retry |
| LRC annotations | Earlier source claimed later row's exact / near-exact translation | Exact-time reservation then nearest-pair streaming alignment using O(N+M) candidate memory |
| Kuwo | Same-time plain annotation attached to previous timestamp; header/indent mismatch | Pair with next same-time original; retain translation + romanization triple; normalize line indentation and detect header-bearing payload |
| AI cache | Delimiter injection and lossy UTF-16 could alias other song's translation/pronunciation/deletion group | Shared lossless UTF-16 special-case encoding; existing ordinary keys retain identity |
| Timeline clock | Same-track content update reset fresh source clock | Reset only for new-track applies (onTrackChanged already resets) |
| Native Korean meaning | No clock and multi-active native rows could light sole available painter | Require singleton native active source row before choosing meaning |
| Native reading | Single-TextView soft wrap bypassed trailing native peer guard; punctuation disabled all word opacity; pending rebind omitted alignment flag | Reuse native overlap gate; preserve identical punctuation slots; update opacity alignment on compatible rebind |
| SystemUI marquee | Posted start callback mutated rebound/paused views | Capture bound model and generation; revoke pending start on pause/role/playback change without resetting already-running progress |
| Session switch | Controller B missing metadata left A's ticker/text/art showing; paused poll missed same-token changes | Emit empty SyncData with fresh epoch when selection becomes unreadable; poll paused tracked state; explicit clear of all artwork variants |
| LunaBeat catalog | Failed disk write still persisted new ETag, future 304 loaded old index | Persist validator only after atomic write; validate revision on disk before short-circuiting same-revision manifest |
| NetEase | Retrofit could buffer response before bounded reader; rejected cookies reloaded from prefs | `@Streaming` ResponseBody, bounded byte reader, remove persisted credentials on 301/401 under init lock if request cookies still current |
| Diagnostic privacy | Fallback log exported raw titles/artists, scoring log exported album strings | Log metadata-presence flags and source/status instead of raw content |

## Source-confirmed or device-dependent follow-ups (not claimed fixed)

1. **Network cancellation/timeouts:** Several legacy providers call synchronous `.execute()` inside coroutines. Coroutine timeout/cancellation cannot stop an already-blocking socket call. This deserves call-level `Call.cancel()` propagation and controlled fake-server timeout tests before release.
2. **Online status specificity:** Provider `null` conflates stable no-match, opt-out, and transient transport errors. Bounded retries reduce the impact but typed failure states and network-aware backoff need integration tests.
3. **MediaSession clock fidelity:** Raw `PlaybackState.position` can be stale and non-1× playback speed is not carried end-to-end. Need sampled-time/speed policy and on-device seek/resume validation.
4. **Artwork-only recovery:** Some same-song cover refreshes still route through a full new-song presentation and can restart lyrics; disentangle artwork generation from track epoch after device evidence.
5. **Preferences while paused:** Lyric-source settings may not trigger a fresh snapshot if player state is stable. Preference listener/refresh and lifecycle tests pending.
6. **Apple meaning/scroll visuals:** Overlay alpha handoff, offscreen follow-on-resume, and native gesture/scroll interaction remain frame/host gated. Source fixes alone cannot verify absence of flicker or actual Apple Music 6.5.3 host restrictions.
7. **Notification fallback:** Static no-lyric presentation may still use dynamic title in a path that ignores its target text; evaluate exact desired UX in one instrumented build.
8. **Provider edge formats:** Multi-row, same-timestamp annotation semantics beyond translation/romanization and duplicate same-time annotation ownership require captured provider fixtures.
9. **Coverage limitation:** New Kotlin JUnit tests were written but not executed; source guards are weaker than real Kotlin compilation and Android UI tests.

## Next-build gate (run only when the user requests the build)

1. Obtain Android SDK and Gradle wrapper distribution in a stable environment. From repository root run `./gradlew :app:testDebugUnitTest :app:assembleDebug` to catch compiler, test and manifest/resource errors.
2. Inspect any Kotlin/JUnit failures first; do not promote an APK until they pass. Test MediaSession A→B→A, network fail→recovery, same-track lyric revision, no-clock multi-native Apple rows, wrapped Japanese source with overlapping translation peer, and delayed marquee callback on real device.
3. Collect screenshots/traces for highlight alignment, opacity, AOD notification, long-lyric scrolling, paused→resume, album art recovery and rotation before claiming pixel correctness.

**Status:** source changes and offline checks are prepared for a single later build; APK/device correctness remains unverified by explicit user constraint.
