from pathlib import Path
import unittest

from base_consistency import paired_inputs, read, report


class BaseConsistencyTest(unittest.TestCase):
    def test_locally_consistent_seed_change_breaks_cross_study_match(self):
        root = Path(__file__).parent
        rows = list(read(root / "base.jsonl.gz"))
        for row in rows:
            if (row["run"], row["stream"], row["hits"]) == (7, 0, 6):
                row["seed"] ^= 1
        with self.assertRaisesRegex(ValueError, "differ from turn trial"):
            paired_inputs(read(root / "turns.jsonl.gz"), rows)

    def test_warmup_must_be_disjoint_from_measured_streams(self):
        root = Path(__file__).parent
        rows = list(read(root / "base.jsonl.gz"))
        measured = next(row["seed"] for row in rows if row["stream"] == 0)
        for row in rows:
            if (row["run"], row["stream"], row["hits"]) == (7, -1, 6):
                row["seed"] = measured ^ (1 << 48)
        with self.assertRaisesRegex(ValueError, "stream drift or reuse"):
            paired_inputs(read(root / "turns.jsonl.gz"), rows)

    def test_matched_switches_and_independent_pairs_are_distinct(self):
        fresh = next(row for row in report() if row["hits"] == 6 and row["priorMs"] == 0)
        self.assertEqual(fresh["acrossRequests"]["matched"], 16)
        self.assertEqual(fresh["acrossRequests"]["differences"], [
            dict(run=8, stream=0, before=1, after=0, roundsBefore=3, roundsAfter=6),
            dict(run=8, stream=2, before=1, after=0, roundsBefore=5, roundsAfter=6)])
        for request in ("750", "1500"):
            self.assertEqual(fresh[request]["eligible"], 8)
            self.assertEqual(fresh[request]["agree"], 4)
