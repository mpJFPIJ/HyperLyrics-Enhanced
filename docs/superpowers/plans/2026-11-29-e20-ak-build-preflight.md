# E-20 Final A–K Build/NPatch Static Preflight Plan

**Goal:** Identify configuration problems that could invalidate the final single-build evidence even when all E mask diagnostics are correct, without prematurely running the forbidden build/CI/device gate.

**Approach:** Read-only comparison of the actual Gradle DSL, wrapper, CI workflow and personal signing instructions. Record exact target versions, debug-only diagnostic requirements, SDK provisioning mismatch and artifact/signature checks. Do not change CI until target platform availability and a final build outcome are confirmed.

**Constraints:** No Gradle/JUnit/lint/CI trigger/APK install. No signing secrets or user credentials copied. Do not push a PR solely for exploratory proof.

## Work

- [x] Compare compile/target SDK, Gradle/AGP/JDK and GitHub Actions SDK provisioning.
- [x] Check DEBUG-only IPC and same-identity NPatch update requirements.
- [x] Document safe final-gate order and conditional SDK mismatch handling.
- [x] Static-check and commit the preflight note.
