"""A host drawable-only rebind must not adopt stale module geometry."""

import unittest
from pathlib import Path


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
      "notification/background/NotificationMediaBackgroundController.kt"
)


class MediaBackgroundNativeDrawableAdoptionTest(unittest.TestCase):
    def test_restore_can_fix_own_geometry_even_after_host_drawable_replacement(self):
        code = SOURCE.read_text(encoding="utf-8")
        restore = code.split("private fun restoreMediaBackground(state: ControllerState)", 1)[1]
        restore = restore.split("private fun isModuleBackgroundDisplayed", 1)[0]
        self.assertNotIn("if (!isModuleBackgroundDisplayed(state)) return", restore)
        self.assertIn("if (moduleDrawableShown)", restore)
        self.assertIn("NotificationMediaBackgroundGeometryOwnership.shouldRestorePadding(", restore)
        self.assertIn("NotificationMediaBackgroundGeometryOwnership.shouldRestoreClip(", restore)
        self.assertNotIn("originalScaleType?.let", restore)

    def test_setters_record_property_ownership_before_host_can_reenter(self):
        code = SOURCE.read_text(encoding="utf-8")
        apply = code.split("private fun applyBackground(", 1)[1]
        apply = apply.split("private fun findDisplayedRenderedBackground", 1)[0]
        self.assertIn("state.geometryOverrideAttempted = true", apply)
        self.assertLess(apply.index("state.geometryOverrideAttempted = true"),
            apply.index("mediaBg.setPadding(0, 0, 0, 0)"))


if __name__ == "__main__":
    unittest.main()
