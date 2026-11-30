"""No lyric ticker may survive a UI-disable or notification permission pause."""

from pathlib import Path
import unittest


SOURCE = Path(__file__).resolve().parents[2] / (
    "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/AppLyricSink.kt"
)


class AppLyricPauseSchedulerStopTest(unittest.TestCase):
    def test_all_gate_returns_retire_fetch_and_ticker(self):
        code = SOURCE.read_text(encoding="utf-8")
        self.assertIn("private fun suspendLyricPresentation()", code)
        helper = code.split("private fun suspendLyricPresentation()", 1)[1].split(
            "private suspend fun processSyncData(", 1
        )[0]
        self.assertIn("fetchGeneration.incrementAndGet()", helper)
        self.assertIn("lyricScheduler.stop()", helper)
        self.assertIn("DynamicLyricData.updateFetchingLyrics(false)", helper)
        gated = code.split("private suspend fun processSyncData(", 1)[1].split(
            "// 1. 新歌初始化", 1
        )[0]
        self.assertGreaterEqual(gated.count("suspendLyricPresentation()"), 2)

    def test_cached_lines_reinstall_into_scheduler_after_reenable(self):
        code = SOURCE.read_text(encoding="utf-8")
        resume = code.split("val linesCache = cachedLyricLines", 1)[1].split(
            "override fun onLyricTick", 1
        )[0]
        self.assertIn("lyricScheduler.updateLyrics(linesCache, isSongChanged)", resume)


if __name__ == "__main__":
    unittest.main()
