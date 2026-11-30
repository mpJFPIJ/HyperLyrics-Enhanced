# I-6: Notification media reflective ClassLoader ownership

## Root cause

`NotificationMediaCoverStyleHooker.nativeApis` uses
`WeakHashMap<ClassLoader, NativeApi>`. Each `NativeApi` stores host
`Method`/`Field` descriptors; a descriptor retains its declaring `Class`
and that class can retain the map's weak-key loader. The cache itself can
therefore prevent the loader from retiring, despite weak keys.

## Decision

Introduce one synchronized weak-key/weak-value `WeakClassLoaderValueCache`
with lazy recreation, then route the notification cover NativeApi through
it. The factory must only receive the loader on invocation and cannot
capture any loader in the cache instance. A locally returned NativeApi
remains strongly held for its entire hook setup or callback invocation;
`hookedClassLoaders` still prevents duplicate native hook installation.

## Performance and verification

A GC between callbacks may discard the descriptor and force costly host
reflection on the next callback. That is an intentional source-level
tradeoff against permanent plugin classloader retention. Device profiling
must distinguish normal cache hits, after-GC misses, and callback latency.
Failed resolution continues to log a warning and returns null. The test
must prove weak storage and deterministic recomputation after explicitly
clearing a weak reference, without depending on nondeterministic GC.

The user's single final A–K gate precludes executing RED/GREEN tests,
Gradle or device checks during this source pass.
