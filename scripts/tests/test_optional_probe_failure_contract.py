"""A host's UI must survive optional DEBUG probe extraction failures.

Source contract only: intentionally not executed until the consolidated
A–K gate. Android callback behavior still requires the patched host.
"""

import unittest
from pathlib import Path


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/"
    "AppleLyricUiRuntimeProbe.kt"
)


class OptionalProbeFailureContractTest(unittest.TestCase):
    def test_optional_view_tree_or_opaque_mask_reads_cannot_crash_host(self):
        source = SOURCE.read_text(encoding="utf-8")
        self.assertIn("runCatching { viewShapeSummary(root) }.getOrNull() ?: return", source)
        self.assertIn("runCatching { details() }.getOrNull() ?: return", source)

    def test_logging_and_rootless_encoder_are_both_optional(self):
        source = SOURCE.read_text(encoding="utf-8")
        self.assertIn("runCatching {\n            ProviderLogger.debug(", source)
        self.assertIn("val safe = runCatching {", source)
        self.assertIn("AppleUiTraceTransportPolicy.encode(", source)
        self.assertIn("if (safe != null) runCatching {", source)


if __name__ == "__main__":
    unittest.main()
