import unittest

import search_work
from picker_cost import interval, measure
from test_picker_evidence import search, sample


def attempt(r, c, offset, duration, submissions=0):
    work = dict(startOffsetNanos=offset, loops=1, choices=submissions + 1, passes=1,
                submissions=submissions)
    return dict(sample(r, c, nanos=duration), work=work)


def staged(attempts):
    call = search(attempts)
    call["stages"].update(checks=1, lastCheckSite="PLAY_OUT", lastCheckNanos=10, lateByNanos=0)
    return call


def read(call):
    return measure(call, staged=True, evidence=True, work=True)


class SearchWorkTest(unittest.TestCase):
    def test_attempt_offsets_include_time_between_lines_and_separate_repeat_samples(self):
        call = staged([attempt(0, 0, 2, 10), attempt(0, 1, 17, 15, 1),
                       attempt(1, 0, 34, 10), attempt(1, 1, 45, 60, 2)])
        row = dict(seat=1, pickerCalls=[call])
        totals = dict(returned=1, rollouts=4, decidedByRollouts=1, **{"reason:kept-heuristic": 1})
        with self.assertRaisesRegex(ValueError, "turn interval"):
            interval(row, {}, totals, 8, 104, staged=True, evidence=True, work=True)
        calls = interval(row, {}, totals, 8, 105, staged=True, evidence=True, work=True)
        self.assertEqual(calls[0]["pairedRounds"], 2)
        work = search_work.summarize(calls)
        self.assertEqual(work["baseline"]["submissions"], 0)
        self.assertEqual(work["firstChallenger"]["submissions"], 1)
        self.assertEqual(work["repeat"]["passes"], 2)
        self.assertEqual(work["repeat"]["choices"], 4)
        self.assertEqual(work["repeat"]["pastLimitNanos"]["maximum"], 5)

    def test_first_challenger_crossing_the_deadline_is_distinct_from_failure_or_exact_fit(self):
        calls = []
        for end, scored in ((100, True), (101, True), (103, False), (99, False)):
            challenger = attempt(0, 1, 20, end - 20)
            challenger["scored"] = scored
            calls.append(read(staged([attempt(0, 0, 2, 10), challenger])))
        summary = search_work.summarize(calls)["firstChallenger"]
        self.assertEqual(summary["scored"], 2)
        self.assertEqual(summary["scoredPastLimit"], 1)
        self.assertEqual(summary["unscoredPastLimit"], 1)
        self.assertEqual(summary["pastLimitNanos"]["observed"], 2)
        self.assertEqual([call["comparison"] for call in calls],
                         ["PAIRED", "PAIRED", "NO_LIVE_PAIR", "NO_LIVE_PAIR"])

    def test_rejects_overlapping_samples_and_impossible_follow_up_work(self):
        for index, change in ((0, dict(passes=0, choices=0)), (1, dict(startOffsetNanos=11)),
                              (1, dict(choices=2, passes=2)), (1, dict(submissions=True)),
                              (1, dict(choices=7, submissions=6)), (1, dict(loops=0))):
            with self.subTest(index=index, change=change), self.assertRaises(ValueError):
                attempts = [attempt(0, 0, 2, 10), attempt(0, 1, 12, 9)]
                attempts[index]["work"].update(change)
                read(staged(attempts))
        with self.assertRaises(ValueError):
            measure(staged([attempt(0, 0, 2, 10), attempt(0, 1, 12, 9)]), staged=True, evidence=True)

    def test_late_check_before_first_choice_does_not_imply_a_simulated_pass(self):
        first = attempt(0, 0, 2, 10)
        first["scored"] = False
        first["work"].update(choices=0, passes=0)
        call = staged([first])
        call.update(budgetNanos=5, limitNanos=10, gate="TIME", firstStatus="ROLLOUT_LIMIT",
                    decided=False, reason="too-slow")
        call["evidence"]["selected"] = None
        call["stages"]["lateByNanos"] = 2
        summary = search_work.summarize([read(call)])["baseline"]
        self.assertEqual((summary["loops"], summary["choices"], summary["passes"]), (1, 0, 0))
        self.assertEqual(summary["scored"], 0)
