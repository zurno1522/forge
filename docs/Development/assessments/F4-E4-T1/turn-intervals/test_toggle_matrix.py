from pathlib import Path
import json
import unittest

from toggle_matrix import compare, validate


class WithinBuildCost(unittest.TestCase):
    def setUp(self):
        path = Path(__file__).parent / "toggle/matrix.jsonl"
        self.rows = [json.loads(line) for line in path.read_text().splitlines()]

    def test_baseline_must_follow_activation_order_and_late_pairs_exclude_warmup(self):
        # Second turns cost 7 ms more in both builds. The toggle build has
        # a shared 12 ms difference, plus an early 3 ms or late 1 ms when on.
        for item in self.rows:
            row = item["turn"]
            extra = 12 if row["vm"].startswith("toggle") else 0
            if item["enumeration"]:
                extra += 90 if row["seed"] < 0 else 3 if row["seed"] < 6 else 1
            row["cpu"] = (50 + 7 * row["order"] + extra) * 10**6
            row["wall"] = row["cpu"] + 1000 * 10**6
            row["native"] = row["wall"] - 1000
        cpu = compare(reversed(self.rows))["cpu"]
        self.assertEqual(cpu["all"]["within"]["n"], 24)
        self.assertEqual(cpu["early"]["adjusted"]["medianMs"], 3)
        self.assertEqual(cpu["late"]["adjusted"]["medianMs"], 1)
        self.assertEqual(cpu["enabledFirst"]["within"]["medianMs"], -5)
        self.assertEqual(cpu["enabledSecond"]["within"]["medianMs"], 9)
        self.assertEqual(cpu["enabledFirst"]["baselineOrder"]["medianMs"], -7)
        self.assertEqual(cpu["enabledSecond"]["baselineOrder"]["medianMs"], 7)
        for group in cpu.values():
            self.assertEqual(group["disabledVsBaseline"]["medianMs"], 12)

    def test_lost_or_relocated_observations_are_not_an_off_turn(self):
        marked = next(r for r in self.rows if r["enumeration"])
        marked["enumeration"] = None
        with self.assertRaisesRegex(ValueError, "activation"):
            validate(self.rows)

    def test_reversed_block_must_use_the_same_compiled_classes(self):
        for r in self.rows:
            if r["turn"]["vm"] == "toggleB":
                r["build"] = "a" * 64
        with self.assertRaisesRegex(ValueError, "compiled build"):
            validate(self.rows)

    def test_equal_worker_totals_cannot_mask_a_change_of_owner(self):
        self.rows[0]["workerShape"] = "a" * 64
        with self.assertRaisesRegex(ValueError, "evaluation owners"):
            validate(self.rows)

    def test_same_position_partition_excludes_enabled_rows_and_worker_overlap(self):
        before = compare(self.rows)["disabledElapsed"]
        # In B, the first position of even seeds has recording enabled.
        for item in self.rows:
            row = item["turn"]
            if row["vm"] == "toggleB" and row["seed"] == 0:
                extra = 5_000_000 if row["order"] == 0 else 800_000
                row["native"] += extra
                row["wall"] += extra
                item["waits"]["workerNanos"] += 400_000
        after = compare(self.rows)["disabledElapsed"]
        self.assertEqual(after["outsidePriority"]["totalNanos"] - before["outsidePriority"]["totalNanos"],
                         800_000)
        self.assertEqual(after["priority"], before["priority"])
        self.assertEqual(after["native"]["totalNanos"],
                         after["outsidePriority"]["totalNanos"] + after["priority"]["totalNanos"])
        self.assertEqual(after["priority"]["totalNanos"],
                         sum(after[k]["totalNanos"] for k in ("prepare", "launch", "wait", "cancel", "other")))

    def test_priority_cannot_outlast_native_turn_even_if_controller_parts_balance(self):
        row = self.rows[0]
        row["turn"]["native"] = row["waits"]["priorityNanos"] - 1
        with self.assertRaisesRegex(ValueError, "priority duration"):
            compare(self.rows)
