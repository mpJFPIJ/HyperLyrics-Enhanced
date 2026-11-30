"""Source contract: AOD refresh descriptors cannot pin retired loaders."""

from pathlib import Path
import unittest


SOURCE = Path(__file__).resolve().parents[2] / (
    "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "notification/NotificationMediaAodLyricHooker.kt"
)


class AodDozeHostOwnershipTest(unittest.TestCase):
    def test_reflection_cache_is_weak_and_live_binding_key_is_host(self):
        source = SOURCE.read_text(encoding="utf-8")
        self.assertIn("WeakClassLoaderValueCache(DozeRefreshApi::create)", source)
        self.assertIn("WeakHashMap<Any, DozeHostBinding>()", source)
        self.assertNotIn("WeakHashMap<ClassLoader, DozeRefreshApi>()", source)
        self.assertIn("private data class DozeHostBinding(", source)
        self.assertIn("dozeRefreshHosts[host] = DozeHostBinding(loader, refreshApi)", source)

    def test_host_tick_and_reload_lifecycle_remain_linked(self):
        source = SOURCE.read_text(encoding="utf-8")
        self.assertIn("DozeHostConstructorHook(refreshApi, classLoader)", source)
        self.assertIn("captureDozeHost(loader, refreshApi, host)", source)
        self.assertIn("dozeRefreshApis.remember(classLoader, refreshApi)", source)
        self.assertIn("synchronized(dozeRefreshHosts)", source)
        self.assertIn("binding.api.snapshotHost()", source)
        self.assertIn("dozeRefreshHosts.clear()", source)
        self.assertIn("knownDozeApiLoaders.clear()", source)

    def test_live_tick_selection_distinguishes_doze_and_plugin_loaders(self):
        """Known Doze loader A must fail closed while unrelated plugin P falls back."""
        source = SOURCE.read_text(encoding="utf-8")
        refresh = source.split("internal fun requestAodFrameRefresh(", 1)[1].split(
            "if (refreshApi == null)", 1
        )[0]
        self.assertIn("DozeHostRefreshSelection.choose(", refresh)
        self.assertIn("knownDozeApiLoaders.contains(classLoader)", refresh)
        self.assertIn("liveApis = bindings.map { it.loader to it.api }", refresh)


if __name__ == "__main__":
    unittest.main()
