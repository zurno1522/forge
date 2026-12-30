"""Offline 4-seat softmax GBDT trainer, temperature calibrator, and VALUE_GBDT_V1 exporter (F5-E3-T1)."""
import argparse
import hashlib
import json
import math
from pathlib import Path
import sys

from dataset import load_verified_snapshots, split_by_block
from schema import (
    CONTRACT_VERSION,
    FEATURE_COUNT,
    FEATURE_NAMES,
    NUM_SEATS,
    SCHEMA_VERSION,
    predict_logits,
    softmax,
    validate_model,
)


def evaluate_metrics(logits_list, targets, temperature=1.0):
    n = len(targets)
    if n == 0:
        raise ValueError("cannot evaluate empty dataset")
    log_loss = 0.0
    brier = 0.0
    correct = 0
    focal_bins = [[0, 0.0, 0.0] for _ in range(10)]
    for logits, y in zip(logits_list, targets):
        probs = softmax(logits, temperature)
        p_y = max(1e-12, min(1.0, probs[y]))
        log_loss -= math.log(p_y)
        brier += sum((probs[c] - (1.0 if c == y else 0.0)) ** 2 for c in range(NUM_SEATS))
        if max(range(NUM_SEATS), key=lambda c: probs[c]) == y:
            correct += 1
        p0 = probs[0]
        b_idx = min(9, int(p0 * 10))
        focal_bins[b_idx][0] += 1
        focal_bins[b_idx][1] += p0
        focal_bins[b_idx][2] += 1.0 if y == 0 else 0.0
    ece = sum(abs(p_sum - y_sum) for count, p_sum, y_sum in focal_bins if count > 0) / n
    return {
        "rows": n,
        "logLoss": log_loss / n,
        "brier": brier / n,
        "top1Accuracy": correct / n,
        "focalEce": ece,
    }


def fit_temperature(val_logits, val_targets, lo=0.25, hi=5.0, steps=40):
    """Golden-section search minimizing multiclass validation log-loss over positive temperature."""
    phi = (math.sqrt(5.0) - 1.0) / 2.0
    a, b = lo, hi
    c = b - phi * (b - a)
    d = a + phi * (b - a)
    fc = evaluate_metrics(val_logits, val_targets, c)["logLoss"]
    fd = evaluate_metrics(val_logits, val_targets, d)["logLoss"]
    for _ in range(steps):
        if fc < fd:
            b, d, fd = d, c, fc
            c = b - phi * (b - a)
            fc = evaluate_metrics(val_logits, val_targets, c)["logLoss"]
        else:
            a, c, fc = c, d, fd
            d = a + phi * (b - a)
            fd = evaluate_metrics(val_logits, val_targets, d)["logLoss"]
    best = 0.5 * (a + b)
    return best


def _fit_pure_tree(xs, grads, hess, max_depth, min_samples_leaf, l2_reg, max_thresholds=16):
    """Fit one shallow Newton-step regression tree (pure Python, zero dependencies)."""
    feature = []
    threshold = []
    left = []
    right = []
    value = []

    def build(indices, depth):
        node_idx = len(feature)
        feature.append(-1)
        threshold.append(0.0)
        left.append(-1)
        right.append(-1)
        g_sum = sum(grads[i] for i in indices)
        h_sum = sum(hess[i] for i in indices)
        leaf_val = -g_sum / (h_sum + l2_reg)
        value.append(leaf_val)
        if depth >= max_depth or len(indices) < 2 * min_samples_leaf:
            return node_idx
        parent_score = (g_sum * g_sum) / (h_sum + l2_reg)
        best_gain = 1e-9
        best_feat = -1
        best_thr = 0.0
        best_left_idx = None
        best_right_idx = None
        for f_idx in range(FEATURE_COUNT):
            vals = sorted({xs[i][f_idx] for i in indices})
            if len(vals) < 2:
                continue
            if len(vals) - 1 <= max_thresholds:
                cand_thrs = [0.5 * (vals[k] + vals[k + 1]) for k in range(len(vals) - 1)]
            else:
                step = (len(vals) - 1) / float(max_thresholds)
                cand_thrs = [0.5 * (vals[int(k * step)] + vals[int(k * step) + 1]) for k in range(max_thresholds)]
            for thr in cand_thrs:
                gl = hl = nl = 0.0
                for i in indices:
                    if xs[i][f_idx] <= thr:
                        gl += grads[i]
                        hl += hess[i]
                        nl += 1
                nr = len(indices) - nl
                if nl < min_samples_leaf or nr < min_samples_leaf:
                    continue
                gr = g_sum - gl
                hr = h_sum - hl
                gain = (gl * gl) / (hl + l2_reg) + (gr * gr) / (hr + l2_reg) - parent_score
                if gain > best_gain:
                    best_gain = gain
                    best_feat = f_idx
                    best_thr = thr
        if best_feat < 0:
            return node_idx
        best_left_idx = [i for i in indices if xs[i][best_feat] <= best_thr]
        best_right_idx = [i for i in indices if xs[i][best_feat] > best_thr]
        feature[node_idx] = best_feat
        threshold[node_idx] = best_thr
        value[node_idx] = 0.0
        left[node_idx] = build(best_left_idx, depth + 1)
        right[node_idx] = build(best_right_idx, depth + 1)
        return node_idx

    build(list(range(len(xs))), 0)
    return {"feature": feature, "threshold": threshold, "left": left, "right": right, "value": value}


def train_pure_gbdt(train_x, train_y, *, n_estimators=20, max_depth=3, learning_rate=0.1,
                    min_samples_leaf=5, l2_reg=1.0):
    """Zero-dependency 4-class softmax GBDT trainer exporting VALUE_GBDT_V1 trees."""
    n = len(train_x)
    counts = [sum(1 for y in train_y if y == c) for c in range(NUM_SEATS)]
    base_scores = [math.log(max(1.0, c) / float(n)) for c in counts]
    raw = [list(base_scores) for _ in range(n)]
    trees = []
    for _ in range(n_estimators):
        probs = [softmax(r, 1.0) for r in raw]
        for cls in range(NUM_SEATS):
            grads = [probs[i][cls] - (1.0 if train_y[i] == cls else 0.0) for i in range(n)]
            hess = [max(1e-6, probs[i][cls] * (1.0 - probs[i][cls])) for i in range(n)]
            tree = _fit_pure_tree(train_x, grads, hess, max_depth, min_samples_leaf, l2_reg)
            # Scale leaf outputs by learning_rate directly into the exported tree.
            tree["value"] = [v * learning_rate if f < 0 else 0.0
                             for f, v in zip(tree["feature"], tree["value"])]
            tree["classIndex"] = cls
            trees.append(tree)
            for i in range(n):
                node = 0
                while tree["feature"][node] >= 0:
                    node = tree["left"][node] if train_x[i][tree["feature"][node]] <= tree["threshold"][node] else tree["right"][node]
                raw[i][cls] += tree["value"][node]
    return base_scores, trees


def _export_lgbm_tree(node_dict, class_index):
    feature, threshold, left, right, value = [], [], [], [], []

    def visit(node):
        idx = len(feature)
        feature.append(-1)
        threshold.append(0.0)
        left.append(-1)
        right.append(-1)
        value.append(0.0)
        if "split_index" in node:
            feature[idx] = int(node["split_feature"])
            threshold[idx] = float(node["threshold"])
            left[idx] = visit(node["left_child"])
            right[idx] = visit(node["right_child"])
        else:
            value[idx] = float(node["leaf_value"])
        return idx

    visit(node_dict)
    return {"classIndex": class_index, "feature": feature, "threshold": threshold,
            "left": left, "right": right, "value": value}


def train_lightgbm(train_x, train_y, *, n_estimators=80, max_depth=4, learning_rate=0.05,
                   min_samples_leaf=20, l2_reg=1.0, seed=42):
    import lightgbm as lgb
    import numpy as np

    clf = lgb.LGBMClassifier(
        objective="multiclass",
        num_class=NUM_SEATS,
        n_estimators=n_estimators,
        max_depth=max_depth,
        learning_rate=learning_rate,
        min_child_samples=min_samples_leaf,
        reg_lambda=l2_reg,
        random_state=seed,
        verbosity=-1,
    )
    clf.fit(np.asarray(train_x, dtype=np.float64), np.asarray(train_y, dtype=np.int64))
    dump = clf.booster_.dump_model()
    trees = []
    for t_idx, info in enumerate(dump["tree_info"]):
        trees.append(_export_lgbm_tree(info["tree_structure"], t_idx % NUM_SEATS))
    return [0.0] * NUM_SEATS, trees


def train_sklearn(train_x, train_y, *, n_estimators=60, max_depth=3, learning_rate=0.08,
                  min_samples_leaf=20, seed=42):
    import numpy as np
    from sklearn.ensemble import GradientBoostingClassifier

    clf = GradientBoostingClassifier(
        n_estimators=n_estimators,
        max_depth=max_depth,
        learning_rate=learning_rate,
        min_samples_leaf=min_samples_leaf,
        random_state=seed,
    )
    clf.fit(np.asarray(train_x, dtype=np.float64), np.asarray(train_y, dtype=np.int64))
    if list(clf.classes_) != [0, 1, 2, 3]:
        raise ValueError(f"expected all 4 seat classes in training split, saw {list(clf.classes_)}")
    # Extract prior log-probabilities (init_ uses class log priors in sklearn GBC).
    priors = clf.init_.class_prior_
    base_scores = [math.log(max(1e-12, float(p))) for p in priors]
    lr = float(clf.learning_rate)
    trees = []
    for stage in clf.estimators_:
        for cls in range(NUM_SEATS):
            t = stage[cls].tree_
            feat = [int(f) for f in t.feature]
            thr = [float(x) if f >= 0 else 0.0 for f, x in zip(feat, t.threshold)]
            left = [int(x) for x in t.children_left]
            right = [int(x) for x in t.children_right]
            val = [float(t.value[i, 0, 0]) * lr if feat[i] < 0 else 0.0 for i in range(len(feat))]
            trees.append({"classIndex": cls, "feature": feat, "threshold": thr,
                          "left": left, "right": right, "value": val})
    return base_scores, trees


def resolve_backend(requested):
    if requested != "auto":
        return requested
    for name, module in (("lightgbm", "lightgbm"), ("sklearn", "sklearn")):
        try:
            __import__(module)
            return name
        except ImportError:
            continue
    return "pure"


def train_and_export(train_rows, val_rows, *, backend="auto", n_estimators=20, max_depth=3,
                     learning_rate=0.1, min_samples_leaf=5, l2_reg=1.0, blend_mode="PROB_CENTERED",
                     blend_weight=400.0, calibrate=True, seed=42, metadata=None):
    chosen = resolve_backend(backend)
    train_x = [r["features"] for r in train_rows]
    train_y = [r["target"] for r in train_rows]
    val_x = [r["features"] for r in val_rows]
    val_y = [r["target"] for r in val_rows]

    if chosen == "lightgbm":
        base_scores, trees = train_lightgbm(
            train_x, train_y, n_estimators=n_estimators, max_depth=max_depth,
            learning_rate=learning_rate, min_samples_leaf=min_samples_leaf, l2_reg=l2_reg, seed=seed,
        )
    elif chosen == "sklearn":
        base_scores, trees = train_sklearn(
            train_x, train_y, n_estimators=n_estimators, max_depth=max_depth,
            learning_rate=learning_rate, min_samples_leaf=min_samples_leaf, seed=seed,
        )
    elif chosen == "pure":
        base_scores, trees = train_pure_gbdt(
            train_x, train_y, n_estimators=n_estimators, max_depth=max_depth,
            learning_rate=learning_rate, min_samples_leaf=min_samples_leaf, l2_reg=l2_reg,
        )
    else:
        raise ValueError(f"unknown backend: {chosen}")

    model = {
        "schemaVersion": SCHEMA_VERSION,
        "featureContract": CONTRACT_VERSION,
        "featureNames": list(FEATURE_NAMES),
        "numClasses": NUM_SEATS,
        "temperature": 1.0,
        "blendMode": blend_mode,
        "blendWeight": float(blend_weight),
        "baseScores": base_scores,
        "trees": trees,
    }
    train_logits = [predict_logits(model, x) for x in train_x]
    val_logits = [predict_logits(model, x) for x in val_x]
    uncal_val = evaluate_metrics(val_logits, val_y, 1.0)
    temp = fit_temperature(val_logits, val_y) if calibrate else 1.0
    model["temperature"] = temp
    cal_val = evaluate_metrics(val_logits, val_y, temp)
    train_metrics = evaluate_metrics(train_logits, train_y, temp)
    model["training"] = {
        "backend": chosen,
        "nEstimators": n_estimators,
        "maxDepth": max_depth,
        "learningRate": learning_rate,
        "minSamplesLeaf": min_samples_leaf,
        "l2Reg": l2_reg,
        "trainMetrics": train_metrics,
        "valMetricsUncalibrated": uncal_val,
        "valMetricsCalibrated": cal_val,
        **(metadata or {}),
    }
    validate_model(model)
    return model


def write_checkpoint(model, output_path):
    out = Path(output_path)
    out.parent.mkdir(parents=True, exist_ok=True)
    payload = json.dumps(model, separators=(",", ":"), allow_nan=False) + "\n"
    out.write_text(payload, encoding="utf-8")
    return hashlib.sha256(payload.encode("utf-8")).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("runs", type=Path, nargs="+", help="campaign run root directories containing verified attempts")
    parser.add_argument("--output", type=Path, required=True, help="destination VALUE_GBDT_V1 JSON path")
    parser.add_argument("--arms", choices=("all", "candidate", "control"), default="all")
    parser.add_argument("--backend", choices=("auto", "lightgbm", "sklearn", "pure"), default="auto")
    parser.add_argument("--val-fraction", type=float, default=0.20)
    parser.add_argument("--n-estimators", type=int, default=60)
    parser.add_argument("--max-depth", type=int, default=4)
    parser.add_argument("--learning-rate", type=float, default=0.05)
    parser.add_argument("--min-samples-leaf", type=int, default=20)
    parser.add_argument("--l2-reg", type=float, default=1.0)
    parser.add_argument("--blend-mode", choices=("PROB_CENTERED", "LOGIT_CENTERED"), default="PROB_CENTERED")
    parser.add_argument("--blend-weight", type=float, default=400.0)
    parser.add_argument("--no-calibrate", action="store_true")
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    rows, stats = load_verified_snapshots(args.runs, arms=args.arms)
    train_rows, val_rows, splits = split_by_block(rows, val_fraction=args.val_fraction)
    train_blocks = sorted(b for b, s in splits.items() if s == "train")
    val_blocks = sorted(b for b, s in splits.items() if s == "val")
    model = train_and_export(
        train_rows,
        val_rows,
        backend=args.backend,
        n_estimators=args.n_estimators,
        max_depth=args.max_depth,
        learning_rate=args.learning_rate,
        min_samples_leaf=args.min_samples_leaf,
        l2_reg=args.l2_reg,
        blend_mode=args.blend_mode,
        blend_weight=args.blend_weight,
        calibrate=not args.no_calibrate,
        seed=args.seed,
        metadata={
            "arms": args.arms,
            "ingestionStats": stats,
            "trainBlockCount": len(train_blocks),
            "valBlockCount": len(val_blocks),
        },
    )
    sha = write_checkpoint(model, args.output)
    summary = {
        "output": str(args.output.resolve()),
        "sha256": sha,
        "backend": model["training"]["backend"],
        "trees": len(model["trees"]),
        "temperature": model["temperature"],
        "trainBlocks": len(train_blocks),
        "valBlocks": len(val_blocks),
        "valMetrics": model["training"]["valMetricsCalibrated"],
    }
    print(json.dumps(summary, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
