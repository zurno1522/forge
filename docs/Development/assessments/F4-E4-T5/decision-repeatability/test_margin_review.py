import unittest

from margin_review import BASE, RUNS, checked, read, review, stages


class MarginTest(unittest.TestCase):
    def test_first_round_and_mean_use_different_tie_breaks(self):
        self.assertEqual(stages([80] * 6), (False, False, False, False))
        self.assertEqual(stages([159] * 6), (False, True, True, True))
        self.assertEqual(stages([160] * 6), (True, True, True, True))

    def test_high_mean_with_three_wins_depends_on_loss_threshold(self):
        self.assertEqual(stages([200] * 3 + [20, 0, -20]), (True, True, True, True))
        self.assertEqual(stages([200] * 3 + [20, 0, -21]), (True, True, True, False))
        self.assertEqual(stages([200] * 3 + [21, 0, -21]), (True, True, True, True))

    def test_same_recommendation_does_not_prove_same_draw_or_stream(self):
        rows = list(read(BASE / "depth.jsonl.gz"))
        index = checked(rows, RUNS)
        records = list(read(BASE / "scores.jsonl"))
        self.assertEqual(sum(review(records, rows, index)[6].values()), 16)
        records[0]["scores"][1][0] += 1
        with self.assertRaisesRegex(ValueError, "first pair"):
            review(records, rows, index)
        records[0]["seed"] = records[2]["seed"]
        with self.assertRaisesRegex(ValueError, "wrong stream"):
            review(records, rows, index)
