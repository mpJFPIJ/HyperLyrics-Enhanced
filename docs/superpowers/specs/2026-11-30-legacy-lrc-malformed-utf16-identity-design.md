# Legacy LRC malformed UTF-16 cache identity (2026-11-30)

## Problem and evidence

The historical title/artist LRC filename policy accepts plain names containing
unpaired UTF-16 surrogate code units. `java.io.File` maps distinct high and low
surrogates onto the same replacement byte sequence on Java 21: a disposable
Java source-mode probe wrote a file via the high-surrogate name and found the
low-surrogate name to exist. The other legacy hash path also replaces malformed
surrogates with `?` via UTF-8 encoding. This permits one malformed metadata
identity to reuse a different malformed metadata identity's cached lyrics.

## Chosen behavior

- Continue using historical plain filenames and `hle_` UTF-8 filenames for
  valid Unicode metadata, including supplementary emoji; no cache migration
  or existing ordinary songs' misses.
- For title or artist containing *unpaired* UTF-16 surrogates, choose a new
  `hle_u16_` SHA-256 file keyed by UTF-16 code units with component lengths.
  The filename contains ASCII only, so filesystem replacement cannot collapse
  distinct strings. The existing v3 album/duration key already uses this
  encoding and remains unchanged.
- Never fall back from a malformed new key to an ambiguous old filename.
  A one-time refetch is safer than loading the wrong song's lyrics.

## Alternatives

- Change all title/artist hashes to UTF-16: simpler algorithm, but existing
  valid Unicode `hle_` caches could become inaccessible.
- Disable caching entirely for malformed metadata: safe but forces repeated
  network fetching for a metadata producer that consistently emits malformed
  strings.

## Scope

Modify only legacy LRC filename selection and tests. Preserve cache payloads,
atomic reads/writes, size caps, normal Unicode handling, online fetch policy,
and all UI/rendering paths. Offline evidence cannot establish Android device
integration without the Gradle/SDK/NPatch acceptance gate.
