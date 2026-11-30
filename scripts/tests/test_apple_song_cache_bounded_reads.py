"""Apple Music Xposed song cache must not load unbounded compressed disk data."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/DiskSongManager.kt"


class AppleSongCacheBoundedReadsTest(unittest.TestCase):
    def test_both_debug_and_release_read_paths_use_limit(self):
        code = SOURCE.read_text(encoding="utf-8")
        self.assertGreaterEqual(code.count("AppleSongCacheReadLimit.read(file)"), 2)
        self.assertNotIn("file.takeIf(File::exists)?.readBytes()", code)

    def test_limit_checks_file_size_and_stream_progress(self):
        code = SOURCE.read_text(encoding="utf-8")
        self.assertIn("file.length() > maxBytes", code)
        self.assertIn("maxBytes - total + 1", code)
        self.assertIn("throw IOException(", code)


if __name__ == "__main__":
    unittest.main()
