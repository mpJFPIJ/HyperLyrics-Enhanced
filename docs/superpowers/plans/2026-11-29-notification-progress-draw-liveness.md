# I-34 implementation plan

1. Write structural source tests requiring module-only exception
   isolation, unchanged `chain.proceed()`, and weak failure dedupe.
2. Guard progress color application, log a single failure per owner,
   and cool down failed setters for two seconds to protect frame rate
   while allowing transient recovery. Add independently cleared weak
   tracking to release cleanup.
3. Update source diagnostics and final fault-injection runbook.
4. Obtain read-only code review and diff check; commit without running
   any executable test/build before A–K.
