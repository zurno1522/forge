import csv
import unittest

from later_draws import HERE, SENSITIVE, counts, load, split_choices


class LaterDrawTest(unittest.TestCase):
    def test_first_six_draws_cannot_move_a_tied_later_mean(self):
        for score in (-100, 200):
            early, late = split_choices([score] * 6 + [80] * 44)
            self.assertEqual(early["six"], int(score > 80))
            self.assertEqual(late, 0)
        early, late = split_choices([159] + [-100] * 5 + [81] * 44)
        self.assertEqual((early["one"], early["meanOne"], early["six"], late), (0, 1, 0, 1))

    def test_archived_prefixes_do_not_double_count_or_reverse_switch_direction(self):
        trials = load(HERE / SENSITIVE.filename, SENSITIVE)
        with (HERE / "scores.csv").open(newline="") as source:
            reader = csv.reader(source)
            next(reader)
            result = counts(reader, trials)
        for hits in SENSITIVE.positions:
            for rule in ("one", "meanOne", "six"):
                self.assertEqual(sum(result[hits, rule, i, j] for i in (0, 1) for j in (0, 1)), 40)
        # 17 original one-round overrides on the six-hit board, versus 36 later.
        self.assertEqual(result[6, "one", 0, 1] - result[6, "one", 1, 0], 36 - 17)
