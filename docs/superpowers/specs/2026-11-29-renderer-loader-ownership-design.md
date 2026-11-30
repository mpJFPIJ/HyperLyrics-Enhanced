# I-4: SystemUI background renderer loader ownership

## Confirmed source path

`MediaBackgroundRendererPool` stores a
`WeakHashMap<ClassLoader, NotificationMediaBackgroundRenderer>`, but its
renderer holds the exact key as `private val classLoader` and also holds
`MonetApi`, whose `Constructor` and `Field` objects retain classes loaded
by that same loader. Thus both value edges can keep a retired plugin
loader and up to eight cached rendered backgrounds alive even after the
pool's weak key is otherwise unreachable. `releaseAll()` clears on
explicit SystemUI hot reload, but the cache contract cannot rely on
that callback for every host classloader retirement.

## Considered alternatives and selected design

- Weak-reference the renderer in the pool: frees the loader but allows a
  live loader's heavy bitmap/render cache to vanish on each GC, causing
  expensive background rerenders; rejected.
- Replace the weak map with a small strong LRU of loader→renderer pairs:
  bounds memory but deliberately retains the most recent retired loaders
  and may close a still-used renderer if more plugin loaders coexist;
  rejected as a larger lifecycle change.
- **Selected:** keep the renderer strongly cached under its weak loader
  key, but make the renderer's loader and loaded `MonetApi` metadata
  independently weak. A missed Monet handle is re-resolved using a
  still-live loader under the renderer's existing lock. A loader that has
  truly retired can collect without invalidating still-live cached
  backgrounds. Preserve original initial resolution/fallback behavior.

## Constraints and evidence

No changes to image composition, cache sizes (profile 12 / render 8),
thumbnail bitmap ownership, or diagnostics payloads. The JVM test
checks that no direct strong ClassLoader or Monet API field remains;
real loader GC, memory footprint and first-render cost are unverified
until the user-deferred A–K gate. No partial Gradle/JUnit/Python runs.
