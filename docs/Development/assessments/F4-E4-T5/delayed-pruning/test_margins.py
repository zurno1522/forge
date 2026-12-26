import csv
import unittest

from margins import HERE, SENSITIVE, assess, budget, load, reconcile, trace_rows


class MarginTest(unittest.TestCase):
    def test_bonus_tie_and_both_edges_of_the_close_band(self):
        self.assertEqual(assess([80] * 20).choice, 0)
        for difference, choice in ((55, 0), (105, 1)):
            observed = assess([difference] * 20)
            self.assertEqual((observed.group, observed.choice), ("close", choice))
            self.assertEqual(budget(observed, "screen"), 50)

    def test_a_lead_with_different_variance_changes_the_work_decision(self):
        steady = assess([120] * 20)
        noisy = assess([40, 200] * 10)
        self.assertEqual((steady.choice, steady.gap), (noisy.choice, noisy.gap))
        self.assertEqual(budget(steady, "screen"), 20)
        self.assertEqual(budget(noisy, "screen"), 50)

    def test_a_clear_mean_lead_can_fail_the_majority_test(self):
        # Tied win count. A loss beyond the deadband defeats never-worse.
        vetoed = assess([-21, 521] * 10)
        exception = assess([-20, 520] * 10)
        self.assertEqual((vetoed.choice, vetoed.veto, vetoed.group), (0, True, "uncertain"))
        self.assertEqual((exception.choice, exception.veto, exception.group), (1, False, "separated"))

    def test_changed_order_breaks_a_matched_prefix_even_with_equal_means(self):
        trials = load(HERE / SENSITIVE.filename, SENSITIVE)
        with (HERE / "scores.csv").open(newline="") as source:
            rows = list(csv.reader(source))[1:]
        reconcile(rows, trials)
        row = next(r for r in rows if r[3] == "20" and len(set(r[5].split())) > 1)
        scores = row[5].split()
        row[5] = " ".join(scores[1:] + scores[:1])
        with self.assertRaisesRegex(ValueError, "prefix"):
            reconcile(rows, trials)

    def test_trace_checks_truncated_java_means_including_negative_values(self):
        lines = ["[flatmc MAIN] Rumbling Baloth: n=2 mean=-1 values=[-2, -1]",
                 "[flatmc MAIN] Look at the top six cards: n=2 mean=4 values=[-6, 16]"]
        with self.assertRaisesRegex(ValueError, "Incomplete probe"):
            list(trace_rows(lines[:1], {}))
        with self.assertRaisesRegex(ValueError, "mean mismatch"):
            list(trace_rows(lines, {}))

    def test_trace_with_unfinished_search_cannot_pass(self):
        lines = ["[flatmc MAIN] Rumbling Baloth: n=2 mean=125 values=[125, 125]",
                 "Total tests run: 1, Passes: 1, Failures: 0, Skips: 0"]
        with self.assertRaisesRegex(ValueError, "Incomplete probe"):
            list(trace_rows(lines, {}))
