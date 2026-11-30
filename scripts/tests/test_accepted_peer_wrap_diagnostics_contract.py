"""Confirmed native soft wraps should be observable for successful flex rows.

The current failed-projection trace intentionally excludes already-accepted
rows. Device evidence for extending inline Layout-line placement must also
cover those successful peer-shared rows, without leaking lyric characters.
"""

import unittest
from pathlib import Path


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLineWidePronunciationRow.kt"
)


class AcceptedPeerWrapDiagnosticsContractTest(unittest.TestCase):
    def test_successful_interleave_samples_measured_multiline_peer_geometry_lazily(self):
        source = SOURCE.read_text(encoding="utf-8")
        bound = source.split("fun recordCommittedInterleaving() {", 1)[1]
        bound = bound.split("fun recordCommittedFallbackGeometry(", 1)[0]
        self.assertIn('"linewide_visual_rows_interleaved"', bound)
        self.assertIn('"linewide_verified_native_wrap"', bound)
        self.assertIn("observedMultiwrapGeometry()", bound)
        for safe_field in (
            '"nativeWrappedCells=', '"wrappedWithPeers=',
            '"additionalNativeSoftLines=',
        ):
            self.assertIn(safe_field, bound)

    def test_expensive_multiline_layout_sampling_remains_inside_probe_lambda(self):
        source = SOURCE.read_text(encoding="utf-8")
        helper = source.split("fun observedMultiwrapGeometry()", 1)[1]
        helper = helper.split("val timedVariants by lazy", 1)[0]
        self.assertIn("AppleNativeMultiWrapGeometryPolicy.summarize(", helper)
        # Helper definition alone is cold. Every execution must be from
        # recordLazy, which short-circuits RELEASE and enforces a sample cap.
        call_sites = source.count("observedMultiwrapGeometry()")
        self.assertEqual(4, call_sites)  # definition, failed, common, rare success


if __name__ == "__main__":
    unittest.main()
