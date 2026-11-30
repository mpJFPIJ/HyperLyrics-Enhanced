# I-93 wave bitmap identity metadata guard — design

## Intent and source evidence

`IslandMusicWaveColorHooker.scheduleOptimizedColors` assembles its same-input key
by accessing a foreign/native Bitmap's `generationId`, `width`, and `height`
before reaching `MediaArtworkSampler.sample`, whose metadata probes are already
guarded. If one of those preflight getters throws, the color refresh aborts;
depending on its caller, the exception can escape the main-thread callback.

## Approaches and maintainer decision

1. **Selected: guard only the identity snapshot.** One pure helper evaluates
   the existing key format inside exception containment, validates positive
   dimensions and returns null on exceptional metadata. The scheduling method
   leaves all existing desired/pending/cache state unchanged on failure.
2. Wrap the entire scheduler in `runCatching`: would swallow unrelated
   errors, obscure ownership and make retry conditions unclear.
3. Duplicate the sampler and fingerprint: unnecessary extra Bitmap work.

## Behavioral contract

- Existing identity key format stays `<identity>:<generation>:<width>x<height>:<gradient>`.
- Read native metadata exactly once per attempt, in a predictable order.
- Zero/negative dimensions or throwing getters yield no key, and no sampling
  or token changes; future independent callbacks may retry.
- Never recycle the caller-owned Bitmap. Existing retirement, worker and
  native-color flows remain untouched.
- Tests are authored before implementation, but per the user's explicit
  instruction they are **not executed** until the single final A–K gate.

## Non-goals and verification gap

This cannot verify actual OEM Bitmap getter failures, same-frame rendering,
UI callback cancellation, Apple 6.5.3 mask behavior or the A–K symptom fixes.
