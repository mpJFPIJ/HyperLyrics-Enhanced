# I-26 — independently restore notification View geometry

`NotificationMediaBackgroundController.restoreMediaBackground` starts
with an exact module-drawable identity check to avoid overwriting a
native image newly painted by SystemUI. Once that check succeeds, it
restores the original ImageView drawable, scale type, padding and
clip-to-outline in one unguarded sequence. A throwing native setter
short-circuits subsequent properties. If drawable restoration already
removed the module Drawable, later `isModuleBackgroundDisplayed`
checks will refuse a second attempt, leaving geometry residue.

Keep the exact existing module-only eligibility check. After it passes,
attempt **every independent property** even if an earlier setter
throws, and always attempt `invalidate()`. Record the first exception
and rethrow it only after attempting remaining properties so callers'
existing per-View recovery logging still observes failure. Do not
restore geometry on a View that now displays a host-native drawable,
because doing so after `chain.proceed()` may clobber fresh native style.

Source contracts are authored without executing; final A–K device
failure injection must verify independent property restore attempts
and native repaint ordering.
