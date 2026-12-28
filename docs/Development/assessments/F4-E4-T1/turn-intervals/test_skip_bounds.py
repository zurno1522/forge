import unittest

from skip_bounds import bounds


class SkipBounds(unittest.TestCase):
    def setUp(self):
        self.calls = [dict(turn=t, seat=s, nanos=n) for t, s, n in
                      [(1, 1, 100), (1, 1, 2), (1, 1, 20), (2, 1, 1), (1, 2, 300)]]
        self.counts = {(1, 1): {"INELIGIBLE": 2, "EMPTY": 1},
                       (2, 1): {"INELIGIBLE": 1}, (1, 2): {"EMPTY": 1}, (2, 2): {}}

    def test_mixed_reasons_bound_only_their_own_seat_and_turn(self):
        result = bounds(self.calls, self.counts)
        self.assertEqual(result["totalNanos"], 423)
        self.assertEqual(result["mixedNanos"], 122)
        self.assertEqual(result["reasons"]["INELIGIBLE"], dict(calls=3, minimumNanos=23, maximumNanos=121))
        self.assertEqual(result["reasons"]["EMPTY"], dict(calls=2, minimumNanos=302, maximumNanos=400))
        self.assertEqual(bounds(self.calls[::-1], self.counts), result)

    def test_preserving_grand_total_cannot_mask_a_counter_moved_to_another_seat(self):
        self.counts[1, 1].pop("EMPTY")
        self.counts[1, 2]["EMPTY"] += 1
        with self.assertRaisesRegex(ValueError, "skip count"):
            bounds(self.calls, self.counts)

    def test_missing_seat_cannot_drop_calls(self):
        del self.counts[2, 1]
        with self.assertRaisesRegex(ValueError, "without a seat"):
            bounds(self.calls, self.counts)
