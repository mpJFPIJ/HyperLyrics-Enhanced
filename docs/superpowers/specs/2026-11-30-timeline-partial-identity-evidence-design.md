# Timeline partial identity evidence design — 2026-11-30

## User intent and problem

Before the next APK build, eliminate source-demonstrable paths where the
wrong song's lyrics/clock can attach to the active MediaSession. The in-process
timeline intentionally allows missing fields, while cross-process content
requires strict matching.

`TrackIdentity.matchesAvailableFields` checks fields present on both sides,
then currently returns true if *either* side has a mediaId. If one mediaId is
absent and no common title is present, that unverified one-sided ID can make
two otherwise unrelated tracks match. `TimelineContentPolicy.decide` then
accepts that content. `LyriconSource.timelineTrack` allows a blank title from
`song.name.orEmpty()`, so this is a reachable source-level state.

## Choice

Preserve exact package mismatch rejection, QQ Music HD special semantics,
and the both-present mediaId equality short circuit. When one/both mediaId
fields are missing, require both tracks to offer the same *nonblank title*.
Continue checking shared artist and album for mismatches. Incomplete title
metadata should wait for a new content revision rather than be associated
with a potentially wrong playback clock.

Alternatives:

- Always require strict `matches`: rejects legitimate in-process sources
  lacking MediaSession IDs or album/duration.
- Accept matching artist/album without a title: insufficient to distinguish
  two songs on the same album or an unknown next track.

## Non-goals / compatibility

- No new fuzzy title normalization; existing trim and QQ HD behavior stay.
- Do not change renderer row positioning, song source priority, or provider
  track construction in this minimal correction.
- No APK/Gradle invocation in this phase; Kotlin tests are authored and
  runnable only when the pinned Android toolchain becomes available.
