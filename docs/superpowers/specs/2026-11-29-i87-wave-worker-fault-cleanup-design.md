# I-87: Wave sample cleanup and diagnostics cannot suppress result delivery

## Evidence

After the I-86 result-post guard, the wave `colorExecutor.execute` task still calls `HookLogger.e` directly in its palette-extraction catch and `sample.recycle()` directly in its `finally`. A throwing logger or bitmap recycler escapes that task before it reaches the guarded main-thread result submission, leaving the same active `pendingToken` stuck. This is a source-confirmed exception chain; occurrence on the user's host remains unknown.

## Approaches

1. **Chosen:** A pure owned-wave-sample extraction helper catches extraction/reporting errors, always attempts safe release and returns null on failure. The worker can then post a null result and clear the existing input/pending state using I-86's delivery path.
2. Catch only `HookLogger.e`, leaving `recycle()` able to suppress the result.
3. Move recycling after result post, which can retain a temporary Bitmap across UI work and leak on post errors.

## Constraints

- Retain single background extraction, cache/palette behavior, request identity and main post ordering.
- Safely recycle stale-request samples before early return.
- Do not swallow native UI application errors as part of bitmap cleanup.
- Author tests first but defer execution to the final A–K gate.
