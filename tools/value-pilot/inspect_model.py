"""Diagnostic inspector for VALUE_GBDT_V1 models, pod deck win rates, and paired M/MV screens (F5-E3-T2)."""
import argparse
from collections import Counter
import json
from pathlib import Path
import sys

from schema import (
    FEATURE_COUNT,
    FEATURE_NAMES,
    delta_from_probabilities,
    load_json,
    predict_probabilities,
    validate_model,
)

FEATURE_INDEX = {name: idx for idx, name in enumerate(FEATURE_NAMES)}

DEFAULT_PROBES = (
    ("own_exile_playable_count", (0.0, 1.0, 2.0), "non_decreasing"),
    ("s0_commanders_in_play", (0.0, 1.0, 2.0), "non_decreasing"),
    ("s0_lands_total", (4.0, 5.0, 6.0, 7.0), "non_decreasing"),
    ("s0_creature_power_sum", (2.0, 5.0, 10.0, 15.0), "non_decreasing"),
    ("s0_evasion_power_sum", (0.0, 4.0, 8.0), "non_decreasing"),
    ("s0_life", (20.0, 30.0, 40.0), "non_decreasing"),
    ("s1_creature_power_sum", (0.0, 5.0, 12.0, 20.0), "non_increasing"),
    ("s1_life", (40.0, 25.0, 10.0), "non_decreasing"),
)


def neutral_board():
    """Neutral Turn-6 4-player Commander board used for one-factor sensitivity checks."""
    vec = [0.0] * FEATURE_COUNT
    vec[FEATURE_INDEX["turn_number"]] = 6.0
    vec[FEATURE_INDEX["is_own_turn"]] = 1.0
    vec[FEATURE_INDEX["phase_code"]] = 3.0
    vec[FEATURE_INDEX["alive_players"]] = 4.0
    vec[FEATURE_INDEX["own_hand_nonland_count"]] = 3.0
    vec[FEATURE_INDEX["own_hand_avg_cmc"]] = 3.0
    vec[FEATURE_INDEX["own_hand_lands"]] = 1.0
    for k in range(4):
        vec[FEATURE_INDEX[f"s{k}_in_game"]] = 1.0
        vec[FEATURE_INDEX[f"s{k}_life"]] = 36.0
        vec[FEATURE_INDEX[f"s{k}_hand_size"]] = 4.0
        vec[FEATURE_INDEX[f"s{k}_lands_total"]] = 5.0
        vec[FEATURE_INDEX[f"s{k}_untapped_mana_sources"]] = 2.0
        vec[FEATURE_INDEX[f"s{k}_nonland_permanents"]] = 3.0
        vec[FEATURE_INDEX[f"s{k}_creature_count"]] = 2.0
        vec[FEATURE_INDEX[f"s{k}_creature_power_sum"]] = 5.0
        vec[FEATURE_INDEX[f"s{k}_creature_toughness_sum"]] = 5.0
    return vec


def inspect_model(model, *, top_k=15, base_vector=None):
    validate_model(model)
    splits = Counter()
    for tree in model["trees"]:
        for feat_idx in tree["feature"]:
            if feat_idx >= 0:
                splits[FEATURE_NAMES[feat_idx]] += 1

    base = list(neutral_board() if base_vector is None else base_vector)
    base_probs = predict_probabilities(model, base)
    base_delta = delta_from_probabilities(model, base_probs)

    probes = {}
    warnings = []
    for feat_name, values, expected_dir in DEFAULT_PROBES:
        f_idx = FEATURE_INDEX[feat_name]
        sweep = []
        for v in values:
            x = list(base)
            x[f_idx] = float(v)
            probs = predict_probabilities(model, x)
            sweep.append({
                "value": v,
                "p0": round(probs[0], 6),
                "delta": delta_from_probabilities(model, probs),
            })
        probes[feat_name] = sweep
        first_p0 = sweep[0]["p0"]
        last_p0 = sweep[-1]["p0"]
        if expected_dir == "non_decreasing" and last_p0 + 0.005 < first_p0:
            warnings.append(
                f"{feat_name}: inverted trend ({values[0]}->{first_p0:.4f}, {values[-1]}->{last_p0:.4f})"
            )
        elif expected_dir == "non_increasing" and last_p0 > first_p0 + 0.005:
            warnings.append(
                f"{feat_name}: inverted trend ({values[0]}->{first_p0:.4f}, {values[-1]}->{last_p0:.4f})"
            )

    training = model.get("training", {})
    return {
        "schemaVersion": model["schemaVersion"],
        "featureContract": model["featureContract"],
        "blendMode": model["blendMode"],
        "blendWeight": model["blendWeight"],
        "temperature": model["temperature"],
        "trees": len(model["trees"]),
        "objective": training.get("objective", "multiclass"),
        "observer": training.get("observer", "all"),
        "valMetrics": training.get("valMetricsCalibrated"),
        "topSplitFeatures": splits.most_common(top_k),
        "neutralBase": {"p0": round(base_probs[0], 6), "delta": base_delta},
        "sensitivity": probes,
        "signWarnings": warnings,
    }


def _seat_deck_labels(slot_dir):
    child_path = slot_dir / "child.jsonl"
    if not child_path.is_file():
        return {}
    with child_path.open(encoding="utf-8") as stream:
        first_line = stream.readline().strip()
    if not first_line:
        return {}
    assigned = json.loads(first_line)
    labels = {}
    for part in assigned.get("participants", ()):
        seat = part.get("seat")
        deck = part.get("deck", {})
        cmd_entries = deck.get("Commander") if isinstance(deck, dict) else None
        if isinstance(cmd_entries, list) and cmd_entries:
            name = " + ".join(str(c["name"]) for c in cmd_entries if isinstance(c, dict) and "name" in c)
        else:
            name = (deck.get("name") if isinstance(deck, dict) else None) or f"seat-{seat}"
        if seat is not None:
            labels[int(seat)] = str(name)
    return labels


def summarize_deck_wins(run_dir):
    """Count verified NORMAL wins per deck name across all slots in a campaign run directory."""
    root = Path(run_dir)
    wins = Counter()
    games = 0
    for attempt_path in sorted(root.glob("*/*/*/*/attempt.json")):
        receipt = load_json(attempt_path)
        result = receipt.get("result", {})
        if result.get("status") != "NORMAL" or result.get("outcome") != "WIN":
            continue
        winner = result.get("winnerSeat")
        if type(winner) is not int:
            continue
        labels = _seat_deck_labels(attempt_path.parent)
        deck_name = labels.get(winner, f"seat-{winner}")
        wins[deck_name] += 1
        games += 1
    breakdown = [
        {"deck": name, "wins": count, "winRate": round(count / float(games), 6) if games else 0.0}
        for name, count in wins.most_common()
    ]
    return {"verifiedWinningGames": games, "byDeck": breakdown}


def summarize_paired_screen(screen_runs_dir):
    """Compare paired control vs candidate NORMAL winning outcomes in a Stage 2 screen."""
    root = Path(screen_runs_dir)
    paired = {}
    for attempt_path in sorted(root.glob("*/*/*/*/attempt.json")):
        receipt = load_json(attempt_path)
        result = receipt.get("result", {})
        slot_id = result["id"]
        block, rot, arm = slot_id.split("/")
        key = (receipt["planDigest"], block, int(rot))
        paired.setdefault(key, {})[arm] = result

    normal_pairs = 0
    same_winner = 0
    diff_winner = 0
    both_focal = 0
    control_only_focal = 0
    candidate_only_focal = 0
    for (_, _, rot), arms in sorted(paired.items()):
        c = arms.get("control")
        v = arms.get("candidate")
        if not c or not v:
            continue
        if (c.get("status") != "NORMAL" or v.get("status") != "NORMAL"
                or c.get("outcome") != "WIN" or v.get("outcome") != "WIN"):
            continue
        normal_pairs += 1
        focal = rot + 1
        cw, vw = c["winnerSeat"], v["winnerSeat"]
        if cw == vw:
            same_winner += 1
        else:
            diff_winner += 1
        c_win = cw == focal
        v_win = vw == focal
        if c_win and v_win:
            both_focal += 1
        elif c_win:
            control_only_focal += 1
        elif v_win:
            candidate_only_focal += 1

    return {
        "pairedNormalWinningGames": normal_pairs,
        "sameWinner": same_winner,
        "diffWinner": diff_winner,
        "focalWins": {
            "both": both_focal,
            "controlOnly": control_only_focal,
            "candidateOnly": candidate_only_focal,
        },
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", type=Path, help="VALUE_GBDT_V1 JSON checkpoint to inspect")
    parser.add_argument("--runs", type=Path, help="campaign runs directory for per-deck win breakdown")
    parser.add_argument("--screen", type=Path, help="Stage 2 screen runs directory for paired divergence summary")
    parser.add_argument("--top-k", type=int, default=15)
    args = parser.parse_args()

    if not any((args.model, args.runs, args.screen)):
        parser.error("provide at least one of --model, --runs, or --screen")

    out = {}
    if args.model:
        out["model"] = inspect_model(load_json(args.model), top_k=args.top_k)
    if args.runs:
        out["deckWins"] = summarize_deck_wins(args.runs)
    if args.screen:
        out["pairedScreen"] = summarize_paired_screen(args.screen)
    print(json.dumps(out, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
