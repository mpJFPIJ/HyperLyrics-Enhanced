# Online LRC recording identity — owner report (2026-11-30)

## Confirmed collision in the former code

`OnlineLyricSource` already forwards `SyncData` title, artist, album and duration to `LyricProviderImpl`. The online search uses album and duration to rank/filter the actual recording. Former `LrcCacheManager` read and saved files selected only from title and artist. Thus two tracks with equal title/artist but different albums or durations shared the same file and could overwrite each other's timed lines. This is a deterministic source-level identity collision; it is **not** direct evidence that the user's A–K UI report was caused by a specific collision.

## Chosen correction

- The legacy two-field `fileName(title, artist)` and `findExistingFile(dir, title, artist)` continue to work and are unchanged in meaning.
- When an album is nonblank or duration positive, a four-field SHA-256 identity selects a new `hle_v3_*.lrc` filename. The `v3` refers to the **cache key version**, not the existing V2 payload encoding. Album is trimmed; unknown duration (`<=0`) becomes zero; the title/artist are not silently normalized. Encoded boundaries include string lengths to avoid delimiter ambiguity. Hashing preserves literal UTF-16 code units so malformed surrogate halves cannot alias literal `?` after UTF-8 replacement.
- Both provider cache read and save pass album and duration from the exact metadata used for online search. Unknown-album/unknown-duration requests still select the old title/artist key. Identified tracks **never** accept an unverifiable legacy lyric timeline, including a legacy `.bak`; scoped files preserve `AtomicFile` backup recovery and 4 MiB limits.
- After a fresh online fetch, a matcher can reuse old translation/romanization line by line **only when every fetched original text and millisecond timestamp matches** the legacy cached list, in order. Newly fetched nonblank annotations take priority. Any changed line, timing, order or count stops all reuse.
- Nothing was deleted or renamed. Translations from an old cache may survive when the fetched recording has an exactly matching timeline. Offline before a fresh fetch, or after a mismatch, access to old annotations is **not guaranteed**. The independent AI translation SQLite store was not changed. This is the deliberate safety cost of avoiding cross-recording contamination.

## Verification

- Before changes: 267 Python offline tests passed.
- Added Kotlin JUnit behavior cases for album, duration, unknown metadata, unsafe Unicode filenames, old-backup isolation, malformed surrogates, and exact-line annotation reuse/mismatch; **not executed** because Gradle 9.5.0 distribution / SDK / Kotlin compiler are unavailable.
- Added five structural Python source checks; observed RED on the old code for missing scoped policy/caller and later malformed-UTF16/reuse gaps, then GREEN. Updated one now-obsolete assertion to expect the new five-argument cache selector.
- Current Python suite: **272 tests pass**; `git diff --check` passed. This is not an APK, Android unit suite, or on-device confirmation.
- No signing, push, merge, APK build/install, Apple Music or NPatch device gate was executed.

## Remaining limits

If both album and duration are unknown, different recordings can still share the legacy two-field filename; the supplied metadata cannot distinguish them. Exact millisecond duration can create additional cache files if a player's reported duration changes slightly across sessions. Cross-app providers still share keys for an equal four-field recording identity. Neither option alters underlying native Apple Music rendering, whose A–K acceptance remains device-blocked.
