"""Source contract: transient image/cache failures cannot strand owned bitmaps."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
RENDERER = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "notification/background/NotificationMediaBackgroundRenderer.kt"
)


class NotificationRendererBitmapFailureTest(unittest.TestCase):
    def test_source_bitmap_recycled_for_every_render_exit(self):
        source = RENDERER.read_text(encoding="utf-8")
        body = source.split("private fun renderArtwork(", 1)[1].split("private fun colorConfig(", 1)[0]
        self.assertIn("val source = artwork.toBitmapSafe() ?: return null", body)
        self.assertIn("try {", body)
        self.assertIn("finally {", body)
        self.assertIn("source.recycle()", body.split("finally {", 1)[1])
        self.assertIn("runCatching { cacheBackground(cacheKey, result, colors) }", body)

    def test_cache_copy_is_nullable_and_never_steals_returned_bitmap(self):
        source = RENDERER.read_text(encoding="utf-8")
        cached = source.split("private fun cachedBackground(", 1)[1].split(
            "private fun cacheBackground(", 1
        )[0]
        inserted = source.split("private fun cacheBackground(", 1)[1].split(
            "private fun Drawable.toBitmapSafe(", 1
        )[0]
        self.assertIn("cached.bitmap.copy(Bitmap.Config.ARGB_8888, true)", cached)
        self.assertIn("?.let { copy ->", cached)
        self.assertIn("bitmap.copy(Bitmap.Config.ARGB_8888, false)", inserted)
        self.assertIn("?: return", inserted)
        self.assertIn("CachedBackground(cacheBitmap, colors)", inserted)

    def test_failed_draw_discards_temporary_bitmap_and_restores_bounds(self):
        source = RENDERER.read_text(encoding="utf-8")
        body = source.split("private fun Drawable.toBitmapSafe()", 1)[1].split(
            "private fun Bitmap.centerCrop(", 1
        )[0]
        self.assertIn("val bitmap = createBitmap(width, height)", body)
        self.assertIn("val restored = runCatching { setBounds(originalBounds) }", body)
        self.assertIn("if (!succeeded || restored.isFailure) bitmap.recycle()", body)
        self.assertIn("restored.getOrThrow()", body)


if __name__ == "__main__":
    unittest.main()
