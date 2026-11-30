"""LunaBeat local cache lengths can race; limit actual file stream reads too."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class LunaBeatBoundedLocalCacheReadsTest(unittest.TestCase):
    def test_catalog_and_ttml_local_cache_reads_have_active_byte_limits(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/lunabeat/LunaBeatTtmlRepository.kt").read_text(encoding="utf-8")
        self.assertGreaterEqual(code.count("OnlineBytePayloadLimit.read("), 2)
        self.assertNotIn("file.readBytes()", code)
        self.assertNotIn("cacheFile.readBytes()", code)


if __name__ == "__main__":
    unittest.main()
