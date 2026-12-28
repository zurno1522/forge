from pathlib import Path
import unittest

from diagnostic import partitions
from verify_operations import verify_fixture


class OriginalGameReport(unittest.TestCase):
    def setUp(self):
        self.report = verify_fixture(Path(__file__).parent / "capture/operations/mixed")

    def test_nested_search_time_counts_once_and_untap_aggregates_all_occurrences(self):
        turns = self.report["turns"]
        all_turns = partitions(turns)
        self.assertEqual(all_turns["callsBySeat"], [20, 22, 21, 20])
        self.assertEqual(all_turns["pickerWithinPriorityNanos"], 553362059)
        self.assertEqual(all_turns["phaseNanos"]["UNTAP"],
                         sum(turn["phases"][1][1] for turn in turns))
        elapsed = self.report["nativeMatchNanos"] - self.report["beforeFirstTurnNanos"]
        self.assertEqual(sum(all_turns["activityNanos"].values()), elapsed)
        self.assertEqual(sum(all_turns["phaseNanos"].values()), elapsed)
        no_search = partitions([t for t in turns if t["noPicker"]])
        self.assertEqual(no_search["elapsedNanos"], elapsed - turns[0]["elapsedNanos"])
        self.assertEqual(no_search["callsBySeat"], [8, 8, 9, 8])
        self.assertEqual(no_search["pickerWithinPriorityNanos"], 0)

    def test_seat_clock_loss_rejected_when_activity_and_phase_partitions_still_balance(self):
        turns = self.report["turns"]
        turns[0]["priorityNanosBySeat"][1] -= 1
        with self.assertRaisesRegex(ValueError, "clocks"):
            partitions(turns)
