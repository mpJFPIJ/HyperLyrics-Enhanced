"""Service metadata debug records should not persist user song/artist/album strings."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class MetadataSongLogPrivacyTest(unittest.TestCase):
    def test_metadata_sync_logs_only_presence_and_state(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/MetadataSource.kt").read_text(encoding="utf-8")
        self.assertNotIn("标题=$rawTitle", code)
        self.assertNotIn("艺术家=$artist", code)
        self.assertNotIn("专辑=$album", code)
        self.assertIn("titlePresent=", code)


if __name__ == "__main__":
    unittest.main()
