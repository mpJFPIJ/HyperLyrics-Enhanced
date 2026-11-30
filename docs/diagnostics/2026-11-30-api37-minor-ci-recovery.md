# Android 37.0 CI package identity recovery — 2026-11-30

## Evidence

- GitHub Actions run `46427886578`, commit `071e00fc`, attempts 1 and 2 both
  stopped in `Setup diagnostic Android SDK` before Python, Kotlin/JUnit,
  Android Lint or APK build could run. The fatal line was:
  `Warning: Failed to find package 'platforms;android-37'`.
- The Android 17 SDK repository publishes `platforms;android-37.0`, not
  `platforms;android-37`. GitHub's runner team confirmed that spelling and the
  target-hash mismatch in https://github.com/actions/runner-images/issues/13859.
- Google's Android Gradle Plugin documentation supports explicit minor API
  levels through `compileSdk { version = release(37) { minorApiLevel = 0 } }`:
  https://developer.android.com/build
- The project uses AGP 9.2.1, above the 8.13.0 floor for the expanded DSL.

## Minimal source correction

1. Request `platforms;android-37.0` in **both** diagnostic and release SDK
   setup steps, preserving `build-tools;34.0.0` for the existing signature gate.
2. Compile explicitly against release(37), minorApiLevel 0. Do not change
   `targetSdk = 37`, the app version, API behavior, or user signing identity.
3. Tighten `scripts/tests/test_ci_android_gate_contract.py` so the exact
   requested platform must match the Gradle major/minor SDK selection.

## Verification and gate

Both modified source contracts failed before the correction, then passed;
all 306 offline Python tests and `git diff --check` passed locally.
The remote Android job must still run on this **new** revision. The failed
`071e00fc` run is environment evidence, never evidence that Kotlin tests pass.
The temporary diagnostic signature cannot update the user's personal-signed
installation; device A–K acceptance remains blocked until real-device proof.
