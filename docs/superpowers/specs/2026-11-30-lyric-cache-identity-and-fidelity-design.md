# Lyric Cache Identity and Fidelity — Design

## Intent and constraints

Online lyrics must remain the same after disk caching: original line text,
start time, translation and romanization, including exact millisecond timing.
Different artist/title inputs must not share an on-disk cache file solely
because a filesystem sanitizer replaces characters. Preserve readable
existing safe-name cache files and read older plain-LRC content without a
forced migration or deletion. Keep the current 4-MiB per-file read/write
limit, `AtomicFile` commits, IO dispatching and caller-facing fallback flow.

This is a bounded offline-cache correction, not an Apple Music native
layout/paint change, a new online source, or a new global song identity
policy. Repeated versions of one title with different albums/durations are
outside this local file-name fix and require separate matching evidence.

## Approaches evaluated

1. **Append custom translation tags to plain LRC.** Minimal disk format
   change, but escaping arbitrary multiline texts, ordering and duplicate
   timestamps would create another bespoke parser and fragile metadata.
2. **Versioned JSON using the app's existing kotlinx.serialization plugin
   and dependency (chosen).** `@Serializable` explicit line DTO, a short
   header distinguishing the new content from old LRC, and ordinary JSON
   escaping. Old plain LRC continues to use `LrcParser` with no ambiguity.
3. **Database migration.** Transactional identities but high complexity,
   duplicate storage mechanism, migration risk, and much larger blast radius.

For filenames, retain old readable `"Artist - Title.lrc"` only when the
original inputs satisfy the old sanitizer, contain neither `_` (the old
sanitizer's replacement character) nor the component delimiter `" - "`,
and fit in 240 UTF-8 bytes. Otherwise use a lowercase SHA-256 digest over
the exact original artist/title tuple. `A/B` and `A_B` must both avoid
the old ambiguous canonical path. A source identity containing `" - "`
must not collide with a different split of the same components. Do not
delete existing files, but do not trust unidentifiable old aliases.

**Review ruling:** Remove the prior `(2).lrc` numbered fallback entirely:
`Song (2)` is a valid *different title*, not proof of a duplicate cache.
Ordinary unambiguous legacy LRC files stay readable. Historical underscore,
delimiter, or numbered caches stay on disk but may require a one-time
online refetch. Historical trim-only aliases can still be unverifiable;
forcing a complete purge of all plain-LRC caches would violate the user's
cache-retention requirement. The remaining provenance risk is documented,
not represented as a formal identity proof for old unversioned files.

## Interfaces and observed behavior

- `LrcCacheFilePolicy.fileName(title: String, artist: String): String`: stable
  for the same exact inputs; safe readable names retain their old spelling;
  sanitization collisions produce distinct paths; result fits filesystem
  filename byte limits and never includes a directory delimiter.
- `LrcCacheFilePolicy.findExistingFile(dir, title, artist)`: select only the
  exact canonical regular file; never a numbered alias or a directory.
- `LrcCacheCodec.encode(lines: List<LrcLine>): String`: versioned JSON with
  original text, nullable translation/romanization and full millisecond
  start time, preserving line order.
- `LrcCacheCodec.decode(text: String): List<LrcLine>?`: legacy LRC parsed
  with existing parser; valid v2 restores all fields; malformed v2 returns
  `null` so the existing source refetches rather than falsely using it.
- `LrcCacheManager.getLyricFromCache(...)`: returns decoded lines rather
  than a raw string. `saveLyricToCache(...)`: accepts the original lines,
  not a hand-reformatted LRC that discards fields. `LyricProviderImpl` does
  not change its public `ILyricProvider` contract.

## Proof and limitations

Author Kotlin/JVM behavior tests for safe-name continuity, name collisions,
long Unicode metadata, versioned round trip (including newlines and
translations), legacy plain LRC, invalid new payload and millisecond
precision, actual file-backed selection and numbered title disambiguation.
Offline structural checks can validate call wiring in this
environment but **cannot prove Kotlin behavior or APK compatibility**.
Do not label the Android gate passed without running Gradle JUnit, lint,
build/ABI/signature and the real Galaxy Buddy3/NPatch device gate. No
remote push or release is part of this design.
