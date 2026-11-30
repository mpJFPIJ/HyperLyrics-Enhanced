"""Exit-status and JSON contracts for the legacy original-APK hook verifier."""

import contextlib
import io
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from scripts import verify_apple_music_profiles as verifier


class AppleMusicProfilesCliTest(unittest.TestCase):
    def run_cli(self, statuses, *, json_output=False, version="6.5.2"):
        with tempfile.TemporaryDirectory() as directory:
            apk = Path(directory) / "original.apk"
            apk.touch()
            args = ["verify_apple_music_profiles.py", "--apk", str(apk),
                    "--version", version]
            if json_output:
                args.append("--json")
            output = io.StringIO()
            with patch("sys.argv", args), patch.object(verifier, "ApkDexContext") as context, \
                    patch.object(verifier, "verify_target") as verify_target, \
                    contextlib.redirect_stdout(output):
                context.return_value.classes = {"example": object()}
                verify_target.side_effect = [
                    {"status": status, "hook_point": name, "target": name}
                    for name, status in zip(verifier.KNOWN_TARGETS_6_5_2, statuses)
                ]
                exit_code = verifier.main()
        return exit_code, output.getvalue()

    def test_mismatched_original_apk_exits_with_failure(self):
        statuses = ["exact"] * len(verifier.KNOWN_TARGETS_6_5_2)
        statuses[-1] = "signature_mismatch"
        code, output = self.run_cli(statuses)
        self.assertEqual(1, code)
        self.assertIn("SIGNATURE_MISMATCH", output)

    def test_successful_original_apk_exits_cleanly(self):
        statuses = ["exact"] * len(verifier.KNOWN_TARGETS_6_5_2)
        code, output = self.run_cli(statuses)
        self.assertEqual(0, code)
        self.assertIn("Exact & Verified", output)

    def test_json_output_is_a_single_machine_readable_document(self):
        statuses = ["exact"] * len(verifier.KNOWN_TARGETS_6_5_2)
        statuses[0] = "missing"
        code, output = self.run_cli(statuses, json_output=True)
        self.assertEqual(1, code)
        payload = json.loads(output)
        self.assertEqual(len(statuses), len(payload))
        self.assertEqual("missing", payload[0]["status"])

    def test_unsupported_653_cannot_be_verified_as_652(self):
        # Only KNOWN_TARGETS_6_5_2 exists; a 6.5.3 request must never
        # silently pass using the unrelated legacy 6.5.2 hook mapping.
        statuses = ["exact"] * len(verifier.KNOWN_TARGETS_6_5_2)
        errors = io.StringIO()
        with contextlib.redirect_stderr(errors):
            code, output = self.run_cli(statuses, version="6.5.3")
        self.assertEqual(2, code)
        self.assertNotIn("Exact & Verified", output)
        self.assertIn("6.5.3", errors.getvalue())

    def test_json_without_original_apk_is_not_a_successful_verification(self):
        output, errors = io.StringIO(), io.StringIO()
        with patch("sys.argv", ["verify_apple_music_profiles.py", "--json"]), \
                contextlib.redirect_stdout(output), contextlib.redirect_stderr(errors):
            code = verifier.main()
        self.assertEqual(2, code)
        self.assertEqual("", output.getvalue())
        self.assertIn("--apk", errors.getvalue())


if __name__ == "__main__":
    unittest.main()
