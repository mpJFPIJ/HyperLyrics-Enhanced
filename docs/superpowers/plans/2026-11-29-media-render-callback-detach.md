# I-22 implementation plan

1. Trace notification and expanded worker render/failure delivery and
   confirm that `View.post` retains undelivered bitmap closures.
2. Author source-contract regressions before implementation (unexecuted).
3. Deliver worker results via main-handler callbacks with rejected-post
   ownership cleanup and unchanged request-generation checks; preserve
   layout-on-attach posting.
4. Independently review, record the device matrix and commit without
   executing tests or builds before the final A–K gate.
