from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
import unittest

from cost import compare


class PairedCostTest(unittest.TestCase):
    rows = Path(__file__).with_name("cost.txt").read_text().splitlines()

    def test_stock_repeat_must_also_match_both_collector_conditions(self):
        with redirect_stdout(StringIO()):
            results = compare(self.rows[::-1])
        self.assertEqual(len(results), 24)
        self.assertEqual(results[0, 2][:2], (3, 4))
        for field in (6, 7, 8):
            changed = self.rows.copy()
            fields = changed[0].split()
            fields[field] = str(int(fields[field]) ^ (4 if field == 7 else 1))
            changed[0] = " ".join(fields)
            with self.assertRaisesRegex(ValueError, "changed decision"):
                compare(changed)

    def test_missing_duplicate_or_inactive_recording_cannot_bias_overhead(self):
        for rows in (self.rows[:-1], self.rows + self.rows[:1],
                     [line.replace("study COST 0 2 1 1", "study COST 0 2 1 0") for line in self.rows]):
            with self.assertRaises(ValueError):
                compare(rows)
