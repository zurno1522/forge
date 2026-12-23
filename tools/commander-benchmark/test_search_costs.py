import unittest

import search_costs
from picker_cost import measure
from rollout_stages import STAGES


def decision(check, first, turn, mode):
    times = dict.fromkeys(STAGES, 0)
    times["COPY"] = first
    call = measure(dict(
        mode=mode, requestedNanos=50, budgetNanos=50, limitNanos=100, buildNanos=1,
        firstNanos=first, firstStatus="SCORED", checkNanos=check,
        gate="TIME" if check + first > 100 else "ALLOWED",
        reason="too-slow" if check + first > 100 else "hold",
        rollouts=1 if check + first > 100 else 2, decided=check + first <= 100,
        stages=dict(nanos=times, startOffsetNanos=1, transitions=2, checks=0,
                    lastCheckSite=None, lastCheckNanos=None, previousGapNanos=None,
                    lateByNanos=None, interruptedStage=None)), staged=True)
    return dict(call, seat=1, turn=turn)


class SearchCostsTest(unittest.TestCase):
    def test_exact_limit_and_partial_games_do_not_distort_stage_costs(self):
        slots, games = [], []
        for key, verified, calls in (
                ("finished", True, [decision(100, 80, 24, "MAIN"), decision(60, 40, 25, "RESPOND")]),
                ("partial", False, [decision(101, 90, 25, "MAIN")]),
                ("zero", True, []), ("missing", False, None)):
            slots.append(dict(id=key, focalSeat=1, policies=["M"], arm="candidate"))
            progress = None if calls is None else dict(
                finalSearchVerified=verified, pickerTiming=dict(stagesByStatus={}, calls=calls))
            games.append(dict(id=key, status="NORMAL" if verified else "TIMEOUT", progress=progress))
        result = search_costs.compare(dict(planDigest="same", slots=slots), dict(planDigest="same", games=games), 25)
        self.assertEqual(result["withoutStageTiming"], {"missing": "TIMEOUT"})
        full = result["groups"]["candidate/verified"]
        self.assertEqual(full["games"], 2)
        self.assertEqual(full["byGame"][0]["stoppedFirstNanos"], 80)
        self.assertEqual(full["byWindowAndMode"]["before/MAIN"]["projected"]["stageNanos"]["COPY"], 80)
        self.assertEqual(full["byWindowAndMode"]["fromTurn/RESPOND"]["informed"]["firstNanos"], 40)
        partial = result["groups"]["candidate/partial"]
        self.assertEqual(partial["totals"]["elapsed"]["firstNanos"], 90)
        self.assertNotIn("elapsed", full["totals"])
