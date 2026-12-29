import unittest
from copy import deepcopy

from strategy_schedule import align, preview, refocus
from test_schedule import pod_plan


class StrategyScheduleTest(unittest.TestCase):
    def test_every_focal_deck_keeps_the_absolute_pod_and_arm_order(self):
        plan = pod_plan()
        plan["blocks"] = [dict(seed=i, opponentOrder=i % 6, candidateFirst=i < 6) for i in range(12)]
        original = deepcopy(plan)
        for deck in plan["decks"]:
            shifted = refocus(plan, deck)
            matches = align(plan, shifted)
            self.assertEqual(len(matches), 48)
            for before, after in matches:
                for source, target in zip(before, after):
                    self.assertEqual((source["seed"], source["seats"], source["arm"]),
                                     (target["seed"], target["seats"], target["arm"]))
                    pos = target["seats"].index(deck)
                    self.assertEqual(target["focalSeat"], pos + 1)
                    self.assertEqual(target["policies"], ["M" if i == pos and source["arm"] == "candidate"
                                                         else "H" for i in range(4)])
                    if deck != plan["decks"][0]:
                        self.assertNotEqual(source["id"], target["id"])
        self.assertEqual(plan, original)
        report = preview(plan)
        self.assertEqual((report["blocks"], report["plannedPairs"], report["repeatedControlAssignments"]),
                         (12, 192, 144))

    def test_matching_rejects_changed_order_seeds_or_runtime_even_if_slot_ids_match(self):
        plan = pod_plan()
        for field, value in (("opponentOrder", 1), ("candidateFirst", False), ("seed", 19 + 2**48)):
            changed = deepcopy(plan)
            changed["blocks"][0][field] = value
            with self.subTest(field=field), self.assertRaises(ValueError):
                align(plan, changed)
        with self.assertRaisesRegex(ValueError, "runtime binding"):
            align(plan, dict(plan, executionConfigDigest="f" * 64))
        for partition in ("calibration", "evaluation"):
            with self.assertRaisesRegex(ValueError, "development"):
                preview(dict(plan, partition=partition))
