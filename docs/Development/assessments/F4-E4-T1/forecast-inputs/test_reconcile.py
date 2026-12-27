from pathlib import Path
import unittest

from reconcile import reconcile


class WorkerComparisonTest(unittest.TestCase):
    lines = Path(__file__).with_name("worker-windows.txt").read_bytes().splitlines()

    def test_native_windows_are_matched_by_game_and_require_both_completions(self):
        result = reconcile(reversed(self.lines))
        self.assertEqual({key: value[:3] for key, value in result.items()},
                         {"MAIN": (3, 2, 0), "COPY": (3, 2, 0)})
        for bad in (self.lines[1:], self.lines[:-1], self.lines * 2,
                    [line.replace(b"RETURNED RETURNED", b"RETURNED EXPIRED") for line in self.lines]):
            with self.assertRaises(ValueError):
                reconcile(bad)

    def test_outer_window_cannot_omit_a_visit_or_exceed_worker_lifetime(self):
        for observation in (b"2 2 0 41228953", b"3 2 0 1", b"3 2 0 1000000000"):
            changed = [b"FORECAST_WINDOW MAIN " + observation if line.startswith(b"FORECAST_WINDOW MAIN ")
                       else line for line in self.lines]
            with self.assertRaises(ValueError):
                reconcile(changed)
