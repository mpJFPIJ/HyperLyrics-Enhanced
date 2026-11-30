# I-102 + A–K High 1 source continuation — 2026-11-29

**Source-only continuation; NOT a release or APK approval.**

## I-102: prior-song wave cover fallback

- Confirmed root: a lone weak bitmap was used by `refresh()` without lyric
  song identity, while native color callbacks overwrote it without metadata.
- Added immutable `WaveArtworkSongStamp` (lyric generation, optional song ID,
  title) and weak `AcceptedArtwork` owner. Refresh and delayed renderer/native
  callbacks check live provenance before rescheduling.
- Require positive title/album evidence for media art; artist equality alone
  cannot prove which of two consecutive tracks owns the cover.
- A song transition retires a prior palette when media metadata lags. Native
  palette callbacks can no longer poison the fallback with unverified art.
- Asynchronous work checks live song identity before sampling and UI apply;
  the previous weak source itself is never copied or recycled.
- Independent review found three further lifecycle risks and they received
  follow-up source corrections: obsolete workers now conditionally retire
  their pending token on main; applied and pending palettes carry their own
  song stamps separately from the latest accepted artwork; the root lyric
  sink explicitly retires color state on `clearState()` transitions, even
  without later `updateSong()` events. A failure to restore native colors
  no longer suppresses the attempt to fetch the new song's artwork.
- The native SetLottie color callback no longer recopies the native snapshot
  or schedules a nested metadata lookup during our own holder re-registration.
- Native color clamps now capture the host's newly written native colors
  **before** rejecting an obsolete desired palette; subsequent rollback can
  restore the correct native state after a song change.

## A–K High 1: pronunciation exception blocks translation restoration

- Confirmed source chain: `bindLineWidePronunciation()` formerly called
  pronunciation row bind and native Hangul size fitting before meaning bind.
  An exception could skip meaning binding entirely.
- Added `AppleRowBindFailureIsolation` to retire a failed pronunciation row
  and return `false` even if cleanup fails. Translation binding proceeds in
  the original holder pass; source-cell queries are guarded as well.

## Evidence and remaining gate

- Two new offline source wiring test modules failed before changes; after
  review corrections all **119 Python tests passed** (`python3 -m unittest discover -s
  scripts/tests -p 'test_*.py' -q`). Individual tests were RED first.
- Kotlin/JUnit behavior tests were authored, but **not executed**. Gradle
  wrapper 9.5.0 download still fails with `Network is unreachable`.
- No Android build, lint, APK, Apple Music/NPatch runtime test, or real
  frame/pixel/GC measurement was performed. These changes may need Kotlin
  compile and device adjustments before they can be considered fixed.
- The separate High 2 risk—missing per-cell timing for Japanese↔Hangul
  1:1 layout/highlighting—remains open; a sentence-level clock cannot safely
  invent per-cell timings. E native clipping/mask evidence and G/H/J/I device
  regressions also remain open.
- No remote push, PR, merge, or release was requested in this continuation.
- Remaining reviewer caveat: subtitle/album substring-based positive track
  evidence can be overbroad for very short song titles, and Python wiring
  checks cannot prove the asynchronous Android state machine. These require
  conservative runtime evaluation and actual instrumented transitions.
