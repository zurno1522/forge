from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from check import compare, intervals, Marker, read_calls


class AdvanceMatchingTest(unittest.TestCase):
    def setUp(self):
        self.expected = [(8, "open", 100), (8, "close", 120)]
        self.a = Marker(1000, 1002, "open", 100, 8)
        self.b = Marker(1020, 1021, "close", 120, 8)

    def test_filters_by_caller_and_strict_clock_bounds_regardless_of_buffer_order(self):
        samples = [(1002, 8, 1), (1003, 9, 1), (1010, 8, 0), (1020, 8, 1)]
        self.assertEqual(intervals(self.expected, [self.b, self.a], samples, False), ([20], 1))

    def test_missing_or_ambiguous_marks_cannot_be_matched_by_proximity(self):
        for marks in ([self.a], [self.a, self.a, self.b],
                      [self.a, self.b._replace(offset=121)], [self.a, self.b._replace(thread=9)],
                      [self.a, self.b._replace(begin=1030, end=1032)]):
            with self.subTest(marks=marks), self.assertRaises(ValueError):
                intervals(self.expected, marks, [], False)

    def test_lost_events_or_an_incomplete_stack_do_not_count_as_zero_cost(self):
        for samples, loss in (([], True), ([(1004, 8, 1)], False)):
            with self.assertRaises(ValueError):
                intervals(self.expected, [self.a, self.b], samples, loss)

    def test_an_exception_leaving_only_an_open_boundary_is_not_a_complete_advance(self):
        with self.assertRaises(ValueError):
            intervals(self.expected[:1], [self.a], [], False)

    def test_matching_choices_cannot_mask_a_score_change(self):
        rows = Path(__file__).with_name("samples.txt").read_text().splitlines()
        fields = rows[2].split()
        fields[6] = str(int(fields[6]) + 1)
        rows[2] = " ".join(fields)
        with TemporaryDirectory() as directory:
            path = Path(directory) / "samples.txt"
            path.write_text("\n".join(rows))
            with self.assertRaisesRegex(ValueError, "score, choice or work"):
                read_calls(path)

    def test_recording_comparison_uses_adjacent_control_with_same_seed_and_markers_off(self):
        charges = {(block, seed, "RESPOND", marker): ((ms * 1_000_000,), 0)
                   for block, seed, marker, ms in [(0, 1, 0, 500), (1, 1, 0, 250), (2, 1, 0, 300),
                                                   (3, 1, 0, 200), (2, 1, 1, 460), (3, 0, 0, 100)]}
        self.assertEqual(compare(charges, "RESPOND", True, 0), ([-250, 100], [-50, 50], 1))

    def test_combined_overhead_compares_against_both_disabled(self):
        charges = {(block, 0, "MAIN", marker): ((ms * 1_000_000,), 0)
                   for block, marker, ms in [(0, 0, 400), (0, 1, 600), (1, 0, 510), (1, 1, 500)]}
        self.assertEqual(compare(charges, "MAIN", True, 1, combined=True), ([100], [25], 1))

    def test_mirror_rejects_order_errors_and_drift_even_when_consistent_within_one_vm(self):
        original = Path(__file__).with_name("samples.txt")
        signatures = {}
        read_calls(original, signatures=signatures)
        with self.assertRaisesRegex(ValueError, "unmatched condition"):
            read_calls(original, mirror=True)
        lines = original.read_text().splitlines()
        blocks = [lines[i:i + 24] for i in range(0, len(lines), 24)]
        with TemporaryDirectory() as directory:
            path = Path(directory) / "samples.txt"
            rows = [line.replace(" 1157 ", " 1158 ") for i in range(8) for line in blocks[i ^ 1]]
            path.write_text("\n".join(rows))
            read_calls(path, mirror=True)
            with self.assertRaisesRegex(ValueError, "score, choice or work"):
                read_calls(path, mirror=True, signatures=signatures)
