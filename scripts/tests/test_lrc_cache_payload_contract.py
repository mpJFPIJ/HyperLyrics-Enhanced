"""Source-level guard for online lyric payload preservation; JVM codec tests are separate."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
CODEC = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheCodec.kt"
MANAGER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheManager.kt"
PROVIDER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/lyric/LyricProviderImpl.kt"


class LrcCachePayloadWiringTest(unittest.TestCase):
    def test_disk_payload_codec_preserves_all_song_line_fields(self):
        self.assertTrue(CODEC.is_file(), "Versioned lyric codec must exist")
        code = CODEC.read_text(encoding="utf-8")
        for field in ("startTimeMs", "content", "translation", "romanization"):
            self.assertIn(field, code)
        self.assertIn("HLE_LRC_CACHE_V2", code)
        self.assertIn('payload.startsWith("HLE_LRC_CACHE_")', code)

    def test_provider_keeps_line_objects_through_cache_save_and_load(self):
        manager = MANAGER.read_text(encoding="utf-8")
        provider = PROVIDER.read_text(encoding="utf-8")
        self.assertIn("LrcCacheCodec.decode(", manager)
        self.assertIn("LrcCacheCodec.encode(", manager)
        self.assertNotIn("buildLrcString(", provider)
        self.assertNotIn("LrcParser.parse(", provider)


if __name__ == "__main__":
    unittest.main()
