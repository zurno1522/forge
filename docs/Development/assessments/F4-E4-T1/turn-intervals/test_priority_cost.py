from pathlib import Path
import unittest

from priority_cost import calls_by_turn, summarize
from verify_operations import verify_fixture, read_closed


class PriorityCost(unittest.TestCase):
    def test_nested_land_and_repeated_phases_preserve_calls_and_threshold_equality(self):
        lines = """1 0 0 start - 0
1 1 1 phase MAIN1 0
1 2 2 enter priority 1
1 3 3 enter land 1
1 4 10 exit land 1
1 5 100000002 exit priority 1
1 6 100000003 phase MAIN1 0
1 7 100000004 enter priority 3
1 8 100000024 exit priority 3
1 9 100000025 end - 0""".splitlines()
        turns = [dict(turn=1, calls=[1, 0, 1, 0], priorityNanosBySeat=[100000000, 0, 20, 0], noPicker=True)]
        report = summarize(calls_by_turn(lines, turns))
        self.assertEqual(report["total"]["nanos"], 100000020)
        self.assertEqual(report["total"]["p50"], 20)
        self.assertEqual(report["total"]["p95"], 100000000)
        self.assertEqual(report["total"]["atLeast100ms"], 1)
        self.assertEqual(report["byPhase"]["MAIN1"]["calls"], 2)
        self.assertEqual(report["bySeat"]["1"]["nanos"], 100000000)
        self.assertEqual([c["ordinal"] for c in report["longest"]], [2, 7])

    def test_search_turn_checked_but_excluded_even_for_other_seats(self):
        path = Path(__file__).parent / "capture/operations/mixed"
        turns = verify_fixture(path)["turns"]
        lines = read_closed(path / "edges.txt")[1:]
        calls = calls_by_turn(lines, turns)
        self.assertEqual({c["turn"] for c in calls}, {2})
        self.assertEqual(len(calls), 33)
        self.assertEqual(sum(c["nanos"] for c in calls), turns[1]["activity"]["priority"])
        turns[0]["priorityNanosBySeat"][0] -= 1
        with self.assertRaisesRegex(ValueError, "seat time"):
            calls_by_turn(lines, turns)
