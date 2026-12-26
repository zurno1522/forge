import unittest

from attribute import category, PHASE, PICKER, reconcile


class AttributionTest(unittest.TestCase):
    def setUp(self):
        self.root = [PHASE + "devAdvanceToPhase", PICKER + "rolloutMain"]
        self.attack = PHASE + "declareAttackersTurnBasedAction"
        self.trigger = "forge.game.trigger.TriggerHandler.runTrigger"
        self.resolve = "forge.game.zone.MagicStack.resolveStack"

    def test_innermost_operation_wins_once_even_during_declaration(self):
        for frames, result in [
            ([self.resolve, self.trigger, self.attack], "resolution"),
            ([self.trigger, self.resolve, self.attack], "trigger"),
            (["forge.game.GameAction.checkStateEffects", self.resolve], "state"),
            (["forge.game.GameAction.dealDamage", self.trigger], "damage"),
            (["forge.ai.ComputerUtilCombat.damageIfUnblocked", self.attack], "attackers"),
            ([PHASE + "declareBlockersTurnBasedAction"], "blockers"),
        ]:
            with self.subTest(frames=frames):
                self.assertEqual(category(frames + self.root, "rolloutMain"), result)

    def test_work_above_advance_does_not_influence_category(self):
        self.assertEqual(category([PHASE + "onPhaseBegin"] + self.root + [self.attack],
                                  "rolloutMain"), "residual")
        for frames in ([], [self.attack], self.root):
            with self.assertRaisesRegex(ValueError, "missing advance or wrong"):
                category(frames, "rolloutRespond")

    def test_sparse_coverage_and_multiple_samples_in_a_single_advance(self):
        groups = [("MAIN", []), ("MAIN", [(1, 55, 2), (1, 56, 2)])]
        tail = " ".join(self.root)
        rows = [f"FRAME 1 56 2 {self.trigger} {self.attack} {tail}", f"FRAME 1 55 2 {self.attack} {tail}"]
        self.assertEqual(reconcile(groups, rows), {("MAIN", "sampled"): 1, ("MAIN", "unsampled"): 1,
                                                  ("MAIN", "attackers"): 1, ("MAIN", "trigger"): 1})

    def test_frame_projection_must_match_each_caller_sample_exactly_once(self):
        key = (1, 55, 2)
        groups = [("MAIN", [key])]
        row = "FRAME 1 55 2 " + " ".join(self.root)
        for rows in ([], [row, row], [row.replace("55 2", "55 3")], [row.replace("55 2", "56 2")]):
            with self.subTest(rows=rows), self.assertRaises(ValueError):
                reconcile(groups, rows)
        with self.assertRaisesRegex(ValueError, "ambiguous sample"):
            reconcile(groups + groups, [row])
