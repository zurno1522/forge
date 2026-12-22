import json
import unittest
from unittest.mock import patch

from schedule import digest
from search_windows import compare, summarize
from test_progress_report import OBSERVE
from test_run_slot import PEER, SlotFixture


class SearchWindowTest(SlotFixture):
    def play(self, mode):
        marker = "    if mode == 'v2-service-loss'"
        with patch("test_run_slot.PEER", PEER.replace(marker, OBSERVE + marker)):
            self.configure(mode)
        result = self.run_attempt("0/1/candidate")
        self.assertEqual(result.returncode, 1 if mode == "v2-timeout" else 0, result.stderr)
        self.runs = self.work / "runs"
        self.path = self.runs / digest(self.plan) / "0/1/candidate/progress.jsonl"

    def report(self, turn):
        return {g["id"]: g for g in summarize(self.plan, self.runs, turn)["games"]}

    def add_timing(self):
        lines = self.path.read_text().splitlines(keepends=True)
        rows = [json.loads(line) for line in lines if line.endswith("\n")]
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V2"
            for seat in row["activity"]:
                seat["pickerCalls"] = []
        rows[1]["activity"][1]["pickerCalls"].append(dict(
            mode="RESPOND", requestedNanos=40, budgetNanos=30, limitNanos=60, buildNanos=4,
            firstNanos=30, firstStatus="SCORED", checkNanos=36, gate="TIME",
            reason="too-slow", rollouts=1, decided=False))
        self.path.write_text("".join(json.dumps(r) + "\n" for r in rows) + "".join(lines[len(rows):]))

    def test_rotated_seat_keeps_missing_timing_distinct_from_an_empty_window(self):
        self.play("v2-normal")
        key = "0/1/candidate"
        report = self.report(2)
        self.assertEqual(report[key]["coverage"], "NO_TIMING")
        self.assertIsNone(report[key]["before"])
        self.assertEqual(report["0/0/candidate"]["status"], "MISSING_RECEIPT")
        self.assertEqual(report["0/1/control"]["coverage"], "HEURISTIC")
        self.add_timing()
        row = self.report(2)[key]
        self.assertEqual(row["focalSeat"], 2)
        self.assertEqual(row["coverage"], "COMPLETE")
        self.assertEqual(row["fromTurn"]["total"]["returned"], 0)
        # Turn 2's opening snapshot carries a return from turn 1.
        early = row["before"]["byMode"]["RESPOND"]
        self.assertEqual(early["gates"], {"TIME": 1})
        self.assertEqual(early["timeStopsPastLimit"], 0)
        self.assertIsNone(early["followUpNanos"])
        self.assertEqual(self.report(1)[key]["fromTurn"]["total"], early)
        short = self.report(3)[key]
        self.assertEqual(short["coverage"], "ENDED_BEFORE_TURN")
        self.assertIsNone(short["fromTurn"])
        self.path.write_text(self.path.read_text().replace('"checkNanos": 36', '"checkNanos": 101'))
        with self.assertRaisesRegex(ValueError, "exceed turn interval"):
            self.report(2)

    def test_partial_turn_does_not_establish_a_game_end_or_a_verified_zero(self):
        self.play("v2-timeout")
        self.add_timing()
        key = "0/1/candidate"
        row = self.report(2)[key]
        self.assertEqual(row["status"], "TIMEOUT")
        self.assertEqual(row["coverage"], "PARTIAL")
        self.assertEqual(row["before"]["total"]["returned"], 1)
        self.assertIsNone(row["fromTurn"])
        self.assertEqual(self.report(1)[key]["fromTurn"]["total"]["returned"], 1)
        self.assertEqual(self.report(3)[key]["coverage"], "PARTIAL")
        self.assertIsNone(self.report(3)[key]["fromTurn"])


class StageWindowTest(unittest.TestCase):
    def test_first_attempt_deadline_is_independent_of_the_second_candidate_and_decision(self):
        slot = {"id": "0/0/candidate", "policies": ["M", "H", "H", "H"], "focalSeat": 1}
        first = dict(seat=1, turn=25, mode="MAIN", gate="TIME", reason="too-slow",
                     decided=False, rollouts=1, remainingNanos=-2, firstStatus="ROLLOUT_LIMIT",
                     firstNanos=12, stages={"nanos": {"COPY": 3, "FOLLOW_UP": 9}})
        second = dict(first, mode="RESPOND", gate="ALLOWED", firstStatus="SCORED", reason="hold",
                      decided=True, rollouts=3, remainingNanos=30, firstNanos=10,
                      stages={"nanos": {"COPY": 2, "FOLLOW_UP": 8}})
        third = dict(second, gate="MEMORY", reason="too-slow", decided=False, rollouts=1)
        game = {"id": slot["id"], "status": "NORMAL", "progress": {
            "lastSnapshot": {"kind": "MATCH_END"}, "progressSha256": "a" * 64, "turnsObserved": 25, "finalSearchVerified": True,
            "pickerTiming": {"calls": [first, second, third], "stagesByStatus": {}}}}
        late = compare(slot, game, 25)["fromTurn"]
        total = late["total"]
        self.assertEqual(total["gates"], {"TIME": 1, "MEMORY": 1, "ALLOWED": 1})
        self.assertEqual(total["firstStatuses"], {"ROLLOUT_LIMIT": 1, "SCORED": 2})
        self.assertEqual(total["timeStopsPastLimit"], 1)
        self.assertEqual(total["rollouts"], 5)
        self.assertEqual(total["copyNanos"], 7)
        self.assertEqual(total["followUpNanos"], 25)
        self.assertEqual(late["byMode"]["RESPOND"]["decidedByRollouts"], 1)
        with self.assertRaisesRegex(ValueError, "disagree on slot"):
            compare(slot, dict(game, id="0/1/candidate"), 25)
