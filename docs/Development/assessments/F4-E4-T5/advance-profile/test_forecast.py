import unittest

from forecast import inventory, origin
from live import Event


class ForecastOriginTest(unittest.TestCase):
    forecast = "forge.ai.ComputerUtil.predictNextCombat"
    life = "forge.ai.ComputerUtil.predictNextCombatsRemainingLife"
    board = "forge.ai.ComputerUtil.evaluateBoardPositionChanged"
    defender = "forge.ai.AiAttackController.choosePreferredDefenderPlayer"

    def test_does_not_count_nested_board_evaluation_twice(self):
        inner = [self.forecast, self.life, self.board, self.defender]
        reserve = [self.forecast, self.life, self.life, "forge.ai.AiAttackController.notNeededAsBlockers"]
        self.assertEqual(origin(inner), "boardDuringDefenderChoice")
        self.assertEqual(origin(inner + reserve), "reserve")
        self.assertEqual(origin(inner + inner[:-1]), "boardOther")

    def test_thread_membership_requires_an_evaluation_start_and_an_in_match_sample(self):
        frames = [self.forecast, self.life, self.board]
        data = {"forge.Clock": [Event(100, 102, 1, ["-1"]), Event(130, 132, 1, ["0"])],
                "jdk.ThreadStart": [Event(105, 105, 10, ["1", "forge.ai.AiController.chooseSpellAbilitiesToPlayFromList"])],
                "jdk.ExecutionSample": [Event(t, t, thread, frames) for t, thread in
                                        [(102, 1), (110, 1), (115, 10), (125, 10), (130, 10)]]}
        self.assertEqual(inventory(data), [
            dict(origin="boardOther", evaluationThreadStart=False, samples=1),
            dict(origin="boardOther", evaluationThreadStart=True, samples=2)])
        data["jdk.ExecutionSample"].append(Event(115, 115, 11, ["INCOMPLETE"]))
        with self.assertRaisesRegex(ValueError, "incomplete"):
            inventory(data)
