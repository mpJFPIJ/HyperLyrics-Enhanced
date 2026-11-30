# I-25 implementation plan

1. Trace expanded target, live Bitmap and fake-presentation ownership
   through every callback failure and synchronous native rebind.
2. Author source regression contracts, unexecuted.
3. Add a per-generation exception-safe UI completion boundary and
   view-visible bitmap ownership detection; preserve latest/fake
   presentation leases and clean genuinely unowned copies.
4. Independent read-only review, A–K fault-injection notes, commit;
   no executable checks before the consolidated gate.
