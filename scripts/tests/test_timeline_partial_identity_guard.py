"""Offline wiring guard; the actual pure behavior is covered by Kotlin JUnit."""

from pathlib import Path
import unittest


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/timeline/model/TrackIdentity.kt"
)


class TimelinePartialIdentityGuard(unittest.TestCase):
    def test_one_sided_media_id_must_not_be_sufficient_evidence(self):
        code = SOURCE.read_text(encoding="utf-8")
        function = code.split("fun matchesAvailableFields(other: TrackIdentity): Boolean {", 1)[1].split(
            "companion object", 1
        )[0]
        self.assertNotIn("return selfId.isNotEmpty() || otherId.isNotEmpty() ||", function)
        self.assertIn("return selfTitle.isNotEmpty() && otherTitle.isNotEmpty()", function)

    def test_both_ids_still_use_exact_equality_first(self):
        code = SOURCE.read_text(encoding="utf-8")
        self.assertIn("if (selfId.isNotEmpty() && otherId.isNotEmpty()) return selfId == otherId", code)
        self.assertIn("selfTitle.isNotEmpty() && otherTitle.isNotEmpty() && selfTitle != otherTitle", code)


if __name__ == "__main__":
    unittest.main()
