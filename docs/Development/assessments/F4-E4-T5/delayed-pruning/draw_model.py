"""Exact draw model for the two ST5d.2d.5 fixtures. No live policies or game-state inputs."""
from fractions import Fraction
from math import comb

from compare import SENSITIVE
from margins import BONUS

BALOTH = 125
MISS = -6
PER_HIT = 226
DRAW_COUNT = comb(32, 6)
BONUSES = (0, 40, BONUS, 120)
CAPS = (20, 50, 100, 200, 500, 1000)


def draw_counts(hits):
    """Numbers of six-card subsets producing zero, one or two creatures."""
    empty = comb(32 - hits, 6)
    single = hits * comb(32 - hits, 5)
    return empty, single, DRAW_COUNT - empty - single


def company_probability(hits, rounds, *, bonus=BONUS):
    """Sum exact multinomial weights over all combinations that pass both picker gates."""
    if bonus not in BONUSES or hits not in SENSITIVE.positions or not 2 <= rounds <= max(CAPS):
        raise ValueError("Outside the two-option study")
    empty, single, double = draw_counts(hits)
    # A miss loses, every other draw wins outside the deadband. With no losses
    # all rounds win, so the never-worse exception cannot change this majority.
    favorable = 0
    one_gap = MISS + PER_HIT - BALOTH - bonus
    for misses in range((rounds - 1) // 2 + 1):
        wins = rounds - misses
        # The adjusted score sum must be strictly positive:
        # rounds * one_gap + PER_HIT * (doubles - misses) > 0.
        minimum = max(0, misses - (rounds * one_gap - 1) // PER_HIT)
        if minimum > wins:
            continue
        allowed = (single + double) ** wins
        # Subtract binomial terms below the threshold by recurrence. This keeps
        # even a thousand rounds in integer arithmetic until the final ratio.
        term = single ** wins
        for k in range(minimum):
            allowed -= term
            term = term * (wins - k) * double // ((k + 1) * single)
        favorable += comb(rounds, misses) * empty ** misses * allowed
    return Fraction(favorable, DRAW_COUNT ** rounds)


def agreement(p):
    return p * p + (1 - p) ** 2


def percent(p):
    if p < 1 and f"{float(p):.3%}" == "100.000%":
        return ">99.999%"
    return f"{float(p):.3%}"


if __name__ == "__main__":
    for hits in SENSITIVE.positions:
        counts = draw_counts(hits)
        expected = MISS + PER_HIT * Fraction(counts[1] + 2 * counts[2], DRAW_COUNT)
        print(hits, "hits, draw counts", counts,
              f"raw gap {float(expected - BALOTH):+.3f}, adjusted {float(expected - BALOTH - BONUS):+.3f}")
        print("rounds rollouts company agreement")
        for rounds in CAPS:
            p = company_probability(hits, rounds)
            print(rounds, 2 * rounds, percent(p), percent(agreement(p)))
