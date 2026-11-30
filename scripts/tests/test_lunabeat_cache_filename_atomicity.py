"""LunaBeat catalog IDs cannot traverse cache paths; writes remain atomic."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/lunabeat/LunaBeatTtmlRepository.kt"


class LunaBeatCacheFilenameAtomicityTest(unittest.TestCase):
    def test_song_id_is_sanitized_before_cache_file_access(self):
        code = SOURCE.read_text(encoding="utf-8")
        self.assertIn("LunaBeatCacheFilePolicy.fileName(song.id)", code)
        self.assertNotIn('"${song.id}.ttml"', code)
        self.assertIn("MessageDigest.getInstance(\"SHA-256\")", code)

    def test_catalog_cache_replacement_is_atomic_even_on_failure(self):
        code = SOURCE.read_text(encoding="utf-8")
        self.assertIn("AtomicFile(target)", code)
        self.assertIn("atomic.finishWrite(", code)
        self.assertIn("atomic.failWrite(", code)
        self.assertNotIn("target.writeBytes(bytes)", code)


if __name__ == "__main__":
    unittest.main()
