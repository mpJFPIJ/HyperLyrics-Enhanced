"""Missing native cover art must not repeatedly generate new-song events."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
METADATA = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/MetadataSource.kt"
POLICY = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/MediaSongRefreshPolicy.kt"


class AlbumArtMissingSongIdentityTest(unittest.TestCase):
    def test_new_song_requires_changed_identity_or_recovered_artwork(self):
        code = METADATA.read_text(encoding="utf-8")
        self.assertIn("MediaSongRefreshPolicy.needsNewSongPresentation(", code)
        self.assertNotIn(
            "(newIdentifier != currentSongIdentifier) || DynamicLyricData.currentState.albumBitmap == null",
            code,
        )
        self.assertIn("publishedCoverAvailable = albumBitmap != null", code)
        self.assertIn("existingCoverPresent = publishedCoverAvailable", code)
        policy = POLICY.read_text(encoding="utf-8") if POLICY.exists() else ""
        self.assertIn("currentIdentifier != previousIdentifier", policy)
        self.assertIn("!existingCoverPresent && nativeCoverAvailable", policy)


if __name__ == "__main__":
    unittest.main()
