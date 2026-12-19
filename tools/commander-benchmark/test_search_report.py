import json
from unittest.mock import patch

from runtime_inputs import file_hash
from schedule import digest
from search_report import summarize
from test_run_slot import PEER, SlotFixture


class SearchReportTest(SlotFixture):
    def report(self):
        return summarize(self.plan, self.work / "runs")

    def slot(self, key):
        return self.work / "runs" / digest(self.plan) / key

    def test_capped_logs_and_returned_reasons_are_independent(self):
        # Use the real runner with an out-of-order participant list and a non-first focal seat.
        peer = PEER.replace("    print(json.dumps(row), file=stream)", """
    if int(mc):
        activity[int(mc)-1]['search'].update(started=4, returned=3, rollouts=6, decidedByRollouts=2,
            returnedReasons={'heuristic-unsimulatable':1, 'hold':2})
        activity.reverse()
        for _ in range(5):
            print('Flat Monte Carlo rollout failed, using the heuristic choice instead: example')
        print('example stack trace: Flat Monte Carlo rollout failed')
    print(json.dumps(row), file=stream)""")
        with patch("test_run_slot.PEER", peer):
            self.configure("normal")
        for key in ("0/2/candidate", "0/2/control"):
            run = self.run_attempt(key)
            self.assertEqual(run.returncode, 0, run.stderr)
        self.slot("0/2/control").joinpath("child.log").unlink()
        report = self.report()
        candidate = report["arms"]["candidate"]
        self.assertEqual(candidate["statuses"], {"NORMAL": 1, "MISSING_RECEIPT": 3})
        self.assertEqual(candidate["returnedReasons"], {"heuristic-unsimulatable": 1, "hold": 2})
        self.assertEqual(candidate["searchTotals"], dict(started=4, returned=3, rollouts=6, decidedByRollouts=2))
        self.assertEqual(candidate["gamesWithPrintedFailures"], 1)
        games = {row["id"]: row for row in report["games"]}
        self.assertEqual(games["0/2/candidate"]["unverifiedFailureLines"], 5)
        self.assertEqual(games["0/2/candidate"]["searchSeats"][0]["seat"], 3)
        self.assertEqual(games["0/2/control"]["searchSeats"], [])
        self.assertIsNone(games["0/2/control"]["unverifiedFailureLines"])
        self.assertIsNone(games["0/1/candidate"]["searchSeats"])

    def test_timeout_does_not_become_zero_search_activity(self):
        self.configure("v2-timeout")
        self.assertEqual(self.run_attempt().returncode, 1)
        report = self.report()
        self.assertEqual(report["games"][0]["status"], "TIMEOUT")
        self.assertIsNone(report["games"][0]["searchSeats"])
        self.assertIsNone(report["arms"]["candidate"]["searchTotals"])

    def test_observed_idle_search_seat_is_distinct_from_unobserved_activity(self):
        self.configure("normal")
        self.assertEqual(self.run_attempt().returncode, 0)
        report = self.report()
        candidate = report["arms"]["candidate"]
        self.assertEqual(candidate["completedWithSearchPolicy"], 1)
        self.assertEqual(candidate["searchTotals"]["started"], 0)
        self.assertEqual(candidate["returnedReasons"], {})
        self.assertEqual(report["games"][0]["unverifiedFailureLines"], 0)
        self.assertIsNone(report["arms"]["control"]["searchTotals"])

    def test_reject_changed_child_and_contradictory_outcome(self):
        self.configure("normal")
        self.assertEqual(self.run_attempt().returncode, 0)
        work = self.slot("0/0/candidate")
        path = work / "child.jsonl"
        assigned, outcome = map(json.loads, path.read_text().splitlines())
        outcome["activity"][0]["search"]["started"] = 1
        path.write_text(json.dumps(assigned) + "\n" + json.dumps(outcome) + "\n")
        with self.assertRaisesRegex(ValueError, "changed child"):
            self.report()
        receipt = work / "attempt.json"
        attempt = json.loads(receipt.read_text())
        attempt.update(childSha256=file_hash(path))
        attempt["result"]["winnerSeat"] = 3
        receipt.write_text(json.dumps(attempt))
        with self.assertRaisesRegex(ValueError, "outcome differs"):
            self.report()
