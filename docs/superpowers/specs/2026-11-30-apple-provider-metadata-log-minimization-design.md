# Apple provider metadata log minimization — design

## Intent and scope

Debug builds of the Apple Music provider write diagnostic messages through
`ProviderLogger` into the hook log, which the app can read and export. The
playback metadata coordinator, catalog identity and response paths, queue
binding, visible-view scan and Media3/data-binding reporting currently
interpolate original song, artist, album, visible `TextView` and resolved-alias
text into those messages.
No playback operation needs the raw text in order to run; these are logging
side effects only.

Remove those text values from the identified provider code paths while
preserving event names, metadata source, catalog IDs, queue IDs, retry
reasons and useful field-presence/hit flags for troubleshooting. The
resulting diagnostics must be able to distinguish an absent alias, a
present title and an empty title without printing private listening data.

## Approaches

1. Central string redaction inside `ProviderLogger`: rejected because a
   free-form formatter cannot reliably distinguish sensitive values from
   harmless status text and may corrupt diagnostic event keys.
2. Replace raw fields at the concrete producer call sites with boolean
   presence/hit fields (chosen): does not alter playback and keeps the
   logging behavior explicit and reviewable.
3. Remove all Apple provider logs: rejected because it would impair
   native timing/metadata diagnostics needed for the A–K device gate.

## Boundaries and acceptance

- No changes to catalog requests, metadata alias resolution, song identity,
  IPC, caching, UI, or notification formatting.
- No raw `title`, `artist`, `album`, visible-view text or resolved-alias
  interpolations in `ProviderLogger` messages in the listed producer paths or in their metadata identity
  diagnostic details.
- Keep the numeric/catalog IDs already present for event correlation; their
  broader privacy policy is outside this bounded correction.
- Shared metadata-flow snapshots may retain nonempty numeric media IDs and
  only the exact enumerated source codes `QM`, `NE`, `KUWO`, `KUGOU`, `LB`.
  Unknown source strings are categorized as `other`; the supplement flag
  is a boolean. Song/artist/title values get a process-secret, short
  HMAC-SHA256 token plus length: equal-length tracks remain distinguishable
  within a process, but their raw text cannot be recovered from a public
  deterministic unsalted fingerprint. A process restart intentionally
  changes the token; compare verified numeric IDs for cross-process traces.
- Reuse a per-thread HMAC initialized with that process key. A compact
  Base64url prefix keeps multi-snapshot checkpoints within the existing
  1,000-character trace detail cap for ordinary metadata. The key is never
  exported or persisted. Debug-only CPU/GC impact still requires runtime
  measurement on the intended host.
- Add an offline regression guard; it is a source check, not Kotlin/Android
  runtime proof. Keep Gradle, APK and real-device gates blocked until run.

**Owner ruling:** The user has repeatedly delegated code-maintenance design
and opted out of per-change approval questions. This scoped logging-only
change follows the existing app-side privacy convention.
