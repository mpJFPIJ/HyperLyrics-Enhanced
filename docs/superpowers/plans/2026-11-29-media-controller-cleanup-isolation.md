# I-23 implementation plan

1. Inspect releaseAll loops, native refresh ordering and fake bitmap
   lease failure semantics.
2. Author source regression contracts, unexecuted.
3. Add per-View exception isolation in notification release/refresh
   and expanded release, preserving conservative fake lease cleanup.
4. Read-only independent review, document A–K failure injection and
   commit; no executable checks before the final consolidated gate.
