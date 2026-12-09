import unittest

from report import analyze
from schedule import build_schedule
from test_schedule import pod_plan


class OutcomeAnalysisTest(unittest.TestCase):
    def setUp(self):
        self.plan = pod_plan()
        schedule = build_schedule(self.plan)
        self.results = {"version": "COMMANDER_DISPOSITIONS_V1", "planDigest": schedule["planDigest"],
                        "attempts": []}
        self.slots = schedule["slots"]

    def record(self, slot, result, start=1):
        status = "NORMAL" if result in ("win", "loss", "draw") else result
        winner = None
        if result == "win":
            winner = slot["focalSeat"]
        elif result == "loss":
            winner = slot["focalSeat"] % 4 + 1
        self.results["attempts"].append({"id": slot["id"], "status": status, "startingSeat": start,
                                        "outcome": "WIN" if winner else "DRAW" if result == "draw" else None,
                                        "winnerSeat": winner})

    def test_paired_censoring_example_is_scored_against_all_assigned_slots(self):
        for slot in self.slots:
            results = (["win", "loss", "loss", "UNSTARTED"] if slot["arm"] == "control" else
                       ["win", "win", "draw", "TIMEOUT"])
            result = results[slot["rotation"]]
            self.record(slot, result, None if result == "UNSTARTED" else 2)
        report = analyze(self.plan, self.results, .05)
        self.assertEqual(report["assignedWinDifference"], [0, .5])
        self.assertEqual(report["arms"]["candidate"]["conditionalWinRate"], 2 / 3)
        self.assertEqual(report["arms"]["control"]["conditionalWinRate"], 1 / 3)
        self.assertEqual(report["arms"]["control"]["completionRate"], .75)
        self.assertEqual(report["arms"]["candidate"]["draws"], 1)
        self.assertEqual(report["pairedStarts"], {"agree": 3, "unknown": 1})

    def test_missing_receipts_remain_distinct_from_verified_unstarted_slots(self):
        self.record(self.slots[0], "UNSTARTED", None)
        report = analyze(self.plan, self.results, .05)
        self.assertEqual(report["assignedWinDifference"], [-1, 1])
        self.assertIsNone(report["arms"]["candidate"]["conditionalWinRate"])
        self.assertEqual(report["arms"]["candidate"]["statuses"], {"UNSTARTED": 1, "MISSING_RECEIPT": 3})

    def test_duplicate_foreign_or_contradictory_receipts_cannot_supply_a_score(self):
        self.record(self.slots[0], "win")
        row = self.results["attempts"][0]
        for bad in ([row, row], [dict(row, id="other")], [dict(row, status="TIMEOUT")],
                    [dict(row, winnerSeat=True)], [dict(row, startingSeat=0)]):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                analyze(self.plan, dict(self.results, attempts=bad), .05)
        with self.assertRaises(ValueError):
            analyze(self.plan, dict(self.results, planDigest="foreign"), .05)

    def test_results_from_different_execution_config_cannot_be_pooled(self):
        revised = dict(self.plan, executionConfigDigest="f" * 64)
        with self.assertRaisesRegex(ValueError, "exact schedule"):
            analyze(revised, self.results, .05)

    def test_confidence_radius_uses_blocks_not_eight_times_as_many_games(self):
        import math
        self.plan["blocks"] = [dict(self.plan["blocks"][0], seed=i) for i in range(32)]
        schedule = build_schedule(self.plan)
        self.results["planDigest"] = schedule["planDigest"]
        for slot in schedule["slots"]:
            self.record(slot, "win", 1 if slot["arm"] == "control" else 2)
        report = analyze(self.plan, self.results, .05)
        radius = math.sqrt(2 * math.log(40) / 32)
        self.assertAlmostEqual(report["independentBlockInterval"][1], radius)
        self.assertEqual(report["pairedStarts"], {"disagree": 128})
