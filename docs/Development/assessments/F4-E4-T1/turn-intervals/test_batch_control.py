import unittest

from batch_control import batch


class BatchControlTest(unittest.TestCase):
    def test_balanced_order_cancels_first_call_cost_but_reveals_one_sided_delay(self):
        rows = {(2, seed, order): dict(wall=(90 + seed + 8 * order) * 1_000_000)
                for seed in range(12) for order in (0, 1)}
        for suffix in "AB":
            self.assertEqual(batch(rows, suffix, 2, "wall"),
                             dict(controlMs=0, injectedMs=3, resolved=True))
        # One 18 ms stall is enough to reach the 1.5 ms batch tolerance.
        rows[2, 0, 1]["wall"] += 18_000_000
        self.assertEqual(batch(rows, "A", 2, "wall"),
                         dict(controlMs=1.5, injectedMs=4.5, resolved=False))
        self.assertEqual(batch(rows, "B", 2, "wall"),
                         dict(controlMs=-1.5, injectedMs=1.5, resolved=False))
