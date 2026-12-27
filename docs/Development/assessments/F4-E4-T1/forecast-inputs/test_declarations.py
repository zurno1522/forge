from pathlib import Path
import unittest

from declarations import compare


class DeclarationReview(unittest.TestCase):
    def setUp(self):
        self.lines = Path(__file__).with_name("declarations.txt").read_text().splitlines()

    def test_duplicate_cannot_replace_missing_seed(self):
        with self.assertRaisesRegex(ValueError, "missing"):
            compare(self.lines[:-1])
        with self.assertRaisesRegex(ValueError, "repeated"):
            compare(self.lines[:-1] + self.lines[:1])

    def test_payment_and_target_must_match_each_condition(self):
        for field, replacement in [(5, "OLD"), (6, "0")]:
            with self.subTest(field=field):
                lines = self.lines.copy()
                i = next(i for i, line in enumerate(lines) if line.startswith("DECLARATION bypass 0 PAID true "))
                fields = lines[i].split()
                fields[field] = replacement
                lines[i] = " ".join(fields)
                with self.assertRaisesRegex(ValueError, "wrong attack or payment"):
                    compare(lines)

    def test_random_drift_rejected_even_when_target_and_payment_match(self):
        times, drift = compare(self.lines)
        self.assertEqual(len(times), 288)
        self.assertEqual(len(drift), 72)
        fields = self.lines[-1].split()
        fields[7] = str(int(fields[7]) + 1)
        with self.assertRaisesRegex(ValueError, "random stream"):
            compare([" ".join(fields)] + self.lines[:-1])
