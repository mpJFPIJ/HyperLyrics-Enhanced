# A–K manual CI diagnostic source continuation — 2026-11-30

**Status: source gates green; actual GitHub Actions and Android/device gate NOT RUN.**

## Confirmed CI root cause

`android-release.yml` has a `workflow_dispatch` trigger on the existing
default-branch workflow, but the release job's version gate marks a stable
non-main branch `skip=true` before all the real checks. Changing that one
guard to `skip=false` would feed development manuals into non-PR signing,
beta release and canary tag steps. A brand-new standalone workflow could
not be dispatched on a development branch before it exists on the default
branch. These are distinct failures, not reasons to call a no-op green.

## Source correction

- A manual **non-main** ref now selects only the new `diagnostic` job. A
  manual **main** ref, a main push and a pull request retain only `build`.
- `diagnostic` has repository read and Actions read permissions. It does
  not see custom signing secrets, execute `git push`, tag or create releases.
- It runs Python contracts, JDK21/SDK37 Gradle JVM unit tests/lint for
  both variants, DEBUG/RELEASE assembly and provider ABI in one revision.
- Tests/lint XML reports are uploaded even if the build stops. On success,
  it ZIP-checks and verifies the temporary debug certificate, publishes
  exactly one raw APK (without a second ZIP container), waits for artifact
  indexing, downloads that APK and compares actual bytes/SHA-256.
- A post-implementation review caught a reproducible artifact-name collision
  on **Re-run jobs**: the same run/revision would upload the same report and
  raw APK names a second time. Both names now include the run attempt;
  an offline Bash fixture verifies attempts 1 and 2 create distinct APK names.
- The workflow summary explicitly warns that this runner-signed debug APK
  cannot update an installation signed with the user's existing key.

## Evidence and limits

The `scripts/tests/test_ci_android_gate_contract.py` event/ref matrix was
**RED** for development manuals before the job separation and **GREEN**
afterward. Separate RED-first checks covered missing gate stages,
test/report persistence, round-trip download, index waiting and retry
artifact uniqueness. Source suite: `python3 -m unittest discover -s
scripts/tests -p 'test_*.py' -q` reported **211/211**. The changed YAML
parsed with PyYAML's BaseLoader;
`bash -n` passed for all eight diagnostic `run` blocks.

These checks prove neither GitHub's actual job dispatch nor Android
compilation. The source branch is local, no push/merge/PR is performed,
and the user-selected single build gate still requires a runner with SDK37,
the pinned Gradle/Sudachi dependencies, and a same-revision Android 16 +
NPatch Apple Music 6.5.3 device frame capture. A temporary debug APK is
only diagnostic, not an update package.

## How to execute once the revision is remote

Use **Actions → Android Build & Release → Run workflow → the intended
non-main branch**. Confirm `diagnostic` ran and the report bundle contains
real test XML, not only green workflow status. If successful, use the
single-file `*-temporary-key.apk` artifact for an isolated test install;
do not overwrite the user's personally signed app with it. Gate I/J/K
still need actual APK identity, original host, and same-process frames.
