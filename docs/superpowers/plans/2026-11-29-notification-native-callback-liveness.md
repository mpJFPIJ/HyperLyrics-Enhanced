# I-32 implementation plan

1. Author native-callback forwarding source tests for the feature-on
   and feature-off DETACH paths, BIND restore, and failure-safe logs.
2. Add shared pre-detach/prebind cleanup wrappers using I-29's
   best-effort helper; keep `chain.proceed()` outside those wrappers.
3. Guard diagnostics/preparation-failure reports that run on either
   side of the native call without changing their content.
4. Amend fault-injection instructions and maintainer handoff.
5. Perform read-only whitespace/source review and commit I-32, with no
   tests, builds, lint, APK or device tests before final A–K gate.
