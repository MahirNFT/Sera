import unittest
from video_release_preflight import exact_ci_status

class ExactCiTests(unittest.TestCase):
    def run_row(self, id, path, sha="a", status="completed", conclusion="success", event="push"):
        return dict(id=id,path=path,head_sha=sha,status=status,conclusion=conclusion,event=event)

    def test_other_sha_and_dispatch_never_satisfy_required_checks(self):
        required={"one","two"}
        rows=[self.run_row(1,"one"),self.run_row(2,"two",sha="b"),
              self.run_row(3,"two",event="workflow_dispatch")]
        self.assertEqual(exact_ci_status(rows,"a",required),({"one"},set()))

    def test_later_failed_check_blocks_earlier_success(self):
        rows=[self.run_row(1,"one"),self.run_row(2,"one",conclusion="failure")]
        self.assertEqual(exact_ci_status(rows,"a",{"one"}),({"one"},{"one"}))

    def test_same_source_push_and_pr(self):
        rows=[self.run_row(1,"one@main"),self.run_row(2,"two",event="pull_request")]
        self.assertEqual(exact_ci_status(rows,"a",{"one","two"}),({"one","two"},set()))

if __name__=="__main__":
    unittest.main()
