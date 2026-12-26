from fractions import Fraction
from itertools import combinations, product
from math import prod
import unittest

from draw_model import BONUSES, agreement, company_probability, draw_counts
from margins import assess


class DrawModelTest(unittest.TestCase):
    def test_counts_match_dealing_all_six_card_subsets_and_capping_at_two(self):
        for hits in (5, 6):
            counts = [0, 0, 0]
            deck = [1] * hits + [0] * (32 - hits)
            for draw in combinations(deck, 6):
                counts[min(2, sum(draw))] += 1
            self.assertEqual(draw_counts(hits), tuple(counts))

    def test_probability_matches_ordered_rounds_including_majority_vetoes(self):
        # Two-hit + miss has a positive adjusted mean, but only one win in two.
        self.assertTrue(assess([446 - 125, -6 - 125]).veto)
        for hits in (5, 6):
            weights = draw_counts(hits)
            for rounds in (2, 3, 6):
                totals = [0, 0]
                for sequence in product(range(3), repeat=rounds):
                    outcome = assess([(-6, 220, 446)[i] - 125 for i in sequence])
                    totals[outcome.choice] += prod(weights[i] for i in sequence)
                p = company_probability(hits, rounds)
                self.assertEqual(p, Fraction(totals[1], sum(totals)))
                matches = sum(count ** 2 for count in totals)
                self.assertEqual(agreement(p), Fraction(matches, sum(totals) ** 2))

    def test_bonus_changes_the_mean_threshold_without_changing_the_draws(self):
        for hits in (5, 6):
            weights = draw_counts(hits)
            for bonus in BONUSES:
                favorable = 0
                for sequence in product(range(3), repeat=5):
                    values = [(-6, 220, 446)[i] for i in sequence]
                    # Every hit beats the deadband for all four settings.
                    choose = sum(values) > 5 * (125 + bonus) and sequence.count(0) < 3
                    result = assess([value - 125 for value in values], bonus=bonus)
                    self.assertEqual(result.choice, int(choose))
                    if choose:
                        favorable += prod(weights[i] for i in sequence)
                self.assertEqual(company_probability(hits, 5, bonus=bonus),
                                 Fraction(favorable, sum(weights) ** 5))

    def test_model_rejects_bonuses_that_could_change_the_pairwise_wins(self):
        with self.assertRaisesRegex(ValueError, "Outside"):
            company_probability(6, 20, bonus=400)

    def test_exact_mean_tie_stays_with_the_heuristic(self):
        # At 226 rounds, 15 more misses than doubles exactly cancel 15 points per round.
        # Compare a direct enumeration of score counts, including the ties, with the recurrence.
        from math import comb
        empty, single, double = draw_counts(5)
        favorable = 0
        for misses in range(113):
            for doubles in range(227 - misses):
                singles = 226 - misses - doubles
                if -6 * misses + 220 * singles + 446 * doubles > 226 * 205:
                    ways = comb(226, misses) * comb(226 - misses, doubles)
                    favorable += ways * empty ** misses * single ** singles * double ** doubles
        self.assertEqual(company_probability(5, 226), Fraction(favorable, (empty + single + double) ** 226))
