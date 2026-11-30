# High 2: independently verified Hangul/native-clock ownership — 2026-11-29

## Scope and root cause

This is a bounded continuation of the previously reported Japanese-source /
Hangul-reading 1:1 timing issue. It does **not** replace Apple Music's native
renderer or create syllable timestamps. The earlier I-102 wave-artwork fix is
already in commit `ce725f06`/`b6843c6d` history and is not bypassed here.

`AppleTimedPronunciationHighlightPolicy.splitVerifiedKana()` previously
required a **strictly positive rest** between at least two actual Apple word
clocks before it would use an independently reproducible Kanji/Kana phonetic
fragment boundary. For `脳|みそ` / `노|미소`, real native intervals of
`[1000,1300]` and `[1300,1900]` therefore fell back to one grouped clock,
even with an exact source-authenticated `脳みそ → 노미소` token. A timestamp
rest is not sound-boundary evidence; independently verified Japanese source
fragments are.

The same code had coupled sound segmentation to **valid timed** native words.
If `脳` had no valid timestamp but `みそ` did, the entire verified provider
token stayed unsplit and the real `みそ` clock was lost.

## Source changes

1. Treat directly adjacent, nonoverlapping real native word clocks as distinct
   clocks when their source/reading fragment correspondence is independently
   proven. Unknown Han/han splits remain indivisible.
2. For a native word vector whose **complete concatenated source identity**
   matches the current source line, use even untimed native cells to establish
   *source/phonetic segmentation only*. The downstream `verifiedUnits()` still
   creates timed Hangul units exclusively for words with valid original Apple
   clock intervals.
3. Retain the former partial-vector matching path when the native word vector
   does not reproduce the entire source. Do not manufacture the missing cell's
   clock, or infer Korean syllable lengths from Japanese character counts.

Kotlin behavior regressions cover adjacent valid `脳|みそ` clocks, missing
prefix and suffix clocks, and two unknown `世|界` fragments that cannot gain
invented per-word sound boundaries. An integrated row projection regression
checks that a genuinely untimed first source row does not borrow the valid
second row's karaoke window. Overlapping native clocks and non-additive Kana
digraph boundaries also refuse invented word ownership. An offline Python
source-path guard
captures the intended implementation gates; it is **not** a replacement for
executing the Kotlin behavior tests.

## Verification boundary

- Before production edits, the offline source regression failed on the
  positive-rest check; after edits the focused guard passed.
- `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q`:
  **121 tests passed**.
- `git diff --check`: passed.
- `./gradlew :app:testDebugUnitTest --offline --no-daemon`: **blocked** before
  Gradle/Kotlin compilation because the wrapper cannot download Gradle 9.5.0
  (`java.net.SocketException: Network is unreachable`).
- No Android build, APK, Apple Music runtime instrumentation, device replay,
  or native-vs-Hangul pixel-level alpha comparison has passed. **Release
  approval is not claimed.**

## Still open

Where the selected reading provider supplies no source-to-phonetic map for
multiple independent unknown Kanji sounds, there is no legitimate 1:1
segmentation. A whole-line fallback can still collect after the final source
Flex cell. A single whole-line clock cannot safely drive separate Hangul
visual rows; such rows retain unanimated readings rather than fabricated
per-row karaoke windows. Multi-child `TextView` internal wraps remain guarded
until matching host geometry is available.

Next verification gate: execute Kotlin JUnit and an Android/Apple Music
6.5.3 playback capture for source word clocks, provider span ownership,
measured physical rows, native word opacity, seek/repeat, and holder reuse.
