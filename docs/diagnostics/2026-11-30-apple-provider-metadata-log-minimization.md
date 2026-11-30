# 2026-11-30 Apple provider metadata-log privacy continuation

**Status: local source-only correction, not Android/device acceptance.**
Baseline HEAD `141a0379d09cced25b76a44176c2ab3f4a75223c` followed the
lossless cache work. This continuation focuses on debug hook logs exported
from Apple Music. It does not alter metadata or lyric fetch/selection,
notification rewrite return values, bound `TextView` assignments or the
native lyrics renderer.

## Reproduced sources of privacy leakage

The provider's log producers interpolated raw song title, artist, album,
resolved catalog aliases, action-sheet text, native queue/model text and
live `TextView` contents into exportable diagnostic records. These
included MediaSession capture/rewrite and view-bound metadata traces.
`AppleMetadataFlowDiagnostics.text()` truncated but retained the first
64 characters of each private field, and its bounded replay saved those
values in debug checkpoints. Raw name-based artist region keys could also
appear in identity details when numeric IDs were missing.

## Source changes

- Producer-specific logs now emit field-presence, alias-hit, comparison,
  rendered-view counts, request/priority states and existing event IDs;
  catalog resolution, notification rewrites and UI updates still use the
  complete values in memory. Direct raw metadata/visible text is no longer
  interpolated at the identified call sites.
- The shared data-binding debug snapshot emits only text-node counts.
- Metadata-flow snapshots use process-private HMAC-SHA256 identifiers for
  nonblank free-form song/artist strings; a compact Base64url digest allows
  same-process, equal-length values to remain distinguishable without
  exporting the actual content or a static reversible dictionary hash.
  Per-thread `Mac` reuse reduces repeated setup work. Numeric media IDs
  and the fixed `QM`/`NE`/`KUWO`/`KUGOU`/`LB` source categories remain
  readable for event correlation; unknown sources collapse to `other`,
  and supplement state is recorded as a boolean.
- Old log records already on disk were **not** deleted or rewritten. This
  is a future-recording change, not retroactive privacy erasure.

## Evidence, strict limits and review

| Gate | Observed result |
| --- | --- |
| New `test_apple_provider_metadata_log_privacy.py` RED before producer edits | 4, then 10, 18, 21, 25 targeted tests exposed existing raw interpolations in successive cycles |
| Same new source contracts GREEN after edits | **25/25 pass** |
| Whole Python offline suite | **260/260 pass** at final local verification |
| `python3 -m compileall -q scripts`; `git diff --check` | Exit **0** |
| `./gradlew --offline --version` | Exit **1**, `java.net.SocketException: Network is unreachable` downloading Gradle 9.5.0 |
| New `AppleMetadataFlowPrivacyTest.kt` Kotlin behavior tests | Authored, **NOT RUN**; Gradle/SDK unavailable |
| Android/JVM JUnit, both lint variants, APK build/sign/install, Galaxy Buddy3 + Apple Music 6.5.3 + NPatch | **BLOCKED** / not run |

An independent read-only review identified missed MediaSession, action
sheet, playlist row, artist region and Listen Now text leaks, plus a
same-length identity/trace-truncation regression in the first simple
presence/length proposal. The scoped call sites were subsequently patched
and the shared formatter upgraded to short keyed tokens with numeric-ID
and categorical-source handling. The reviewer did not compile or execute
the latest Android code; those findings are addressed **in source only**.

**Reviewer minor deferred:** Some debug reflection `field != null`
presence checks do not distinguish an empty string from a populated
string. This is diagnostic polish, not a functional playback change.

**Known privacy boundary:** Error objects, unrelated exporter modules,
generic lyric diagnostics and numeric track/catalog IDs were not globally
redesigned. The legacy trace buffer accepts caller-provided text, and old
on-disk exported logs may still contain earlier raw values. Do not claim
complete application-wide log anonymity or automatically delete the
user's log history.

## Next real acceptance gate

Freeze one revision and run the repository's pinned Gradle JUnit,
`lintDebug`/`lintRelease`, debug/release APK builds, provider ABI and
signing checks. On the actual Galaxy Buddy3 Android 16 with Apple Music
6.5.3 and rootless NPatch, verify exported logs using distinctive test
track metadata, check DEBUG trace correlation, and re-run the A–K visual
tests. Measure startup and repeated-island-frame impact of the HMAC
debug formatter. No push, merge, tag, release or final APK was created
by this continuation.
