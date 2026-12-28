import copy
import json
from pathlib import Path
import unittest

from early_calls import first_difference


class TurnDifferences(unittest.TestCase):
    def test_search_and_activity_drain_in_the_following_snapshot(self):
        folder = Path(__file__).parent / "capture/operations"
        a, b = ([json.loads(line) for line in (folder / name / "progress.jsonl").read_text().splitlines()]
                for name in ("single", "mixed"))
        self.assertEqual(first_difference(a, b, "search"), 1)
        self.assertEqual(first_difference(a, b, "availability"), 1)
        self.assertIsNone(first_difference(a, b, "priorityCalls"))

    def test_terminal_row_belongs_to_last_opener_and_seats_may_reorder(self):
        a = [dict(turn=turn, activity=[dict(seat=i, priorityCalls=1 + i) for i in range(1, 5)])
             for turn in (1, 2, 0)]
        b = copy.deepcopy(a)
        b[1]["activity"].reverse()
        self.assertIsNone(first_difference(a, b, "priorityCalls"))
        b[-1]["activity"][2]["priorityCalls"] += 1
        self.assertEqual(first_difference(a, b, "priorityCalls"), 2)
