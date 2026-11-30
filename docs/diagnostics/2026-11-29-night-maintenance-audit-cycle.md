# 2026-11-29 unattended maintenance — verified source changes

## Goal and limits

The user requested sustained independent work: repeat **whole-project audit →
minimal fix → regression checks**. This ledger separates source-confirmed
failure paths from Android/device observations. No production APK, Apple Music
runtime replay, or live frame timing was available. No push or merge was made.

Baseline on branch `fix/e7-mask-cache-20261129`: `982900f3`, clean tree,
127/127 offline Python checks. Subsequent Kotlin unit scenarios were added
but **could not be executed**: `./gradlew :app:testDebugUnitTest --offline
--no-daemon` needs the unavailable Gradle 9.5.0 distribution, and the
networked wrapper attempt failed with `java.net.SocketException: Network is
unreachable` before compilation.

## Audit/fix ledger

| Commit | Source-confirmed failure before the change | Bounded change / regression |
| --- | --- | --- |
| `b1577bcf` | An offscreen native-follow candidate waited for the preceding row's four-second scroll cooldown. At expiry, its original 2.5-second transient sample window had elapsed: one empty/SETTLING/reflection-failure sample could strand the row without another observer callback. | Exactly one new bounded transient budget at delivered cooldown; same-row single-dispatch and stale owner checks remain. Android chronology tests and an offline wiring guard. |
| `72928b48` | RELEASE holder rebinds constructed a diagnostic-only native `Layout` line-end snapshot that the DEBUG-only transport would drop. | Early DEBUG guard, before any fallback geometry snapshot; offline source-order guard. |
| `2b5d866e` | Synthetic Hangul painted between a native TextView's internal soft lines applied ancestor Flex alpha to timed spans but not unspanned characters; timed spans also double-counted ancestors if a future group layer was applied. | Own TextView alpha per timed span, one native-ancestor `saveLayerAlpha` around all synthetic ink, shared-fade pre-draw wake even at alpha zero. Offline ownership guards. |
| `791cefb2` | During pause, a real clamped Exo getter sample (e.g. seek 77s → measured 75.5s) was returned but not saved; subsequent null/zero reverted the highlight to unplayed 77s. | Same-player/song, generation-gated remembered paused measurement; unresolved seek-to-zero protection; no interpolation of paused wall time on resume. Kotlin sequence tests and offline source guard. |
| `16c4578a` | Native layout observer, paint repair, and delayed holder bind could each independently start recursive retry chains for the same exact generation; repeated full source scans and fits were possible. | One weak, generation/song/revision-owned retry slot. Preserve the lower retry ordinal for a long fallback budget, and move its callback to any earlier requested deadline. Retired tickets fail identity checks. Kotlin policy and offline wiring guards; device cost unknown. |
| `6bd8592b` | A fractional soft-wrap group fade added a nested canvas layer; a thrown `Layout.draw` could leave the holder's canvas clip/layer unbalanced. | `try/finally` restores the pre-overlay canvas save count. Offline guard. |
| `93f30415` | A slow Exo clock read checked only `lyricsId ?: metadataId`, failing to notice that the *other* identity changed. Coupling an accepted physical seek to lyric ViewModel changes could also drop real seek IPC; conversely a lyric-only guard could publish a false physical position of zero during a pending presentation. | Physical position/seek/worker compare queue playback identity; native Hangul/meaning/follow paint reads compare both observed identity sources. Seek IPC is sent once for an owned player even without a song ID; delayed optional row wake rechecks both owners. Preserve known ADAM/catalog aliases (do not blank a stable unequal pair). Kotlin identity chronology and offline wiring guards. |
| `7608103d` | DEBUG diagnostic only sampled *failed* multi-TextView internal wraps. A safe, successful measured Flex row with an internally wrapped TextView and peer words was invisible to that evidence. | Share a lazy native `Layout` topology summarizer between failed and successful DEBUG stages. Add an independent, privacy-filtered `linewide_verified_native_wrap` budget with counts only; no inferred UTF-16 inner-line splits or UI change. Kotlin privacy and offline guard tests. |

## Additional whole-project audit → fix passes

| Commit | Verified source edge | Change / added regression coverage |
| --- | --- | --- |
| `71a2e4bc` | A failed native scroll snapshot at row 20 could survive a later explicit drag begun on row 0 and surprise-jump back when restoration retried. | Revoke the failed anchor when the user drags any owned row, including index zero. Kotlin scenario and offline guard. |
| `25c3f2ea` | A notification-focus Shizuku networking cut could outlive a canceled Service job; its cancellable delay/restore path could leave XMSF blocked. | Process-wide serialized cut/publish/restore transaction, with restoration in `NonCancellable` and cancellation fencing before mutation. Coroutine scenarios and offline guard. External Binder restoration failure still needs device verification. |
| `23734a9c` | SystemUI could replace only the native album drawable, leaving module padding and clip settings; a later native snapshot would mistake them for native geometry. | Track property override attempts; restore only still-module geometry even after native drawable replacement, without overwriting the host's new image or host-modified geometry. Kotlin ownership tests and offline guards. |
| `128aa3b7` | AI cache clear marks its gate before `scope.launch`; a canceled scope may reject the coroutine before entering its `finally`, indefinitely holding the clear gate. | Once-only completion finalizer invoked by both coroutine `finally` and Job completion, with failed deletion fail-closed. Kotlin canceled-scope tests and offline guard. |
| `aaab61a2` | A Storage Access Framework export could report success when `openOutputStream` returned null. A user-supplied restore document used unbounded `readText`. | Explicit output-open failure and 4 MiB bounded UTF-8 import reader, with JVM byte-stream cases and source guards. |
| `4f95e1d0` | Each metadata tick could restart a still-active fetch with the same raw hash. A completed failed fetch could remain referenced and suppress retry. A separate early new-song `Unit` event could arrive after a new fetch and cancel it. Source switches on an unchanged song also retained stale lyrics. | Input-hash dedup, completed-job retry, source-change invalidation, a monotonic song epoch shared by early notices and `SyncData`, and online cancellation/error propagation. Kotlin policy and offline wiring tests. |
| `fc33884c` | `albumBitmap == null` alone classified every later same-song playback callback as a new song, restarting lyrics whenever no art existed. | New-song only on identity change or newly available native cover; retain a metadata-owned published-art marker independent of renderer timing. Kotlin policy and offline guard. |
| `8d7c833d` | Disabling island/AOD listening or losing notification permission returned without stopping a live lyric ticker; old ticks could keep dispatching. | Cancel the fetch and ticker on gating; reinstall preserved cached lyrics into the scheduler when listening resumes. Offline guard. |
| `1ccc72ea` | Service LRC parser rejected `[mm:ss]`, one-digit decimal and `[mm:ss:cc]` Netease variants. | Support whole seconds, tenths, centiseconds, milliseconds and repeat tags. Kotlin parser cases and offline guard. |
| `36a46bc3` | `lyricInfo` plain-LRC and translation grouping used a stricter timestamp parser than the service LRC fallback. | One shared optional-fraction timestamp normalizer for `lyricInfo` plain-line parsing and paired meaning matching; ELRC word timing intentionally unchanged. Kotlin JSON cases and offline guard. |
| `7bd8d8b4` | Several network clients called `readText().take(limit)`, allocating the unbounded HTTP body first; SSE `BufferedReader.readLine()` and multi-line events could also allocate unbounded text. | Strict nonstreaming response cap, bounded prefix reads for error/fallback bodies, per-line and cumulative SSE-event caps before JSON parse. Kotlin synthetic-reader/SSE tests and offline guards. |
| `fd53dcf6` | Corrupt canonical LRC cache would be read first forever while each refetch saved `(2).lrc`, `(3).lrc` and so on, wasting network and disk. | Deterministic canonical filename and `AtomicFile` replacement, preserving legacy numbered files without deleting data. Kotlin filename and offline structural guards. |

## Further provider, network and cache safety passes

| Commit | Verified source edge | Change / added regression coverage |
| --- | --- | --- |
| `aaf5fbd1` | A provider-pack file could be read into one unbounded byte array before the 16 MiB verifier limit ran, both during install and SystemUI runtime loading. | Cap the input stream while reading in a shared pack reader; Kotlin byte-stream and offline source guards. |
| `3369cc1d` | Official provider catalog and pack downloads allocated the complete OkHttp response before checking their maximum sizes. | Bound catalog to 512 KiB and pack to 16 MiB during download; structural tests. |
| `fe83e38c` | A signed provider catalog restored from disk was decoded from an unbounded cache file. | Limit cached catalog input before decode; structural tests. |
| `b89417fa` | Kugou network JSON and KRC inflate paths could allocate unbounded data. | 512 KiB HTTP and 2 MiB text inflation caps, Kotlin synthetic-reader cases and structural tests. |
| `9196c45b` | Kuwo LRCX body and zlib expansion used unbounded stream reads. | 2 MiB network and 4 MiB inflated caps, Kotlin reader cases and structural tests. |
| `733c8d9b` | Netease anonymous-login and generic encrypted requests called `ResponseBody.bytes()` before decrypting. | 4 MiB streaming cap before AES and parse, Kotlin reader cases and structural tests. |
| `189143ee` | An externally cached LRC could grow without limit and `readText()` on lookup consumed the complete file; cache writes accepted arbitrary-sized lyric strings. | File-length and active stream-read 4 MiB caps; refuse oversized cache writes. Structural tests. |
| `331a0449` | Update checks, changelog pagination and opt-in private GitHub diagnostics read whole API responses before parsing or truncated only after reading. Changelog could also paginate indefinitely when pages stayed full. | Stream caps (512 KiB metadata, 4 MiB release page), maximum 20 release pages, structural tests. |
| `c4ea6188` | Apple Music's Xposed-side compressed song cache read entire disk files in RELEASE and DEBUG, although later zlib output was bounded. | Bounded 17 MiB compressed input with file-length precheck and active stream limit, Kotlin cache-reader cases and structural tests. |
| `07716e90` | QQ Music QRC zlib decoder could grow without limit and spin when an inflater made no progress; encrypted text input also had no size cap. | 4 MiB encoded-text and inflated-body caps, fail-closed no-progress handling, Kotlin zlib scenarios and source guards. |
| `df6cf87b` | QQ Music Retrofit converted the complete HTTP body into model objects without any size gate. | Buffer at most 4 MiB in its application interceptor before converter dispatch, Kotlin HTTP-body cases and source guards. |
| `8ac96764` | LunaBeat catalog's remote song ID was interpolated into a cache filename and could traverse directories, including a hash-mismatch delete. Its write fallback could truncate the previous cache in place. | Preserve safe IDs, hash unsafe IDs into isolated file names, and use Android `AtomicFile` without non-atomic fallback. Kotlin filename cases and structural guards. |
| `0d3c7cfc` | Netease's synchronous Retrofit `.execute()` ran inside a `Dispatchers.Default` context, occupying CPU dispatcher threads during network waits. | Route the request block to `Dispatchers.IO`; source dispatcher regression guard. |
| `e74e26dd` | A legacy root process helper interpolated a caller-provided package into broad `pgrep`/`grep` shell matches, potentially targeting unrelated processes. Root script completion also waited indefinitely. | Delegate validated package stops to the exact-target path, accept only previous kill signals, and cap root shell waits at 30 seconds. Structural regressions. |
| `a8f93f1e` | LunaBeat cached index and TTML were size-checked using `File.length()` but could grow before their unbounded `readBytes()` calls. | Reuse active byte-stream caps after the precheck, guarding races with concurrent disk writes. Structural regression. |
| `0fa4a5a0` | Central's song-change DEBUG logger interpolated the entire structured `Song`, including full lyrics, on every new song. | Log only song presence and lyric-line count, avoiding large string construction and private text persistence. Structural regression. |
| `1d5001f1` | Netease DEBUG logs contained complete decrypted search JSON and full lyric, translation, romanization objects. | Log response counts and lyric-format presence only. Structural regression. |
| `5d655cf4` | App metadata sync DEBUG logs retained raw titles, artists and albums in the app's log file. | Log the availability flags, duration and new-song state without text values. Structural regression. |
| `68d4328e` | Netease search caught `CancellationException` as a generic error, and its lyric fetch could propagate a bounded HTTP read exception beyond the source's normal nullable failure result. | Rethrow job cancellation and return `null` with a content-free error label on lyric fetch failure. Structural guards. |
| `f373756a` | QQ Music also swallowed request cancellation in both source methods, returning empty results as though an active search/lyric request had finished. | Rethrow cancellation before generic fallback. Structural guard. |
| `8cb2a4f4` | Device-info `su` helper bounded its stdout-reading thread but used unbounded `Process.waitFor()` if the output closed before the subprocess exited. | Apply the same timeout to process completion and force termination on expiry. Structural guard. |
| `c1645d02` | App DEBUG logs are persisted under `files/logs/`, and Android backup rules excluded credential preferences but not those potentially sensitive local diagnostics. | Exclude `logs/` from both legacy full backup and Android cloud/device-transfer extraction rules. XML parser regressions. |

## 2026-11-30 continuation: I102 short-title artwork proof

| Commit | Source-confirmed failure path | Narrow fix and proof boundary |
| --- | --- | --- |
| `67c928c3` | A one-character lyric title such as `A` passed `hasPositiveTrackEvidence` against an unrelated stale MediaSession title such as `BAD` by substring alone, even with a different artist and album. Short album substrings had the same problem. | Preserve exact normalized matches at any length; allow fuzzy containment only if **both** sides have at least four normalized characters. Added Kotlin behavior cases and a RED-first offline wiring guard. The Python suite now reports **204/204**; the new Kotlin tests and actual Android cover transition remain unexecuted. |

This correction is limited to **wave color artwork admission**, the two
`IslandMusicWaveColorHooker` entry points that already call this policy.
Other island cover paths use a different title/artist fallback; their host
behavior and the broader stale-metadata problem still require separate
evidence. Long shared substrings remain potentially ambiguous, so this is
not a general proof of same-track identity.

## Behavioral boundaries deliberately preserved

- Original Apple Japanese `TextView`/word/shader/click/seek targets remain host-owned;
  the Hangul interleave does not split source content or fabricate word timings.
- A source row with multiple peer `TextView.Layout` internal lines is **not**
  automatically promoted to one-to-one Hangul inner-line placement. Native
  per-line drawing/spacing requires a device-verified coordinate, clipping,
  and ownership model before modifying native children.
- F/K Korean meaning's very first frame still has a source-confirmed
  asynchronous reconciliation gap (new bind/reattach posts the shared 0-ms
  refresh). A pre-draw mutation of the host's live RecyclerView hierarchy is
  more invasive than the available Android evidence supports; defer with a
  device-frame test rather than claim the white frame is fixed.
- In-place host changes to a controlled mutable Korean meaning's color spans
  are another conditional failure path; a source-owned `SpanWatcher`/snapshot
  recovery needs actual host mutation evidence and Android execution.
- Stable unequal native ADAM and playback content IDs can describe the same
  song. Dual-source validation invalidates *changes while a read is running*,
  not all unequal steady pairs. Ambiguous pairs skip only optional immediate
  seek-to-lyric wake, not the actual seek or normal clock polls.
- Some optional LSPosed log collection/export helpers still drain a privileged
  subprocess before calling their unbounded `waitFor()`. A bounded child-process
  reader or watchdog is needed to guarantee deadlines for a hung root logger;
  a `waitFor(timeout)` applied only *after* a potentially blocking read would
  not solve it. Leave this larger I/O contract change for a device-backed pass.
- An early single-key AI preference (`KEY_HOOK_AI_TRANS_API_KEY`) is deliberately
  retained in the legacy settings file for old Xposed compatibility, even after
  the new private credential file is saved. The new file is backup-excluded, but
  the legacy key needs a compatibility/migration decision before any claim that
  *all* historical credentials are absent from Android backups.

## Verification and device handoff

Offline suite: `python3 -m unittest discover -s scripts/tests -p 'test_*.py'
-q` (baseline 127; after the changes **203/203**). `git diff --check` was run for
each committed scope. These guards are mostly structural; they **do not**
substitute for executing the Kotlin tests or for an Apple Music device frame.

The app-level service, HTTP parser, cache, LRC and media-card cases above
are source-confirmed defensive paths, not evidence that users actually saw
each failure. Newly added Kotlin tests have **not** been executed, because
the environment still lacks the required Gradle distribution and Android SDK.
`git fsck --no-reflogs --no-progress` reported no object corruption; it only
listed unreachable older commit/blob objects. No garbage-collection, branch
switching, pushes or merges were performed.

Once an Android build/device is available, run the `:app:testDebugUnitTest`
gate, then investigate these content-free runtime stages: `linewide_verified_native_wrap`,
`linewide_multiwrap_geometry`, `linewide_visual_rows_interleaved`,
`softwrap_paint_clip`, `translation_painter_inactive`,
`native_follow_dispatch_visible`, and `native_follow_dispatch_unconfirmed`.
Correlate with actual line layout and a recorded white/dark seam frame; do
not infer that a traced sample is the user's original symptom.

### Device smoke-test matrix (not executed here)

| Scenario | Needed observation |
| --- | --- |
| I102 native Apple Music Korean meaning first entrance and next-row seek | Record the very first frame after attach, plus at least one row rebind; determine whether a bright F/K seam remains before the 0-ms refresh. |
| Long Japanese row that *internally soft-wraps* with a neighboring peer `TextView` | Compare DEBUG `linewide_verified_native_wrap` with the visible line count and Hangul positions; do not infer per-word inner line geometry from coarse bounds. |
| Pause → physical seek → null/zero player-position sample → resume | Check highlight stays on last trustworthy paused Exo sample and real seek IPC still arrives once; verify no false zero jump. |
| Rapid song/source switches before online fetch finishes | Confirm old fetches do not replace newer lyrics, same-song retries can recover, and source-change invalidation works. |
| Oversized/untrusted provider or corrupt lyric cache fixtures | Confirm payload rejection returns a usable empty/error state instead of OOM, app crash, or cross-directory cache writes. |
| Notification artwork mutation and focus networking cancellation | Confirm native drawable survives module geometry restoration and XMSF network restoration completes after coroutine cancellation. |
