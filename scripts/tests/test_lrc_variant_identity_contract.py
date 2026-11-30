"""Offline wiring guard for song-variant cache identities (Android/JUnit not available locally)."""

from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[2]
POLICY = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicy.kt"
MANAGER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheManager.kt"
PROVIDER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/lyric/LyricProviderImpl.kt"


class LrcVariantIdentityContractTest(unittest.TestCase):
    def test_policy_supports_scoped_filename_and_canonical_lookup(self):
        code = POLICY.read_text(encoding="utf-8")
        self.assertIn("album: String, durationMs: Long", code)
        self.assertIn('"hle_v3_$hash.lrc"', code)
        self.assertIn("OnlineAtomicCacheFilePolicy.readableSource", code)

    def test_cache_reader_and_writer_select_the_same_scoped_recording_file(self):
        code = re.sub(r"\s+", " ", MANAGER.read_text(encoding="utf-8"))
        self.assertRegex(
            code,
            r"LrcCacheFilePolicy\.findExistingFile\( getCacheDir\(context\), title, artist, album, durationMs,",
        )
        self.assertIn("LrcCacheFilePolicy.fileName(title, artist, album, durationMs)", code)
        self.assertIn("cacheMutex.withLock", code)
        self.assertIn("OnlineAtomicCacheFilePolicy.openRead(file)", code)

    def test_search_provider_passes_album_and_duration_to_both_cache_ends(self):
        code = re.sub(r"\s+", " ", PROVIDER.read_text(encoding="utf-8"))
        self.assertRegex(
            code,
            r"LrcCacheManager\.getLyricFromCache\( context, params\.title, params\.artist, params\.album, params\.duration,",
        )
        self.assertIn(
            "LrcCacheManager.saveLyricToCache( context, params.title, params.artist, params.album, params.duration, enriched",
            code,
        )
        self.assertIn("album = params.album", code)

    def test_scoped_hash_preserves_raw_utf16_code_units_not_lossy_utf8(self):
        code = POLICY.read_text(encoding="utf-8")
        self.assertIn("identity.forEach", code)
        self.assertIn("digest.update", code)

    def test_old_annotations_are_only_reused_after_exactly_matching_fetched_lyrics(self):
        code = PROVIDER.read_text(encoding="utf-8")
        self.assertIn("LrcCacheAnnotationReusePolicy.enrich(", code)
        matcher = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheAnnotationReusePolicy.kt"
        self.assertTrue(matcher.exists(), "missing exact-line legacy annotation matcher")


if __name__ == "__main__":
    unittest.main()
