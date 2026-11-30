"""Source contract: all intermediate render and GPU objects have fail-safe cleanup."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
RENDERER = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "notification/background/NotificationMediaBackgroundRenderer.kt"
)


class RendererIntermediateBitmapOwnershipTest(unittest.TestCase):
    def test_cover_and_blur_renderers_guard_intermediates(self):
        source = RENDERER.read_text(encoding="utf-8")
        cover = source.split("private fun renderCoverArt(", 1)[1].split("private fun renderBlurredCover(", 1)[0]
        blurred = source.split("private fun renderBlurredCover(", 1)[1].split("private fun renderRadialGradient(", 1)[0]
        self.assertIn("tile.useOwned", cover)
        self.assertIn("smallTile.useOwned", cover)
        self.assertIn("mosaic.useOwned", cover)
        self.assertIn("corrected.useOwned", cover)
        self.assertIn("blurred.useOwned", cover)
        self.assertIn("if (transformed !== source)", cover)
        self.assertIn("base.useOwned", blurred)
        self.assertIn("blurred.useOwned", blurred)

    def test_crop_recycles_only_distinct_scaled_and_window_bitmaps(self):
        source = RENDERER.read_text(encoding="utf-8")
        crop = source.split("private fun Bitmap.centerCrop(", 1)[1].split("private fun Bitmap.scaleOwned(", 1)[0]
        self.assertIn("if (window !== scaled && window !== this)", crop)
        self.assertIn("if (scaled !== this)", crop)
        self.assertIn("finally", crop)

    def test_software_gradient_result_recycles_on_exception(self):
        source = RENDERER.read_text(encoding="utf-8")
        radial = source.split("private fun renderRadialGradient(", 1)[1].split("private fun renderLinearGradient(", 1)[0]
        linear = source.split("private fun renderLinearGradient(", 1)[1].split("private fun renderSoftCover(", 1)[0]
        self.assertIn("if (!completed) result.recycle()", radial)
        self.assertIn("if (!completed) result.recycle()", linear)
        self.assertIn("cover.useOwned", linear)

    def test_gpu_objects_and_hardware_wrapper_have_nested_finally(self):
        source = RENDERER.read_text(encoding="utf-8")
        blur = source.split("private fun Bitmap.hardwareBlur(", 1)[1].split("private fun Int.withAlpha(", 1)[0]
        self.assertIn("try {", blur)
        self.assertIn("finally { reader.close() }", blur)
        self.assertIn("finally { node.discardDisplayList() }", blur)
        self.assertIn("finally { renderer.destroy() }", blur)
        self.assertIn("wrapped.recycle()", blur)


if __name__ == "__main__":
    unittest.main()
