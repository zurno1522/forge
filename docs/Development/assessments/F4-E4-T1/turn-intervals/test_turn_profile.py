import unittest

from turn_profile import ACTIONS, ATTACK, EVAL, PHASE, measure
from live import Event, Turn


class ProfileTurns(unittest.TestCase):
    def setUp(self):
        self.turn = Turn(7, 100, 200)
        priority = next(frame for frame, label in ACTIONS.items() if label == "priority")
        self.data = {
            "forge.EvaluationWait": [Event(110, 150, 1, ["3", "false", "true"])],
            "jdk.ThreadStart": [Event(109, 109, 3, ["1", EVAL])],
            "jdk.ExecutionSample": [
                Event(100, 100, 1, [priority]), Event(200, 200, 1, [priority]),
                Event(111, 111, 3, []), Event(150, 150, 3, []),
                Event(170, 170, 1, [PHASE + "checkStateBasedEffects", priority]),
            ],
        }

    def test_boundary_and_nested_work_are_not_double_counted(self):
        result = measure(self.data, self.turn, 1)
        self.assertEqual(result["residualNanos"], 60)
        self.assertEqual(result["samples"], {"main.priority": 1, "worker.evaluation": 1, "otherThread": 1})

    def test_wrong_parent_or_copied_wait_stays_unattributed(self):
        for field in (self.data["jdk.ThreadStart"][0].fields, self.data["forge.EvaluationWait"][0].fields):
            original = field[:]
            field[:] = ["2", EVAL] if len(field) == 2 else ["3", "true", "true"]
            result = measure(self.data, self.turn, 1)
            self.assertEqual(result["residualNanos"], 100)
            self.assertEqual(result["waits"]["unmatchedNanos"], 40)
            self.assertNotIn("worker.evaluation", result["samples"])
            field[:] = original

    def test_pool_wait_counts_once_for_multiple_workers_and_nested_wait_is_excluded(self):
        self.data["forge.EvaluationWait"].extend([
            Event(160, 190, 1, ["-1", "false", "true"]),
            Event(120, 140, 3, ["-1", "false", "true"])])
        for thread in (7, 8):
            self.data["jdk.ThreadStart"].append(Event(161, 161, thread, ["1", ATTACK]))
            self.data["jdk.ExecutionSample"].append(Event(170, 170, thread, []))
        result = measure(self.data, self.turn, 1)
        self.assertEqual(result["residualNanos"], 30)
        self.assertEqual(result["samples"]["worker.attack"], 2)

    def test_overlapping_or_cross_turn_wait_stops_attribution(self):
        for bounds in [(130, 170), (170, 201)]:
            self.data["forge.EvaluationWait"].append(Event(*bounds, 1, ["4", "false", "true"]))
            with self.assertRaisesRegex(ValueError, "overlapping or unbounded"):
                measure(self.data, self.turn, 1)
            self.data["forge.EvaluationWait"].pop()


class PriorityPaths(unittest.TestCase):
    def test_require_nested_caller_order_and_count_recursion_once(self):
        from turn_profile import BONUS, REPLACE, SCORE, SORT, UNTAP, priority_path
        path = [REPLACE, REPLACE, UNTAP, SCORE, SORT, BONUS]
        observed = priority_path(path)
        self.assertEqual(observed["fromBlockerBonus"], 1)
        self.assertEqual(observed["replacement"], 1)
        self.assertEqual(priority_path(list(reversed(path)))["sortScoreUntapReplacement"], 0)
        self.assertEqual(priority_path([BONUS, *path[:-1]])["fromBlockerBonus"], 0)
        self.assertEqual(priority_path(["INCOMPLETE", *path]), {"incomplete": 1})

    def test_innermost_replacement_skips_handler_helpers_and_preserves_missing_callers(self):
        from turn_profile import REPLACE, UNTAP, priority_path
        helper = "forge.game.replacement.ReplacementHandler.cantHappenCheck"
        nested = priority_path([REPLACE, helper, UNTAP, REPLACE, "forge.ai.AiController.landEntersTapped"])
        self.assertEqual(nested["repeatedLookupFrame"], 1)
        self.assertEqual(nested["caller." + UNTAP], 1)
        self.assertEqual(sum(v for k, v in nested.items() if k.startswith("caller.")), 1)
        self.assertEqual(priority_path([REPLACE, helper])["caller.unknown"], 1)


class PriorityRoutes(unittest.TestCase):
    def setUp(self):
        self.entry = [
            "forge.ai.AiController.chooseSpellAbilityToPlayImpl",
            "forge.ai.AiController.chooseSpellAbilityToPlaySession",
            "forge.ai.AiController.chooseSpellAbilityToPlayNative",
            "forge.ai.AiController.chooseSpellAbilityToPlayWithContext",
            "forge.ai.PlayerControllerAi.chooseSpellAbilityToPlayWithContext",
        ]
        self.card = [
            "forge.game.card.Card.getAllPossibleAbilities",
            "forge.ai.ComputerUtilAbility.getSpellAbilities",
            "forge.ai.AiController.getSpellAbilityToPlay",
            *self.entry,
        ]

    def test_disjoint_sample_counts_follow_outer_caller_and_ignore_other_threads(self):
        from turn_profile import ALTERNATIVES, ZONE_CHECK
        alt = [ZONE_CHECK, ALTERNATIVES, "forge.game.card.Card.lambda$getAllPossibleAbilities$4"]
        nested = [*alt, "forge.game.spellability.Spell.canPlay",
                  "forge.game.card.Card.lambda$getAllPossibleAbilities$5"]
        data = {"forge.EvaluationWait": [], "jdk.ThreadStart": [], "jdk.ExecutionSample": [
            Event(120, 120, 1, [*alt, *self.card]),
            Event(130, 130, 1, [*nested, *self.card]),
            Event(140, 140, 1, [*alt, "forge.ai.AiController.chooseBestLandToPlay", *self.entry]),
            Event(150, 150, 1, [*alt, *self.card[1:]]),
            Event(160, 160, 2, [*alt, *self.card]),
            Event(170, 170, 1, [*alt, *self.card, "INCOMPLETE"]),
        ]}
        result = measure(data, Turn(7, 100, 200), 1)
        self.assertEqual(result["routes"], {"enumeration.card.alternative.zoneCheck": 1,
                                          "enumeration.card.playability": 1, "landChoice": 1,
                                          "enumeration.other": 1})
        self.assertEqual(result["priority"]["complete"], 4)
        self.assertEqual(result["samples"]["main.incomplete"], 1)

    def test_nonadjacent_zone_check_and_unresolved_priority_are_preserved(self):
        from turn_profile import ALTERNATIVES, ZONE_CHECK, priority_route
        self.assertEqual(priority_route([ZONE_CHECK, "forge.game.GameAction.checkStaticAbilities",
                                         ALTERNATIVES, *self.card]), "enumeration.card.alternative.other")
        self.assertEqual(priority_route([*self.card, *self.entry]), "unresolved")
        self.assertEqual(priority_route(self.entry[1:]), "unresolved")
