import unittest

from wait_matrix import compare, VMS, SEEDS


class PairedWaitCost(unittest.TestCase):
    def setUp(self):
        self.data = []
        for vm in VMS:
            for seed in SEEDS:
                for order in (0, 1):
                    active = bool((seed + order) % 2) != vm.endswith("B")
                    # A 6 ms VM difference reverses on the second block. The
                    # incremental cost of recording is 2 ms in both blocks.
                    cpu = 20 + order * 5
                    waits = None
                    if vm.startswith("waits"):
                        cpu += 6 if vm.endswith("A") else -6
                        if active:
                            cpu += 2 if seed >= 0 else 40
                            waits = dict(priorityNanos=4000, controllerNanos={"wait": 4000},
                                         getNanos=dict(before=500, during=2000, after=1500, neverEntered=0),
                                         workerNanos=2200, getOutcomes={"RETURNED": 11}, workerOutcomes={"returned": 11},
                                         evaluationsPerCall={"0": 39, "1": 11})
                    row = dict(vm=vm, seed=seed, order=order, mode="active" if active else "dormant",
                               cpu=cpu * 10**6, wall=cpu * 2 * 10**6, native=5000000,
                               defender=1, nextRandom=seed, calls=[12, 14, 12, 12],
                               capture=[232, 8, 2] if active else [])
                    self.data.append(dict(turn=row, waits=waits))

    def test_match_order_then_remove_dormant_difference_without_warmup(self):
        result = compare(reversed(self.data))
        self.assertEqual(result["cpu"]["active"]["firstBlockMedianMs"], 8)
        self.assertEqual(result["cpu"]["active"]["secondBlockMedianMs"], -4)
        self.assertEqual(result["cpu"]["incremental"]["medianMs"], 2)
        self.assertEqual(result["wall"]["incremental"]["medianMs"], 4)
        self.assertEqual(result["evaluations"], 264)

    def test_equal_totals_cannot_mask_different_worker_multiplicity(self):
        self.data[0]["waits"]["evaluationsPerCall"] = {"0": 40, "1": 9, "2": 1}
        with self.assertRaisesRegex(ValueError, "worker coverage"):
            compare(self.data)

    def test_subtotals_must_reconcile_even_when_the_controller_total_is_intact(self):
        self.data[0]["waits"]["getNanos"]["before"] += 1
        with self.assertRaisesRegex(ValueError, "get partition"):
            compare(self.data)
