# I-75: Contain malformed island extras during media package detection

## Evidence and goal

`IslandProbeUtils.extractExtras` and `hasMediaPendingIntent` already guard reflection/parceled-bundle faults, but the intervening `extras.getString("miui.pkg.name")` executes outside error containment. A malformed native Bundle can throw when accessed; at the album-style hook boundary that aborts all remaining post-native cover styling. Treat unknown/malformed package metadata as non-media for that probe, allowing independent hook work to continue where the caller supports it. This is a source-level exception path, not a reproduced host stack trace.

## Approaches

1. **Chosen:** Isolate the package getter in a small pure `safeMediaIslandPackageName` helper and return null on missing, blank or throwing input; reuse existing pending-intent validation.
2. Wrap the whole island-style hook body in another catch; existing hook boundaries do so already, but still discard all later style work when an exception occurs.
3. Trust `Bundle.getString` because it normally returns null for missing keys; it can still throw on unparcel/runtime errors.

## Boundaries

- No change to the extras key, media PendingIntent requirement, or valid package value.
- No new logging of user app package names or raw exception values.
- Unit tests first, but all test execution deferred under the user's single A–K gate rule.
