# I-83: Re-arm wave colors after executor rejects a sample

## Root cause

After I-82 successfully acquires a sampled Bitmap, `IslandMusicWaveColorHooker` records `inputToken`, `pendingToken`, and request number before calling `colorExecutor.execute`. The rejection `onFailure` currently recycles the sample and conditionally clears `pendingToken`, but leaves `inputToken` equal to the rejected input. The same-input early return then replays old `desiredColors` instead of trying to submit again. Shutdown/restart races can reject an otherwise valid request. This is a source-level deterministic state-machine hole, not a reproduced device event.

## Approaches

1. **Chosen:** After rejecting a request, clear its recorded input only when the rejected request and token are still current, and the input is still the one this submission recorded. Preserve newer requests and inputs. Retain the original pending-token clear.
2. Clear all wave state whenever any executor error occurs: can invalidate a newer request that arrived concurrently.
3. Keep the recorded input, hoping native redraw supplies a different Bitmap identity: unchanged artwork then remains poisoned.

## Constraints

- Preserve successful queue/worker path, color cache and Lottie binding.
- Rejecting stale worker submission must never clear a newer request's input.
- JUnit tests are authored only; all executable verification remains final A–K.
