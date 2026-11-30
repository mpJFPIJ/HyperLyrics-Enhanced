"""J native-follow rootless trace call-site contract (author-only until A–K gate)."""

import re
import unittest
from pathlib import Path


class NativeFollowIpcContractTest(unittest.TestCase):
    def test_offscreen_probe_is_lazy_and_supplies_actual_recycler_root(self):
        source = (
            Path(__file__).resolve().parents[2]
            / "app/src/main/java/io/github/proify/lyricon/amprovider/"
              "xposed/lyrics/AppleLyricsBlurHooks.kt"
        ).read_text(encoding="utf-8")
        self.assertIsNotNone(re.search(
            r'AppleLyricUiRuntimeProbe\.recordLazy\(\s*'
            r'"native_follow_offscreen_candidate"\s*,\s*recyclerView\s*,\s*\)',
            source,
        ))
        section = source.split('"native_follow_offscreen_candidate"', 1)[1]
        section = section.split("// A successful native method invocation", 1)[0]
        for numeric_field in (
            "activeCount=", "visibleCount=", "verifiedRowKnown=", "cooldown_ms=",
        ):
            self.assertIn(numeric_field, section)

    def test_successful_dispatch_is_traceable_without_native_clock_or_method(self):
        root = Path(__file__).resolve().parents[2]
        source = (
            root / "app/src/main/java/io/github/proify/lyricon/amprovider/"
                   "xposed/lyrics/AppleLyricsBlurHooks.kt"
        ).read_text(encoding="utf-8")
        section = source.split('"native_follow_recovery_requested"', 1)[1]
        section = section.split("private fun rememberAppleLyricsRecyclerAdapter(", 1)[0]
        self.assertRegex(section, r"^\s*,\s*recyclerView\s*,", msg=section[:200])
        self.assertIn("position=$targetPosition", section)
        self.assertIn("activeCount=${active.size}", section)
        self.assertIn("visibleCount=${visible.size}", section)
        self.assertNotIn("appleLyricsCurrentPlaybackPositionMs()", section)
        self.assertNotIn("method=$method", section)
        sampler = (
            root / "app/src/main/java/io/github/proify/lyricon/amprovider/"
                   "xposed/lyrics/AppleUiProbeSamplingPolicy.kt"
        ).read_text(encoding="utf-8")
        self.assertIn('"native_follow_recovery_requested",', sampler)
