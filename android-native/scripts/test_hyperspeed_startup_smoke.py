import unittest
from unittest.mock import patch, call
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from hyperspeed_startup_smoke import launch_ms, metric, summary, install_fixture

class StartupSmokeTests(unittest.TestCase):
    def test_launch_parser(self):
        self.assertEqual(launch_ms("Status: ok\nTotalTime: 321\nWaitTime: 330\n"),321)
        for output in ("Status: timeout\nTotalTime: 5","Status: ok\nTotalTime: 0","Status: ok"):
            with self.assertRaises(RuntimeError):
                launch_ms(output)

    def test_summary_and_missing_metric(self):
        self.assertEqual(summary([50,10,30,20,40]),{"n":5,"p50":30,"p95":50})
        self.assertIsNone(summary([]))
        self.assertIsNone(metric("unavailable","TOTAL PSS"))
        self.assertEqual(metric(" TOTAL PSS: 12345 TOTAL RSS: 45678","TOTAL PSS"),12345)

    def test_fixture_reinstalls_after_instrumentation(self):
        with TemporaryDirectory() as tmp:
            apk=Path(tmp)/"test.apk"
            apk.touch()
            args=SimpleNamespace(allow_reset=True,apk=apk)
            with patch("hyperspeed_startup_smoke.adb",side_effect=[
                "emulator-5554\n","1\n","package:et.sera.nativeapp\n","",
                "Success\n","Success\n","package:et.sera.nativeapp\n"
            ]) as mock:
                install_fixture(args)
                self.assertIn(call("uninstall","et.sera.nativeapp"),mock.call_args_list)
                self.assertIn(call("install",str(apk)),mock.call_args_list)

    def test_fixture_refuses_physical_device(self):
        with patch("hyperspeed_startup_smoke.adb",return_value="physical-device") as mock:
            with self.assertRaises(RuntimeError):
                install_fixture(SimpleNamespace(allow_reset=True,apk=Path("test.apk")))
            mock.assert_called_once_with("get-serialno")

if __name__=="__main__":
    unittest.main()
