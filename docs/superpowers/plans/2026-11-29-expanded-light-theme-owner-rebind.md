# I-15 implementation plan

1. Inspect the View-anchored `ViewThemeState` and native target resolution.
2. Author source regression contracts before changing implementation.
3. Rebuild state when expanded child or mini bar identity changes.
4. Reapply from the native background-update callback even if the child
   changed before the next binder/theme update.
5. Select the current native child when restoring the appearance.
6. Independently review source, document remaining host unknowns, and
   commit; defer all executable tests to the consolidated gate.
