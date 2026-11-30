"""The device-info root helper must time out even when stdout closes early."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class DeviceInfoRootProcessTimeoutTest(unittest.TestCase):
    def test_reader_and_process_share_one_deadline(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/ui/page/main/AboutDeviceInfoHelper.kt").read_text(encoding="utf-8")
        method = code.split("fun executeRootCommand(", 1)[1].split("fun getRootSystemProperty(", 1)[0]
        self.assertIn("BoundedProcessReader.read(process, timeoutMs)", method)
        self.assertNotIn("readerThread", method)
        self.assertNotIn("process.waitFor()", method)


if __name__ == "__main__":
    unittest.main()
