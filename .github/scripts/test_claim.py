import unittest
from datetime import datetime, timedelta, timezone
from unittest.mock import patch

import claim

NOW = datetime(2026, 12, 28, 10, tzinfo=timezone.utc)


def assignment(number, hours=1, user_id=42):
    return {
        "id": number, "event": "assigned", "issue": {"number": number, "state": "closed"},
        "created_at": (NOW - timedelta(hours=hours)).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "assignee": {"id": user_id}, "assigner": {"login": "github-actions[bot]"},
    }


class ClaimTest(unittest.TestCase):
    def setUp(self):
        self.issue = {"state": "open", "labels": [{"name": "help wanted"}], "assignees": []}
        self.six = [assignment(i, i) for i in range(1, 7)]
        api = patch("claim.api")
        run = patch("claim.subprocess.run")
        clock = patch("claim.datetime", wraps=datetime)
        self.api = api.start()
        self.run = run.start()
        clock.start().now.return_value = NOW
        self.addCleanup(patch.stopall)

    def request(self, events):
        self.api.side_effect = [self.issue, events]
        claim.claim("owner/repo", "184", "reader", 42)
        return [call.args[0] for call in self.run.call_args_list]

    def test_seventh_assignment_allowed(self):
        self.issue["labels"].append({"name": "needs reply"})
        edit, reply = self.request(self.six)
        self.assertEqual(edit[-4:], ["--add-assignee", "reader", "--remove-label", "needs reply"])
        self.assertIn("Assigned to @reader", reply[-1])

    def test_eighth_waits_even_if_previous_issues_closed(self):
        reply, = self.request(self.six + [assignment(7, 23)])
        self.assertEqual(reply[2], "comment")
        self.assertIn("7 tasks", reply[-1])
        self.assertIn("2026-12-28 11:00:00 UTC", reply[-1])

    def test_exactly_24_hours_frees_a_slot(self):
        edit, _ = self.request(self.six + [assignment(7, 24)])
        self.assertIn("--add-assignee", edit)

    def test_other_people_manual_assignments_prs_and_unassignments_do_not_count(self):
        other = [assignment(10, user_id=43), dict(assignment(11), assigner={"login": "maintainer"}),
                 dict(assignment(12), issue={"pull_request": {}}), dict(assignment(13), event="unassigned")]
        edit, _ = self.request(other + self.six)
        self.assertIn("--add-assignee", edit)

    def test_pagination_and_duplicate_event(self):
        page = [assignment(i, user_id=43) for i in range(94)] + self.six
        self.api.side_effect = [page, [self.six[-1], assignment(7, 20)]]
        self.assertEqual(claim.next_slot("owner/repo", 42, NOW), NOW + timedelta(hours=4))
        self.assertTrue(self.api.call_args.args[0].endswith("page=2"))

    def test_repeated_or_competing_request(self):
        self.issue["assignees"] = [{"id": 42, "login": "reader"}]
        self.assertEqual(self.request([]), [])
        self.issue["assignees"] = [{"id": 43, "login": "other"}]
        reply, = self.request([])
        self.assertIn("already assigned to @other", reply[-1])

    def test_closed_or_unlabelled_issue(self):
        self.issue["state"] = "closed"
        self.assertEqual(self.request([]), [])
        self.issue.update(state="open", labels=[])
        edit, = self.request([])
        self.assertEqual(edit[-2:], ["--add-label", "needs reply"])

    def test_history_error_does_not_allow_extra_claims(self):
        with self.assertRaises(RuntimeError):
            self.request(RuntimeError("unavailable"))
        self.run.assert_not_called()


if __name__ == "__main__":
    unittest.main()
