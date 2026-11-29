"""Offline checks for the Android smoke test's artifact gate."""

import hashlib
import importlib.util
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock


spec = importlib.util.spec_from_file_location("smoke", Path(__file__).with_name("smoke-debug-startup.py"))
smoke = importlib.util.module_from_spec(spec)
spec.loader.exec_module(smoke)


class InstalledApkTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.apk = Path(temporary.name) / "debug.apk"
        self.apk.write_bytes(b"synthetic APK contents")
        self.installed_path = "/data/app/~~signed_test=/base.apk"
        self.path_result = f"package:{self.installed_path}\n"
        self.digest = hashlib.sha256(self.apk.read_bytes()).hexdigest()

    def test_matches_installed_apk_for_active_user(self):
        adb = Mock(side_effect=[self.path_result, f"{self.digest}  {self.installed_path}\n"])
        smoke.verify_installed_apk(adb, "10", self.apk)
        self.assertEqual(adb.call_args_list[0].args, ("shell", "pm", "path", "--user", "10", smoke.APP))
        adb.assert_called_with("shell", "sha256sum", self.installed_path)

    def test_rejects_another_apk(self):
        adb = Mock(side_effect=[self.path_result, f"{'0' * 64}  {self.installed_path}\n"])
        with self.assertRaisesRegex(SystemExit, "SHA-256 does not match"):
            smoke.verify_installed_apk(adb, "10", self.apk)

    def test_does_not_pass_unexpected_shell_path_to_adb(self):
        adb = Mock(return_value="package:/data/app/invalid path/base.apk\n")
        with self.assertRaisesRegex(SystemExit, "Unexpected installed APK path"):
            smoke.verify_installed_apk(adb, "10", self.apk)
        adb.assert_called_once()


if __name__ == "__main__":
    unittest.main()
