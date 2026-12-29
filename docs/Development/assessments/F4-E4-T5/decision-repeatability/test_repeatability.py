import unittest

from pathlib import Path

from repeatability import checked, group, read, schedule
from fixed_rounds import sensitivity


def call(selected, rounds=1, pruned=False):
    attempts = [dict(candidate=i, scored=True) for _ in range(rounds) for i in (0, 1)]
    return dict(comparison="FALLBACK" if selected is None else "PRUNED_PAIR" if pruned else "PAIRED",
                pairedRounds=rounds, evidence=dict(selected=selected, attempts=attempts))


class RepeatabilityTest(unittest.TestCase):
    def test_misses_cannot_turn_into_agreement_or_move_the_pairs(self):
        observed = [call(1), call(None), call(None), call(1), call(1), call(0), call(0), call(0)]
        result = group(observed, observed)
        self.assertEqual((result["compared"], result["both"], result["agree"]), (6, 2, 1))
        self.assertEqual(result["bothOverride"], 0)
        self.assertEqual(result["oneRoundOverrides"], 3)

    def test_reversal_with_more_samples_is_not_a_same_depth_reversal(self):
        observed = [call(1, 2, True), call(0, 2, True), call(1, 2), call(0, 2, True)]
        controls = [call(0, 3), call(1, 2), call(0, 2), call(None)]
        result = group(observed, controls)
        self.assertEqual(result["controlDisagreements"], 3)
        self.assertEqual((result["prunedWithControl"], result["prunedDisagreements"]), (2, 2))
        self.assertEqual((result["sameDepth"], result["sameDepthDisagreements"]), (1, 1))

    def test_real_stream_cannot_change_options_or_effective_random_source(self):
        path = Path(__file__).with_name("observations.jsonl.gz")
        rows = list(read(path))[:128]
        checked(rows, [1])
        rows[1]["options"].reverse()
        with self.assertRaisesRegex(ValueError, "candidate"):
            checked(rows, [1])
        rows[1]["options"].reverse()
        rows[16]["seed"] = rows[0]["seed"] + (1 << 48)
        with self.assertRaisesRegex(ValueError, "reuse"):
            checked(rows, [1])

    def test_same_seed_reversals_are_distinct_from_independent_pair_agreement(self):
        short = [call(1), call(1), call(0), call(None)]
        deep = [call(0, 6), call(1, 6), call(1, 6), call(1, 6)]
        result = sensitivity(short, deep)
        self.assertEqual(result["matched"], 3)
        self.assertEqual((result["overrideToBaseline"], result["baselineToOverride"]), (1, 1))
        self.assertEqual((result["one"]["agree"], result["one"]["both"]), (1, 1))
        self.assertEqual((result["six"]["agree"], result["six"]["both"]), (1, 2))

    def test_order_reverses_for_each_position_and_stream(self):
        for stream in range(8):
            for hits in (6, 10):
                orders = [[c for _, s, h, c in schedule(r) if s == stream and h == hits] for r in (1, 2)]
                self.assertEqual(sorted(orders[0]), list(range(8)))
                self.assertEqual(orders[0], orders[1][::-1])
