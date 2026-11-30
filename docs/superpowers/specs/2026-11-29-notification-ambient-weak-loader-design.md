# I-10: Notification ambient/theme reflective API loader retention

`NotificationMediaAmbientFlowHooker` has two weak-key maps of plugin
ClassLoaders to strong reflective API bundles: `nativeApis` stores
`NativeMusicBgApi` and `themeApis` stores `CardThemeApi`. Both retain
host Method/Field descriptors, which can point back to the weak loader
key. The singleton tables therefore prevent loader reclamation until
explicit `releaseAll()`, even when the SystemUI plugin was retired.

Reuse the synchronized `WeakClassLoaderValueCache` from I-6 for both.
Keep native-unavailable-loader suppression separate and preserve
`NativeMusicBgApi`'s existing log-on-success *creation*, not on every
cache hit. A still-live API reference remains strong for each callback;
values can be re-resolved after collection without reinstalling hooks.
Do not change ambient flow, color executor, night mode, foreground or
layout decisions.

Structural tests assert both fields use the weak-value cache. These and
all other executable/device checks remain unexecuted until one final
A–K gate. Measure post-GC reflection frame cost, plugin loader
reachability and both ambient/theme restoration paths on device.
