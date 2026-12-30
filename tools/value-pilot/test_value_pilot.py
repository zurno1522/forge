"""Unit, dataset-integrity, calibration, and live Java-vs-Python parity tests for tools/value-pilot."""
import json
import math
from pathlib import Path
import random
import subprocess
import tempfile
import unittest

from dataset import load_verified_snapshots, split_by_block
from schema import (
    CONTRACT_VERSION,
    FEATURE_COUNT,
    FEATURE_NAMES,
    delta_from_probabilities,
    predict_probabilities,
    validate_model,
)
from train import train_and_export, write_checkpoint

REPO_ROOT = Path(__file__).resolve().parents[2]


def _make_feature_row(rng, winning_rel_seat):
    feats = [0.0] * FEATURE_COUNT
    feats[0] = float(rng.randint(2, 18))  # turn_number
    feats[1] = float(rng.randint(0, 1))   # is_own_turn
    feats[3] = 3.0                        # phase_code = MAIN2
    feats[4] = 4.0                        # alive_players
    feats[6] = float(rng.randint(1, 6))   # own_hand_nonland_count
    feats[15] = float(rng.randint(0, 3))  # own_exile_playable_count
    for k in range(4):
        base = 16 + 14 * k
        bonus = 18.0 if k == winning_rel_seat else 0.0
        feats[base] = 1.0
        feats[base + 1] = 20.0 + bonus + rng.uniform(-6.0, 6.0)       # life
        feats[base + 4] = float(rng.randint(2, 7))                    # hand_size
        feats[base + 6] = 4.0 + (2.0 if k == winning_rel_seat else 0.0) + rng.uniform(-1.0, 1.0)
        feats[base + 9] = 2.0 + (3.0 if k == winning_rel_seat else 0.0)
        feats[base + 10] = 4.0 + (10.0 if k == winning_rel_seat else 0.0) + rng.uniform(-3.0, 3.0)
        feats[base + 11] = feats[base + 10]
        feats[base + 13] = 1.0 if k == winning_rel_seat else float(rng.randint(0, 1))
    return feats


class ValuePilotTest(unittest.TestCase):
    def test_feature_names_match_java_contract_verbatim(self):
        java_src = (REPO_ROOT / "forge-ai/src/main/java/forge/ai/simulation/ValueStateFeatures.java").read_text()
        for name in FEATURE_NAMES[:16]:
            self.assertIn(f'names.add("{name}")', java_src)
        self.assertEqual(len(FEATURE_NAMES), 72)
        self.assertEqual(len(set(FEATURE_NAMES)), 72)

    def test_verified_snapshot_ingestion_excludes_non_normal_and_splits_by_block(self):
        rng = random.Random(7)
        plan_digest = "a" * 64
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            slots = [
                ("0/0/control", "NORMAL", "WIN", 2),
                ("0/0/candidate", "NORMAL", "WIN", 1),
                ("1/0/control", "NORMAL", "WIN", 3),
                ("1/0/candidate", "TIMEOUT", None, None),
                ("2/0/control", "NORMAL", "DRAW", None),
                ("2/0/candidate", "CHILD_FAILURE", None, None),
                ("3/0/candidate", "NORMAL", "WIN", 4),
            ]
            for slot_id, status, outcome, winner in slots:
                slot_dir = root / plan_digest / slot_id
                slot_dir.mkdir(parents=True)
                receipt = {
                    "version": "COMMANDER_ATTEMPT_V1",
                    "planDigest": plan_digest,
                    "result": {
                        "id": slot_id,
                        "status": status,
                        "outcome": outcome,
                        "winnerSeat": winner,
                        "startingSeat": 1,
                    },
                }
                (slot_dir / "attempt.json").write_text(json.dumps(receipt))
                lines = []
                for obs_seat in range(1, 5):
                    rel = [((obs_seat - 1 + k) % 4) + 1 for k in range(4)]
                    win_rel = rel.index(winner) if winner is not None else 0
                    lines.append(json.dumps({
                        "version": CONTRACT_VERSION,
                        "planDigest": plan_digest,
                        "slot": slot_id,
                        "seed": 123,
                        "turn": 5,
                        "activeSeat": 1,
                        "observerSeat": obs_seat,
                        "relativeSeats": rel,
                        "features": _make_feature_row(rng, win_rel),
                    }))
                (slot_dir / "value-snapshots.jsonl").write_text("\n".join(lines) + "\n")

            rows, stats = load_verified_snapshots([root], arms="all")
            self.assertEqual(stats["admitted_games"], 4)
            self.assertEqual(stats["skipped_non_normal"], 2)
            self.assertEqual(stats["skipped_draws"], 1)
            self.assertEqual(len(rows), 16)
            # Check relative-seat target mapping for slot 0/0/control (winnerSeat = 2):
            # observer 1 -> rel [1,2,3,4] -> target 1; observer 2 -> rel [2,3,4,1] -> target 0.
            c_rows = [r for r in rows if r["slot"] == "0/0/control"]
            by_obs = {r["observer_seat"]: r["target"] for r in c_rows}
            self.assertEqual(by_obs, {1: 1, 2: 0, 3: 3, 4: 2})

            # Candidate-only arm filter
            cand_rows, cand_stats = load_verified_snapshots([root], arms="candidate")
            self.assertEqual(cand_stats["admitted_games"], 2)
            self.assertTrue(all(r["arm"] == "candidate" for r in cand_rows))

            # Block-level split never mixes a block across train and val
            train_rows, val_rows, _ = split_by_block(rows, val_fraction=0.35)
            train_blocks = {r["block_id"] for r in train_rows}
            val_blocks = {r["block_id"] for r in val_rows}
            self.assertTrue(train_blocks and val_blocks)
            self.assertTrue(train_blocks.isdisjoint(val_blocks))

    def test_pure_gbdt_training_calibration_and_live_java_parity(self):
        rng = random.Random(2026)
        rows = []
        for block in range(10):
            for _ in range(16):
                target = rng.randint(0, 3)
                rows.append({
                    "block_id": f"plan:{block}",
                    "features": _make_feature_row(rng, target),
                    "target": target,
                })
        train_rows, val_rows, _ = split_by_block(rows, val_fraction=0.25)

        ai_classes = REPO_ROOT / "forge-ai/target/classes"
        if not (ai_classes / "forge/ai/simulation/ValueModel.class").is_file():
            self.skipTest("forge-ai classes not compiled yet")
        cp = ":".join(str(REPO_ROOT / p) for p in (
            "forge-ai/target/classes",
            "forge-game/target/classes",
            "forge-core/target/classes",
        ))

        for blend_mode in ("PROB_CENTERED", "LOGIT_CENTERED"):
            model = train_and_export(
                train_rows,
                val_rows,
                backend="pure",
                n_estimators=10,
                max_depth=3,
                learning_rate=0.15,
                min_samples_leaf=4,
                l2_reg=1.0,
                blend_mode=blend_mode,
                blend_weight=400.0,
                calibrate=True,
            )
            validate_model(model)
            val_loss = model["training"]["valMetricsCalibrated"]["logLoss"]
            # Must substantially beat uniform 4-seat baseline ln(4) ≈ 1.386
            self.assertLess(val_loss, math.log(4.0) - 0.3)

            with tempfile.TemporaryDirectory() as tmp:
                model_path = Path(tmp) / "model.json"
                vectors_path = Path(tmp) / "vectors.jsonl"
                write_checkpoint(model, model_path)
                test_vectors = [r["features"] for r in val_rows[:25]]
                vectors_path.write_text(
                    "\n".join(json.dumps({"features": v}) for v in test_vectors) + "\n",
                    encoding="utf-8",
                )
                proc = subprocess.run(
                    ["java", "-cp", cp, "forge.ai.simulation.ValueModel",
                     str(model_path), str(vectors_path)],
                    capture_output=True,
                    text=True,
                    timeout=30,
                )
                self.assertEqual(proc.returncode, 0, proc.stderr)
                java_lines = [json.loads(line) for line in proc.stdout.splitlines() if line.strip()]
                self.assertEqual(len(java_lines), len(test_vectors))
                for vec, java_out in zip(test_vectors, java_lines):
                    py_probs = predict_probabilities(model, vec)
                    py_delta = delta_from_probabilities(model, py_probs)
                    for c in range(4):
                        self.assertAlmostEqual(
                            java_out["probs"][c], py_probs[c], delta=1e-6,
                            msg=f"Java/Python probability mismatch on class {c} ({blend_mode})",
                        )
                    self.assertEqual(
                        java_out["delta"], py_delta,
                        msg=f"Java/Python residual delta mismatch ({blend_mode})",
                    )

    def test_prepare_pilot_samples_disjoint_seeds_and_excludes_prior_plans(self):
        from prepare_pilot_run import gather_excluded_seeds, sample_blocks
        from schedule import effective_seed

        excluded = gather_excluded_seeds()
        self.assertGreater(len(excluded), 50)
        blocks = sample_blocks(20, excluded, rng=random.Random(123))
        self.assertEqual(len(blocks), 20)
        excluded_eff = {effective_seed(s) for s in excluded}
        sampled_eff = [effective_seed(b["seed"]) for b in blocks]
        self.assertEqual(len(set(sampled_eff)), 20)
        self.assertTrue(excluded_eff.isdisjoint(sampled_eff))
        for b in blocks:
            self.assertIn(b["opponentOrder"], range(6))
            self.assertIsInstance(b["candidateFirst"], bool)


if __name__ == "__main__":
    unittest.main()
