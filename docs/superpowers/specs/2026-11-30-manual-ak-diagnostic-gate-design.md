# Manual A–K diagnostic gate on development branches

## Problem and intent

`android-release.yml` already exists on the GitHub default branch and exposes `workflow_dispatch`, but its stable-development-branch version gate skips every test and build. A green manual workflow can thus be a no-op. The user needs one deliberate, same-revision A–K *build* gate; actual NPatch/Apple Music frames remain a separate device gate.

## Approaches

1. Amend the version gate to admit all manual runs. Rejected because the existing non-PR path decodes signing secrets and creates beta/canary releases or tags.
2. Create a new manual workflow. Cleaner isolation, but GitHub requires the `workflow_dispatch` workflow file on the default branch first; the current work lives only on a fix branch. [GitHub docs](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/manually-run-a-workflow).
3. **Chosen for the user's ongoing unattended execution:** add a mutually exclusive diagnostic job to the *existing* workflow. A manual non-main ref takes the diagnostic job; existing PR/main runs keep their release job. This preserves a workflow already present on default branch, while the diagnostic job has read-only repository permission and never signs or publishes releases.

## Diagnostic job contract

- `workflow_dispatch` on a non-main ref only; select the current ref with the GitHub Actions branch picker. Existing PR/push/main behavior remains unchanged.
- One checkout/revision, JDK21, SDK37, Gradle wrapper. Run Python source contracts, Kotlin JVM unit tests, lint, DEBUG and RELEASE builds, provider ABI, debug APK ZIP/signature checks.
- Upload diagnostic XML/lint reports even when later steps fail; upload only a *temporary-signature* DEBUG APK as a direct single-file artifact when all gates pass. No signing secrets, tags, Git pushes, releases or main-side effects.
- Do not claim this runner produces the existing installed application's updateable signing certificate. A device-side A–K test remains blocked until someone installs a correctly signed artifact and records same-build frames.
- This is a source/workflow change; a real GitHub Actions job cannot run from the local-only branch until the source is available remotely.
