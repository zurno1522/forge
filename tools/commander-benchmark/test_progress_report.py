import json
from unittest.mock import patch

from progress_report import summarize
from report import collect_attempts
from schedule import digest
from test_run_slot import PEER, SlotFixture


# Write before the supervisor deadline, using the actual assignment and activity
# that the child will also publish if allowed to finish.
OBSERVE = """
    row['nativeMatchNanos'] = 1000000
    path_progress = path.with_name('progress.jsonl')
    with path_progress.open('x') as progress:
        def observe(turn, seat, elapsed):
            print(json.dumps(dict(version='COMMANDER_PROGRESS_V1', planDigest=plan, id=slot,
                kind='TURN_BEGAN' if turn else 'MATCH_END', turn=turn, seat=seat, elapsedNanos=elapsed,
                priorWriteNanos=10 if elapsed > 100 else 0,
                activity=[dict(a, priorityCalls=elapsed//100) for a in activity])), file=progress)
        observe(1, 1, 100)
        activity[int(mc)-1]['search'].update(started=1, returned=1, rollouts=1, returnedReasons={'too-slow':1})
        observe(2, 1, 200)
        if mode == 'v2-timeout':
            progress.write('{"part')
        else:
            observe(0, 0, row['nativeMatchNanos'])
"""


class ProgressReportTest(SlotFixture):
    def play(self, mode):
        marker = "    if mode == 'v2-service-loss'"
        with patch("test_run_slot.PEER", PEER.replace(marker, OBSERVE + marker)):
            self.configure(mode)
        run = self.run_attempt()
        self.assertEqual(run.returncode, 1 if mode == "v2-timeout" else 0, run.stderr)
        self.runs = self.work / "runs"
        self.path = self.runs / digest(self.plan) / "0/0/candidate/progress.jsonl"
        return summarize(self.plan, self.runs)["games"]

    def test_killed_child_retains_extra_turn_but_no_final_counts_or_outcome(self):
        games = self.play("v2-timeout")
        self.assertEqual(games[0]["status"], "TIMEOUT")
        progress = games[0]["progress"]
        self.assertEqual(progress["partialTailBytes"], 6)
        self.assertEqual(progress["turnsObserved"], 2)
        self.assertEqual(progress["lastSnapshot"]["activity"][0]["search"]["returnedReasons"], {"too-slow": 1})
        self.assertFalse(progress["finalSearchVerified"])
        self.assertTrue(all(g["progress"] is None for g in games[1:]))
        self.assertIsNone(collect_attempts(self.plan, self.runs)["attempts"][0]["outcome"])
        first, second, _ = self.path.read_text().splitlines()
        late = dict(json.loads(second), elapsedNanos=10**12)
        self.path.write_text(first + "\n" + json.dumps(late) + "\n")
        with self.assertRaisesRegex(ValueError, "release window"):
            summarize(self.plan, self.runs)

    def test_final_snapshot_checked_against_verified_search_and_clock_without_rescoring(self):
        games = self.play("v2-normal")
        self.assertTrue(games[0]["progress"]["finalSearchVerified"])
        scored = collect_attempts(self.plan, self.runs)
        lines = self.path.read_text().splitlines(keepends=True)
        for change in ('clock', 'rollouts'):
            end = json.loads(lines[-1])
            if change == 'clock':
                end["elapsedNanos"] += 1
            else:
                end["activity"][0]["search"]["rollouts"] += 1
            self.path.write_text(''.join(lines[:-1]) + json.dumps(end) + '\n')
            with self.assertRaisesRegex(ValueError, 'disagrees'):
                summarize(self.plan, self.runs)
            self.assertEqual(collect_attempts(self.plan, self.runs), scored)
        self.path.unlink()
        self.assertIsNone(summarize(self.plan, self.runs)["games"][0]["progress"])

    def test_reject_foreign_turns_impossible_clocks_and_rewritten_cumulative_counts(self):
        self.play("v2-normal")
        original = self.path.read_text()
        for name, change in [
            ("foreign", lambda rows: rows[1].update(planDigest="foreign")),
            ("starter", lambda rows: rows[0].update(seat=2)),
            ("gap", lambda rows: rows[1].update(turn=3)),
            ("write cost", lambda rows: rows[1].update(priorWriteNanos=101)),
            ("priority", lambda rows: rows[1]["activity"][3].update(priorityCalls=0)),
            ("reason", lambda rows: rows[1]["activity"][0]["search"].update(returnedReasons={"other": 1})),
            ("duplicate", lambda rows: rows.append(rows[-1])),
        ]:
            with self.subTest(name=name):
                rows = list(map(json.loads, original.splitlines()))
                change(rows)
                self.path.write_text(''.join(json.dumps(row) + '\n' for row in rows))
                with self.assertRaises(ValueError):
                    summarize(self.plan, self.runs)

    def test_timed_returns_belong_to_preceding_turn_and_match_terminal_counts(self):
        self.play("v2-normal")
        rows = list(map(json.loads, self.path.read_text().splitlines()))
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V2"
            for participant in row["activity"]:
                participant["pickerCalls"] = []
        call = dict(mode="MAIN", requestedNanos=50, budgetNanos=30, limitNanos=60, buildNanos=5,
                    firstNanos=31, firstStatus="SCORED", checkNanos=40, gate="TIME",
                    reason="too-slow", rollouts=1, decided=False)
        rows[1]["activity"][0]["pickerCalls"].append(call)

        def review():
            self.path.write_text("".join(json.dumps(row) + "\n" for row in rows))
            return summarize(self.plan, self.runs)["games"][0]["progress"]

        progress = review()
        self.assertTrue(progress["finalSearchVerified"])
        timing = progress["pickerTiming"]
        self.assertEqual(timing["calls"], [dict(call, seat=1, turn=1, projectedNanos=71,
                                                 remainingNanos=20, marginNanos=-11)])
        self.assertEqual(timing["durations"]["marginNanos"]["median"], -11)
        self.assertEqual(timing["gates"], {"TIME": 1})
        for change in ({"gate": "MEMORY"}, {"budgetNanos": 35}, {"checkNanos": 35},
                       {"rollouts": 0}, {"firstNanos": False}, {"firstStatus": None}, {"checkNanos": 101}):
            with self.subTest(change=change):
                rows[1]["activity"][0]["pickerCalls"] = [dict(call, **change)]
                with self.assertRaises(ValueError):
                    review()
        rows[1]["activity"][0]["pickerCalls"] = []
        rows[2]["activity"][0]["pickerCalls"] = [call]
        with self.assertRaisesRegex(ValueError, "cumulative"):
            review()

    def test_rollout_stage_report_keeps_scored_and_interrupted_calls_separate(self):
        from rollout_stages import STAGES

        self.play("v2-timeout")
        lines = self.path.read_text().splitlines()
        rows = list(map(json.loads, lines[:2]))
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V3"
            for participant in row["activity"]:
                participant["pickerCalls"] = []
        times = dict.fromkeys(STAGES, 0)
        times.update(COPY=10, FOLLOW_UP=20, SCORE=4)
        stages = dict(nanos=times, startOffsetNanos=5, transitions=6, checks=1, lastCheckSite="PLAY_OUT",
                      lastCheckNanos=20, previousGapNanos=None, lateByNanos=0, interruptedStage=None)
        scored = dict(mode="MAIN", requestedNanos=30, budgetNanos=30, limitNanos=60, buildNanos=4,
                      firstNanos=34, firstStatus="SCORED", checkNanos=40, gate="TIME",
                      reason="too-slow", rollouts=1, decided=False, stages=stages)
        stopped = dict(scored, budgetNanos=15, limitNanos=30, firstStatus="ROLLOUT_LIMIT", stages=dict(
            stages, nanos=dict(times, FOLLOW_UP=24, SCORE=0), lastCheckNanos=33, lateByNanos=8))
        seat = rows[1]["activity"][0]
        seat["pickerCalls"] = [scored, stopped]
        seat["search"].update(started=2, returned=2, rollouts=2, returnedReasons={"too-slow": 2})
        self.path.write_text("".join(json.dumps(row) + "\n" for row in rows) + lines[-1])
        progress = summarize(self.plan, self.runs)["games"][0]["progress"]
        self.assertEqual(progress["partialTailBytes"], 6)
        groups = progress["pickerTiming"]["stagesByStatus"]
        self.assertEqual(groups["SCORED"]["nanos"]["SCORE"], 4)
        self.assertEqual(groups["ROLLOUT_LIMIT"]["nanos"]["SCORE"], 0)
        self.assertEqual(groups["ROLLOUT_LIMIT"]["firstNanos"], 34)
        self.assertEqual(progress["pickerTiming"]["calls"][1]["turn"], 1)

    def test_availability_accounts_for_skips_and_failed_plays_on_the_correct_turn(self):
        from test_picker_evidence import sample, search

        self.play("v2-normal")
        rows = list(map(json.loads, self.path.read_text().splitlines()))
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V5"
            for participant in row["activity"]:
                participant["pickerCalls"] = []
                participant["priorityCalls"] = 1 if row["turn"] == 1 else 2
                skipped = {"INELIGIBLE": 1} if row["turn"] else {}
                participant["availability"] = dict(prioritySkips=skipped, attackSkips={}, returns=[])
        seat = rows[1]["activity"][0]
        call = search([sample(0, 0)], None, "too-slow")
        call.update(gate="TIME", budgetNanos=10, limitNanos=20)
        seat["pickerCalls"] = [call]
        disposition = dict(route="LAND", selection="SAME_ABILITY", play="FAILED")
        seat["availability"].update(prioritySkips={}, returns=[disposition])
        rows[0]["activity"][0]["availability"]["prioritySkips"] = {"MAIN_PAUSED": 1}

        def review():
            self.path.write_text("".join(json.dumps(row) + "\n" for row in rows))
            return summarize(self.plan, self.runs)["games"][0]["progress"]["pickerTiming"]

        timing = review()
        self.assertEqual(timing["calls"][0]["disposition"], disposition)
        self.assertEqual(timing["calls"][0]["comparison"], "FALLBACK")
        self.assertEqual(timing["calls"][0]["turn"], 1)
        totals = timing["availabilityBySeat"]
        self.assertEqual(totals[1]["prioritySkips"], {"MAIN_PAUSED": 1})
        self.assertEqual(totals[1]["plays"], {"FAILED": 1})
        self.assertEqual(totals[2]["prioritySkips"], {"INELIGIBLE": 2})
        for change in (dict(returns=[]), dict(prioritySkips={"MAIN_BUDGET": 1}),
                       dict(returns=[dict(disposition, route="ATTACK")]),
                       dict(returns=[dict(disposition, selection="PASS")])):
            with self.subTest(change=change), self.assertRaises(ValueError):
                original = seat["availability"]
                seat["availability"] = dict(original, **change)
                try:
                    review()
                finally:
                    seat["availability"] = original

        # V6 requires the work on each captured attempt. The same bypass and
        # execution accounting must survive the additional observation.
        for row in rows:
            row["version"] = "COMMANDER_PROGRESS_V6"
        with self.assertRaisesRegex(ValueError, "attempt fields"):
            review()
        call["evidence"]["attempts"][0]["work"] = dict(
            startOffsetNanos=2, loops=0, choices=0, passes=0, submissions=0)
        measured = review()
        self.assertEqual(measured["availabilityBySeat"], totals)
        self.assertEqual(measured["work"]["baseline"]["pastLimitNanos"]["observed"], 0)
        self.assertEqual(measured["work"]["baseline"]["scored"], 1)

        for row in rows:
            row.update(version="COMMANDER_PROGRESS_V7", clockPolicy="bounded")
        call["turnClock"] = dict(turnBudgetNanos=30, remainingNanos=30, elapsedNanos=15, chargedNanos=15)
        with self.assertRaisesRegex(ValueError, "frozen command"):
            review()
