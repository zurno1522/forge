import unittest

from picker_cost import measure, summarize_calls


class PickerCostTest(unittest.TestCase):
    def test_exact_fit_can_stop_for_memory_and_early_exits_have_no_projection(self):
        call = dict(mode="RESPOND", requestedNanos=500, budgetNanos=450, limitNanos=900,
                    buildNanos=50, firstNanos=400, firstStatus="NO_SCORE", checkNanos=500,
                    gate="MEMORY", reason="too-slow", rollouts=1, decided=False)
        memory = measure(call)
        self.assertEqual(memory["marginNanos"], 0)
        admitted = measure(dict(call, gate="ALLOWED", reason="heuristic-unsimulatable", rollouts=2))
        self.assertEqual(admitted["marginNanos"], 0)
        early = measure(dict(call, budgetNanos=None, limitNanos=None, firstNanos=None, firstStatus=None,
                             checkNanos=None, gate="NOT_REACHED", reason="single-candidate", rollouts=0))
        self.assertIsNone(early["marginNanos"])
        costs = summarize_calls([memory, admitted, early])
        self.assertEqual(costs["durations"]["projectedNanos"]["observed"], 2)
        self.assertEqual(costs["durations"]["buildNanos"]["observed"], 3)
        self.assertEqual(costs["gates"], {"MEMORY": 1, "ALLOWED": 1, "NOT_REACHED": 1})
        with self.assertRaisesRegex(ValueError, "projection"):
            measure(dict(call, gate="TIME"))

    def test_stage_clocks_and_deadline_gaps_must_fit_the_original_attempt(self):
        from rollout_stages import STAGES

        nanos = dict.fromkeys(STAGES, 0)
        nanos.update(COPY=350, SHUFFLE=20, APPLY=50, FOLLOW_UP=500)
        stages = dict(nanos=nanos, startOffsetNanos=60, transitions=7, checks=2, lastCheckSite="PLAY_OUT",
                      lastCheckNanos=915, previousGapNanos=400, lateByNanos=75, interruptedStage=None)
        call = dict(mode="MAIN", requestedNanos=450, budgetNanos=450, limitNanos=900,
                    buildNanos=50, firstNanos=920, firstStatus="ROLLOUT_LIMIT", checkNanos=981,
                    gate="TIME", reason="too-slow", rollouts=1, decided=False, stages=stages)
        self.assertEqual(measure(call, staged=True)["remainingNanos"], -81)
        for change in ({"nanos": dict(nanos, APPLY=51)}, {"checks": 1}, {"lateByNanos": 74},
                       {"previousGapNanos": 74}, {"previousGapNanos": 510}, {"lastCheckSite": "RESPONSE"},
                       {"startOffsetNanos": 62}, {"interruptedStage": "COPY"}):
            with self.subTest(change=change), self.assertRaises(ValueError):
                measure(dict(call, stages=dict(stages, **change)), staged=True)
        with self.assertRaisesRegex(ValueError, "deadline"):
            measure(dict(call, firstStatus="SCORED"), staged=True)
