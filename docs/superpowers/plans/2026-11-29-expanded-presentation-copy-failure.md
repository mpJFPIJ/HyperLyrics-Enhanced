# I-19 implementation plan

1. Trace live/fake presentation split and all asynchronous callbacks.
2. Author nullable-copy source regression contracts, unexecuted.
3. Catch presentation copy failure without dropping a valid live render;
   retire stale shared presentation on fallback and recycle nullable
   copies in all cancellation branches.
4. Independently source-review, document device scenarios and commit;
   defer builds/tests to the single final A–K gate.
