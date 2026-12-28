from pathlib import Path
import unittest

from enumeration_matrix import load_matrix
from inventory_bound import envelope, review


class InventoryBound(unittest.TestCase):
    def setUp(self):
        self.rows = load_matrix(Path(__file__).parent / "toggle/matrix.jsonl")
        self.row = next(r for r in self.rows if r["enumeration"] and r["turn"]["seed"] == 0)

    def test_source_bound_excludes_land_cancellation_and_both_sites_once(self):
        waits = self.row["waits"]
        waits["priorityNanos"] = 200
        waits["controllerNanos"] = dict(prepare=10, launch=10, wait=70, cancel=10, other=100)
        lists = self.row["enumeration"]
        lists["controllerGapsNanos"] = dict(land=20, beforeCancel=7, before=42, noEvaluation=31)
        lists["gapNanos"] = dict(before=40, noEvaluation=10)
        lists["siteNanos"] = dict(OWN=15, MAIN=35)
        result = envelope(self.row)
        self.assertEqual(result["sourceUpperNanos"], 23)
        self.assertEqual(result["enumerationNanos"], 50)
        # Empty lists still ran the rules engine. A different empty count
        # cannot turn that work into time spent gathering cards.
        lists["counts"]["empty"] = 0
        self.assertEqual(envelope(self.row), result)

    def test_unknown_clock_cannot_be_credited_as_avoidable(self):
        gaps = self.row["enumeration"]["controllerGapsNanos"]
        gaps["unclassified"] = gaps.pop("land")
        with self.assertRaisesRegex(ValueError, "enclosing clocks"):
            envelope(self.row)

    def test_only_enabled_post_warmup_turns_contribute_to_both_denominator_and_bound(self):
        result = review(iter(self.rows), switched=True)
        self.assertEqual(result["turns"], 24)
        for r in self.rows:
            if r["turn"]["seed"] < 0 or r["enumeration"] is None:
                r["turn"]["native"] += 500
                r["turn"]["wall"] += 500
        self.assertEqual(result, review(self.rows, switched=True))
        self.rows.pop()
        with self.assertRaisesRegex(ValueError, "incomplete"):
            review(self.rows, switched=True)
