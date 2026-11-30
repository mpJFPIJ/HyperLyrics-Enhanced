# E-50 — Original native Paint direct-call inspection

The E-12/E-14 mask analysis currently observes cached mask `Paint` and
host `Q` Paint as separate alpha candidates. A DEX-backed list of
**direct** Paint method calls from the exact original host and its nested
mask class will help identify possible writer sites without changing
or rebuilding the app.

Add `--paint` to the stdlib DEX auditor, enumerate all direct
`android.graphics.Paint` methods from these two classes, inspect all
four original 6.5.3 DEX entries with zero unparsed methods, and record
resulting signatures and limitations. Do not infer the receiver object
solely from a method descriptor; identical `Paint.setAlpha` targets
could apply to different paints. Keep the original APK read-only and
the A–K Android/test gate deferred. No renderer or masks changed.
