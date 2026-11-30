# Manual A–K Diagnostic Gate Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ensure an intentional workflow_dispatch on a non-main development ref actually executes the A–K source/build checks, without enabling a release or using signing secrets.

**Architecture:** Add mutually exclusive job guards to the existing `android-release.yml`, keeping its existing `build` job untouched apart from the job-level guard and introducing an isolated `diagnostic` job. Test behavior by evaluating the parsed job conditions for concrete GitHub event/ref fixtures; check that the diagnostic job has no publishing steps.

**Tech Stack:** GitHub Actions YAML; JDK21; Android SDK37; Gradle wrapper; Python `unittest` and PyYAML for offline validation.

**Spec:** `docs/superpowers/specs/2026-11-30-manual-ak-diagnostic-gate-design.md`

## Global Constraints

- No main/PR release behavior changes; no remote push or workflow execution in this local step.
- No private signing material, tags, or release publication from the diagnostic job.
- Android/JUnit device verification remains a separate gate.

## Review Focus

- Manual stable development branch: exactly diagnostic, never release.
- Manual beta/canary development branch: exactly diagnostic, never tag or release.
- Manual main, push main and PR: existing build only.
- Offline failure or JVM/lint failure: no downloadable APK asserted as passed.
- A completed diagnostic APK carries a temporary debug key, explicitly not updatable.

---

### Task 1: Event and ref job separation

**Files:** Modify `.github/workflows/android-release.yml`; Test `scripts/tests/test_ci_android_gate_contract.py`.

**Interfaces:** Read `jobs.<name>.if` in YAML and select jobs from concrete `github.event_name` / `github.ref` inputs.

- [x] Add RED event/ref fixtures for development manual dispatch, main manual dispatch, main push and PR; check release job cannot run on a development manual ref.
- [x] Run focused `python3 -m unittest discover -s scripts/tests -p 'test_ci_android_gate_contract.py' -v`; observe the expected failure.
- [x] Guard existing build job and introduce the diagnostic job with its opposite guard.
- [x] Re-run focused cases GREEN.

### Task 2: Complete non-publishing A–K diagnostic job

**Files:** Modify `.github/workflows/android-release.yml`; Test `scripts/tests/test_ci_android_gate_contract.py`.

**Interfaces:** The diagnostic job uses single-ref checkout and publishes test/lint report and unsigned-for-update DEBUG APK artifact only after success.

- [x] Add RED checks for single-revision Python→Kotlin/lint→DEBUG/RELEASE→ABI→ZIP/apksigner→raw APK order, reports on failure, read-only permissions and no release/secret side effects.
- [x] Run focused test to confirm the missing behavior.
- [x] Implement minimal steps in diagnostic job; use same pinning as current workflow. Also validate direct-download integrity and artifact indexing with RED-first checks.
- [x] Run focused cases and full Python suite; verify YAML syntax and `git diff --check`.
- [ ] Record the unexecuted GitHub/Android/device status and commit this scoped change.
