# Timeline partial identity evidence gate — 2026-11-30

## Confirmed source-level defect

`TrackIdentity.matchesAvailableFields` accepted in-process content if only
*one* side provided a nonblank mediaId even when neither side shared a title.
For example, a lyric source with `package=player.package`, blank title and no
mediaId could be matched to an active MediaSession of the same package solely
because its *anchor* exposed an ID. `TimelineContentPolicy.decide` would
return `APPLY` and send that content to the common timeline. The Lyricon
source's `song.name.orEmpty()` makes blank source titles possible.

## Narrow correction

After the existing package, QQ HD, both-ID, and shared artist/album checks,
partial matching now requires both titles to be nonblank. Title equality is
already enforced earlier. Both-present matching mediaIds still have precedence;
no fuzzy matching or new text normalization was introduced.

## Evidence

- New Kotlin JUnit regression cases exercise no shared title with only one
  mediaId, consumer `DROP_WRONG_TRACK` behavior, exact-title fallback, and
  both-present-ID priority. **Authored, not executed** without Kotlin/Gradle.
- Offline Python contract test RED on the original one-sided-ID condition,
  GREEN after correction: 2 tests passed.
- Full `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q`:
  **285 tests passed**. Python compileall and `git diff --check`: exit 0.

## Limits

This establishes a logic bug and source-level corrected control path, not
visual parity. The real Galaxy Buddy3 + Apple Music 6.5.3 + rootless NPatch
seek/highlight/row layout gate and pinned Kotlin unit tests remain unrun.
No APK was built, installed, signed or released.
