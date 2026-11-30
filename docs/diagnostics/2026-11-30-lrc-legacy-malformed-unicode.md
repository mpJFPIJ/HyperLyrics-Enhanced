# Legacy LRC cache malformed Unicode identity (2026-11-30)

## Reproduction and root cause

`LrcCacheFilePolicy.fileName(title, artist)` historically returned a plain
`"Artist - Title.lrc"` name when metadata did not contain forbidden filename
characters. That test did not reject unpaired UTF-16 surrogates. Its fallback
SHA-256 key used `String.toByteArray(UTF_8)`, which replaces such malformed
code units. On this Linux OpenJDK 21 runtime, a disposable Java probe found:

```
UTF8 collision=true
path collision=true
```

The probe wrote via `new File(dir, "Singer - \uD800.lrc")` and found
`new File(dir, "Singer - \uDC00.lrc").exists()` true. This is a real
filesystem collision for different strings, not just a hypothetical digest
collision. A `java.nio.file.Path.resolve` probe instead rejected malformed
input; this cache uses `java.io.File`, so the latter behavior is relevant.

## Fix and compatibility

- Detect unpaired high/low surrogates in *title or artist*; a valid high/low
  pair (e.g. emoji) remains valid Unicode.
- Only those malformed strings select `hle_u16_` filenames hashed from their
  exact UTF-16 code units and length-prefixed title/artist identity.
- Leave all valid-UTF-16 legacy names, including old `hle_` UTF-8 hashed
  filenames, byte-for-byte unchanged.
- Reuse the exact existing UTF-16 digest algorithm in scoped `hle_v3_` key
  construction; album/duration partition semantics and output remain unchanged.
- Do **not** reuse collision-prone old files for malformed metadata. The
  affected rare input may refetch once; serving wrong lyrics is worse than a
  one-time cache miss.

## Verification

- RED: new offline contract test initially failed in its malformed filename
  routing and UTF-16 helper assertions (2 failures; normal filename policy
  assertion already passed).
- GREEN: focused 3 offline checks passed.
- Full offline `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q`:
  **283 tests OK**.
- Python `compileall` and `git diff --check`: both exit 0.
- Kotlin JUnit tests cover distinct malformed title/artist values, disk files,
  valid emoji and exact historical UTF-8 digest; **not run** because pinned
  Gradle 9.5.0 / Android SDK tooling is absent in this environment.

## Remaining verification

These checks do not demonstrate a signed APK, device acceptance, lyric
rendering, Apple Music 6.5.3 metadata production or NPatch behavior. Rerun
the pinned Kotlin suite and the full A–K/I-102 device gate together before
any release claim. No push, merge, release, or APK creation is implied.
