"""Clear() must finish its gate even if a retired cache scope never starts work."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
CACHE = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/aitrans/AITranslationCache.kt"
GATE = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/aitrans/AiCacheClearGate.kt"


class CacheClearCancellationContractTest(unittest.TestCase):
    def test_clear_finalization_is_guaranteed_even_if_launch_does_not_start(self):
        source = CACHE.read_text(encoding="utf-8")
        clear = source.split("    fun clear(callback: () -> Unit)", 1)[1].split(
            "    private class DatabaseHelper", 1
        )[0]
        self.assertIn("val finalizer = AiCacheClearFinalizer(clearGate)", clear)
        self.assertIn("finalizer.finish(cleared)", clear)
        self.assertIn("job.invokeOnCompletion { finalizer.finish(success = false) }", clear)

    def test_gate_finalizer_is_once_only(self):
        source = GATE.read_text(encoding="utf-8")
        self.assertIn("internal class AiCacheClearFinalizer", source)
        self.assertIn("AtomicBoolean(false)", source)
        self.assertIn("finished.compareAndSet(false, true)", source)
        self.assertIn("gate.finishClear(success)", source)


if __name__ == "__main__":
    unittest.main()
