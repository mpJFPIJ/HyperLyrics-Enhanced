"""Source contract: a disabled rebind cannot leave module media artwork behind."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
CONTROLLER = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "notification/background/NotificationMediaBackgroundController.kt"
)
HOOKER = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "notification/NotificationMediaAmbientFlowHooker.kt"
)


class InactiveBackgroundRestoreSourceTest(unittest.TestCase):
    def test_inactive_bind_revokes_module_render_without_post_native_restore(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        body = source.split("fun onBind(controller: Any, mediaData: Any?) {", 1)[1]
        branch = body.split("if (!isActive(controller)) {", 1)[1].split("return", 1)[0]

        self.assertIn("state.request.incrementAndGet()", branch)
        self.assertNotIn("restoreMediaBackground(state)", branch)
        self.assertNotIn("clearSeekBarColor(controller)", branch)
        self.assertIn("state.customApplied = false", branch)
        self.assertIn("state.appliedToken = null", branch)
        self.assertIn("state.artworkFingerprint = null", branch)

    def test_native_restore_occurs_before_both_proceed_paths(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        prebind = source.split("fun restoreBeforeNativeBind(controller: Any) {", 1)[1]
        prebind = prebind.split("fun onBind(controller: Any, mediaData: Any?)", 1)[0]
        self.assertIn("if (isActive(controller)) return", prebind)
        self.assertIn("state.request.incrementAndGet()", prebind)
        self.assertIn("restoreMediaBackground(state)", prebind)
        self.assertIn("clearSeekBarColor(controller)", prebind)
        self.assertIn("runCatching { restoreMediaBackground(state) }", prebind)
        self.assertIn("runCatching { clearSeekBarColor(controller) }", prebind)
        self.assertIn("finally", prebind)
        self.assertIn("state.mediaBg = null", prebind)
        self.assertIn("state.originalDrawable = null", prebind)

        hooker_source = HOOKER.read_text(encoding="utf-8")
        helper = hooker_source.split("private fun restoreBackgroundBeforeNativeBind(", 1)[1]
        helper = helper.split("class ControllerHook(", 1)[0]
        self.assertIn("BestEffortCleanup.run(", helper)
        self.assertIn("NotificationMediaBackgroundController.restoreBeforeNativeBind(controller)", helper)
        hooker = hooker_source.split("class ControllerHook(", 1)[1].split("enum class Action", 1)[0]
        disabled = hooker.split("if (!SystemUiEnhancementGate.isEnabled()) {", 1)[1]
        disabled = disabled.split("return result", 1)[0]
        self.assertLess(disabled.index("restoreBackgroundBeforeNativeBind(controller)"),
                        disabled.index("val result = chain.proceed()"))
        self.assertIn("if (action == Action.BIND)", disabled)
        enabled = hooker.split("return result", 1)[1]
        self.assertLess(enabled.index("restoreBackgroundBeforeNativeBind(controller)"),
                        enabled.index("val result = chain.proceed()"))
        self.assertIn("runCatching {", enabled)


if __name__ == "__main__":
    unittest.main()
