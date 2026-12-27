from pathlib import Path
import unittest

from draws import review


class DrawReview(unittest.TestCase):
    def setUp(self):
        self.lines = Path(__file__).with_name("draws.txt").read_text().splitlines()
        self.ref = Path(__file__).with_name("declarations.txt").read_text().splitlines()

    def test_attribute_only_additional_calls_in_matched_replays(self):
        flips, extra = review(reversed(self.lines), self.ref)
        self.assertEqual(flips, {"false": 3, "true": 3})
        self.assertEqual(sum(extra.values()), 72)
        self.assertTrue(all("ComputerUtilCombat.lifeInDanger" in site for site in extra))

    def test_truncated_stacks_cannot_account_for_full_count(self):
        self.lines[0] = self.lines[0].rsplit(" | ", 1)[0]
        with self.assertRaisesRegex(ValueError, "incomplete draw attribution"):
            review(self.lines, self.ref)

    def test_reject_mismatched_next_draw_and_defender_ids(self):
        for index, message in [(5, "unexpected replay"), (8, "changed defender identities")]:
            head, stacks = self.lines[0].split(" | ", 1)
            fields = head.split()
            fields[index] = str(int(fields[index]) + 1)
            with self.assertRaisesRegex(ValueError, message):
                review([" ".join(fields) + " | " + stacks] + self.lines[1:], self.ref)
