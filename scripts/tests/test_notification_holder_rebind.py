"""Source contract: recycled native media holders cannot inherit stale custom art."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
CONTROLLER = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "notification/background/NotificationMediaBackgroundController.kt"
)


class NotificationHolderRebindTest(unittest.TestCase):
    def test_view_replacement_invalidates_generation_before_skip(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        bind = source.split("fun onBind(controller: Any, mediaData: Any?)", 1)[1].split(
            "fun onDetach(controller: Any)", 1
        )[0]
        self.assertIn("val mediaBgChanged = state.mediaBg !== mediaBg", bind)
        self.assertIn("val holderChanged = state.holderRef?.get() !== holder", bind)
        self.assertIn("state.request.incrementAndGet()", bind)
        self.assertIn("state.appliedArtworkValid = false", bind)
        self.assertIn("state.holderRef = WeakReference(holder)", bind)
        self.assertIn("captureNativeBackground(state, mediaBg)", bind)
        self.assertLess(bind.index("val holderChanged"), bind.index("if (mediaData == null)"))
        self.assertLess(bind.index("val mediaBgChanged"), bind.index("if (artworkUpdated)"))
        self.assertIn("val nativeBackgroundReplaced =", bind)
        self.assertIn("state.customApplied && !isModuleBackgroundDisplayed(state)", bind)

    def test_native_drawable_never_overwritten_after_host_adopts_view(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        self.assertIn("private fun isModuleBackgroundDisplayed(state: ControllerState)", source)
        self.assertIn("state.moduleSettledDrawable?.let { it === current } == true", source)
        self.assertIn("state.moduleTransitionDrawable?.let { it === current } == true", source)
        restore = source.split("private fun restoreMediaBackground(", 1)[1].split(
            "private fun resolveRenderer(", 1
        )[0]
        self.assertIn("val moduleDrawableShown = isModuleBackgroundDisplayed(state)", restore)
        self.assertIn("if (moduleDrawableShown) attemptRestore {", restore)
        self.assertIn("val moduleTouchedGeometry =", restore)
        self.assertIn("shouldRestorePadding(", restore)
        self.assertIn("shouldRestoreClip(", restore)
        self.assertIn("state.originalDrawable", restore)
        self.assertIn("state.moduleSettledDrawable = applied.settled", source)
        self.assertIn("state.moduleTransitionDrawable = applied.transition", source)

    def test_old_seekbar_restores_independent_of_new_holder(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        self.assertIn("var trackedSeekBar: WeakReference<SeekBar>?", source)
        self.assertIn("state.trackedSeekBar?.get()", source)
        self.assertIn("clearSeekBarColor(previousSeekBar)", source)
        self.assertIn("private fun clearSeekBarColor(seekBar: SeekBar)", source)


if __name__ == "__main__":
    unittest.main()
