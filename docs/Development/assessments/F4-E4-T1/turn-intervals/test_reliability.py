import unittest

from reliability import BLOCKS, ORDERS, RUNS, SEEDS, compare, number, reference


class FixedReliability(unittest.TestCase):
    def setUp(self):
        expected = reference()
        self.environment = dict(schedule=[[run, vm] for run, vms in RUNS.items() for vm in vms],
                                builds={"toggle": "toggle", "waits": "waits"})
        self.samples = []
        for run, vms in RUNS.items():
            for vm in vms:
                rows = []
                for block in BLOCKS:
                    for seed in SEEDS:
                        for order in ORDERS:
                            wall = 500 if block < 2 else 100
                            rows.append(dict(seed=seed, block=block, order=order, game=number(block, seed, order),
                                             wall=wall*10**6, cpu=50000000, native=90000000,
                                             behavior=expected[vm, seed, order]))
                self.samples.append(dict(run=run, vm=vm, build=vm[:-1], rows=rows))

    def test_missing_or_swapped_block_cannot_pass_as_a_repeat_of_the_same_seed(self):
        rows = self.samples[0]["rows"]
        rows[48]["game"] = rows[24]["game"]
        with self.assertRaisesRegex(ValueError, "shifted"):
            compare(self.samples, self.environment)
        rows[48]["game"] = 49
        rows.pop()
        with self.assertRaisesRegex(ValueError, "missing"):
            compare(self.samples, self.environment)

    def test_fresh_repeat_requires_matching_behavior_build_and_launch_order(self):
        self.samples[-1]["build"] = "recompiled"
        with self.assertRaisesRegex(ValueError, "changed build"):
            compare(self.samples, self.environment)
        self.samples[-1]["build"] = "waits"
        self.samples[-1]["rows"][1]["behavior"] = "changed"
        with self.assertRaisesRegex(ValueError, "foreign"):
            compare(self.samples, self.environment)
        self.samples.reverse()
        with self.assertRaisesRegex(ValueError, "launch order"):
            compare(self.samples, self.environment)

    def test_consistent_samples_still_have_to_match_the_launcher(self):
        for sample in self.samples:
            if sample["build"] == "toggle":
                sample["build"] = "other"
        with self.assertRaisesRegex(ValueError, "differ from launch record"):
            compare(self.samples, self.environment)
        self.environment["builds"]["toggle"] = "other"
        self.environment["schedule"].reverse()
        with self.assertRaisesRegex(ValueError, "recorded launch order"):
            compare(self.samples, self.environment)

    def test_warmups_excluded_and_one_unstable_vm_disqualifies_whole_comparison(self):
        result = compare(self.samples, self.environment)
        self.assertEqual(result["status"], "PASSED")
        self.assertEqual(result["runs"]["first"]["wall"]["windows"]["toggleA"]["firstMs"], 500)
        for row in self.samples[0]["rows"]:
            if row["block"] == 3:
                row["wall"] += 3000000
        result = compare(self.samples, self.environment)
        self.assertEqual(result["status"], "INCONCLUSIVE")
        self.assertEqual(result["issues"], [["first", "toggleA", "drift"]])

    def test_large_opposing_differences_do_not_disappear_in_signed_median(self):
        for row in self.samples[0]["rows"]:
            if row["block"] == 2 and row["order"] == 0:
                row["wall"] += 6000000
        result = compare(self.samples, self.environment)
        group = result["runs"]["first"]["wall"]["pairs"]["A2"]["adjusted"]
        self.assertEqual(group["medianMs"], 0)
        self.assertEqual(group["medianAbsMs"], 6)
        self.assertIn(["first", "A2", "variability"], result["issues"])
