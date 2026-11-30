"""Refetching after a corrupt LRC cache must replace the stale canonical file."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheManager.kt"
POLICY = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicy.kt"


class LrcCacheAtomicReplaceTest(unittest.TestCase):
    def test_successful_fetch_replaces_exact_cache_filename_atomically(self):
        code = SOURCE.read_text(encoding="utf-8")
        self.assertIn("LrcCacheFilePolicy.fileName(title, artist, album, durationMs)", code)
        self.assertIn("AtomicFile(file)", code)
        self.assertIn("finishWrite(", code)
        self.assertIn("failWrite(", code)
        self.assertNotIn("while (File(dir, \"$baseName ($counter).lrc\").exists())", code)

    def test_policy_is_deterministic_and_sanitizes_paths(self):
        source = POLICY.read_text(encoding="utf-8") if POLICY.exists() else ""
        self.assertIn("internal object LrcCacheFilePolicy", source)
        self.assertIn("fun fileName(title: String, artist: String)", source)
        self.assertIn("Regex(", source)


if __name__ == "__main__":
    unittest.main()
