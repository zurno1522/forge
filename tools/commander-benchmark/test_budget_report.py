import unittest

from budget_report import compare, turn_costs
from schedule import build_schedule
from test_schedule import pod_plan


def search(turn, elapsed, limit, seat=1):
    return dict(turn=turn, seat=seat, mode="MAIN", checkNanos=elapsed, limitNanos=limit,
                gate="NOT_REACHED" if elapsed is None else "TIME")


class BudgetReportTest(unittest.TestCase):
    def test_deadline_excess_is_distinct_from_multiple_admissions_within_each_deadline(self):
        # A 2 ms turn with a late first operation, then a turn whose
        # individual checks fit, but together already exceed the allowance.
        games = {"a": [search(1, 2_000_001, 900_000),
                       search(2, 900_000, 900_000), search(2, 800_000, 900_000),
                       search(2, None, None), search(2, 400_000, 600_000),
                       search(3, 2_000_000, 2_000_000), search(3, 1, 1, seat=2)],
                 "b": [search(1, 500_000, 900_000), search(2, 500_000, 900_000)]}
        result = turn_costs(games, 2)
        self.assertEqual(result["turnsWithReturns"], 6)
        self.assertEqual(result["turnsOverBudget"], 2)
        self.assertEqual(result["turnsStillOverAfterClipping"], 1)
        self.assertEqual(result["gamesOverBudget"], 1)
        self.assertEqual(result["maxObservedSubtotalNanos"], 2_100_000)

    def test_same_projection_at_and_past_turn_balance_distinguishes_late_admission(self):
        # A previous decision used at least 1.4 ms of a 2 ms allowance.
        # The challenger costs are unknown. Only the admission projection can be tested.
        calls = []
        for turn, at, estimate in [(1, 350_000, 250_000), (2, 350_000, 250_001), (3, 600_001, 100_000)]:
            calls.extend([search(turn, 1_400_000, 900_000),
                          dict(search(turn, at, 900_000), gate="ALLOWED", firstNanos=estimate)])
        result = turn_costs({"one": calls}, 2)
        self.assertEqual(result["admittedChallengers"], {
            "total": 3, "alreadyPastTurnAllowance": 1,
            "projectionExceedsTurnAllowance": 1, "undetermined": 1})

    def test_entries_follow_deck_rotation_and_require_a_complete_control_block_only(self):
        plan = pod_plan()
        plan["blocks"].append(dict(seed=71, opponentOrder=3, candidateFirst=False))
        schedule = build_schedule(plan)
        entries = dict(zip(plan["decks"], [7, 9, 3, 11]))
        games = []
        for slot in schedule["slots"]:
            rows = [dict(seat=i, priorityCalls=entries[deck] + slot["rotation"])
                    for i, deck in enumerate(slot["seats"], 1)]
            complete = slot["id"] not in ("1/0/control", "0/1/candidate")
            progress = dict(finalSearchVerified=complete, lastSnapshot=dict(activity=rows[::-1]),
                            pickerTiming=dict(calls=[search(1, 3_000_000, 900_000, slot["focalSeat"])]
                                              if not complete else []))
            games.append(dict(id=slot["id"], status="NORMAL" if complete else "TIMEOUT", progress=progress))
        report = dict(planDigest=schedule["planDigest"], games=games)
        result = compare(plan, report, 2)
        self.assertEqual(result["completeControlBlocks"], [0])
        self.assertEqual(result["excluded"]["1/1/control"], "INCOMPLETE_CONTROL_ROTATION")
        for deck, n in entries.items():
            self.assertEqual(result["priorityCallsByDeck"][deck], {
                "total": n * 4 + 6, "median": n + 1.5, "gamesAboveFocal": 4 if n > 7 else 0})
        self.assertEqual(result["monteCarlo"]["games"], 7)
        self.assertEqual(result["monteCarlo"]["turnsOverBudget"], 0)
        games[0], games[1] = games[1], games[0]
        with self.assertRaisesRegex(ValueError, "schedule"):
            compare(plan, report, 2)
