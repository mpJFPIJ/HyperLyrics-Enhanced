"""Source contract for fake-transition root ownership and bitmap lease balance."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
CONTROLLER = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "island/background/IslandExpandedMediaBackgroundController.kt"
)


class ExpandedFakeTransitionLeaseSourceTest(unittest.TestCase):
    def test_fake_root_is_weak_key_and_anchors_weak_value(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        self.assertIn("WeakHashMap<View, WeakReference<FakeState>>()", source)
        self.assertIn("val transitionRoot = target.extensionBackgroundView ?: return false", source)
        self.assertIn("fakeStates[transitionRoot]?.get()", source)
        self.assertIn("fakeStates.put(transitionRoot, WeakReference(created))", source)
        self.assertIn("transitionRoot.addOnAttachStateChangeListener(this)", source)
        self.assertIn("transitionRoot.removeOnAttachStateChangeListener(this)", source)
        self.assertIn("val fakeLeases = WeakLeaseLedger<FakeState, LatestPresentation>", source)

    def test_previous_lease_is_released_only_after_root_background_replaced(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        method = source.split("fun applyFakeTransition(", 1)[1].split("fun applyForeground(", 1)[0]
        self.assertLess(method.index("created.lease = fakeLeases.track(created, presentation)"),
                        method.index("transitionRoot.background = transitionBackground"))
        self.assertLess(method.index("fakeStates.put(transitionRoot, WeakReference(created))"),
                        method.index("transitionRoot.background = transitionBackground"))
        self.assertLess(method.index("transitionRoot.background = transitionBackground"),
                        method.index("previous?.let(::releaseFakeState)"))
        self.assertIn("if (transitionRoot.background === transitionBackground)", method)
        self.assertIn("releaseFakeState(created)", method)
        self.assertIn("sameFakeStructure", method)
        self.assertIn("originalTransitionBackground = if (state != null)", method)
        self.assertIn("originalOccludingBackgrounds", method)
        self.assertIn("retainedByState", method)

    def test_all_fake_paths_unwrap_weak_references_and_restore_before_release(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        self.assertIn("fakeStates.values.any { reference ->", source)
        self.assertIn("reference.get()?.target", source)
        self.assertIn("fakeStates.remove(transitionRoot)?.get()", source)
        self.assertIn("fakeStates.values.mapNotNull { it.get() }", source)
        restore = source.split("fun restoreFakeTransition(", 1)[1].split("fun releaseAll()", 1)[0]
        self.assertIn("restoreFakeState(state, target, api)", restore)
        self.assertIn("fakeStates[transitionRoot] = WeakReference(state)", restore)
        helper = source.split("private fun restoreFakeState(", 1)[1].split("private fun applyForeground(", 1)[0]
        self.assertLess(helper.index("state.transitionRoot.background = state.originalTransitionBackground"),
                        helper.index("releaseFakeState(state)"))
        self.assertLess(helper.index("api.restoreNativeBackground(target)"),
                        helper.index("releaseFakeState(state)"))
        self.assertIn("if (state.transitionRoot.background === state.transitionBackground) return false", helper)
        release_all = source.split("fun releaseAll()", 1)[1].split("private fun applyTarget(", 1)[0]
        self.assertLess(release_all.index("restoreFakeState(state, state.target, state.api)"),
                        release_all.index("drainCollectedLeases = { fakeLeases.drain() }"))
        self.assertIn("ExpandedBackgroundReleaseCleanup.restore(", release_all)
        self.assertIn("retainFailedFake = { state ->", release_all)
        self.assertNotIn("fakeLeases.releaseAll()", release_all)
        cleanup_source = (
            CONTROLLER.parent / "ExpandedBackgroundReleaseCleanup.kt"
        ).read_text(encoding="utf-8")
        self.assertIn("if (!restored)", cleanup_source)
        self.assertIn("attempt({ retainFailedFake(fake) }, onFailure)", cleanup_source)
        self.assertIn("attempt(drainCollectedLeases, onFailure)", cleanup_source)
        self.assertIn("fakeLeases.drain()", source)


if __name__ == "__main__":
    unittest.main()
