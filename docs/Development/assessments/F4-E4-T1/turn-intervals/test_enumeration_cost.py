from hashlib import sha256
from pathlib import Path
import unittest

from enumeration_cost import bind, review, summarize

EXAMPLES = Path(__file__).parent / "enumeration/examples"


class EnumerationTiming(unittest.TestCase):
    def test_real_priority_paths_and_search_do_not_confuse_pass_and_empty_list(self):
        for name, ordinary, skipped, abilities in [("single", 79, 2, 90), ("mixed", 77, 4, 84)]:
            with self.subTest(name=name):
                result = review(EXAMPLES / name)
                timing = result["enumeration"]
                counts = timing["counts"]
                self.assertEqual(counts["priority"], 83)
                self.assertEqual(counts["skippedSelection"], skipped)
                self.assertEqual(counts["MAIN"], ordinary)
                self.assertEqual(counts["OWN"], 2)
                self.assertEqual(counts["ownStackPass"], 2)
                self.assertEqual(counts["empty"], 54)
                self.assertEqual(counts["abilities"], abilities)
                self.assertEqual(sum(timing["siteNanos"].values()), sum(timing["gapNanos"].values()))
                self.assertEqual(sum(timing["controllerGapsNanos"].values()),
                                 result["waits"]["controllerNanos"]["other"])

    def setUp(self):
        self.edges = (b"CAPTURE 1 1 4 0 0\n1 0 0 enter priority 3\n1 1 5 enter land 3\n"
                      b"1 2 9 exit land 3\n1 3 100 exit priority 3\n")
        self.waits = (f"WAITS {sha256(self.edges).hexdigest()} 1 2\nP 1 0 3 2\n"
                      "E 7 20 21 22 35 RETURNED -1 -1 false 24 34 1\n"
                      "E 8 50 51 52 70 TIMED_OUT 72 80 false 53 77 2\n").encode()
        self.rows = [f"ENUM {sha256(self.waits).hexdigest()} 1 4", "P 1 0 3 4", "S 0 false",
                     "S 1 false", "MAIN 10 20 4 0", "S 1 true", "OWN 36 40 5 3",
                     "S 1 false", "MAIN 80 98 2 1"]

    def test_repeated_selections_around_two_workers_exclude_cancellation(self):
        timing = summarize(bind(self.edges, self.waits, self.rows))
        self.assertEqual(timing["gapNanos"], {"before": 10, "between": 4, "after": 18})
        self.assertEqual(timing["siteNanos"], {"MAIN": 28, "OWN": 4})
        self.assertEqual(timing["counts"]["noEnumeration"], 1)
        self.assertEqual(timing["counts"]["empty"], 1)
        self.assertEqual(timing["counts"]["skippedSelection"], 0)
        self.assertEqual(timing["counts"]["cards"], 11)

    def test_evaluation_land_cleanup_and_overlapping_list_builds_rejected(self):
        for i, line in [(4, "MAIN 3 7 4 0"), (4, "MAIN 10 23 4 0"), (6, "OWN 16 19 5 3"),
                        (8, "MAIN 71 73 2 1"), (8, "MAIN 81 101 2 1")]:
            with self.subTest(line=line), self.assertRaises(ValueError):
                bind(self.edges, self.waits, self.rows[:i] + [line] + self.rows[i+1:])

    def test_wrong_parent_misowned_or_incomplete_path_rejected(self):
        with self.assertRaisesRegex(ValueError, "foreign"):
            bind(self.edges, self.waits.replace(b"24 34", b"25 34"), self.rows)
        for i, line in [(1, "P 1 0 2 4"), (1, "P 1 1 3 4"), (3, "S 1 true"),
                        (4, "MAIN 10 20 0 1"), (5, "S 0 true"), (8, "UNKNOWN 80 98 2 1")]:
            with self.subTest(line=line), self.assertRaises(ValueError):
                bind(self.edges, self.waits, self.rows[:i] + [line] + self.rows[i+1:])
        for rows in [self.rows[:-1], self.rows + ["S 0 false"]]:
            with self.assertRaises(ValueError):
                bind(self.edges, self.waits, rows)
