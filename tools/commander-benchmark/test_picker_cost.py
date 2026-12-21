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
