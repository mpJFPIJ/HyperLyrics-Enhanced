# Bounded Apple pronunciation language history — design

## Intent and scope

Prevent unbounded process-lifetime retention of Apple Music song IDs in
`AppleLyricsPronunciationState.languagesBySongId` during long listening sessions.
Keep the existing synchronous `languages(songId)` lookup and the latest
language-list semantics intact. This change does **not** alter karaoke timing,
translation selection, native view ownership or on-device acceptance criteria.

## Alternatives

1. **Chosen — concurrent lookup with bounded insertion recency.** Preserve the
   existing `ConcurrentHashMap` for lock-free reads; serialize writes and keep
   a small ordered set of the 256 most recently *remembered* song IDs. When a
   new ID exceeds the cap, remove the oldest ID from both structures.
   Refresh recency when the same song is remembered again. Writes cost at most
   an O(256) list removal, far below lyric row rendering frequency.
2. Synchronized access-ordered `LinkedHashMap`: fewer structures, but every
   per-row language lookup would contend on its monitor and modify recency.
3. Keep only the currently playing song: minimal memory, but late holder or
   callback work referring to the previous song would lose its language data.

## Requirements and verification

- Retain at most 256 distinct song records, including during concurrent writes.
- An update to an existing song replaces its languages and makes it recent.
- Lookups of retained songs are unchanged; an evicted song returns `null` so
  the existing fallback handling applies.
- Exercise expiration, recency, and normal lookup in JVM unit tests. Add a
  lightweight offline source guard because Gradle cannot run in the current
  environment. Run the complete Android CI gate before considering the revision
  verified; device-specific A–K gates remain separate.
