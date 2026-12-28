import unittest

from warmup_review import HERE, load_matrix, windows


class WarmupReview(unittest.TestCase):
    def test_drift_uses_both_positions_per_seed_and_keeps_startup_out_of_measured_windows(self):
        data = load_matrix(HERE / "matrix.jsonl")
        for record in data:
            turn = record["turn"]
            # A large initial cold turn, then an early window with a
            # position effect and a slower late window in only one JVM.
            cold = turn["seed"] < 0
            delay = 25 if turn["seed"] >= 6 and turn["vm"] == "waitsB" else 0
            turn["wall"] = ((3000 if cold else 1000) + delay + 10 * turn["order"]) * 10**6
        result = windows(reversed(data), cpu_probe=False)
        self.assertEqual(result["byJvm"]["waitsB"]["wall"],
                         dict(firstMs=3000, earlyMs=1005, lateMs=1030, lateMinusEarlyMs=25))
        self.assertEqual(result["byJvm"]["waitsA"]["wall"]["lateMinusEarlyMs"], 0)
        self.assertEqual(result["baselineOrderWall"]["late"]["medianMs"], 0)
        self.assertEqual(result["baselineOrderWall"]["late"]["medianAbsMs"], 10)

    def test_cpu_experiment_cannot_silently_lose_compilation_evidence(self):
        data = load_matrix(HERE / "cpu.jsonl")
        data[1]["controller"]["compilerEndMs"] = -1
        with self.assertRaisesRegex(ValueError, "compiler clock"):
            windows(data, cpu_probe=True)
