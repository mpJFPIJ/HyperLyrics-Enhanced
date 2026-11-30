"""Online provider logging should not retain raw searches or full lyric payloads."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class NeteaseLyricLogPrivacyTest(unittest.TestCase):
    def test_no_raw_search_or_lyric_objects_in_logs(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/ne/NeSource.kt").read_text(encoding="utf-8-sig")
        for fragment in ("Search raw: $rawJson", "Search result: $resp", "Lyric lrc result: ${resp.lrc}",
                         "Lyric yrc result: ${resp.yrc}", "Lyric translation result: ${resp.tlyric}",
                         "Lyric romanization result: ${resp.romalrc}"):
            self.assertNotIn(fragment, code)
        self.assertIn("Lyric formats:", code)


if __name__ == "__main__":
    unittest.main()
