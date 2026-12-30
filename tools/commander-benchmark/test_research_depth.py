import unittest

from picker_evidence import classify
from research_depth import depth


def search(rounds, selected, *, route="MAIN", pruned=(), reason="override"):
    attempts = [dict(round=r, candidate=c, scored=ok, nanos=5, work={})
                for r, entries in enumerate(rounds) for c, ok in enumerate(entries) if ok is not None]
    for i, attempt in enumerate(attempts):
        attempt["work"]["startOffsetNanos"] = 10 * (i + 1)
    call = dict(mode="MAIN" if route == "LAND" else route, disposition=dict(route=route),
                turn=1, rollouts=len(attempts), reason=reason, decided=selected is not None, firstStatus="SCORED",
                firstNanos=5, gate="ALLOWED", turnClock=dict(elapsedNanos=10 * len(attempts) + 10),
                evidence=dict(candidates=len(rounds[0]), selected=selected, pruned=list(pruned),
                              attempts=attempts, playCap=6, truncated=False))
    call["comparison"], call["pairedRounds"] = classify(call, work=True)
    return call


class DepthTest(unittest.TestCase):
    def test_later_land_winner_and_surviving_pair_outlast_full_field(self):
        call = search([[True] * 4, [True] * 4, [True, None, True, None]], 2, route="LAND", pruned=(1, 3))
        row = depth(call)
        self.assertEqual(row["route"], "LAND")
        self.assertEqual((row["fullRounds"], row["pairedRounds"]), (2, 3))
        self.assertEqual((row["firstTwoNanos"], row["firstSelectedComparisonNanos"],
                          row["firstFullRoundNanos"]), (25, 35, 45))

    def test_failed_second_option_leaves_no_first_pair_or_complete_round(self):
        row = depth(search([[True, False, True]], 2, route="END_STEP"))
        self.assertEqual(row["unscoredObserved"], 1)
        self.assertEqual(row["fullRounds"], 0)
        self.assertIsNone(row["firstTwoNanos"])
        self.assertIsNone(row["firstFullRoundNanos"])
        self.assertEqual(row["firstSelectedComparisonNanos"], 35)
        self.assertEqual(row["extensionMs"], 6000)

    def test_truncation_keeps_first_round_but_cannot_establish_final_depth(self):
        call = search([[True, True]] * 128, 0, reason="kept-heuristic")
        call["evidence"]["truncated"] = True
        call["rollouts"] += 1
        call["comparison"], call["pairedRounds"] = classify(call, work=True)
        row = depth(call)
        self.assertTrue(row["truncated"])
        self.assertEqual(row["firstFullRoundNanos"], 25)
        self.assertIsNone(row["fullRounds"])
        self.assertIsNone(row["pairedRounds"])
