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
    CONTRACT_VERSION_V1,
    CONTRACT_VERSION_V2,
    FEATURE_COUNT,
    FEATURE_NAMES,
    V1_FEATURE_COUNT,
    V1_FEATURE_NAMES,
    V2_FEATURE_COUNT,
    V2_FEATURE_NAMES,
    delta_from_probabilities,
    predict_probabilities,
    validate_model,
)
from train import train_and_export, write_checkpoint

REPO_ROOT = Path(__file__).resolve().parents[2]


def _make_feature_row(rng, winning_rel_seat, contract=CONTRACT_VERSION_V2):
    from inspect_model import recompute_v2_derived

    n = V2_FEATURE_COUNT if contract == CONTRACT_VERSION_V2 else V1_FEATURE_COUNT
    feats = [0.0] * n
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
        if contract == CONTRACT_VERSION_V2:
            v2_base = 72 + 7 * k
            feats[v2_base] = float(rng.randint(0, 3))
            feats[v2_base + 1] = 6.0 + (8.0 if k == winning_rel_seat else 0.0)
            feats[v2_base + 2] = float(rng.randint(0, 3))
            feats[v2_base + 3] = 1.0 + (2.0 if k == winning_rel_seat else 0.0)
            feats[v2_base + 4] = 1.0 if k == winning_rel_seat else 0.0
            feats[v2_base + 5] = feats[base + 10] * 0.5
            feats[v2_base + 6] = 1.0 if k == winning_rel_seat else 0.0
    if contract == CONTRACT_VERSION_V2:
        recompute_v2_derived(feats)
    return feats


class ValuePilotTest(unittest.TestCase):
    def test_feature_names_match_java_contract_verbatim(self):
        from schema import _SEAT_SUFFIXES_V1, _SEAT_SUFFIXES_V2_EXTRA

        java_src = (REPO_ROOT / "forge-ai/src/main/java/forge/ai/simulation/ValueStateFeatures.java").read_text()
        for name in V1_FEATURE_NAMES[:16]:
            self.assertIn(f'names.add("{name}")', java_src)
        for suffix in (*_SEAT_SUFFIXES_V1, *_SEAT_SUFFIXES_V2_EXTRA):
            self.assertIn(f'"{suffix}"', java_src)
        for name in V2_FEATURE_NAMES[100:]:
            self.assertIn(f'names.add("{name}")', java_src)
        self.assertEqual(len(V1_FEATURE_NAMES), 72)
        self.assertEqual(len(set(V1_FEATURE_NAMES)), 72)
        self.assertEqual(len(V2_FEATURE_NAMES), 116)
        self.assertEqual(len(set(V2_FEATURE_NAMES)), 116)
        self.assertEqual(V2_FEATURE_NAMES[:72], V1_FEATURE_NAMES)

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
            self.assertEqual(stats["contract"], CONTRACT_VERSION_V2)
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

            # Mixing V1 and V2 snapshots in one ingestion call must fail loudly.
            v1_dir = root / plan_digest / "4/0/candidate"
            v1_dir.mkdir(parents=True)
            (v1_dir / "attempt.json").write_text(json.dumps({
                "version": "COMMANDER_ATTEMPT_V1",
                "planDigest": plan_digest,
                "result": {"id": "4/0/candidate", "status": "NORMAL", "outcome": "WIN",
                           "winnerSeat": 1, "startingSeat": 1},
            }))
            (v1_dir / "value-snapshots.jsonl").write_text(json.dumps({
                "version": CONTRACT_VERSION_V1,
                "planDigest": plan_digest,
                "slot": "4/0/candidate",
                "seed": 456,
                "turn": 5,
                "activeSeat": 1,
                "observerSeat": 1,
                "relativeSeats": [1, 2, 3, 4],
                "features": _make_feature_row(rng, 0, contract=CONTRACT_VERSION_V1),
            }) + "\n")
            with self.assertRaisesRegex(ValueError, "mixed snapshot contracts"):
                load_verified_snapshots([root], arms="all")

    def test_pure_gbdt_training_calibration_and_live_java_parity(self):
        ai_classes = REPO_ROOT / "forge-ai/target/classes"
        if not (ai_classes / "forge/ai/simulation/ValueModel.class").is_file():
            self.skipTest("forge-ai classes not compiled yet")
        cp = ":".join(str(REPO_ROOT / p) for p in (
            "forge-ai/target/classes",
            "forge-game/target/classes",
            "forge-core/target/classes",
        ))

        for contract in (CONTRACT_VERSION_V2, CONTRACT_VERSION_V1):
            rng = random.Random(2026)
            rows = []
            for block in range(10):
                for _ in range(16):
                    target = rng.randint(0, 3)
                    rows.append({
                        "contract": contract,
                        "block_id": f"plan:{block}",
                        "features": _make_feature_row(rng, target, contract=contract),
                        "target": target,
                    })
            train_rows, val_rows, _ = split_by_block(rows, val_fraction=0.25)

            for blend_mode in ("PROB_CENTERED", "LOGIT_CENTERED"):
                model = train_and_export(
                    train_rows,
                    val_rows,
                    backend="pure",
                    n_estimators=8,
                    max_depth=3,
                    learning_rate=0.15,
                    min_samples_leaf=4,
                    l2_reg=1.0,
                    blend_mode=blend_mode,
                    blend_weight=400.0,
                    calibrate=True,
                )
                validate_model(model)
                self.assertEqual(model["featureContract"], contract)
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
                                msg=f"Java/Python probability mismatch on class {c} ({contract}/{blend_mode})",
                            )
                        self.assertEqual(
                            java_out["delta"], py_delta,
                            msg=f"Java/Python residual delta mismatch ({contract}/{blend_mode})",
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

    def test_focal_observer_filter_and_simpsons_paradox_elimination(self):
        from inspect_model import inspect_model, neutral_board

        rng = random.Random(31415)
        plan_digest = "b" * 64
        exile_idx = FEATURE_NAMES.index("own_exile_playable_count")
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            # Construct an asymmetric pod matching Doctor/Yasmin's real regime:
            # focal deck uniquely uses exile-playable cards, wins 20% with exile=2 vs 0% with exile=0,
            # while opponents always have exile=0 and average ~30% win rate each (90% combined).
            # Pooled across seats: exile=2 => 20% < exile=0 => ~26% (Simpson's paradox!).
            # Filtered to observer="focal": exile=2 => 20% >> exile=0 => 0% (true positive signal!).
            for block in range(20):
                for rot in range(4):
                    slot_id = f"{block}/{rot}/candidate"
                    focal_seat = rot + 1
                    exile_val = 2.0 if (block * 4 + rot) % 2 == 0 else 0.0
                    # Exactly 20% of exile=2 games win for focal; 0% of exile=0 games win for focal.
                    focal_wins = (exile_val > 0) and (((block * 4 + rot) // 2) % 5 == 0)
                    if focal_wins:
                        winner = focal_seat
                    else:
                        opps = [s for s in range(1, 5) if s != focal_seat]
                        winner = opps[(block + rot) % 3]
                    slot_dir = root / plan_digest / slot_id
                    slot_dir.mkdir(parents=True)
                    (slot_dir / "attempt.json").write_text(json.dumps({
                        "version": "COMMANDER_ATTEMPT_V1",
                        "planDigest": plan_digest,
                        "result": {"id": slot_id, "status": "NORMAL", "outcome": "WIN",
                                   "winnerSeat": winner, "startingSeat": 1},
                    }))
                    lines = []
                    for turn in (4, 6, 8):
                        for obs_seat in range(1, 5):
                            rel = [((obs_seat - 1 + k) % 4) + 1 for k in range(4)]
                            feats = neutral_board()
                            feats[0] = float(turn)
                            feats[exile_idx] = exile_val if obs_seat == focal_seat else 0.0
                            lines.append(json.dumps({
                                "version": CONTRACT_VERSION,
                                "planDigest": plan_digest,
                                "slot": slot_id,
                                "seed": 1000 + block,
                                "turn": turn,
                                "activeSeat": obs_seat,
                                "observerSeat": obs_seat,
                                "relativeSeats": rel,
                                "features": feats,
                            }))
                    (slot_dir / "value-snapshots.jsonl").write_text("\n".join(lines) + "\n")

            all_rows, all_stats = load_verified_snapshots([root], arms="all", observer="all")
            focal_rows, focal_stats = load_verified_snapshots([root], arms="all", observer="focal")
            self.assertEqual(len(all_rows), 4 * len(focal_rows))
            self.assertEqual(focal_stats["skipped_non_focal_rows"], 3 * len(focal_rows))
            self.assertTrue(all(r["observer_seat"] == r["focal_seat"] for r in focal_rows))

            # Pooling all seats reproduces Simpson's paradox (exile=2 hurts p0 because only the underdog has it).
            tr_all, va_all, _ = split_by_block(all_rows, val_fraction=0.25)
            pooled_model = train_and_export(
                tr_all, va_all, backend="pure", objective="multiclass",
                n_estimators=8, max_depth=2, learning_rate=0.2, min_samples_leaf=5,
                blend_mode="LOGIT_CENTERED", blend_weight=200.0, calibrate=True,
            )
            pooled_report = inspect_model(pooled_model)
            pooled_exile = pooled_report["sensitivity"]["own_exile_playable_count"]
            self.assertLess(pooled_exile[-1]["p0"], pooled_exile[0]["p0"])
            self.assertTrue(any("own_exile_playable_count" in w for w in pooled_report["signWarnings"]))

            # Filtering to observer="focal" eliminates Simpson's paradox under both objectives.
            tr_foc, va_foc, _ = split_by_block(focal_rows, val_fraction=0.25)
            for objective in ("multiclass", "binary-focal"):
                focal_model = train_and_export(
                    tr_foc, va_foc, backend="pure", objective=objective,
                    n_estimators=8, max_depth=2, learning_rate=0.2, min_samples_leaf=5,
                    blend_mode="LOGIT_CENTERED", blend_weight=200.0, calibrate=True,
                )
                focal_report = inspect_model(focal_model)
                focal_exile = focal_report["sensitivity"]["own_exile_playable_count"]
                self.assertGreater(
                    focal_exile[-1]["p0"], focal_exile[0]["p0"],
                    msg=f"focal {objective} should reward exile_playable_count",
                )
                self.assertFalse(any("own_exile_playable_count" in w for w in focal_report["signWarnings"]))
                val_m = focal_model["training"]["valMetricsCalibrated"]
                self.assertGreater(val_m["focalAuroc"], 0.70)
                self.assertLess(val_m["focalLogLoss"], val_m["focalBaseLogLoss"])

    def test_binary_focal_calibration_and_live_java_parity(self):
        rng = random.Random(9001)
        rows = []
        for block in range(12):
            for game in range(2):
                target = 0 if (block + game) % 3 == 0 else rng.randint(1, 3)
                # Give game 0 three times as many rows as game 1 to exercise --weight-by-game too.
                n_turns = 9 if game == 0 else 3
                for _ in range(n_turns):
                    rows.append({
                        "block_id": f"plan:{block}",
                        "game_id": f"plan:{block}/{game}",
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
                objective="binary-focal",
                weight_by_game=True,
                n_estimators=10,
                max_depth=3,
                learning_rate=0.15,
                min_samples_leaf=4,
                l2_reg=1.0,
                blend_mode=blend_mode,
                blend_weight=250.0,
                calibrate=True,
            )
            validate_model(model)
            self.assertEqual(model["temperature"], 1.0)
            self.assertEqual(len(model["trees"]), 10)
            self.assertTrue(all(t["classIndex"] == 0 for t in model["trees"]))
            for c in (1, 2, 3):
                self.assertAlmostEqual(model["baseScores"][c], -math.log(3.0), places=12)

            with tempfile.TemporaryDirectory() as tmp:
                model_path = Path(tmp) / "binary.json"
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
                    # Verify opponent probability symmetry (1 - p0) / 3
                    expected_opp = (1.0 - py_probs[0]) / 3.0
                    for c in (1, 2, 3):
                        self.assertAlmostEqual(py_probs[c], expected_opp, places=12)
                    for c in range(4):
                        self.assertAlmostEqual(java_out["probs"][c], py_probs[c], delta=1e-6)
                    self.assertEqual(java_out["delta"], py_delta)

    def test_focal_auroc_game_weights_and_campaign_summaries(self):
        from inspect_model import summarize_deck_wins, summarize_paired_screen
        from train import compute_sample_weights, focal_auroc

        self.assertAlmostEqual(focal_auroc([0.1, 0.2, 0.8, 0.9], [0, 0, 1, 1]), 1.0)
        self.assertAlmostEqual(focal_auroc([0.9, 0.8, 0.2, 0.1], [0, 0, 1, 1]), 0.0)
        self.assertAlmostEqual(focal_auroc([0.5, 0.5, 0.5, 0.5], [0, 1, 0, 1]), 0.5)
        self.assertIsNone(focal_auroc([0.2, 0.8], [0, 0]))

        weighted_rows = [
            {"block_id": "b0", "game_id": "g1"},
            {"block_id": "b0", "game_id": "g1"},
            {"block_id": "b0", "game_id": "g1"},
            {"block_id": "b0", "game_id": "g2"},
        ]
        ws = compute_sample_weights(weighted_rows, weight_by_game=True)
        self.assertAlmostEqual(sum(ws), 4.0, places=12)
        self.assertAlmostEqual(sum(ws[:3]), ws[3], places=12)

        plan_digest = "c" * 64
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            entries = [
                ("0/0/control", "NORMAL", "WIN", 1),
                ("0/0/candidate", "NORMAL", "WIN", 2),
                ("0/1/control", "NORMAL", "WIN", 2),
                ("0/1/candidate", "NORMAL", "WIN", 2),
                ("0/2/control", "TIMEOUT", None, None),
                ("0/2/candidate", "NORMAL", "WIN", 3),
            ]
            for slot_id, status, outcome, winner in entries:
                d = root / plan_digest / slot_id
                d.mkdir(parents=True)
                (d / "attempt.json").write_text(json.dumps({
                    "version": "COMMANDER_ATTEMPT_V1",
                    "planDigest": plan_digest,
                    "result": {"id": slot_id, "status": status, "outcome": outcome,
                               "winnerSeat": winner, "startingSeat": 1},
                }))
                (d / "child.jsonl").write_text(json.dumps({
                    "kind": "ASSIGNED",
                    "participants": [
                        {"seat": 1, "deck": {"Commander": [
                            {"name": "The Thirteenth Doctor", "count": 1},
                            {"name": "Yasmin Khan", "count": 1},
                        ]}},
                        {"seat": 2, "deck": {"Commander": [{"name": "Y'shtola, Night's Blessed", "count": 1}]}},
                        {"seat": 3, "deck": {"Commander": [{"name": "Atarka, World Render", "count": 1}]}},
                        {"seat": 4, "deck": {"Commander": [{"name": "Emmara, Soul of the Accord", "count": 1}]}},
                    ],
                }) + "\n")
            decks = summarize_deck_wins(root)
            self.assertEqual(decks["verifiedWinningGames"], 5)
            by_name = {x["deck"]: x["wins"] for x in decks["byDeck"]}
            self.assertEqual(by_name, {
                "Y'shtola, Night's Blessed": 3,
                "The Thirteenth Doctor + Yasmin Khan": 1,
                "Atarka, World Render": 1,
            })

            screen = summarize_paired_screen(root)
            self.assertEqual(screen["pairedNormalWinningGames"], 2)
            self.assertEqual(screen["sameWinner"], 1)
            self.assertEqual(screen["diffWinner"], 1)
            self.assertEqual(screen["focalWins"], {"both": 1, "controlOnly": 1, "candidateOnly": 0})

    def test_deck_balanced_compact_v2_eliminates_simpsons_paradox_and_matches_java(self):
        from collections import defaultdict
        from inspect_model import inspect_model, neutral_board, recompute_v2_derived
        from schema import V2_COMPACT_INDICES
        from train import compute_sample_weights

        plan_digest = "d" * 64
        idx = {n: i for i, n in enumerate(V2_FEATURE_NAMES)}
        deck_names = [
            "The Thirteenth Doctor + Yasmin Khan",
            "Y'shtola, Night's Blessed",
            "Atarka, World Render",
            "Emmara, Soul of the Accord",
        ]
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            # Asymmetric 4-deck pod: focal deck wins 10% overall (20% with exile=2 vs 0% with exile=0),
            # while Y'shtola wins 55%, Atarka 25%, Emmara 10% (all with exile=0).
            # Nonland MV helps whichever seat holds it win.
            for block in range(20):
                for rot in range(4):
                    slot_id = f"{block}/{rot}/candidate"
                    focal_seat = rot + 1
                    exile_val = 2.0 if (block * 4 + rot) % 2 == 0 else 0.0
                    # Rotate deck assignment across seats matching COMMANDER_SCHEDULE_V1
                    seat_decks = {((rot + k) % 4) + 1: deck_names[k] for k in range(4)}
                    g_idx = block * 4 + rot
                    if exile_val > 0 and (g_idx // 2) % 5 == 0:
                        winner_deck = deck_names[0]  # 10% overall focal win rate (20% with exile)
                    elif g_idx % 20 < 11:
                        winner_deck = deck_names[1]  # ~55% Y'shtola
                    elif g_idx % 20 < 16:
                        winner_deck = deck_names[2]  # ~25% Atarka
                    else:
                        winner_deck = deck_names[3]  # ~10% Emmara
                    winner_seat = next(s for s, d in seat_decks.items() if d == winner_deck)

                    d = root / plan_digest / slot_id
                    d.mkdir(parents=True)
                    (d / "attempt.json").write_text(json.dumps({
                        "version": "COMMANDER_ATTEMPT_V1",
                        "planDigest": plan_digest,
                        "result": {"id": slot_id, "status": "NORMAL", "outcome": "WIN",
                                   "winnerSeat": winner_seat, "startingSeat": 1},
                    }))
                    (d / "child.jsonl").write_text(json.dumps({
                        "kind": "ASSIGNED",
                        "participants": [
                            {"seat": s, "deck": {"Commander": [{"name": name, "count": 1}]}}
                            for s, name in sorted(seat_decks.items())
                        ],
                    }) + "\n")
                    lines = []
                    for turn in (22, 28):
                        for obs_seat in range(1, 5):
                            rel = [((obs_seat - 1 + k) % 4) + 1 for k in range(4)]
                            feats = neutral_board(CONTRACT_VERSION_V2)
                            feats[idx["turn_number"]] = float(turn)
                            feats[idx["own_exile_playable_count"]] = exile_val if obs_seat == focal_seat else 0.0
                            # Put strong nonland MV on the eventual winner seat + noisy distractor on rotated s1
                            for k, seat_num in enumerate(rel):
                                feats[idx[f"s{k}_nonland_mv_sum"]] = 18.0 if seat_num == winner_seat else 6.0
                            feats[idx["s1_graveyard_size"]] = 99.0 if winner_seat == obs_seat else 0.0
                            recompute_v2_derived(feats)
                            lines.append(json.dumps({
                                "version": CONTRACT_VERSION_V2,
                                "planDigest": plan_digest,
                                "slot": slot_id,
                                "seed": 2000 + block,
                                "turn": turn,
                                "activeSeat": obs_seat,
                                "observerSeat": obs_seat,
                                "relativeSeats": rel,
                                "features": feats,
                            }))
                    (d / "value-snapshots.jsonl").write_text("\n".join(lines) + "\n")

            all_rows, stats = load_verified_snapshots([root], arms="all", observer="all")
            self.assertEqual(stats["contract"], CONTRACT_VERSION_V2)
            self.assertEqual({r["deck"] for r in all_rows}, set(deck_names))

            tr, va, _ = split_by_block(all_rows, val_fraction=0.25)
            # Verify deck-balanced weights give exact 25%/75% per deck and exact 2x total mass on focal deck.
            ws = compute_sample_weights(tr, weighting="deck-balanced", focal_boost=2.0)
            by_deck_pos = defaultdict(float)
            by_deck_tot = defaultdict(float)
            for w, r in zip(ws, tr):
                by_deck_tot[r["deck"]] += w
                if r["target"] == 0:
                    by_deck_pos[r["deck"]] += w
            for dname in deck_names:
                self.assertAlmostEqual(by_deck_pos[dname] / by_deck_tot[dname], 0.25, places=9)
            focal_mass = by_deck_tot[deck_names[0]]
            for opp in deck_names[1:]:
                self.assertAlmostEqual(focal_mass / by_deck_tot[opp], 2.0, places=9)

            model = train_and_export(
                tr, va, backend="pure", objective="binary-focal",
                weighting="deck-balanced", focal_boost=2.0,
                feature_set="compact-v2", calibrate_on="auto",
                n_estimators=8, max_depth=2, learning_rate=0.2, min_samples_leaf=8,
                blend_mode="LOGIT_CENTERED", blend_weight=200.0, calibrate=True,
            )
            validate_model(model)
            self.assertEqual(model["featureContract"], CONTRACT_VERSION_V2)
            self.assertEqual(len(model["featureNames"]), 116)
            self.assertEqual(model["training"]["calibrateOn"], "focal")
            self.assertEqual(model["training"]["activeFeatureCount"], 53)
            # Every tree split must map strictly inside V2_COMPACT_INDICES (no raw rotated s1/s2/s3 splits).
            compact_set = set(V2_COMPACT_INDICES)
            for tree in model["trees"]:
                for feat_idx in tree["feature"]:
                    if feat_idx >= 0:
                        self.assertIn(feat_idx, compact_set)

            report = inspect_model(model)
            self.assertEqual(report["signWarnings"], [])
            # Focal validation calibration must reflect Doctor's true low base rate (well below 0.25).
            val_m = model["training"]["valMetricsCalibrated"]
            self.assertLess(val_m["focalPositiveRate"], 0.20)
            self.assertGreater(val_m["focalAuroc"], 0.80)
            self.assertIsNotNone(val_m.get("focalTurn20Auroc"))

            # Live Java ValueModel.class parity on remapped compact-v2 trees over full 116-element vectors.
            ai_classes = REPO_ROOT / "forge-ai/target/classes"
            if (ai_classes / "forge/ai/simulation/ValueModel.class").is_file():
                cp = ":".join(str(REPO_ROOT / p) for p in (
                    "forge-ai/target/classes",
                    "forge-game/target/classes",
                    "forge-core/target/classes",
                ))
                model_path = Path(tmp) / "compact_v2.json"
                vectors_path = Path(tmp) / "vectors.jsonl"
                write_checkpoint(model, model_path)
                test_vectors = [r["features"] for r in va[:20]]
                vectors_path.write_text(
                    "\n".join(json.dumps({"features": v}) for v in test_vectors) + "\n",
                    encoding="utf-8",
                )
                proc = subprocess.run(
                    ["java", "-cp", cp, "forge.ai.simulation.ValueModel",
                     str(model_path), str(vectors_path)],
                    capture_output=True, text=True, timeout=30,
                )
                self.assertEqual(proc.returncode, 0, proc.stderr)
                java_lines = [json.loads(line) for line in proc.stdout.splitlines() if line.strip()]
                self.assertEqual(len(java_lines), len(test_vectors))
                for vec, java_out in zip(test_vectors, java_lines):
                    py_probs = predict_probabilities(model, vec)
                    py_delta = delta_from_probabilities(model, py_probs)
                    for c in range(4):
                        self.assertAlmostEqual(java_out["probs"][c], py_probs[c], delta=1e-6)
                    self.assertEqual(java_out["delta"], py_delta)


if __name__ == "__main__":
    unittest.main()
