import unittest
from hyperspeed_startup_smoke import launch_ms, metric, summary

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

if __name__=="__main__":
    unittest.main()
