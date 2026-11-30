# I-102 — Song-scoped artwork fallback provenance

## Purpose

Prevent SystemUI's wave palette from using an earlier song's artwork after
lyric/song transitions, metadata lag, or native callback retries. Retain the
same-track preference-refresh fallback when it has verifiable provenance.

## Current cause

`IslandMusicWaveColorHooker.lastArtworkRef` stores a `WeakReference<Bitmap>`
without song identity. `refresh()` dereferences it after MediaSession failure
without comparing the current song, and `SetLottieColorHook` overwrites it
without metadata verification. A native callback can also directly schedule
colors from its unverified bitmap if MediaSession refresh fails.

## Behavior and boundaries

- Capture a weak artwork only with an observed lyric-song generation and
  nonblank song identity, plus positive media-title/album evidence; use it
  only while that exact generation and identity remain.
- A delayed UI-posted update rechecks its origin generation before scheduling.
- Native callbacks without trustworthy track metadata must not replace the
  accepted fallback or trigger unverified palette sampling.
- Never recycle or copy a Bitmap owned by the host. After invalidation or GC,
  keep/recover host-native colors rather than paint an earlier song's palette.
- Do not change Apple native lyrics highlight, shader, or word timing.
- Keep caller-owned weak retention and the existing bounded MediaSession retry.

## Alternatives

1. **Chosen:** Store song-generation metadata next to a weak bitmap and
   validate on reuse; smallest change with explicit provenance.
2. Clear the cache on any mismatch: safe but forfeits legitimate same-song
   offline preference refresh.
3. Permit old bitmaps until media changes: preserves color but repeats the
   precise cross-song regression I-102 is intended to prevent.

## Acceptance

Tests distinguish same-generation reuse, different generations with the same
title, unavailable identity, expired weak bitmaps, and native unverified input.
Final Android unit/build and live album-art transitions remain separate gates.
