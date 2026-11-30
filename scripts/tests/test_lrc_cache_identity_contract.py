"""Offline source wiring guard; Kotlin behavior requires the Android JVM gate."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
POLICY = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicy.kt"
MANAGER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheManager.kt"


class LrcCacheIdentityWiringTest(unittest.TestCase):
    def test_unsafe_and_overlong_metadata_use_digest_not_sanitized_name(self):
        code = POLICY.read_text(encoding="utf-8")
        self.assertIn('MessageDigest.getInstance("SHA-256")', code)
        self.assertIn('toByteArray(Charsets.UTF_8)', code)
        self.assertIn('contains(" - ")', code)
        self.assertIn("contains('_')", code)

    def test_lookup_uses_only_exact_canonical_file_not_ambiguous_numbered_alias(self):
        policy = POLICY.read_text(encoding="utf-8")
        code = MANAGER.read_text(encoding="utf-8")
        self.assertIn('fun findExistingFile(dir: File, title: String, artist: String)', policy)
        self.assertIn('LrcCacheFilePolicy.findExistingFile(', code)
        self.assertNotIn('counter <= 100', code)


if __name__ == "__main__":
    unittest.main()
