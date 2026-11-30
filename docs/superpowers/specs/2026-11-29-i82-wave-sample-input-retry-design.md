# I-82: Do not mark a wave-artwork input handled before its sample exists

## Root-cause evidence

`IslandMusicWaveColorHooker` computes `nextInputToken` from a Bitmap and returns early on a repeated token when no request is pending. The current path assigns `inputToken = nextInputToken` **before** `MediaArtworkSampler.sample(bitmap) ?: return` and `fingerprint(sample)`. A transient null sample leaves `inputToken` marked as handled without any work scheduled. The next event for the identical input sees `inputToken` equal and returns early with potentially stale `desiredColors`, so the sample never retries. A throwing fingerprint additionally leaks the newly owned sample. This is a source-confirmed control-flow/ownership issue, not a reproduced wave reset.

## Options

1. **Chosen:** Acquire and fingerprint sample as one pure owned-sample operation. On a fingerprint failure release the sample. Set `inputToken` only after a valid sample/token exists, preserving retriability after transient failure.
2. Clear `inputToken` only in the null-sample branch: doesn't handle thrown fingerprint/cleanup and duplicates state transitions.
3. Change early-return policy to always resample: adds repeated image sampling to every lyric update and risks performance.

## Constraints

- Preserve existing fingerprint formatting and cache/desired/pending-token branches.
- On failed sampling leave `inputToken` unchanged and avoid queuing work.
- Only release samples owned by the helper on failed fingerprint; successful returns transfer ownership to the existing wave scheduling code.
- Tests written before production, execution deferred to single final A–K gate.
