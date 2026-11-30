"""Source wiring guard; behavior is exercised by BoundedProcessReaderTest on JVM."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
UTILS = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/utils"


class RootLogProcessDeadlineContractTest(unittest.TestCase):
    def test_all_log_process_streams_use_bounded_reader(self):
        manager = (UTILS / "LogManager.kt").read_text()
        collector = (UTILS / "LogExportEnvironment.kt").read_text()
        self.assertGreaterEqual(manager.count("BoundedProcessReader.read("), 4)
        self.assertIn("BoundedProcessReader.read(", collector)
        self.assertNotIn("process.waitFor()", manager)
        self.assertNotIn("checkProcess.waitFor()", manager)
        self.assertNotIn("listProcess.waitFor()", manager)
        self.assertNotIn("process.waitFor()", collector)

    def test_about_page_getprop_fallback_has_a_deadline(self):
        helper = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/ui/page/main/AboutDeviceInfoHelper.kt").read_text()
        getprop = helper.split("fun getSystemProperty(", 1)[1].split("fun executeRootCommand(", 1)[0]
        self.assertIn("BoundedProcessReader.read(", getprop)
        self.assertNotIn("process.inputStream", getprop)

    def test_privileged_log_files_are_verified_before_cat(self):
        manager = (UTILS / "LogManager.kt").read_text()
        self.assertIn("XposedLogPathPolicy.verifiedFile(", manager)

    def test_both_saf_log_exports_stage_the_whole_document(self):
        pages = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/ui/page"
        for name in ("LogPage.kt", "SettingsPage.kt"):
            with self.subTest(page=name):
                source = (pages / name).read_text()
                self.assertIn("LogExportDocument.write(", source)

    def test_process_reader_caps_uninterruptible_pipe_workers(self):
        reader = (UTILS / "BoundedProcessReader.kt").read_text()
        self.assertIn("Semaphore(", reader)
        self.assertIn("tryAcquire(", reader)

    def test_main_page_device_properties_are_not_read_synchronously_in_composition(self):
        page = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/ui/page/MainPage.kt").read_text()
        about = page.split("// --- about page data ---", 1)[1].split("// --- nav items ---", 1)[0]
        self.assertNotIn("remember { AboutDeviceInfoHelper.resolveDeviceModel() }", about)
        self.assertNotIn("mutableStateOf(AboutDeviceInfoHelper.resolveDeviceName(context))", about)
        self.assertNotIn('remember { AboutDeviceInfoHelper.getSystemProperty(', about)
        self.assertIn("withContext(Dispatchers.IO)", about)


if __name__ == "__main__":
    unittest.main()
