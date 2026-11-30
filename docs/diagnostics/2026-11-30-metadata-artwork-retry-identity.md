# MetadataSource delayed artwork identity guard (2026-11-30)

## Finding

The normal metadata path used the first nonblank, trimmed title line in
`MediaSongIdentity`. The delayed-artwork retry compared the metadata's raw title
to the earlier normalized title. A title such as `"\n  First song\nSecond line"`
could therefore never pass the same-song check when the cover arrived late.
The old check also considered different recordings with the same title equal.

## Change

- `MediaSongIdentity.canonicalTitle` now defines the existing title fallback
  and trimming semantics for both polling and metadata synchronization.
- The retry takes the identifier from the original synchronization and compares
  its full package/title/artist/album/duration key with metadata at image arrival.
- The redundant mutable `lastEmittedDynamicTitle` comparison is removed.
- The existing retry schedule (five attempts, 500 ms apart), `SyncData` contract,
  artwork transformations and notification refresh policy are unchanged.

## Independent review and correction

The fresh-context review of the first commit identified two important
stale-artwork paths and a retry-lifecycle issue:

1. A retry could validate cover A and then `syncToGlobalData` re-read B or
   a coverless A. The retry now passes the verified metadata snapshot and
   safely copied bitmap to sync. Before side effects, sync independently
   confirms that the selected controller and latest song metadata still match
   the expected identifier. Missing playback state or a transient failed sync
   consumes an attempt without publishing stale art.
2. When a new playing session replaced the old controller but had no metadata
   yet, the old job remained alive. Unregistering controllers now invalidates
   their outstanding artwork retries before syncing the successor. The retry
   also checks live controller selection before each attempt.
3. A nonnull native bitmap may still fail `safeCopyBitmap`. Each job now owns
   its attempt counter and checks successful copying before synchronization;
   failures cannot launch new full-budget jobs recursively. Only the current
   job clears its loading state when it naturally finishes. Explicit
   cancellation clears the loading flag immediately. If the snapshot is
   rejected, its temporary copied bitmap is recycled before another attempt.

These paths have additional Python wiring guards and a Kotlin value-level
`canApplyArtworkRetry` test. They have **not** been exercised in a running
Android MediaSession integration test.

## Verification

- RED: new Python offline contract tests initially failed at the old title-only
  branch (3 test methods, 7 failing subchecks).
- GREEN: `python3 -m unittest discover -s scripts/tests -p 'test_metadata_album_retry_identity_contract.py' -v` — 8 passed; the five review-driven test methods also failed before their implementation (the isolated local-counter assertion failed separately before its implementation).
- Full offline suite after the review fixes: `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q` — 280 passed.
- `python3 -m compileall -q scripts` — passed.
- `git diff --check` — passed.
- Kotlin JUnit value tests added for newline/blank-title normalization and
  strict identity fields and retry guard decisions; **not executed**. `./gradlew --offline
  :app:testDebugUnitTest --tests ...` attempts to download Gradle 9.5.0
  and fails with `java.net.SocketException: Network is unreachable`.

## Outstanding validation

These are source-level and offline test results, **not proof of Android 16,
Apple Music 6.5.3, NPatch, actual pixel output, or album-art recovery on a
real device**. A build-capable environment should execute the JUnit suite,
then capture a late-artwork session trace, test line-broken titles, and
verify that a same-title/different-album transition never shows stale art.
