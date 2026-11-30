"""Local diagnostic text must not silently transfer through Android backups."""

from pathlib import Path
import unittest
from xml.etree import ElementTree


ROOT = Path(__file__).resolve().parents[2] / "app/src/main/res/xml"


class DebugLogsExcludedFromAndroidBackupTest(unittest.TestCase):
    def test_legacy_backup_excludes_app_log_directory(self):
        root = ElementTree.parse(ROOT / "backup_rules.xml").getroot()
        self.assertIsNotNone(root.find("./exclude[@domain='file'][@path='logs/']"))

    def test_cloud_and_device_transfer_exclude_app_logs(self):
        root = ElementTree.parse(ROOT / "data_extraction_rules.xml").getroot()
        for section in ("cloud-backup", "device-transfer"):
            self.assertIsNotNone(root.find(f"./{section}/exclude[@domain='file'][@path='logs/']"))


if __name__ == "__main__":
    unittest.main()
