import unittest

from study_low_wins import block_distribution


class LowWinStudyTest(unittest.TestCase):
    def test_partial_sharing_preserves_gain_but_changes_variance(self):
        # Half the blocks reuse one true pair. The other half average four independent pairs.
        for shared in (0, .5, 1):
            dist = block_distribution(.10, .05, .05, shared, 0, 0, 0)
            self.assertTrue(all(a == b for a, b in dist))
            self.assertAlmostEqual(sum(a * p for (a, b), p in dist.items()), .05)
            variance = sum((a - .05)**2 * p for (a, b), p in dist.items())
            self.assertAlmostEqual(variance, (.15 - .05**2) * (shared + (1 - shared) / 4))

    def test_shared_wins_are_still_masked_independently_by_game(self):
        dist = block_distribution(0, 1, 0, 1, 0, .20, .375)
        # Lose 20% and then 37.5% of the remainder. Each win independently has 50% exposure.
        self.assertEqual(dist, {(i / 4, 1): n / 16 for i, n in enumerate((1, 4, 6, 4, 1))})
        self.assertEqual(block_distribution(.10, .05, .05, .5, 1, 1, 0), {(-1, 1): 1})

    def test_hidden_wins_widen_endpoints_only_on_candidate_wins(self):
        dist = block_distribution(.10, .05, .05, .5, .02, .05, .10)
        low = sum(a * p for (a, b), p in dist.items())
        high = sum(b * p for (a, b), p in dist.items())
        self.assertAlmostEqual(low, .15 * .95 * .90 - (.10 * .98 + .02))
        self.assertAlmostEqual(high, .15 + .85 * .05 - .10 * .98)
        with self.assertRaises(ValueError):
            block_distribution(.10, .05, .12, 0, 0, 0, 0)
