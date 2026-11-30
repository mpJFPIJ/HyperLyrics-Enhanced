"""Verify that CI declares its actual compile SDK and offline contract gate.

This is an authored source contract, not a claim that GitHub Actions or the
Android 37 SDK has been provisioned successfully on a hosted runner.
"""

import os
import re
import subprocess
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


class CiAndroidGateContractTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.workflow = (ROOT / ".github/workflows/android-release.yml").read_text(encoding="utf-8")
        cls.job_conditions = {}
        current_job = None
        for line in cls.workflow.split("\njobs:\n", 1)[1].splitlines():
            match = re.match(r"^  ([A-Za-z_][A-Za-z_0-9-]*):\s*$", line)
            if match:
                current_job = match.group(1)
                cls.job_conditions[current_job] = "true"
            elif current_job is not None:
                guard = re.match(r"^    if:\s*(.+)$", line)
                if guard:
                    cls.job_conditions[current_job] = guard.group(1)

    def selected_jobs(self, event: str, ref: str) -> set[str]:
        """Evaluate the two GitHub job guards for concrete trigger fixtures."""
        selected = set()
        for job_name, guard in self.job_conditions.items():
            condition = guard.strip()
            if condition.startswith("${{") and condition.endswith("}}"):
                condition = condition[3:-2].strip()
            expression = re.sub(
                r"github\.(event_name|ref)",
                lambda m: repr(event if m.group(1) == "event_name" else ref),
                condition,
            ).replace("&&", " and ").replace("||", " or ")
            expression = re.sub(r"\btrue\b", "True", expression)
            expression = re.sub(r"\bfalse\b", "False", expression)
            if eval(expression, {"__builtins__": {}}, {}):
                selected.add(job_name)
        return selected

    def diagnostic_job(self) -> str:
        return self.workflow.split("\n  diagnostic:\n", 1)[1].split("\n  build:\n", 1)[0]

    def test_manual_development_branches_execute_only_safe_diagnostics(self):
        for ref in ("refs/heads/fix/e7-mask-cache-20261129",
                    "refs/heads/8.2.2-beta", "refs/heads/8.2.2-canary"):
            with self.subTest(ref=ref):
                self.assertEqual({"diagnostic"}, self.selected_jobs("workflow_dispatch", ref))

    def test_existing_main_and_pr_triggers_still_select_only_release_build_job(self):
        fixtures = (
            ("workflow_dispatch", "refs/heads/main"),
            ("push", "refs/heads/main"),
            ("pull_request", "refs/pull/123/merge"),
        )
        for event, ref in fixtures:
            with self.subTest(event=event, ref=ref):
                self.assertEqual({"build"}, self.selected_jobs(event, ref))

    def test_diagnostic_job_runs_full_gate_on_one_pinned_revision(self):
        source = self.diagnostic_job()
        required_stages = (
            "actions/checkout@v6",
            "python3 -m unittest discover -s scripts/tests -p 'test_*.py' -v",
            ":app:testDebugUnitTest :app:lintDebug :app:lintRelease",
            ":app:assembleDebug :app:assembleRelease",
            "scripts/verify_official_provider_abi.py",
            "unzip -tqq",
            "apksigner\" verify --verbose --print-certs",
            "- name: Upload diagnostic APK directly without ZIP wrapping",
        )
        for stage in required_stages:
            self.assertIn(stage, source, stage)
        self.assertEqual(sorted(source.index(stage) for stage in required_stages),
                         [source.index(stage) for stage in required_stages])
        self.assertIn("platforms;android-37.0", source)
        self.assertIn("java-version: '21'", source)
        self.assertIn("gradle-version: wrapper", source)
        self.assertIn('ciBuildCommit="$GITHUB_SHA"', source)
        self.assertIn('ciBuildRun="$GITHUB_RUN_ID"', source)

    def test_diagnostic_reports_remain_on_failure_and_apk_is_temporary_key(self):
        source = self.diagnostic_job()
        self.assertIn("if: always()", source)
        self.assertIn("app/build/test-results/testDebugUnitTest/**/*.xml", source)
        self.assertIn("app/build/reports/lint-results-*.xml", source)
        self.assertIn("archive: false", source)
        self.assertIn("temporary-key.apk", source)
        self.assertIn("not updatable", source.lower())

    def test_uploaded_diagnostic_apk_is_downloaded_and_verified_again(self):
        source = self.diagnostic_job()
        actions = (
            "- name: Upload diagnostic APK directly without ZIP wrapping",
            "- name: Wait for direct diagnostic APK indexing",
            "actions/download-artifact@v8",
            'cmp -- "$ORIGINAL_APK" "$downloaded"',
            'sha256sum "$downloaded"',
            "- name: Summarize diagnostic-only result",
        )
        for action in actions:
            self.assertIn(action, source, action)
        self.assertEqual(sorted(source.index(action) for action in actions),
                         [source.index(action) for action in actions])
        self.assertIn('gh api "repos/$REPOSITORY/actions/runs/$RUN_ID/artifacts"', source)
        self.assertIn("actions: read", source)

    def test_diagnostic_has_no_release_secrets_or_remote_mutations(self):
        source = self.diagnostic_job()
        for forbidden in (
            "secrets.", "SIGNING_KEY", "release.jks", "git push", "gh release",
            "softprops/action-gh-release", "contents: write", "GITHUB_TOKEN",
        ):
            self.assertNotIn(forbidden, source, forbidden)
        self.assertIn("contents: read", source)
        self.assertIn("persist-credentials: false", source)

    def test_diagnostic_artifacts_do_not_collide_when_same_run_is_retried(self):
        source = self.diagnostic_job()
        self.assertIn("diagnostic-test-lint-${{ github.run_number }}-${{ github.run_attempt }}", source)
        match = re.search(r'filename="([^"]+-temporary-key\.apk)"', source)
        self.assertIsNotNone(match)
        names = []
        for attempt in ("1", "2"):
            environment = os.environ.copy()
            environment.update(
                GITHUB_SHA="0123456789abcdef" * 3,
                GITHUB_RUN_ID="654321",
                GITHUB_RUN_ATTEMPT=attempt,
            )
            result = subprocess.run(
                ["bash", "-c", f'printf "%s" "{match.group(1)}"'],
                env=environment, capture_output=True, text=True, check=True,
            )
            names.append(result.stdout)
        self.assertNotEqual(names[0], names[1])
        self.assertTrue(all(name.endswith("-temporary-key.apk") for name in names))

    def test_requested_platform_matches_gradle_compile_sdk(self):
        gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
        workflow = (
            ROOT / ".github/workflows/android-release.yml"
        ).read_text(encoding="utf-8")
        sdk = re.search(
            r"compileSdk\s*\{\s*version\s*=\s*release\((\d+)\)\s*\{\s*"
            r"minorApiLevel\s*=\s*(\d+)\s*\}",
            gradle,
        )
        self.assertIsNotNone(sdk)
        requested_package = f"platforms;android-{sdk.group(1)}.{sdk.group(2)}"
        self.assertEqual(2, workflow.count(requested_package))
        self.assertNotIn(f"platforms;android-{sdk.group(1)} ", workflow)
        self.assertIn("build-tools;34.0.0", workflow)

    def test_ci_runs_same_python_contract_discovery_as_final_gate(self):
        workflow = (
            ROOT / ".github/workflows/android-release.yml"
        ).read_text(encoding="utf-8")
        self.assertIn(
            "python3 -m unittest discover -s scripts/tests -p 'test_*.py' -v",
            workflow,
        )
        # A stable development-branch workflow_dispatch can still skip all
        # gates; never treat its green/no-op result as executed verification.
        self.assertIn("if: steps.gate.outputs.skip != 'true'", workflow)


if __name__ == "__main__":
    unittest.main()
