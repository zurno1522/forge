from hashlib import sha256
import unittest

from controller_cpu import partition


class ControllerCpu(unittest.TestCase):
    def setUp(self):
        self.edges = (b"CAPTURE 5 7 10 1 0\n"
                      b"1 0 5 start - 0\n1 1 10 phase MAIN1 0\n1 2 20 enter priority 2\n"
                      b"1 3 30 enter land 2\n1 4 80 exit land 2\n1 5 100 exit priority 2\n"
                      b"1 6 110 end - 0\n2 0 110 start - 0\n2 1 120 phase UNTAP 0\n2 2 125 end - 0\n")
        self.cost = b"active 90 140\n"
        self.samples = [f"CPU {sha256(self.edges).hexdigest()} {sha256(self.cost).hexdigest()} 10 100 5 7",
                        "1 0 15", "1 1 20", "1 2 25", "1 3 32", "1 4 42", "1 5 65", "1 6 70",
                        "2 0 75", "2 1 75", "2 2 90"]
        self.turns = [dict(turn=1, calls=[0, 1, 0, 0]), dict(turn=2, calls=[0, 0, 0, 0])]

    def test_cpu_uses_its_own_boundaries_and_counts_nested_land_once(self):
        actual = partition(self.edges, self.cost, self.samples, self.turns)
        self.assertEqual(actual["activityNanos"], dict(priority=40, residual=30, outsideTurns=20))
        self.assertEqual(actual["landWithinPriorityNanos"], 10)
        self.assertEqual(actual["compilerEndMs"] - actual["compilerStartMs"], 2)

    def test_invalid_clock_sequence_or_wrong_turn_cannot_hide_behind_correct_totals(self):
        for index, change in [(4, "1 3 24"), (5, "1 5 42"), (8, "2 0 69"), (8, "1 0 75"), (10, "2 2 101")]:
            samples = self.samples.copy()
            samples[index] = change
            with self.subTest(change=change), self.assertRaisesRegex(ValueError, "boundary"):
                partition(self.edges, self.cost, samples, self.turns)
        with self.assertRaisesRegex(ValueError, "missing"):
            partition(self.edges, self.cost, self.samples[:-1], self.turns)

    def test_reject_swapped_cost_or_edges_and_inconsistent_cpu_or_compiler_clock(self):
        for edges, cost in [(self.edges, b"active 91 140\n"), (self.edges.replace(b"MAIN1", b"MAIN2"), self.cost)]:
            with self.assertRaisesRegex(ValueError, "foreign"):
                partition(edges, cost, self.samples, self.turns)
        for clocks in ["10 99 5 7", "10 100 7 5"]:
            samples = self.samples.copy()
            samples[0] = samples[0].replace("10 100 5 7", clocks)
            with self.assertRaisesRegex(ValueError, "outer"):
                partition(self.edges, self.cost, samples, self.turns)
