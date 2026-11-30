"""Release metadata and opt-in diagnostic upload checks must cap HTTP bodies."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2] / "app/src/main/java/com/juren233/hyperlyricsenhanced/utils"


class GitHubApiBoundedResponsesTest(unittest.TestCase):
    def test_diagnostic_metadata_reads_are_bounded_before_string_decode(self):
        code = (ROOT / "diagnostics/DiagnosticGitHubUploader.kt").read_text(encoding="utf-8")
        self.assertIn("OnlineBytePayloadLimit.read(", code)
        self.assertNotIn("readText().take(", code)

    def test_latest_release_metadata_has_byte_limit(self):
        code = (ROOT / "UpdateData.kt").read_text(encoding="utf-8")
        self.assertIn("OnlineBytePayloadLimit.read(", code)
        self.assertNotIn("reader.readText()", code)

    def test_changelog_metadata_has_byte_and_page_limits(self):
        code = (ROOT / "ChangelogData.kt").read_text(encoding="utf-8")
        self.assertIn("OnlineBytePayloadLimit.read(", code)
        self.assertIn("MAX_RELEASE_PAGES", code)
        self.assertNotIn("reader.readText()", code)


if __name__ == "__main__":
    unittest.main()
