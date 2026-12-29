import unittest

from turn_trial_report import coverage, screen


class TurnTrialTest(unittest.TestCase):
    def test_later_land_is_not_main_and_budget_skip_is_not_a_failed_rollout(self):
        def call(route, remaining, paired):
            return dict(mode="MAIN", limitNanos=remaining, disposition=dict(route=route), decided=paired,
                        evidence=dict(attempts=[dict(scored=True), dict(scored=paired)]),
                        comparison="PRUNED_PAIR" if paired else "FALLBACK", pairedRounds=2 if paired else None,
                        reason="override" if paired else "too-slow", gate="ALLOWED", rollouts=2,
                        turnClock=dict(remainingNanos=remaining, turnBudgetNanos=3000))
        counts = coverage([call("MAIN", 3000, True), call("LAND", 2000, True), call("MAIN", 500, False)],
                          dict(prioritySkips=dict(REACTIVE_BUDGET=2, MAIN_PAUSED=3, INELIGIBLE=10)))
        self.assertEqual(counts["fallbackGrants"], {"turnClipped": 1})
        self.assertEqual(counts["priorityEntries"], 18)
        self.assertEqual((counts["budgetSkips"], counts["pauseSkips"], counts["unscored"]), (2, 3, 1))
        self.assertEqual(counts["routes"]["MAIN"]["later"], dict(calls=1, paired=0))
        self.assertEqual((counts["paired"], counts["deeper"]), (2, 2))

    def test_immediate_win_and_fallback_with_a_full_grant_stay_out_of_paired_count(self):
        def call(reason, comparison, limit):
            return dict(mode="END_STEP", disposition=dict(route="END_STEP"), decided=reason == "wins",
                        evidence=dict(attempts=[dict(scored=reason == "wins")]), comparison=comparison,
                        pairedRounds=None, reason=reason, gate="NOT_REACHED", rollouts=1, limitNanos=limit,
                        turnClock=dict(remainingNanos=limit, turnBudgetNanos=5_000_000_000))
        summary = coverage([call("wins", "IMMEDIATE_WIN", 3_000_000_000),
                            call("too-slow", "FALLBACK", 3_000_000_000),
                            call("too-slow", "FALLBACK", 1_500_000_000)], dict(prioritySkips={}))
        self.assertEqual(summary["fallbackGrants"], dict(turnClipped=1, full=1))
        self.assertEqual((summary["decided"], summary["paired"], summary["deeper"]), (1, 0, 0))

    def test_same_deadline_can_be_full_or_clipped_depending_on_base_request(self):
        call = dict(mode="MAIN", disposition=dict(route="MAIN"), decided=False, comparison="FALLBACK",
                    reason="too-slow", gate="TIME", rollouts=1, pairedRounds=None, limitNanos=1_500_000_000,
                    evidence=dict(attempts=[dict(scored=True)]),
                    turnClock=dict(remainingNanos=1_500_000_000, turnBudgetNanos=4_000_000_000))
        self.assertEqual(coverage([call], dict(prioritySkips={}), 750)["fallbackGrants"], {"full": 1})
        self.assertEqual(coverage([call], dict(prioritySkips={}), 1500)["fallbackGrants"], {"turnClipped": 1})

    def test_more_pairs_cannot_hide_a_lost_assignment_lower_throughput_or_timeout(self):
        def game(turn, block, pairs, seconds):
            return dict(turnMs=turn, slot=f"{block}/{block}/candidate", processSeconds=seconds,
                        result=dict(status="NORMAL"), verified=True, workerTimeouts=0,
                        workerTimeoutMessages=0, truncatedCalls=0, excludedAttempts=0,
                        totals=dict(returns=10, paired=pairs, deeper=0, decided=pairs, budgetSkips=1,
                                    pauseSkips=0, unscored=0, routes=dict(MAIN=dict(later=dict(calls=10, paired=pairs)))))
        games = [game(t, b, n, seconds) for t, counts, seconds in
                 [(2000, (2, 2), 60), (3000, (1, 4), 60), (4000, (3, 3), 120), (5000, (2, 3), 75)]
                 for b, n in zip((1, 3), counts)]
        observed = screen(games)
        self.assertEqual([observed[t]["screen"] for t in ("3000", "4000", "5000")],
                         ["NO_GAIN", "NO_GAIN", "ADVANCE"])
        games[0]["result"]["status"] = "TIMEOUT"
        partial = screen(games)
        self.assertIsNone(partial["2000"]["pairedPerHour"])
        self.assertEqual(partial["5000"]["screen"], "INCONCLUSIVE")
        with self.assertRaisesRegex(ValueError, "missing"):
            screen(games[:-1])
