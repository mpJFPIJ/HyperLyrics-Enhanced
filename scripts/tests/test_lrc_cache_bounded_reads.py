"""Cached LRC files cannot allocate unlimited bytes on cache lookup."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class LrcCacheBoundedReadsTest(unittest.TestCase):
    def test_cache_lookup_uses_stream_limit_and_checks_file_length(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheManager.kt").read_text(encoding="utf-8")
        self.assertIn("MAX_LRC_CACHE_BYTES", code)
        self.assertIn("OnlineBytePayloadLimit.read(", code)
        self.assertIn("file.length()", code)
        self.assertNotIn("file.readText()", code)

    def test_cache_writer_does_not_persist_oversize_lyrics(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheManager.kt").read_text(encoding="utf-8")
        self.assertIn("bytes.size > MAX_LRC_CACHE_BYTES", code)


if __name__ == "__main__":
    unittest.main()
