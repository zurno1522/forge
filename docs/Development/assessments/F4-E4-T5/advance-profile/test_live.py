from collections import defaultdict
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from attribute import PHASE, PICKER
from check import Marker
from linkage import Turn
from live import Event, analyze, defender_branch, read, static_branch, subwork, turn_windows


class LiveAttributionTest(unittest.TestCase):
    bounds = Marker(100, 101, "open", 0, 8), Marker(200, 201, "close", 100, 8)

    def test_turn_brackets_use_the_verified_elapsed_reading_and_exclude_clock_edges(self):
        progress = [dict(kind="TURN_BEGAN", turn=1, elapsedNanos=50), dict(kind="MATCH_END", turn=0, elapsedNanos=100)]
        clocks = [Event(10, 13, 8, ["-1", "12345"]), Event(60, 64, 8, ["1", "50"]),
                  Event(110, 115, 8, ["0", "100"])]
        self.assertEqual(turn_windows(progress, clocks[::-1]), [Turn(1, 64, 110)])
        progress[1]["elapsedNanos"] += 1
        with self.assertRaisesRegex(ValueError, "clock does not match"):
            turn_windows(progress, clocks)
        with self.assertRaisesRegex(ValueError, "incomplete"):
            turn_windows(progress, clocks[:-1])

    def test_combat_workers_require_matching_parent_stack_and_wait(self):
        frame = "forge.ai.AiAttackController.declareAttackers"
        data = defaultdict(list)
        data["forge.EvaluationWait"] = [Event(120, 180, 8, ["-1", "true", "true"])]
        data["jdk.ThreadStart"] = [Event(130, 130, 12, ["8", frame]), Event(135, 135, 13, ["8", frame]),
                                   Event(140, 140, 14, ["7", frame]), Event(141, 141, 15, ["8", "other"])]
        data["jdk.ExecutionSample"] = [Event(150, 150, tid, ["leaf"]) for tid in range(12, 16)]
        data["jdk.ExecutionSample"].extend([
            Event(181, 181, 12, ["late"]), Event(145, 145, 8, [
                PHASE + "declareAttackersTurnBasedAction", PHASE + "devAdvanceToPhase", PICKER + "rolloutMain"])])
        data["jdk.ThreadPark"] = [Event(99, 120, 8, []), Event(130, 140, 12, [])]
        data["jdk.GCPhasePause"] = [Event(190, 210, 0, [])]
        row = analyze((), self.bounds, "MAIN", data)
        self.assertEqual(row["workers"], dict(attackWaits=1, attackWaitNanos=60, attackStarts=2,
                                              attackSamples=2, otherThreadSamples=3))
        self.assertEqual(row["caller"], {"attackers": 1})
        self.assertEqual((row["parks"], row["gc"]), (19, 10))

    def test_future_wait_uses_worker_id_and_excludes_other_simultaneous_workers(self):
        data = defaultdict(list)
        data["forge.EvaluationWait"] = [Event(120, 180, 8, ["12", "true", "false"])]
        frame = "forge.ai.AiController.chooseSpellAbilitiesToPlayFromList"
        data["jdk.ThreadStart"] = [Event(110, 110, tid, ["8", frame]) for tid in (12, 13)]
        data["jdk.ExecutionSample"] = [Event(150, 150, tid, ["leaf"]) for tid in (12, 13)]
        row = analyze((), self.bounds, "RESPOND", data)
        self.assertEqual(row["workers"], dict(evalWaits=1, evalWaitNanos=60, evalStarts=1,
                                              evalExceptions=1, evalSamples=1, otherThreadSamples=1))
        data["jdk.ThreadStart"].pop(0)
        self.assertEqual(analyze((), self.bounds, "RESPOND", data)["workers"],
                         dict(unmatchedWaits=1, otherThreadSamples=2))

    def test_failed_export_after_match_end_cannot_hide_missing_buffered_events(self):
        row = "forge.Clock 10 11 8 0 100 INCOMPLETE\n"
        with TemporaryDirectory() as root:
            path = Path(root) / "events.txt"
            for tail in ("", "END 2\n", "END 1\n" + row):
                path.write_text(row + tail)
                with self.assertRaises(ValueError):
                    read(path)
            path.write_text(row + "END 1\n")
            self.assertEqual(read(path)["forge.Clock"], [Event(10, 11, 8, ["0", "100", "INCOMPLETE"])])

    def test_blocker_prediction_stays_under_the_outer_decision(self):
        outer = "forge.ai.AiController.declareAttackers"
        attack = "forge.ai.AiAttackController."
        predict = "forge.ai.ComputerUtil.predictNextCombat"
        declare = PHASE + "declareAttackersTurnBasedAction"
        setup = [attack + "choosePreferredDefenderPlayer", attack + "<init>", attack + "<init>", outer]
        reserve = [attack + "notNeededAsBlockers", attack + "declareAttackers", outer, declare]
        self.assertEqual(subwork("attackers", setup + [declare]), "chooseDefender")
        self.assertEqual(subwork("attackers", setup + [predict] + reserve), "reservePrediction")
        self.assertEqual(subwork("attackers", reserve), "otherReserve")
        self.assertEqual(subwork("attackers", [predict, attack + "shouldAttack", attack + "declareAttackers",
                                              outer, declare]), "otherAttack")

    def test_static_checks_require_the_immediate_callee_of_the_innermost_state_operation(self):
        static = "forge.game.GameAction.checkStaticAbilities"
        state = "forge.game.GameAction.checkStateEffects"
        self.assertEqual(subwork("state", [static, state]), "staticChecks")
        self.assertEqual(subwork("state", [state, static, state]), "otherState")
        self.assertEqual(subwork("state", [static, "forge.game.Game.fireEvent", state]), "otherState")

    def test_defender_rating_requires_a_direct_forecast_before_counting_blocker_work(self):
        prefix = "forge.ai.ComputerUtil."
        choice = [prefix + "evaluateBoardPosition",
                  "forge.ai.AiAttackController.choosePreferredDefenderPlayer"]
        rating = [prefix + "evaluateBoardPositionChanged"] + choice
        forecast = [prefix + "buildPredictedCombat", prefix + "predictNextCombat",
                    prefix + "predictNextCombatsRemainingLife"] + rating
        block = ["forge.ai.AiBlockController.assignBlockersForCombat"] + forecast
        self.assertEqual(defender_branch(choice), "boardLookup")
        self.assertEqual(defender_branch(block), "boardBlocking")
        self.assertEqual(defender_branch(forecast), "boardPredictionOther")
        self.assertEqual(defender_branch(block + ["forge.ai.CreatureEvaluator.evaluateCreature"] + rating),
                         "boardOnly")

    def test_static_filter_requires_direct_card_selection_within_the_current_layer(self):
        check = "forge.game.GameAction.checkStaticAbilities"
        state = [check, check, "forge.game.GameAction.checkStateEffects"]
        apply = ["forge.game.staticability.StaticAbilityContinuous.applyContinuousAbility",
                 "forge.game.staticability.StaticAbility.applyContinuousAbilityBefore"] + state
        select = ["forge.game.staticability.StaticAbilityContinuous.getAffectedCards"] + apply
        valid = ["forge.game.card.CardLists.getValidCards"]
        self.assertEqual(static_branch(valid + select), "filterAffected")
        self.assertEqual(static_branch(select), "otherAffected")
        self.assertEqual(static_branch(valid + apply), "otherContinuous")
        self.assertEqual(static_branch(valid + ["forge.game.Game.forEachCardInGame"] + state), "cardScan")
        self.assertEqual(static_branch(state), "otherStatic")
