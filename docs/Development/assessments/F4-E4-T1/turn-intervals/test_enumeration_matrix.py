import json
from pathlib import Path
import unittest

from enumeration_matrix import compare


class EnumerationMatrix(unittest.TestCase):
    def setUp(self):
        source = Path(__file__).parent / "enumeration/matrix.jsonl"
        self.records = [json.loads(line) for line in source.read_text().splitlines()]
        self.measured = next(r for r in self.records if r["turn"]["seed"] == 0 and r["enumeration"])

    def test_warmups_do_not_affect_pair_estimate_or_measured_card_counts(self):
        baseline = compare(self.records)
        for record in self.records:
            row = record["turn"]
            if row["seed"] < 0 and record["enumeration"]:
                row["cpu"] += 10**9
                row["wall"] += 10**9
                record["enumeration"]["counts"]["cards"] += 500
        self.assertEqual(compare(reversed(self.records)), baseline)
        self.assertEqual(baseline["beforeShare"]["n"], 24)
        self.assertEqual(baseline["counts"]["priority"], 1200)

    def test_different_paths_rejected_even_with_identical_counts(self):
        self.measured["enumeration"]["shapeSha256"] = "0" * 64
        with self.assertRaisesRegex(ValueError, "path changed"):
            compare(self.records)

    def test_different_worker_multiplicity_on_baseline_is_detected(self):
        prior = next(r for r in self.records if r["turn"]["seed"] == 0
                     and r["turn"]["vm"] == "waitsA" and r["waits"])
        prior["waits"]["evaluationsPerCall"] = {"0": 40, "1": 9, "2": 1}
        with self.assertRaisesRegex(ValueError, "worker coverage"):
            compare(self.records)

    def test_gap_limit_applies_even_if_site_and_gap_totals_agree(self):
        item = self.measured["enumeration"]
        extra = item["controllerGapsNanos"]["before"] + 1
        item["gapNanos"]["before"] += extra
        item["siteNanos"]["MAIN"] += extra
        with self.assertRaisesRegex(ValueError, "clock partition"):
            compare(self.records)

    def test_shift_across_all_modes_of_one_seed_is_detected_only_by_replication(self):
        from copy import deepcopy
        from enumeration_matrix import replication
        repeat = deepcopy(self.records)
        for record in repeat:
            if record["turn"]["seed"] == 0:
                record["turn"]["nextRandom"] += 1
        compare(repeat)
        with self.assertRaisesRegex(ValueError, "across runs"):
            replication(self.records, repeat)

    def test_repeat_reports_block_b_first_without_reversing_cost_sign(self):
        from enumeration_matrix import replication
        repeat = list(reversed(self.records))
        result = replication(self.records, repeat)
        a = result["original"]["cpu"]["incremental"]
        b = result["repeat"]["cpu"]["incremental"]
        self.assertNotEqual(a["firstBlockMedianMs"], a["secondBlockMedianMs"])
        self.assertEqual(a["secondBlockMedianMs"], b["firstBlockMedianMs"])
        self.assertEqual(a["medianMs"], b["medianMs"])
