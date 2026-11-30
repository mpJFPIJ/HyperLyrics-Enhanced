"""Untrusted installed .hlp files must be capped before signature verification."""

from pathlib import Path
import unittest


DIR = Path(__file__).resolve().parents[2] / (
    "app/src/main/java/com/juren233/hyperlyricsenhanced/provider"
)


class OfficialProviderPackReadLimitTest(unittest.TestCase):
    def test_remote_and_local_pack_reads_are_bounded(self):
        for name in (
            "OfficialProviderInstaller.kt", "OfficialProviderRuntime.kt",
            "OfficialProviderSystemMediaRuntime.kt",
        ):
            with self.subTest(file=name):
                code = (DIR / name).read_text(encoding="utf-8")
                self.assertIn("ProviderPackReadLimit.read(", code)
                self.assertNotIn("it.readBytes()", code)

    def test_same_limit_as_signature_verifier_is_enforced_during_stream_read(self):
        helper = DIR / "ProviderPackReadLimit.kt"
        code = helper.read_text(encoding="utf-8") if helper.exists() else ""
        self.assertIn("ProviderPackVerifier.MAX_PACK_BYTES", code)
        self.assertIn("maxBytes - total + 1", code)
        self.assertIn("throw IOException(", code)

    def test_downloaded_catalog_and_pack_also_limit_before_allocating(self):
        code = (DIR / "OfficialProviderRepository.kt").read_text(encoding="utf-8")
        self.assertIn("body.byteStream().use { ProviderPackReadLimit.read(it, maxBytes) }", code)
        self.assertNotIn("body.bytes()", code)

    def test_corrupt_local_catalog_cache_is_bounded_before_signature_check(self):
        code = (DIR / "OfficialProviderRepository.kt").read_text(encoding="utf-8")
        self.assertIn("MAX_CATALOG_CACHE_BYTES", code)
        self.assertIn("ProviderPackReadLimit.read(it, MAX_CATALOG_CACHE_BYTES)", code)
        self.assertNotIn("catalogCacheFile(context).takeIf(File::isFile)?.readBytes()", code)


if __name__ == "__main__":
    unittest.main()
