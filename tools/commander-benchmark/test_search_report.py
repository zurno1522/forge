import json
from unittest.mock import patch

from runtime_inputs import file_hash
from schedule import digest
from search_report import evaluation_caller, summarize
from test_run_slot import PEER, SlotFixture


class SearchReportTest(SlotFixture):
    def report(self):
        return summarize(self.plan, self.work / "runs")

    def slot(self, key):
        return self.work / "runs" / digest(self.plan) / key

    def test_capped_logs_and_returned_reasons_are_independent(self):
        # Use the real runner with an out-of-order participant list and a non-first focal seat.
        peer = PEER.replace("    print(json.dumps(row), file=stream)", """
    if int(mc):
        activity[int(mc)-1]['search'].update(started=4, returned=3, rollouts=6, decidedByRollouts=2,
            returnedReasons={'heuristic-unsimulatable':1, 'hold':2})
        activity.reverse()
        for _ in range(5):
            print('Flat Monte Carlo rollout failed, using the heuristic choice instead: example')
        print('example stack trace: Flat Monte Carlo rollout failed')
    print(json.dumps(row), file=stream)""")
        with patch("test_run_slot.PEER", peer):
            self.configure("normal")
        for key in ("0/2/candidate", "0/2/control"):
            run = self.run_attempt(key)
            self.assertEqual(run.returncode, 0, run.stderr)
        self.slot("0/2/control").joinpath("child.log").unlink()
        report = self.report()
        candidate = report["arms"]["candidate"]
        self.assertEqual(candidate["statuses"], {"NORMAL": 1, "MISSING_RECEIPT": 3})
        self.assertEqual(candidate["returnedReasons"], {"heuristic-unsimulatable": 1, "hold": 2})
        self.assertEqual(candidate["searchTotals"], dict(started=4, returned=3, rollouts=6, decidedByRollouts=2))
        self.assertEqual(candidate["gamesWithPrintedFailures"], 1)
        games = {row["id"]: row for row in report["games"]}
        self.assertEqual(games["0/2/candidate"]["unverifiedFailureLines"], 5)
        self.assertEqual(games["0/2/candidate"]["searchSeats"][0]["seat"], 3)
        self.assertEqual(games["0/2/control"]["searchSeats"], [])
        self.assertIsNone(games["0/2/control"]["unverifiedFailureLines"])
        self.assertIsNone(games["0/1/candidate"]["searchSeats"])

    def test_timeout_does_not_become_zero_search_activity(self):
        self.configure("v2-timeout")
        self.assertEqual(self.run_attempt().returncode, 1)
        report = self.report()
        self.assertEqual(report["games"][0]["status"], "TIMEOUT")
        self.assertIsNone(report["games"][0]["searchSeats"])
        self.assertIsNone(report["arms"]["candidate"]["searchTotals"])

    def test_observed_idle_search_seat_is_distinct_from_unobserved_activity(self):
        self.configure("normal")
        self.assertEqual(self.run_attempt().returncode, 0)
        report = self.report()
        candidate = report["arms"]["candidate"]
        self.assertEqual(candidate["completedWithSearchPolicy"], 1)
        self.assertEqual(candidate["searchTotals"]["started"], 0)
        self.assertEqual(candidate["returnedReasons"], {})
        self.assertEqual(report["games"][0]["unverifiedFailureLines"], 0)
        self.assertIsNone(report["arms"]["control"]["searchTotals"])

    def test_reject_changed_child_and_contradictory_outcome(self):
        self.configure("normal")
        self.assertEqual(self.run_attempt().returncode, 0)
        work = self.slot("0/0/candidate")
        path = work / "child.jsonl"
        assigned, outcome = map(json.loads, path.read_text().splitlines())
        outcome["activity"][0]["search"]["started"] = 1
        path.write_text(json.dumps(assigned) + "\n" + json.dumps(outcome) + "\n")
        with self.assertRaisesRegex(ValueError, "changed child"):
            self.report()
        receipt = work / "attempt.json"
        attempt = json.loads(receipt.read_text())
        attempt.update(childSha256=file_hash(path))
        attempt["result"]["winnerSeat"] = 3
        receipt.write_text(json.dumps(attempt))
        with self.assertRaisesRegex(ValueError, "outcome differs"):
            self.report()

    def test_worker_samples_do_not_change_game_outcomes_or_picker_counts(self):
        self.configure("normal")
        self.assertEqual(self.run_attempt().returncode, 0)
        log = self.slot("0/0/candidate") / "child.log"
        log.write_bytes(b"java.util.concurrent.TimeoutException\nAI eval thread at timeout:\r\n"
                        b"\tat forge.ai.AiAttackController.shouldAttack(AiAttackController.java:1)\r\n"
                        b"\tat forge.ai.ability.CountersPutAi.checkApiLogic(CountersPutAi.java:629)\r\n"
                        b"\tat forge.ai.ability.PumpAi.canPlay(PumpAi.java:2)\n"
                        b"AI eval thread at timeout:\n\tat forge.ai.ability.Partial")
        baseline = self.report()
        self.assertEqual(baseline["version"], "COMMANDER_SEARCH_REPORT_V1")
        self.assertNotIn("unverifiedEvaluationTimeouts", baseline["games"][0])
        report = summarize(self.plan, self.work / "runs", evaluation_timeouts=True)
        self.assertEqual(report["version"], "COMMANDER_SEARCH_REPORT_V2")
        game = report["games"][0]
        self.assertEqual(game["unverifiedEvaluationTimeouts"], [
            {"frames": 3, "firstAbilityHandler": "CountersPutAi"},
            {"frames": 0, "firstAbilityHandler": None}])
        self.assertEqual(game["unverifiedFailureLines"], 0)
        self.assertEqual(game["status"], "NORMAL")
        candidate = report["arms"]["candidate"]
        self.assertEqual(candidate["evaluationTimeoutMarkers"], 2)
        self.assertEqual(candidate["gamesWithEvaluationTimeoutsByStatus"], {"NORMAL": 1})
        self.assertIsNone(report["games"][1]["unverifiedEvaluationTimeouts"])

    def test_game_timeout_does_not_require_a_worker_timeout(self):
        self.configure("v2-timeout")
        self.assertEqual(self.run_attempt().returncode, 1)
        log = self.slot("0/0/candidate") / "child.log"
        log.write_bytes(b"java.util.concurrent.TimeoutException\nignored AI eval thread at timeout:\n")
        report = summarize(self.plan, self.work / "runs", evaluation_timeouts=True)
        self.assertEqual(report["games"][0]["unverifiedEvaluationTimeouts"], [])
        self.assertEqual(report["games"][0]["status"], "TIMEOUT")
        log.unlink()
        report = summarize(self.plan, self.work / "runs", evaluation_timeouts=True)
        self.assertIsNone(report["games"][0]["unverifiedEvaluationTimeouts"])
        self.assertEqual(report["arms"]["candidate"]["logsObserved"], 0)

    def test_wait_path_uses_innermost_decision_and_never_changes_scoring(self):
        self.configure("normal")
        self.assertEqual(self.run_attempt().returncode, 0)
        work = self.slot("0/0/candidate")
        original = self.report()
        wait = (b"java.util.concurrent.TimeoutException\n"
                b"\tat java.base/java.util.concurrent.FutureTask.get(FutureTask.java:204)\n"
                b"\tat forge.ai.AiController.chooseSpellAbilitiesToPlayFromList(AiController.java:3526)\n")
        rollout = (b"\tat forge.ai.PlayerControllerAi.chooseSpellAbilityToPlay(PlayerControllerAi.java:1294)\n"
                   b"\tat forge.ai.simulation.FlatMonteCarloPicker.playOut(FlatMonteCarloPicker.java:2468)\n")
        outer = (b"\tat forge.ai.PlayerControllerAi.chooseSpellAbilityToPlayWithContext(PlayerControllerAi.java:1300)\n"
                 b"\tat forge.game.phase.PhaseHandler.mainLoopStep(PhaseHandler.java:1262)\n"
                 b"\tat forge.view.CommanderBenchmarkChild.main(CommanderBenchmarkChild.java:48)\n")
        marker = b"AI eval thread at timeout:\n"
        worker = b"\tat forge.ai.ability.CountersPutAi.canPlay(CountersPutAi.java:17)\n"
        # The first sampled worker even contains a rollout frame. Only the preceding wait counts.
        log = wait + outer + marker + worker + rollout + wait + rollout + outer + marker + worker
        (work / "child.log").write_bytes(log.replace(b"\n", b"\r\n"))
        v3 = summarize(self.plan, self.work / "runs", evaluation_callers=True)
        self.assertEqual(v3["version"], "COMMANDER_SEARCH_REPORT_V3")
        self.assertEqual(v3["games"][0]["unverifiedEvaluationTimeouts"], [
            dict(frames=3, firstAbilityHandler="CountersPutAi", caller="MAIN_LOOP"),
            dict(frames=1, firstAbilityHandler="CountersPutAi", caller="ROLLOUT")])
        self.assertEqual(v3["arms"]["candidate"]["evaluationTimeoutMarkersByCaller"],
                         {"MAIN_LOOP": 1, "ROLLOUT": 1})
        self.assertEqual(v3["games"][0]["status"], "NORMAL")
        self.assertEqual(v3["games"][0]["searchSeats"], original["games"][0]["searchSeats"])
        self.assertEqual(self.report(), original)
        v2 = summarize(self.plan, self.work / "runs", evaluation_timeouts=True)
        self.assertNotIn("caller", v2["games"][0]["unverifiedEvaluationTimeouts"][0])
        self.assertNotIn("evaluationTimeoutMarkersByCaller", v2["arms"]["candidate"])

    def test_incomplete_or_unrelated_wait_cannot_attribute_an_evaluation_marker(self):
        self.configure("v2-timeout")
        self.assertEqual(self.run_attempt().returncode, 1)
        log = self.slot("0/0/candidate") / "child.log"
        wait = (b"java.util.concurrent.TimeoutException\n"
                b"\tat java.util.concurrent.FutureTask.get(FutureTask.java:204)\n"
                b"\tat forge.ai.AiController.chooseSpellAbilitiesToPlayFromList(AiController.java:3526)\n"
                b"\tat forge.ai.PlayerControllerAi.chooseSpellAbilityToPlay(PlayerControllerAi.java:1294)\n"
                b"\tat forge.ai.simulation.FlatMonteCarloPicker.playOut(FlatMonteCarloPicker.java:2468)\n")
        end = b"\tat forge.view.CommanderBenchmarkChild.main(CommanderBenchmarkChild.java:48)\n"
        marker = b"AI eval thread at timeout:\n"
        log.write_bytes(wait + marker + wait + end + b"interleaved message\n" + marker
                        + wait.replace(b"FutureTask.get", b"Other.get") + end + marker
                        + wait + end + marker + marker)
        report = summarize(self.plan, self.work / "runs", evaluation_callers=True)
        game = report["games"][0]
        self.assertEqual([s["caller"] for s in game["unverifiedEvaluationTimeouts"]],
                         ["UNKNOWN", "UNKNOWN", "UNKNOWN", "ROLLOUT", "UNKNOWN"])
        self.assertEqual(game["status"], "TIMEOUT")
        self.assertIsNone(game["searchSeats"])
        log.unlink()
        missing = summarize(self.plan, self.work / "runs", evaluation_callers=True)
        self.assertIsNone(missing["games"][0]["unverifiedEvaluationTimeouts"])

    def test_wait_path_accepts_only_contiguous_rollout_guard_frames(self):
        waiting = [b"java.util.concurrent.FutureTask.get", b"forge.ai.AiController.chooseSpellAbilitiesToPlayFromList",
                   b"forge.ai.PlayerControllerAi.chooseSpellAbilityToPlay"]
        outer = [b"forge.ai.PlayerControllerAi.chooseSpellAbilityToPlayWithContext",
                 b"forge.game.phase.PhaseHandler.mainLoopStep", b"forge.view.CommanderBenchmarkChild.main"]
        observed = b"forge.ai.simulation.RolloutGuard.observeChoice"
        chooser = b"forge.ai.simulation.RolloutGuard.choose"
        for follow in (b"forge.ai.simulation.FlatMonteCarloPicker.playOut",
                       b"forge.ai.simulation.FlatMonteCarloPicker.playOutResponding"):
            for frames in ([chooser], [observed, chooser]):
                self.assertEqual(evaluation_caller(waiting + frames + [follow] + outer), "ROLLOUT")
            for frames in ([observed], [chooser, observed], [observed, chooser, b"other.call"]):
                self.assertEqual(evaluation_caller(waiting + frames + [follow] + outer), "UNKNOWN")
