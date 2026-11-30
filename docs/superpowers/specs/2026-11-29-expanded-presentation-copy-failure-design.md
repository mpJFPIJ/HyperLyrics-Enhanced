# I-19 — expanded live background when presentation Bitmap copy fails

The expanded-background worker renders one bitmap for the live native
View and copies it into a second immutable presentation bitmap for fake
transitions. That copy currently runs unguarded before `view.post`. A
null return/exception from `Bitmap.copy` can throw away an otherwise
valid live render, strand its original bitmap and leave `renderPending`
set. Reusing an earlier `latestPresentation` after a new track's copy
failure could also expose stale fake-transition art.

The presentation copy is optional. Catch copy failure, keep rendering
the live native background from the successfully rendered original,
and do not call `updateLatest` with a null presentation. Instead,
retire any previous latest presentation so fake transitions fall back
to native painting; already active fake leases must remain valid until
they restore. On stale/cancelled requests, recycle both the original
and nullable presentation copy. Keep fingerprint, request generation,
foreground tint and normal successful rendering behavior unchanged.

Author unexecuted source contracts for null-safe presentation branches,
old fake lease preservation, stale result recycling, and pending reset.
Device gate must simulate copy allocation failure, new-song fake
transition and recent-bitmap GC, plus compare normal screenshots.
