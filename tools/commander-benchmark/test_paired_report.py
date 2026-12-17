import math
import unittest

from paired_report import compare, paired_interval
from schedule import build_schedule
from test_schedule import pod_plan


class PairedReportTest(unittest.TestCase):
    def score(self, patterns):
        plan = pod_plan()
        plan["blocks"] = [dict(plan["blocks"][0], seed=i, candidateFirst=bool(i % 2))
                          for i in range(len(patterns))]
        schedule = build_schedule(plan)
        rows = []
        for slot in reversed(schedule["slots"]):
            h, m = patterns[slot["block"]]
            result = (h if slot["arm"] == "control" else m)[slot["rotation"]]
            if result == "?":
                continue
            seat = slot["focalSeat"]
            winner = {"W": seat, "L": seat % 4 + 1, "D": None, "T": None}[result]
            rows.append(dict(id=slot["id"], startingSeat=1, winnerSeat=winner,
                             status="TIMEOUT" if result == "T" else "NORMAL",
                             outcome="WIN" if winner else "DRAW" if result == "D" else None))
        return compare(plan, dict(version="COMMANDER_DISPOSITIONS_V1",
                                  planDigest=schedule["planDigest"], attempts=rows), .05)

    def test_missing_pairs_keep_both_extremes_and_draws_score_zero(self):
        mixed = self.score([("WLL?", "WWDT"), ("DDDD", "WWLL"), ("????", "????")])
        self.assertEqual(mixed["blockEndpoints"], [(0, .5), (.5, .5), (-1, 1)])
        self.assertEqual(mixed["completeBlocks"], 1)
        self.assertEqual(mixed["baseline"]["assignedWinDifference"], [-.5 / 3, 2 / 3])
        unknown = self.score([("????", "TTTT")])
        self.assertEqual(unknown["mixtureInterval"], [-1, 1])
        self.assertEqual(unknown["endpointSampleSD"], [None, None])

    def test_identical_arm_totals_distinguish_paired_and_opposing_outcomes(self):
        same = self.score([("WWWW", "WWWW"), ("LLLL", "LLLL")] * 64)
        opposite = self.score([("WWWW", "LLLL"), ("LLLL", "WWWW")] * 64)
        self.assertEqual(same["baseline"], opposite["baseline"])
        self.assertEqual(same["endpointSampleSD"], [0, 0])
        self.assertGreater(same["mixtureInterval"][1], 0)
        self.assertLess(same["mixtureInterval"][1], opposite["mixtureInterval"][1])

    def test_exact_coverage_when_four_rotations_always_move_together(self):
        # Enumerate every possible count of +1 blocks. Treating games as
        # independent would undercover for this perfectly correlated design.
        n = 64
        intervals = []
        for k in range(n + 1):
            xs = [1] * k + [-1] * (n - k)
            intervals.append(paired_interval(xs, xs, .05))
        for p in (.001, .02, .1, .5, .8, .999):
            missed = sum(math.comb(n, k) * p**k * (1-p)**(n-k)
                         for k, (a, b) in enumerate(intervals) if not a <= 2*p-1 <= b)
            self.assertLessEqual(missed, .05)

    def test_large_schedule_stays_finite_and_censoring_cannot_narrow_interval(self):
        full = [0, .25, -.25, .5] * 500
        a, b = paired_interval(full, full, .05)
        c, d = paired_interval(full, [1] * 2000, .05)
        self.assertEqual(c, a)
        self.assertEqual(d, 1)
        self.assertTrue(0 < a < .125 < b < .25)
        self.assertEqual(paired_interval([-1] * 2000, [-1] * 2000, .05)[0], -1)
