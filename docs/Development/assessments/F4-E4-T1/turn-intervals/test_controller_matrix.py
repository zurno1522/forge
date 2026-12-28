import unittest

from controller_matrix import PRIOR, compare, load_matrix


class ControllerComparison(unittest.TestCase):
    def setUp(self):
        self.rows = load_matrix(PRIOR.parent / "cpu.jsonl")

    def test_disabled_position_matches_same_order_and_excludes_warmups(self):
        before = compare(self.rows)["disabledVsBaseline"]
        for row in self.rows:
            turn = row["turn"]
            if turn["vm"] == "toggleB" and turn["seed"] in (-1, 0):
                # For seed zero in B the second position is disabled.
                delta = 1000 if turn["order"] == 1 else 5000
                parts = row["controller"]["activityNanos"]
                parts["priority"] += delta
                parts["state"] -= delta
        after = compare(reversed(self.rows))["disabledVsBaseline"]
        self.assertEqual(before["late"], after["late"])
        self.assertEqual(before["blockA"], after["blockA"])
        for key in ("early", "blockB", "all"):
            self.assertEqual(after[key]["total"], before[key]["total"])
            self.assertEqual(after[key]["priority"]["totalNanos"] - before[key]["priority"]["totalNanos"], 1000)
            self.assertEqual(after[key]["outsidePriority"]["totalNanos"] -
                             before[key]["outsidePriority"]["totalNanos"], -1000)

    def test_compiler_clock_may_reset_between_jvms_but_never_within_a_jvm(self):
        row = self.rows[1]["controller"]
        row["compilerStartMs"] = self.rows[0]["controller"]["compilerEndMs"] - 1
        with self.assertRaisesRegex(ValueError, "compiler clock"):
            compare(self.rows)

    def test_balanced_total_cannot_hide_impossible_land_time(self):
        record = self.rows[0]["controller"]
        record["landWithinPriorityNanos"] = record["activityNanos"]["priority"] + 1
        with self.assertRaisesRegex(ValueError, "partition"):
            compare(self.rows)

    def test_consistent_but_changed_seed_result_no_longer_matches_prior_experiment(self):
        for row in self.rows:
            if row["turn"]["seed"] == 3:
                row["turn"]["nextRandom"] += 1
        with self.assertRaisesRegex(ValueError, "different behavior"):
            compare(self.rows)
