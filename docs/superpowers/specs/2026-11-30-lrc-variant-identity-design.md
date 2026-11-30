# Song-variant-safe online LRC cache — design

## Why

`OnlineLyricSource` sends title, artist, album and duration into `LyricProviderImpl`, and the online targeter uses duration/album to select a source song. On a later lookup `LrcCacheManager` uses only title and artist, so a different recording with identical title/artist can receive a cached lyric timeline from another album or duration. This is a deterministic identity collision (whether any given user has encountered it is not yet established).

## Goals and non-goals

- Prevent known album/duration variants from reading or overwriting one another's online LRC content, translation or pronunciation.
- Keep existing exact title+artist legacy caches on disk. A known recording cannot use a legacy entry as its lyric source; after lyrics are independently fetched, an exact all-lines original text/timestamp match may recover missing translation/romanization fields.
- Preserve literal artist/title identity, filename limits, hash collision protections, byte bounds and atomic backup recovery. Unknown duration (`<=0`) is normalized to absent, and album whitespace is trimmed.
- Do not change search ranking, upstream lyric providers, global song identity, visual/timing renderer, user edits or release behavior.

## Approaches

1. **Chosen: a new versioned scoped file key** for any nonblank album or positive duration, with a length-prefixed SHA-256 identity including title+artist+album+exact duration. The new hash preserves literal UTF-16 code units, including malformed surrogate halves. Legacy key remains the primary lookup only when album and duration are both absent; previously cached annotations are recovered only after the fetched timeline exactly matches every old original line and millisecond. Cost: identified recordings require an online refetch; offline old-only lyric content cannot be proven safe to show. Old files remain on disk.
2. Keep old title+artist key and attempt to infer the version from the last timestamp. Unreliable because songs often have trailing silence and lyric timelines can omit the ending.
3. Always include app package in the new key. Isolates provider preference but prevents safe reuse for a single recording across players and fragments cache much further.

## Test and rollout contract

- Different albums and durations produce different keys; equal identities produce equal keys; blank album/nonpositive duration preserve historical filename exactly; Unicode/unsafe names do not appear in scoped filenames.
- Only the strict scoped file can satisfy a known-variant lookup. Backup recovery is scoped to that canonical name and does not reach into the old key.
- `LyricProviderImpl` supplies album and duration to both cache read and save. Online fetch still receives them unchanged.
- Android JUnit behavioral tests are authored for the real file policy, but unavailable Gradle/SDK limits execution here. Python source-contract regressions can run and must be labeled as structural, not Android runtime proof.
- Malformed surrogate album/title strings must not alias a literal `?` via UTF-8 replacement.
- An original-only refetch can recover legacy annotations only on a complete exact text/time match; offline or mismatched entries never cross variants.
