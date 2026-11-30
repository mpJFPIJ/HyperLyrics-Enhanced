# I-61 — private island Drawable field cache and classloader identity

## Confirmed ownership and correctness flaw

`IslandBackgroundColorSampler.privateDrawableFields` was a process-wide
`HashMap<String, Field?>` indexed by fully qualified native class
**name**. A cached `Field` retains its declaring Class, so the static
map can pin a retired SystemUI/plugin ClassLoader indefinitely. On a
new loader defining the same named native class, the old `Field` can
be returned for an instance from a different runtime Class: reflective
`Field.get` fails rather than discovering that new class's drawable.
Negative `null` entries are also keyed only by name, so different
runtime classes can inherit an old class's false-negative outcome.

## Choice

Index by the actual `Class<*>` identity under one lock. Use weak Class
keys and weak `Field` values so a reflective Field cannot retain its
own weak key through its declaring Class or superclass. Cache a
non-referencing marker for no-field results; on GC of a successful
Field value, recompute it for a still-live Class. Preserve superclass
search up to (but excluding) Android `View`, private accessibility,
nullable fallback and existing native behavior.

Encapsulate the logic in a small `WeakClassFieldCache` so JVM tests can
exercise two different Classes with identical simple names, successful
reuse, deterministic weak-reference clearing, and negative caching.
Avoid strong-string key maps, strong `Field` values, per-frame full
reflection, or tying the lookup lifetime to a global loader object.

## Deferred evidence

No actual classloader unloading or Android native drawable replacement
is proven by structural tests. Native class reload/GC, first lookup
after GC and album-gradient frame time must be captured in final A–K.
No executable tests/build/lint/CI/device operations during I-61.
