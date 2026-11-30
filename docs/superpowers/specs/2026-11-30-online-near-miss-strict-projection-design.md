# Strict online lyric projection — 2026-11-30

## Defect

`OnlineLyricTargeter.fetchBestLyricWithNearMiss` legitimately returns a
provisional low-score candidate in `FetchOutcome.nearMiss` so Apple-specific
callers may independently verify overlapping source lines. The general
`fetchBestLyric` helper currently discards the provisional marker but returns
`.lines`. `LyricProviderImpl` and `LyriconSourceFallback` can consequently
publish the lyrics of a title/duration match with a different artist and
durably cache it under the requested recording's identity.

## Decision

Keep the detailed provisional result for consumers that explicitly verify
near misses; the general helper returns only `FetchOutcome` lines with no
near-miss marker. This is the narrowest safe boundary: it avoids any change to
source scoring, verified hits, or the Apple caller's candidate review.

Alternative of raising `PASS_SCORE` globally rejects legitimate verified
fallbacks. Adding fuzzy song matching in the general helper cannot prove
artist identity and is not appropriate.

## Scope

No API/network/Android build in this batch. Add a pure outcome-projection test,
an offline guard for generic callers, and a diagnostic note. A genuine
provisional match may no longer appear via generic fallback; prioritizing
correct lyric attribution over potentially incorrect lines is intentional.
