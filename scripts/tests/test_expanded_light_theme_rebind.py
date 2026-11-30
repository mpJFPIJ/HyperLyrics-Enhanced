"""Source contract: a reused expanded owner must not keep an obsolete light target."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
THEME = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "island/IslandExpandedAmbientFlowTheme.kt"
)


class ExpandedLightThemeRebindSourceTest(unittest.TestCase):
    def test_reused_owner_checks_child_and_mini_bar_identity(self):
        source = THEME.read_text(encoding="utf-8")
        apply = source.split(
            "internal fun IslandExpandedMediaAmbientFlowHooker.applyLightExpandedBackground(\n"
            "    api: NativeApi,\n    target: IslandExpandedBackgroundTarget,", 1
        )[1].split("internal fun IslandExpandedMediaAmbientFlowHooker.shouldUseLightTheme", 1)[0]

        self.assertIn("val miniBar = api.getMiniBar(target)", apply)
        self.assertIn("existing.target.expandedView === target.expandedView", apply)
        self.assertIn("existing.miniBar === miniBar", apply)
        self.assertIn("existing.detachFromOwner()", apply)
        self.assertIn("lightBackgroundModes.remove(existing.target.expandedView)", apply)
        self.assertIn("existing.miniBar?.backgroundTintList = existing.originalMiniBarTint", apply)
        self.assertIn("ViewThemeState(", apply)
        self.assertIn("created.attachToOwner()", apply)
        self.assertIn("state.miniBar?.backgroundTintList", apply)

    def test_restore_does_not_restore_native_background_to_obsolete_child(self):
        source = THEME.read_text(encoding="utf-8")
        restore = source.split(
            "internal fun IslandExpandedMediaAmbientFlowHooker.restoreTrackedTheme(", 1
        )[1].split("internal fun IslandExpandedMediaAmbientFlowHooker.restoreCardTheme", 1)[0]
        self.assertIn("api.findContentBackgroundTarget(view)", restore)
        self.assertIn("val restoreTarget = currentTarget ?: state.target.takeIf", restore)
        self.assertIn("generateSequence(saved.expandedView)", restore)
        self.assertIn(".any { it === view }", restore)
        self.assertIn("restoreTarget?.let(api::restoreNativeExpandedBackground)", restore)

    def test_background_update_on_new_child_can_reapply_before_another_bind(self):
        source = THEME.read_text(encoding="utf-8")
        reapply = source.split(
            "internal fun IslandExpandedMediaAmbientFlowHooker.reapplyTrackedLightTheme(", 1
        )[1].split("internal fun IslandExpandedMediaAmbientFlowHooker.shouldUseLightTheme", 1)[0]
        self.assertIn("api.findContentBackgroundTarget(state.target.owner)", reapply)
        self.assertIn("themeStates.values.mapNotNull { it.get() }", reapply)
        self.assertLess(
            reapply.index("themeStates.values.mapNotNull { it.get() }"),
            reapply.index("api.findContentBackgroundTarget(state.target.owner)"),
        )
        self.assertIn(".none { it === state.target.owner }", reapply)
        self.assertIn("currentTarget?.expandedView === view", reapply)
        self.assertIn("state.target.expandedView === view", reapply)
        self.assertIn("applyLightExpandedBackground(api, tracked.first, tracked.second)", reapply)


if __name__ == "__main__":
    unittest.main()
