"""Offline contract guard: retry must use the same full song key as metadata sync.

The executable Kotlin unit tests hold the value-level expectations; this guard
protects wiring in environments without the Android build toolchain.
"""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/MetadataSource.kt"


class MetadataAlbumRetryIdentityContractTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.source = SOURCE.read_text(encoding="utf-8")
        cls.sync = cls.source.split("private fun syncToGlobalData(", 1)[1].split(
            "private fun scheduleBitmapRetry(", 1
        )[0]
        cls.retry = cls.source.split("private fun scheduleBitmapRetry(", 1)[1].split(
            "private fun cancelBitmapRetry(", 1
        )[0]

    def test_retry_uses_full_captured_identity_not_last_title(self):
        self.assertIn("expectedIdentifier: String", self.retry)
        self.assertIn("MediaSongIdentity.buildFromRawMetadata(", self.retry)
        self.assertIn("!= expectedIdentifier", self.retry)
        self.assertNotIn("lastEmittedDynamicTitle", self.retry)

    def test_sync_and_retry_share_title_canonicalization(self):
        self.assertIn("MediaSongIdentity.canonicalTitle(", self.sync)
        self.assertIn("scheduleBitmapRetry(controller, newIdentifier)", self.sync)
        self.assertIn("fun canonicalTitle(rawTitle: String?)", self.source)

    def test_retry_identifies_all_media_fields(self):
        for expression in (
            "packageName = controller.packageName ?: \"\"",
            "rawTitle = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)",
            "artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)",
            "album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM)",
            "duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)",
        ):
            with self.subTest(expression=expression):
                self.assertIn(expression, self.retry)

    def test_retry_uses_verified_snapshot_for_publication(self):
        self.assertIn("retryMetadata: MediaMetadata? = null", self.sync)
        self.assertIn("val metadata = retryMetadata ?: controller.metadata", self.sync)
        self.assertIn("retryMetadata = metadata", self.retry)
        self.assertIn("expectedIdentifier = expectedIdentifier", self.retry)
        self.assertIn("MediaSongIdentity.canApplyArtworkRetry(", self.sync)
        self.assertLess(
            self.sync.index("MediaSongIdentity.canApplyArtworkRetry("),
            self.sync.index("syncedSessionToken = controller.sessionToken"),
        )

    def test_retry_rejects_deselected_controller_even_when_new_metadata_pending(self):
        self.assertIn("selectTrackedController()?.sessionToken == controller.sessionToken", self.sync)
        unregister = self.source.split("private fun unregisterAllControllers()", 1)[1].split(
            "private fun syncToGlobalData(", 1
        )[0]
        self.assertIn("cancelBitmapRetry()", unregister)

    def test_failed_artwork_copy_consumes_attempt_without_restarting(self):
        self.assertIn("AlbumImageHelper.safeCopyBitmap(bitmap) ?: continue", self.retry)
        self.assertIn("retryBitmap = copiedBitmap", self.retry)
        self.assertIn("retryBitmap: Bitmap? = null", self.sync)
        self.assertIn("retryBitmap ?: AlbumImageHelper.safeCopyBitmap(raw)", self.sync)
        self.assertIn("var attempts = 0", self.retry)
        self.assertNotIn("bitmapRetryCount", self.retry)

    def test_only_active_retry_clears_loading_flag(self):
        self.assertIn("bitmapRetryJob === coroutineContext[Job]", self.retry)
        cancel = self.source.split("private fun cancelBitmapRetry()", 1)[1].split(
            "companion object", 1
        )[0]
        self.assertIn("DynamicLyricData.updateLoadingAlbumArt(false)", cancel)

    def test_rejected_retry_releases_temporary_copied_cover(self):
        self.assertIn("copiedBitmap.recycle()", self.retry)


if __name__ == "__main__":
    unittest.main()
