# I-24 — notification media UI apply exception safety

The notification render callback installs its generated Bitmap as an
ImageView background and then tints native text/action/SeekBar Views.
These host View setters can throw on changed SystemUI layouts. An
exception before the existing trailing `renderPending = false`
leaves a permanently pending request, making repeated same-token
binds skip retry. An exception while installing the background can
also strand the generated Bitmap unless ownership is determined.

Treat the main-thread callback as a best-effort transaction. Always
clear pending status for the same still-current request in a `finally`
block. If the callback fails, invalidate the committed token so a
future bind retries. Recycle the generated bitmap **only** when the
currently displayed ImageView drawable demonstrably does not own it.
Recognize direct `BitmapDrawable` and the new BitmapDrawable embedded
inside a module `TransitionDrawable`; when already installed, retain
ownership metadata so later native restoration can recover safely.
Never recycle a Bitmap still reachable from a displayed drawable.

Do not change notification colors, animation duration or image
rendering. Author source contracts without running them; the A–K
gate must inject throwing native drawable/text/SeekBar setters before
and after background installation and verify retries and recycle counts.
