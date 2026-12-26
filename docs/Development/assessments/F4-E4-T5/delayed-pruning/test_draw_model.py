from fractions import Fraction
from itertools import combinations, product
from math import prod
import unittest

from draw_model import agreement, company_probability, draw_counts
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
