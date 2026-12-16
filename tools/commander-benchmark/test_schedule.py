import gzip
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from copy import deepcopy

from schedule import audit_seed_history, build_schedule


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

    def test_preflight_checks_prior_blocks_and_trace_seeds_before_emitting_slots(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            plan = pod_plan()
            old = deepcopy(plan)
            old["blocks"][0]["seed"] = 55
            old["blocks"].append(dict(old["blocks"][0], seed=56))
            (root / "old.json").write_text(json.dumps(old))
            # A timed-out or truncated development game still exposes its seed.
            trace = root / "trace.jsonl"
            trace.write_bytes(b'{"type":"RUN_STARTED","seed":60}\n{"partial":"\xff')
            args = [sys.executable, str(Path(__file__).with_name("schedule.py")), "new.json",
                    "--prior-plan", "old.json", "--prior-trace", trace.name]
            plan["excludedSeeds"] = [(1 << 48) + 55]
            for missing in (56, 60):
                (root / "new.json").write_text(json.dumps(plan))
                rejected = subprocess.run(args, cwd=root, capture_output=True, text=True)
                self.assertEqual(rejected.returncode, 2)
                self.assertIn(f"seed {missing} missing", rejected.stderr)
                self.assertEqual(rejected.stdout, "")
                plan["excludedSeeds"].append(missing)
            (root / "new.json").write_text(json.dumps(plan))
            accepted = subprocess.run(args, cwd=root, capture_output=True, text=True, check=True)
            self.assertEqual(json.loads(accepted.stdout), build_schedule(plan))
            trace.write_text('{"type":"RUN_STARTED","seed":null}\n')
            self.assertEqual(subprocess.run(args, cwd=root, capture_output=True).returncode, 2)

    def test_inventory_audit_checks_each_source_and_rejects_unusable_history(self):
        plan = pod_plan()
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "history.json"
            history = {"version": "COMMANDER_SEED_HISTORY_V1",
                       "sources": {"timed out": [(1 << 48) - 1], "archived": [55, 56]}}
            path.write_text(json.dumps(history))
            plan["excludedSeeds"].append(55)
            with self.assertRaisesRegex(ValueError, "archived seed 56 missing"):
                audit_seed_history(plan, [], [], [path])
            plan["excludedSeeds"].append(56)
            audit_seed_history(plan, [], [], [path])
            for sources in ({}, {"unavailable": []}, {"": [55]}, {"bad": [True]}, {"bad": [None]}):
                with self.subTest(sources=sources), self.assertRaises(ValueError):
                    path.write_text(json.dumps(dict(history, sources=sources)))
                    audit_seed_history(plan, [], [], [path])

    def test_preflight_checks_compressed_traces_and_every_export_input(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            trace = root / "raw.jsonl.gz"
            trace.write_bytes(gzip.compress(b'{"type":"RUN_STARTED","seed":48}\n{"partial":"\xff'))
            inputs = [{"type": "RUN_STARTED", "seed": 49, "observationSeed": 111},
                      {"type": "RUN_STARTED", "seed": 50}]
            manifest = root / "manifest.json.gz"
            manifest.write_bytes(gzip.compress(json.dumps({"datasetSchemaVersion": 2, "inputs": inputs}).encode()))
            args = [sys.executable, str(Path(__file__).with_name("schedule.py")), "new.json",
                    "--prior-trace", trace.name, "--prior-manifest", manifest.name]
            plan = pod_plan()
            for seed in (48, 49, 50):
                (root / "new.json").write_text(json.dumps(plan))
                run = subprocess.run(args, cwd=root, capture_output=True, text=True)
                self.assertEqual(run.returncode, 2)
                self.assertIn(f"seed {seed} missing", run.stderr)
                self.assertEqual(run.stdout, "")
                plan["excludedSeeds"].append((1 << 48) + seed)
            (root / "new.json").write_text(json.dumps(plan))
            output = subprocess.check_output(args, cwd=root)
            self.assertEqual(json.loads(output), build_schedule(plan))

    def test_incomplete_or_unknown_dataset_inputs_block_preflight(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "manifest.json"
            known = {"type": "RUN_STARTED", "seed": -1}
            for inputs in ([], [known, {"type": "RUN_STARTED", "seed": None}],
                           [known, {"type": "RUN_FINISHED", "seed": -1}]):
                path.write_text(json.dumps({"datasetSchemaVersion": 1, "inputs": inputs}))
                with self.subTest(inputs=inputs), self.assertRaises(ValueError):
                    audit_seed_history(pod_plan(), [], [], prior_manifests=[path])
