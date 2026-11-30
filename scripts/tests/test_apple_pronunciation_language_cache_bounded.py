"""Apple pronunciation language history must not retain every song forever."""

from pathlib import Path
import unittest


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLyricsSupplementStateOwners.kt"
)


class ApplePronunciationLanguageCacheBoundedTest(unittest.TestCase):
    def test_song_language_history_has_explicit_bounded_eviction(self):
        code = SOURCE.read_text(encoding="utf-8")
        self.assertIn("MAX_LANGUAGE_SONGS = 256", code)
        method = code.split("fun rememberLanguages(songId: String, languages: List<String>) {", 1)[1]
        method = method.split("fun languages(songId: String)", 1)[0]
        self.assertIn("while (recentLanguageSongIds.size >= MAX_LANGUAGE_SONGS)", method)
        eviction = method.index("languagesBySongId.remove(recentLanguageSongIds.removeFirst())")
        publish = method.index("languagesBySongId[songId] = languages")
        self.assertLess(eviction, publish, "evict before publishing the 257th mapping")


if __name__ == "__main__":
    unittest.main()
