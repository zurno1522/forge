from copy import deepcopy
import json
import tempfile
import unittest
from pathlib import Path

from progress_report import read_progress
from turn_clock import check_profile
from test_picker_evidence import sample, search


def attempt(remaining, elapsed=15):
    call = search([sample(0, 0)], None, "too-slow")
    call.update(gate="TIME", budgetNanos=10, limitNanos=min(20, remaining),
                turnClock=dict(turnBudgetNanos=30, remainingNanos=remaining,
                               elapsedNanos=elapsed, chargedNanos=elapsed))
    call["evidence"]["attempts"][0]["work"] = dict(
        startOffsetNanos=2, loops=0, choices=0, passes=0, submissions=0)
    return call


def snapshots():
    rows = []
    for i, (turn, calls) in enumerate(((1, []), (2, [attempt(30), attempt(15, 18)]), (0, [attempt(30)]))):
        activity = []
        for seat in range(1, 5):
            observed = deepcopy(calls) if seat <= 2 else []
            n = (0, 2, 3)[i] if observed else 0
            search_counts = dict(started=n, returned=n, rollouts=n, decidedByRollouts=0,
                                 returnedReasons={"too-slow": n} if n else {})
            result = dict(route="LAND", selection="SAME_ABILITY", play="SUCCEEDED")
            activity.append(dict(seat=seat, priorityCalls=n, search=search_counts, pickerCalls=observed,
                                 availability=dict(prioritySkips={}, attackSkips={}, returns=[result] * len(observed))))
        rows.append(dict(version="COMMANDER_PROGRESS_V7", clockPolicy="bounded", planDigest="plan", id="slot",
                         kind="TURN_BEGAN" if turn else "MATCH_END", turn=turn, seat=turn,
                         elapsedNanos=100 * (i + 1), priorWriteNanos=0, activity=activity))
    return rows


def timing_report(rows):
    with tempfile.TemporaryDirectory() as temp:
        path = Path(temp) / "progress.jsonl"
        path.write_text("".join(json.dumps(row) + "\n" for row in rows))
        slot = dict(id="slot", policies=["M", "M", "H", "H"])
        return read_progress(path, "plan", slot, 1)["pickerTiming"]


class TurnClockTest(unittest.TestCase):
    def read(self, rows):
        return timing_report(rows)["turnClock"]

    def test_profile_applies_end_step_multiplier_only_after_turn_clipping(self):
        profile = dict(FLAT_MC_TURN_BUDGET_MS="2000", FLAT_MC_DECISION_BUDGET_MS="450")
        call = dict(mode="END_STEP", requestedNanos=600_000_000,
                    turnClock=dict(turnBudgetNanos=2_000_000_000, remainingNanos=300_000_000))
        check_profile([call], profile)
        with self.assertRaisesRegex(ValueError, "registered profile"):
            check_profile([dict(call, requestedNanos=900_000_000)], profile)
        with self.assertRaisesRegex(ValueError, "registered profile"):
            check_profile([dict(call, mode="MAIN")], profile)

    def test_each_seat_has_its_own_balance_and_next_turn_resets_after_excess(self):
        rows = snapshots()
        summary = self.read(rows)
        self.assertEqual(summary["seatTurns"], 4)
        self.assertEqual(summary["chargedNanos"], 96)
        self.assertEqual(summary["elapsedNanos"], 96)
        self.assertEqual(summary["limitsAboveBalance"], 0)
        self.assertEqual(summary["clippedExtensions"], 2)
        self.assertEqual(summary["pastHardLimitNanos"]["observed"], 2)
        self.assertEqual(summary["pastTurnBudgetNanos"]["maximum"], 3)
        self.assertEqual(summary["pastTurnBudgetNanos"]["observed"], 2)

    def test_reference_allows_extended_deadlines_and_measures_uncharged_work(self):
        rows = snapshots()
        for row in rows:
            row["clockPolicy"] = "reference"
        for seat in rows[1]["activity"][:2]:
            first, second = seat["pickerCalls"]
            first["turnClock"]["chargedNanos"] = 12
            second["turnClock"]["remainingNanos"] = 18
            second["limitNanos"] = 20
        summary = self.read(rows)
        self.assertEqual(summary["limitsAboveBalance"], 2)
        self.assertEqual(summary["chargedNanos"], 90)
        self.assertEqual(summary["pastHardLimitNanos"]["observed"], 0)
        self.assertEqual(summary["pastTurnBudgetNanos"]["observed"], 2)

    def test_exhausted_controller_cannot_use_the_other_seats_balance(self):
        rows = snapshots()
        first = rows[1]["activity"][0]["pickerCalls"][0]
        first["turnClock"].update(elapsedNanos=30, chargedNanos=30)
        with self.assertRaisesRegex(ValueError, "earlier charges"):
            self.read(rows)
        rows = snapshots()
        rows[1]["elapsedNanos"] = 150
        with self.assertRaisesRegex(ValueError, "combined controller time"):
            self.read(rows)

    def test_rejects_oversized_grant_stale_balance_and_incomplete_debit(self):
        for update in (dict(limitNanos=20), dict(remainingNanos=16, limitNanos=16),
                       dict(chargedNanos=17), dict(elapsedNanos=11, chargedNanos=11)):
            rows = snapshots()
            second = rows[1]["activity"][0]["pickerCalls"][1]
            for key, value in update.items():
                target = second if key == "limitNanos" else second["turnClock"]
                target[key] = value
            with self.subTest(update=update), self.assertRaises(ValueError):
                self.read(rows)
        rows = snapshots()
        rows[1]["clockPolicy"] = "reference"
        with self.assertRaisesRegex(ValueError, "unexpected or foreign"):
            self.read(rows)


class GuardedProgressTest(unittest.TestCase):
    def guarded_rows(self):
        rows = snapshots()
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V8", clockPolicy="guarded")
            for seat in row["activity"]:
                for call in seat["pickerCalls"]:
                    call["evidence"]["attempts"][0]["work"]["stopSite"] = None
        return rows

    def test_stopping_after_copy_preserves_zero_priority_checks_and_rejects_early_stop(self):
        rows = self.guarded_rows()
        call = rows[1]["activity"][0]["pickerCalls"][0]
        call.update(firstStatus="BOUNDARY_LIMIT", budgetNanos=5, limitNanos=10,
                    gate="BOUNDARY", checkNanos=None)
        line = call["evidence"]["attempts"][0]
        line["scored"] = False
        line["work"]["stopSite"] = "AFTER_COPY"
        timing = timing_report(rows)
        self.assertEqual(timing["work"]["baseline"]["stopSites"], {"AFTER_COPY": 1})
        self.assertEqual(timing["gates"]["BOUNDARY"], 1)
        call.update(budgetNanos=6, limitNanos=12)
        with self.assertRaisesRegex(ValueError, "stop site"):
            timing_report(rows)

    def test_a_late_challenger_cannot_claim_a_pair_even_when_the_first_line_scored(self):
        rows = self.guarded_rows()
        seat = rows[-1]["activity"][0]
        call = seat["pickerCalls"][0]
        call.update(gate="ALLOWED", reason="no-time", rollouts=2, budgetNanos=12, limitNanos=24)
        call["turnClock"].update(elapsedNanos=28, chargedNanos=28)
        seat["search"].update(rollouts=4, returnedReasons={"too-slow": 2, "no-time": 1})
        challenger = sample(0, 1, False)
        challenger["work"] = dict(startOffsetNanos=15, loops=1, choices=1, submissions=0, passes=0,
                                  stopSite="AFTER_CHOICE")
        call["evidence"]["attempts"].append(challenger)
        timing = timing_report(rows)
        self.assertEqual(timing["work"]["firstChallenger"]["stopSites"], {"AFTER_CHOICE": 1})
        self.assertEqual(timing["calls"][-2]["comparison"], "FALLBACK")
        for site in (None, "UNKNOWN"):
            challenger["work"]["stopSite"] = site
            with self.subTest(site=site), self.assertRaises(ValueError):
                timing_report(rows)
        challenger["work"]["stopSite"] = "AFTER_SCORE"
        challenger["work"]["passes"] = 1
        challenger["scored"] = True
        with self.assertRaisesRegex(ValueError, "invalid stopped attempt"):
            timing_report(rows)

    def test_guarded_evidence_cannot_be_relabelled_as_bounded(self):
        rows = self.guarded_rows()
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V7", clockPolicy="bounded")
        with self.assertRaisesRegex(ValueError, "follow-up work"):
            timing_report(rows)
