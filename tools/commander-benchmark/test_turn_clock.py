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

    def operations_rows(self):
        rows = self.guarded_rows()
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V11", clockPolicy="operations")
            for seat in row["activity"]:
                for call in seat["pickerCalls"]:
                    line = call["evidence"]["attempts"][0]
                    sites = [("BEFORE_REVALIDATE", 0), ("AFTER_REVALIDATE", 0), ("BEFORE_COPY", 0),
                             ("AFTER_COPY", 10), ("AFTER_SHUFFLE", 10), ("CLEANUP", 10)]
                    line["work"].update(checksTruncated=False, checks=[
                        dict(site=site, offsetNanos=at, workerTimeouts=0) for site, at in sites])
        return rows

    def minimum_rows(self):
        rows = self.operations_rows()
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V12", clockPolicy="minimum200")
            row["elapsedNanos"] *= 20_000_000
            for seat in row["activity"]:
                for call in seat["pickerCalls"]:
                    clock = call["turnClock"]
                    clock.update({key: nanos * 20_000_000 for key, nanos in clock.items()})
                    call["limitNanos"] = 20
        return rows

    def test_minimum_bypasses_require_a_low_positive_balance_without_an_extra_search(self):
        rows = self.minimum_rows()
        seat = rows[-1]["activity"][0]
        seat["priorityCalls"] += 2
        seat["availability"].update(prioritySkips={"MAIN_MINIMUM": 2}, attackSkips={"MINIMUM": 1})
        clock = seat["pickerCalls"][0]["turnClock"]
        clock.update(chargedNanos=400_000_001, elapsedNanos=400_000_001)
        report = timing_report(rows)
        self.assertEqual(len(report["calls"]), 6)
        self.assertEqual(report["availabilityBySeat"][1]["prioritySkips"], {"MAIN_MINIMUM": 2})
        self.assertEqual(report["availabilityBySeat"][1]["attackSkips"], {"MINIMUM": 1})
        self.assertEqual(report["availabilityBySeat"][1]["minimumByTurn"], [
            dict(turn=2, remainingNanos=199_999_999, declined={"MAIN": 2, "ATTACK": 1})])
        for spent in (400_000_000, 600_000_000):
            clock.update(chargedNanos=spent, elapsedNanos=spent)
            with self.subTest(spent=spent), self.assertRaisesRegex(ValueError, "minimum bypass"):
                timing_report(rows)
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V11", clockPolicy="operations")
        with self.assertRaisesRegex(ValueError, "invalid bypass counters"):
            timing_report(rows)

    def test_minimum_cannot_hide_an_admitted_search_below_the_floor(self):
        rows = self.minimum_rows()
        first, second = rows[1]["activity"][0]["pickerCalls"]
        first["turnClock"].update(chargedNanos=400_000_000, elapsedNanos=400_000_000)
        second["turnClock"]["remainingNanos"] = 200_000_000
        self.assertEqual(timing_report(rows)["turnClock"]["policy"], "minimum200")
        first["turnClock"].update(chargedNanos=400_000_001, elapsedNanos=400_000_001)
        second["turnClock"]["remainingNanos"] -= 1
        with self.assertRaisesRegex(ValueError, "entered below trial minimum"):
            timing_report(rows)

    def test_first_late_check_excludes_time_spent_returning_after_expiry(self):
        rows = self.operations_rows()
        call = rows[1]["activity"][0]["pickerCalls"][0]
        call.update(firstStatus="BOUNDARY_LIMIT", budgetNanos=5, limitNanos=10,
                    gate="BOUNDARY", checkNanos=None)
        line = call["evidence"]["attempts"][0]
        line["scored"] = False
        work = line["work"]
        work["stopSite"] = "AFTER_COPY"
        checks = work["checks"]
        del checks[4:]
        checks[-1]["offsetNanos"] = 9
        report = timing_report(rows)["operations"]
        crossing, = report["crossings"]
        self.assertEqual((crossing["previousSite"], crossing["stopSite"]), ("BEFORE_COPY", "AFTER_COPY"))
        self.assertEqual((crossing["startNanos"], crossing["limitNanos"], crossing["endNanos"],
                          crossing["afterStopNanos"]), (2, 10, 11, 1))
        self.assertEqual(report["durationNanos"]["AFTER_COPY"]["observed"], 6)
        for edit in (dict(offsetNanos=8), dict(offsetNanos=11), dict(workerTimeouts=1),
                     dict(site="AFTER_ADVANCE")):
            with self.subTest(edit=edit), self.assertRaises(ValueError):
                damaged = deepcopy(rows)
                first = damaged[1]["activity"][0]["pickerCalls"][0]["evidence"]["attempts"][0]
                first["work"]["checks"][-1].update(edit)
                timing_report(damaged)

    def test_worker_timeout_is_located_even_when_the_choice_finishes_on_time(self):
        rows = self.operations_rows()
        seat = rows[-1]["activity"][0]
        call = seat["pickerCalls"][0]
        call.update(gate="ALLOWED", reason="no-time", rollouts=2, budgetNanos=12, limitNanos=24)
        call["turnClock"].update(elapsedNanos=28, chargedNanos=28)
        seat["search"].update(rollouts=4, returnedReasons={"too-slow": 2, "no-time": 1})
        challenger = sample(0, 1, False)
        work = deepcopy(call["evidence"]["attempts"][0]["work"])
        checks = work["checks"]
        del checks[-1:]
        for check in checks:
            check["offsetNanos"] = 0
        checks.extend([dict(site="PRIORITY", offsetNanos=1, workerTimeouts=0),
                       dict(site="AFTER_CHOICE", offsetNanos=9, workerTimeouts=1),
                       dict(site="BEFORE_ADVANCE", offsetNanos=9, workerTimeouts=0),
                       dict(site="AFTER_ADVANCE", offsetNanos=10, workerTimeouts=0)])
        work.update(startOffsetNanos=15, loops=1, choices=1, passes=1, stopSite="AFTER_ADVANCE")
        challenger["work"] = work
        call["evidence"]["attempts"].append(challenger)
        report = timing_report(rows)["operations"]
        wait, = report["workerTimeouts"]
        self.assertEqual((wait["call"], wait["candidate"], wait["choice"], wait["count"]), (5, 1, 1, 1))
        self.assertEqual((wait["startNanos"], wait["endNanos"]), (16, 24))
        self.assertEqual(report["crossings"][0]["stopSite"], "AFTER_ADVANCE")
        for change in (dict(workerTimeouts=True), dict(offsetNanos=10), dict(offsetNanos=0)):
            with self.subTest(change=change), self.assertRaises(ValueError):
                checks[-3] = dict(site="AFTER_CHOICE", offsetNanos=9, workerTimeouts=1) | change
                timing_report(rows)

    def test_priority_clock_must_match_the_first_rollout_even_for_a_pass(self):
        rows = self.operations_rows()
        call = rows[1]["activity"][0]["pickerCalls"][0]
        work = call["evidence"]["attempts"][0]["work"]
        work.update(loops=1, choices=1, passes=1)
        checks = work["checks"]
        checks[3]["offsetNanos"] = checks[4]["offsetNanos"] = 6
        checks[-1:-1] = [dict(site="PRIORITY", offsetNanos=7, workerTimeouts=0),
                         dict(site="AFTER_CHOICE", offsetNanos=9, workerTimeouts=0)]
        stages = call["stages"]
        stages["nanos"].update(COPY=6, FOLLOW_UP=4)
        stages.update(checks=1, lastCheckNanos=7, lastCheckSite="PLAY_OUT", lateByNanos=0)
        self.assertEqual(timing_report(rows)["operations"]["durationNanos"]["AFTER_CHOICE"]["median"], 2)
        stages["lastCheckNanos"] = 8
        with self.assertRaisesRegex(ValueError, "first rollout checks"):
            timing_report(rows)
        stages["lastCheckNanos"] = 7
        del checks[-2]
        with self.assertRaisesRegex(ValueError, "operation order"):
            timing_report(rows)

    def test_capped_checks_exclude_incomplete_operations_and_preserve_legacy_schema(self):
        rows = self.operations_rows()
        work = rows[1]["activity"][0]["pickerCalls"][0]["evidence"]["attempts"][0]["work"]
        work["checksTruncated"] = True
        with self.assertRaisesRegex(ValueError, "check count"):
            timing_report(rows)
        checks = work["checks"]
        checks.pop()
        checks.extend(dict(site=site, offsetNanos=10, workerTimeouts=0)
                      for site in ["BEFORE_RESOLVE", "AFTER_RESOLVE"] * 125 + ["BEFORE_SCORE"])
        report = timing_report(rows)["operations"]
        self.assertEqual(report["excludedAttempts"], 1)
        self.assertEqual(report["durationNanos"]["AFTER_COPY"]["observed"], 5)
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V8", clockPolicy="guarded")
        with self.assertRaisesRegex(ValueError, "invalid follow-up work"):
            timing_report(rows)

    def test_reservation_charges_setup_and_accepts_first_stop_inside_outer_clock(self):
        rows = self.guarded_rows()
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V10", clockPolicy="carryover")
        seat = rows[-1]["activity"][0]
        seat["availability"]["returns"][0]["route"] = "MAIN"
        call = seat["pickerCalls"][0]
        call.update(firstStatus="BOUNDARY_LIMIT", gate="BOUNDARY", checkNanos=None, firstLimitNanos=11)
        call["evidence"]["candidates"] = 2
        first = call["evidence"]["attempts"][0]
        first["scored"] = False
        first["work"]["stopSite"] = "AFTER_COPY"
        # Setup costs 2, leaving 18 until the hard deadline. Finishing at 12 is one late.
        self.assertEqual(timing_report(rows)["work"]["baseline"]["unscoredPastLimit"], 1)
        call["firstLimitNanos"] = 10
        with self.assertRaisesRegex(ValueError, "first-pair deadline"):
            timing_report(rows)
        call["firstLimitNanos"] = 11
        seat["availability"]["returns"][0]["route"] = "LAND"
        with self.assertRaisesRegex(ValueError, "controller route"):
            timing_report(rows)

    def test_carryover_admits_challenger_when_projection_would_refuse_but_requires_two_scores(self):
        rows = self.guarded_rows()
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V10", clockPolicy="carryover")
        seat = rows[-1]["activity"][0]
        seat["availability"]["returns"][0]["route"] = "MAIN"
        call = seat["pickerCalls"][0]
        call.update(gate="ALLOWED", reason="kept-heuristic", decided=True, rollouts=2, checkNanos=15,
                    budgetNanos=12, limitNanos=24, firstLimitNanos=13)
        call["turnClock"].update(elapsedNanos=24, chargedNanos=24)
        seat["search"].update(rollouts=4, decidedByRollouts=1, returnedReasons={"too-slow": 2, "kept-heuristic": 1})
        challenger = sample(0, 1, nanos=9)
        challenger["work"] = dict(startOffsetNanos=15, loops=0, choices=0, submissions=0, passes=0, stopSite=None)
        call["evidence"].update(candidates=2, selected=0)
        call["evidence"]["attempts"].append(challenger)
        observed = timing_report(rows)["calls"][-2]
        self.assertEqual((observed["comparison"], observed["marginNanos"]), ("PAIRED", -1))
        challenger["scored"] = False
        with self.assertRaisesRegex(ValueError, "first-pair evidence"):
            timing_report(rows)
        challenger["scored"] = True
        for row in rows:
            row["clockPolicy"] = "projected"
        call["firstLimitNanos"] = 24
        with self.assertRaisesRegex(ValueError, "projection contradicts"):
            timing_report(rows)

    def test_short_pair_rejects_a_second_choice_even_in_another_loop(self):
        rows = self.guarded_rows()
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V10", clockPolicy="shortpair")
        seat = rows[-1]["activity"][0]
        seat["availability"]["returns"][0]["route"] = "MAIN"
        call = seat["pickerCalls"][0]
        call.update(gate="ALLOWED", reason="no-time", rollouts=2, budgetNanos=12, limitNanos=24, firstLimitNanos=13)
        call["turnClock"].update(elapsedNanos=28, chargedNanos=28)
        seat["search"].update(rollouts=4, returnedReasons={"too-slow": 2, "no-time": 1})
        challenger = sample(0, 1, False)
        challenger["work"] = dict(startOffsetNanos=15, loops=2, choices=1, submissions=0, passes=1,
                                  stopSite="AFTER_ADVANCE")
        call["evidence"].update(candidates=2, playCap=1)
        call["evidence"]["attempts"].append(challenger)
        self.assertEqual(timing_report(rows)["calls"][-2]["comparison"], "FALLBACK")
        challenger["work"].update(choices=2, passes=2)
        with self.assertRaisesRegex(ValueError, "shared follow-up cap"):
            timing_report(rows)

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


class WorkloadProgressTest(unittest.TestCase):
    def workload_rows(self):
        rows = snapshots()
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V9", clockPolicy="workload")
            for seat in row["activity"]:
                n = seat["search"]["returned"]
                seat["search"].update(rollouts=2 * n, decidedByRollouts=n,
                                      returnedReasons={"kept-heuristic": n} if n else {})
                spent = 0
                for call in seat["pickerCalls"]:
                    attempts = [sample(0, 0), sample(0, 1)]
                    for offset, line in zip((2, 12), attempts):
                        line["work"] = dict(startOffsetNanos=offset, loops=0, choices=0, passes=0, submissions=0)
                    call.update(search(attempts), budgetNanos=None, limitNanos=None)
                    call["turnClock"].update(turnBudgetNanos=20, remainingNanos=max(0, 20 - spent),
                                             chargedNanos=24, elapsedNanos=24)
                    spent += 24
        return rows

    def test_workload_keeps_searching_with_zero_nominal_balance(self):
        rows = self.workload_rows()
        timing = timing_report(rows)
        self.assertEqual(timing["comparisons"]["counts"], {"PAIRED": 6})
        self.assertEqual(timing["turnClock"]["pastNominalTurnBudget"], 4)
        self.assertEqual(timing["turnClock"]["elapsedNanos"], 144)
        self.assertIsNone(timing["calls"][1]["marginNanos"])
        self.assertEqual(timing["calls"][1]["turnClock"]["remainingNanos"], 0)

    def test_outer_deadline_is_cost_but_not_a_completed_recommendation(self):
        rows = self.workload_rows()
        seat = rows[-1]["activity"][0]
        call = seat["pickerCalls"][0]
        call.update(decided=False, rollouts=0, reason="deadline")
        call["evidence"]["selected"] = None
        seat["search"].update(rollouts=4, decidedByRollouts=2, returnedReasons={"kept-heuristic": 2, "deadline": 1})
        timing = timing_report(rows)
        self.assertEqual(timing["turnClock"]["deadlines"], 1)
        self.assertEqual(timing["turnClock"]["calls"]["observed"], 6)
        self.assertEqual(timing["turnClock"]["recommendations"]["observed"], 5)
        self.assertEqual(timing["comparisons"]["counts"]["INTERRUPTED"], 1)

    def test_workload_rejects_local_deadlines_and_relabelled_data(self):
        for update in (dict(budgetNanos=50, limitNanos=100), dict(gate="TIME"), dict(limitNanos=80)):
            rows = self.workload_rows()
            rows[1]["activity"][0]["pickerCalls"][0].update(update)
            with self.subTest(update=update), self.assertRaises(ValueError):
                timing_report(rows)
        rows = self.workload_rows()
        for row in rows:
            row["clockPolicy"] = "bounded"
        with self.assertRaisesRegex(ValueError, "unexpected or foreign"):
            timing_report(rows)

    def test_workload_reports_the_full_profile_request_even_after_exhaustion(self):
        profile = dict(FLAT_MC_TURN_BUDGET_MS="2000", FLAT_MC_DECISION_BUDGET_MS="450")
        call = dict(mode="END_STEP", requestedNanos=900_000_000,
                    turnClock=dict(turnBudgetNanos=2_000_000_000, remainingNanos=0))
        check_profile([call], profile, "workload90")
        with self.assertRaisesRegex(ValueError, "registered profile"):
            check_profile([dict(call, requestedNanos=0)], profile, "workload90")

    def research_rows(self):
        rows = self.workload_rows()
        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V13", clockPolicy="research")
            for seat in row["activity"]:
                seat["priorityTimings"] = [dict(elapsedNanos=24, timeoutSeconds=90) for _ in seat["pickerCalls"]]
                for call in seat["pickerCalls"]:
                    first, second = call["evidence"]["attempts"]
                    first["work"]["copiedChoices"] = []
                    second["work"].update(loops=1, choices=1, passes=1,
                                          copiedChoices=[dict(elapsedNanos=5, workerTimeouts=0)])
        return rows

    def test_research_preserves_priority_turns_and_requires_each_copied_choice(self):
        rows = self.research_rows()
        result = timing_report(rows)
        self.assertEqual([s["turn"] for s in result["priorityTimings"]], [1, 1, 1, 1, 2, 2])
        work = rows[1]["activity"][0]["pickerCalls"][0]["evidence"]["attempts"][1]["work"]
        for bad in ([], [dict(elapsedNanos=99, workerTimeouts=0)], [dict(elapsedNanos=5, workerTimeouts=True)]):
            work["copiedChoices"] = bad
            with self.assertRaisesRegex(ValueError, "copied timing"):
                timing_report(rows)

    def test_research_rejects_missing_misconfigured_or_impossible_priority_times(self):
        for samples in ([], [dict(elapsedNanos=24, timeoutSeconds=5)],
                        [dict(elapsedNanos=23, timeoutSeconds=90)], [dict(elapsedNanos=100, timeoutSeconds=90)]):
            rows = self.research_rows()
            rows[-1]["activity"][0]["priorityTimings"] = samples
            with self.assertRaisesRegex(ValueError, "priority"):
                timing_report(rows)

    def test_research_timeout_ends_the_sample_without_synthesizing_a_pass_or_score(self):
        rows = self.research_rows()
        attempt = rows[1]["activity"][0]["pickerCalls"][0]["evidence"]["attempts"][1]
        work = attempt["work"]
        work["copiedChoices"][0]["workerTimeouts"] = 1
        self.assertEqual(timing_report(rows)["comparisons"]["counts"]["PAIRED"], 6)
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V14"
        with self.assertRaisesRegex(ValueError, "copied failure"):
            timing_report(rows)
        attempt["scored"] = False
        with self.assertRaisesRegex(ValueError, "copied failure"):
            timing_report(rows)
        work["passes"] = 0
        work["failure"] = "COPIED_WORKER_TIMEOUT"
        result = timing_report(rows)
        self.assertEqual(result["comparisons"]["counts"], {"PAIRED": 5, "NO_LIVE_PAIR": 1})
        self.assertEqual(result["turnClock"]["elapsedNanos"], 144)

    def test_application_failure_must_precede_follow_up_and_match_first_status(self):
        rows = self.research_rows()
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V14"
        call = rows[1]["activity"][0]["pickerCalls"][0]
        second = call["evidence"]["attempts"][1]
        second["scored"] = False
        work = second["work"]
        work["failure"] = "PAYMENT_FAILED"
        with self.assertRaisesRegex(ValueError, "invalid research failure"):
            timing_report(rows)
        work.update(loops=0, passes=0, choices=0, copiedChoices=[])
        self.assertEqual(timing_report(rows)["calls"][0]["comparison"], "NO_LIVE_PAIR")
        work["failure"] = "COPIED_WORKER_TIMEOUT"
        with self.assertRaisesRegex(ValueError, "invalid research failure"):
            timing_report(rows)
        work["failure"] = "PAYMENT_FAILED"
        first = call["evidence"]["attempts"][0]
        first.update(scored=False)
        first["work"]["failure"] = "ABILITY_NOT_FOUND"
        call["firstStatus"] = "REVALIDATION_FAILED"
        with self.assertRaisesRegex(ValueError, "contradicts first status"):
            timing_report(rows)

    def test_failed_baseline_allows_fallback_or_immediate_win_without_a_comparison(self):
        from research_report import failures

        rows = self.research_rows()
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V14"
        seat = rows[-1]["activity"][0]
        call = seat["pickerCalls"][0]
        first = call["evidence"]["attempts"][0]
        first["scored"] = False
        first["work"]["failure"] = "ABILITY_NOT_FOUND"
        call["firstStatus"] = "NO_SCORE"
        with self.assertRaisesRegex(ValueError, "failed baseline"):
            timing_report(rows)

        call.update(decided=False, reason="heuristic-unsimulatable")
        call["evidence"]["selected"] = None
        seat["search"].update(decidedByRollouts=2, returnedReasons={"kept-heuristic": 2, call["reason"]: 1})
        result = timing_report(rows)
        failure, = failures(result)
        self.assertEqual((failure["candidate"], failure["searchReason"], failure["disposition"]["play"]),
                         (0, "heuristic-unsimulatable", "SUCCEEDED"))

        call.update(decided=True, reason="wins")
        call["evidence"]["selected"] = 1
        seat["search"].update(decidedByRollouts=3, returnedReasons={"kept-heuristic": 2, "wins": 1})
        self.assertEqual(timing_report(rows)["comparisons"]["counts"]["IMMEDIATE_WIN"], 1)

    def current_research_rows(self):
        rows = self.research_rows()
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V15"
            for seat in row["activity"]:
                for call in seat["pickerCalls"]:
                    for attempt in call["evidence"]["attempts"]:
                        for sample in attempt["work"]["copiedChoices"]:
                            sample.update(workerExpiries=0, priorityExpiries=0, workerErrors=0, interruptedWaits=0)
        return rows

    def test_detailed_lookup_failure_precedes_follow_up_and_requires_v15(self):
        from research_report import failures

        for reason in ("COPIED_MODES", "FLASHBACK_COST_MISMATCH"):
            rows = self.current_research_rows()
            attempt = rows[1]["activity"][0]["pickerCalls"][0]["evidence"]["attempts"][1]
            attempt["scored"] = False
            work = attempt["work"]
            work["failure"] = reason
            with self.assertRaisesRegex(ValueError, "invalid research failure"):
                timing_report(rows)
            work.update(choices=0, loops=0, passes=0, copiedChoices=[])
            failure, = failures(timing_report(rows))
            self.assertEqual(failure["failure"], reason)
            older = self.research_rows()
            for row in older:
                row["version"] = "COMMANDER_PROGRESS_V14"
            older[1]["activity"][0]["pickerCalls"][0]["evidence"]["attempts"][1] = attempt
            with self.assertRaisesRegex(ValueError, "invalid research failure"):
                timing_report(older)

    def test_cooperative_expiry_cannot_score_or_masquerade_as_a_wait(self):
        from research_report import timing_summary

        rows = self.current_research_rows()
        attempt = rows[1]["activity"][0]["pickerCalls"][0]["evidence"]["attempts"][1]
        work = attempt["work"]
        choice = work["copiedChoices"][0]
        choice["workerExpiries"] = 1
        with self.assertRaisesRegex(ValueError, "copied failure"):
            timing_report(rows)
        attempt["scored"] = False
        work.update(passes=0, failure="COPIED_WORKER_TIMEOUT")
        with self.assertRaisesRegex(ValueError, "invalid research failure"):
            timing_report(rows)
        work["failure"] = "COPIED_WORKER_EXPIRED"
        summary = timing_summary([(1, timing_report(rows))], rows[0]["version"])
        self.assertEqual((summary["copiedWorkerExpiries"], summary["copiedWorkerTimeouts"]), (1, 0))
        choice.update(workerExpiries=0, priorityExpiries=1)
        work["failure"] = "COPIED_PRIORITY_EXPIRED"
        self.assertEqual(timing_summary([(1, timing_report(rows))], rows[0]["version"])["copiedPriorityExpiries"], 1)
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V14"
        with self.assertRaisesRegex(ValueError, "disagree with version"):
            timing_report(rows)

    def test_interrupted_wait_wins_over_worker_error_but_both_counts_survive(self):
        from research_report import timing_summary

        rows = self.current_research_rows()
        attempt = rows[1]["activity"][0]["pickerCalls"][0]["evidence"]["attempts"][1]
        work = attempt["work"]
        choice = work["copiedChoices"][0]
        choice.update(workerErrors=1, interruptedWaits=1)
        with self.assertRaisesRegex(ValueError, "copied failure"):
            timing_report(rows)
        attempt["scored"] = False
        work.update(passes=0, failure="COPIED_WORKER_ERROR")
        with self.assertRaisesRegex(ValueError, "invalid research failure"):
            timing_report(rows)
        work["failure"] = "COPIED_WAIT_INTERRUPTED"
        totals = timing_summary([(1, timing_report(rows))], rows[0]["version"])
        self.assertEqual((totals["copiedInterruptedWaits"], totals["copiedWorkerErrors"],
                          totals["copiedWorkerTimeouts"], totals["unscoredAttempts"]), (1, 1, 0, 1))
