# 2026-11-30 owner continuation — lyric cache fidelity and identity

**Status:** Source-level fixes committed locally; Android/JVM runtime acceptance
is **BLOCKED**, not silently passed. This document supplements the
`2026-11-30-owner-final-audit-handoff.md` checkpoint without rewriting its
historical SHA or claiming a generated installable APK.

## Independently identified source failures

1. `LyricProviderImpl.buildLrcString()` reduced every fetched `LrcLine` to
   timestamp + `content` with centisecond formatting. Its optional
   `translation`, `romanization` and sub-10-ms precision were lost on disk
   and could not survive a subsequent cache read.
2. The cache filename sanitizer mapped distinct artist/title values to one
   path, including `A/B` vs `A_B`. A further independent reviewer found
   that `("A - B", "C")` vs `("A", "B - C")` also collided because
   the readable filename used an ambiguous separator.
3. Historical numbered fallback could read a valid different song's
   canonical `Song (2).lrc` for the absent title `Song`.
4. An old sanitized `A/B` cache stored as `A_B.lrc` could be accepted for a
   literal `A_B` title after the initial collision correction.
5. A damaged/future V2 cache header with LRC-looking text could have been
   misinterpreted as ordinary LRC rather than rejected.
6. The online lyric provider's DEBUG request message persisted raw song
   title, artist and album in the exportable app log.

## Corrections and preserved behavior

- `LrcCacheCodec` now writes a versioned JSON payload containing every
  `LrcLine` field and exact millisecond value. It reads older ordinary
  LRC through the existing parser, and treats invalid JSON, unknown V2+
  versions or CRLF-damaged new headers as cache misses eligible for refetch.
- `LrcCacheFilePolicy` keeps the old readable name only when unambiguous
  (no lossy normalization, no `_`, no component delimiter `" - "`, and at
  most 240 UTF-8 bytes). Otherwise it hashes the complete artist/title
  tuple into a distinct bounded `.lrc` cache filename.
- Cache lookup accepts **only the exact canonical regular file**; never
  a `(2)` alias or a directory. Historical files are not deleted; unsafe,
  underscored, delimiter-containing and numbered legacy files require
  a one-time online refetch rather than risk a different song's lyrics.
- The existing 4-MiB read/write caps, `AtomicFile` write/rollback,
  `Dispatchers.IO`, public provider API, and ordinary safe filename cache
  reads remain unchanged. The app's downloaded lyrics still provide a
  fallback when a cache is absent or malformed.
- The DEBUG lyric request log now records only field-availability booleans,
  source app package and duration; no raw title/artist/album text.

## Evidence and limits

| Evidence | Status |
| --- | --- |
| New offline source wiring tests (filename, codec) | RED before code, GREEN after |
| Updated privacy source test | RED before code, GREEN after |
| Full Python discovery `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q` | **235/235 pass** |
| `git diff --check` | Exit **0** |
| Kotlin JUnit behavior tests | Authored **but not run**; Gradle/SDK unavailable |
| `timeout 18s ./gradlew --offline --version` | Exit **1** before Gradle startup: `java.net.SocketException: Network is unreachable` downloading Gradle 9.5.0 |
| Android lint, APK build/sign/install, Galaxy Buddy3 + NPatch screen tests | **NOT RUN** |

The read-only reviewer initially identified three Important wrong-song
cache possibilities; their narrow source fixes and file-backed Kotlin
fixtures were added after the review. The revised code still needs the
single Android/JVM/ABI/signing/A–K gate on an immutable revision.

**Conscious compatibility limit:** a historical plain-LRC file does not
record its originating artist/title. Ordinary readable caches remain
available for offline continuity, but their *past provenance* cannot be
proved if an older app wrote a collision by stripping surrounding spaces.
Fully eliminating that possibility would require refusing every old
unversioned cache, which would discard existing offline availability.
Future versioned files use the new identity-safe filename policy. Do not
label the residual legacy provenance as fixed.

No remote push, release or newly signed APK was produced by this work.
