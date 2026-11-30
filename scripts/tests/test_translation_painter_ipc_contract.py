"""Source contract for K's rootless paint-owner evidence (not run before A–K gate).

The numeric privacy encoder is independently exercised by Android JVM tests.
This check guards the other half of the contract: a locally logged owner
transition cannot reach the separately installed NPatch app without a View
root for its authenticated broadcast.
"""

import re
import unittest
from pathlib import Path


class TranslationPainterIpcContractTest(unittest.TestCase):
    def test_owner_transition_passes_live_holder_root_to_probe(self):
        source = (
            Path(__file__).resolve().parents[2]
            / "app/src/main/java/io/github/proify/lyricon/amprovider/"
              "xposed/lyrics/AppleNativeTranslationHighlight.kt"
        ).read_text(encoding="utf-8")
        start = "if (lastActive != active || lastForegroundReady != foregroundReady) {"
        end = "lastActive = active"
        self.assertIn(start, source)
        transition_block = source.split(start, 1)[1].split(end, 1)[0]
        self.assertRegex(
            transition_block,
            r'AppleLyricUiRuntimeProbe\.record\(\s*'
            r'if \(active\) "translation_painter_active" else '
            r'"translation_painter_inactive"[\s\S]*?'
            r'\broot\s*=\s*root\s*,?\s*\)',
        )

    def test_native_alpha_takeover_also_supplies_holder_root(self):
        source = (
            Path(__file__).resolve().parents[2]
            / "app/src/main/java/io/github/proify/lyricon/amprovider/"
              "xposed/lyrics/AppleNativeTranslationHighlight.kt"
        ).read_text(encoding="utf-8")
        self.assertIsNotNone(re.search(
            r'AppleLyricUiRuntimeProbe\.recordLazy\(\s*'
            r'"meaning_native_alpha_takeover"\s*,\s*root\s*,',
            source,
        ))
