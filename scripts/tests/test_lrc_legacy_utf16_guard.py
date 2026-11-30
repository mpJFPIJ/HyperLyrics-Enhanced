"""Wiring contract for lossless names when legacy metadata is malformed UTF-16.

Value-level behavior belongs to LrcCacheFilePolicyTest (JVM); this lightweight
guard runs offline where the pinned Gradle/Android toolchain is unavailable.
"""

from pathlib import Path
import unittest


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicy.kt"
)


class LegacyLrcUtf16Guard(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.source = SOURCE.read_text(encoding="utf-8")
        cls.legacy = cls.source.split("fun fileName(title: String, artist: String): String {", 1)[1].split(
            "fun fileName(title: String, artist: String, album:", 1
        )[0]

    def test_malformed_title_or_artist_routes_to_disjoint_lossless_key(self):
        self.assertIn("hasUnpairedSurrogate(title) || hasUnpairedSurrogate(artist)", self.legacy)
        self.assertIn('"hle_u16_$', self.legacy)
        self.assertIn("sha256Utf16(identity)", self.legacy)

    def test_normal_legacy_hashed_filename_keeps_original_utf8_key(self):
        self.assertIn("identity.toByteArray(Charsets.UTF_8)", self.legacy)
        self.assertIn('"hle_$digest.lrc"', self.legacy)

    def test_utf16_hash_tracks_code_units_without_utf8_replacement(self):
        self.assertIn("private fun hasUnpairedSurrogate(value: String)", self.source)
        self.assertIn("Character.isHighSurrogate", self.source)
        self.assertIn("Character.isLowSurrogate", self.source)
        self.assertIn("private fun sha256Utf16(identity: String)", self.source)
        self.assertIn("digest.update((unit.code ushr 8).toByte())", self.source)
        self.assertIn("digest.update(unit.code.toByte())", self.source)


if __name__ == "__main__":
    unittest.main()
