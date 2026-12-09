import unittest
from copy import deepcopy

from schedule import build_schedule


def pod_plan():
    return {"version": "COMMANDER_PLAN_V1", "executionConfigDigest": "e" * 64, "decks": [c * 64 for c in "abcd"],
            "partition": "development", "condition": "H/M", "excludedSeeds": [-1],
            "blocks": [{"seed": 19, "opponentOrder": 0, "candidateFirst": True}]}


class ScheduleTest(unittest.TestCase):
    def test_all_orders_pair_seats_seed_and_policies_and_balance_launch_order(self):
        plan = pod_plan()
        plan["blocks"] = [dict(plan["blocks"][0], seed=i, opponentOrder=i) for i in range(6)]
        slots = build_schedule(plan)["slots"]
        self.assertEqual(len({s["id"] for s in slots}), 48)
        self.assertEqual(len({tuple(s["seats"]) for s in slots}), 24)
        for first, second in zip(slots[::2], slots[1::2]):
            pos = first["rotation"]
            self.assertEqual(first["arm"], "control" if pos % 2 else "candidate")
            control, candidate = sorted([first, second], key=lambda s: s["arm"], reverse=True)
            self.assertEqual(control["seats"], candidate["seats"])
            self.assertEqual(control["seed"], candidate["seed"])
            self.assertEqual(candidate["seats"][pos], plan["decks"][0])
            self.assertEqual(candidate["focalSeat"], pos + 1)
            self.assertEqual(control["policies"], ["H"] * 4)
            self.assertEqual(candidate["policies"], ["M" if i == pos else "H" for i in range(4)])

    def test_same_policy_qualification_keeps_distinct_assignments(self):
        plan = pod_plan()
        plan["condition"] = "H/H"
        slots = build_schedule(plan)["slots"]
        self.assertTrue(all(s["policies"] == ["H"] * 4 for s in slots))
        self.assertEqual({s["arm"] for s in slots}, {"control", "candidate"})

    def test_aliases_of_historical_and_within_partition_seeds_are_refused(self):
        plan = pod_plan()
        plan["blocks"][0]["seed"] = (1 << 48) - 1
        with self.assertRaisesRegex(ValueError, "seed reused"):
            build_schedule(plan)
        plan = pod_plan()
        plan["blocks"].append(dict(plan["blocks"][0], seed=(1 << 48) + 19))
        with self.assertRaisesRegex(ValueError, "seed reused"):
            build_schedule(plan)

    def test_invalid_inputs_do_not_generate_a_partial_schedule(self):
        for field, value in [("seed", True), ("seed", 1 << 63), ("opponentOrder", -1),
                             ("candidateFirst", 0)]:
            plan = pod_plan()
            plan["blocks"].append(dict(plan["blocks"][0], seed=20))
            plan["blocks"][-1][field] = value
            with self.subTest(field=field), self.assertRaises(ValueError):
                build_schedule(plan)
        plan = pod_plan()
        copy = deepcopy(plan)
        copy["decks"].reverse()
        self.assertNotEqual(build_schedule(plan)["planDigest"], build_schedule(copy)["planDigest"])
