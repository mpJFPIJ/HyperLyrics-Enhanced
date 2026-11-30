"""A DEBUG-only D geometry snapshot must not allocate on RELEASE holder binds."""

import unittest
from pathlib import Path


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLineWidePronunciationRow.kt"
)


class ReleaseFallbackGeometryProbeContractTest(unittest.TestCase):
    def test_release_returns_before_geometry_snapshot_allocation(self):
        source = SOURCE.read_text(encoding="utf-8")
        fragment = source.split("fun recordCommittedFallbackGeometry(", 1)[1]
        early = fragment.split("val fallbackProbeShape =", 1)[0]
        self.assertIn("!BuildConfig.DEBUG", early)
        self.assertIn("if (", early)
        self.assertIn("return", early)


if __name__ == "__main__":
    unittest.main()
