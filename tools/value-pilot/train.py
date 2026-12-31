"""Offline 4-seat softmax / binary-focal GBDT trainer, calibrator, and VALUE_GBDT_V1 exporter (F5-E3-T1/T2)."""
import argparse
from collections import Counter, defaultdict
import hashlib
import json
import math
from pathlib import Path
import sys

from dataset import load_verified_snapshots, split_by_block
from schema import (
    CONTRACT_VERSION_V1,
    CONTRACT_VERSION_V2,
    NUM_SEATS,
    SCHEMA_VERSION,
    V1_FEATURE_COUNT,
    V2_FEATURE_COUNT,
    feature_names_for_contract,
    predict_logits,
    resolve_feature_indices,
    softmax,
    validate_model,
)

NEG_LN_3 = -math.log(3.0)


def _sigmoid(z):
    clamped = max(-35.0, min(35.0, z))
    return 1.0 / (1.0 + math.exp(-clamped))


def focal_auroc(probs_0, y_bin):
    """Exact tie-aware Mann-Whitney U ROC-AUC for focal win prediction (y == 0)."""
    n_pos = sum(y_bin)
    n_neg = len(y_bin) - n_pos
    if n_pos == 0 or n_neg == 0:
        return None
    order = sorted(zip(probs_0, y_bin), key=lambda pair: pair[0])
    pos_rank_sum = 0.0
    i = 0
    n = len(order)
    while i < n:
        j = i + 1
        score = order[i][0]
        while j < n and order[j][0] == score:
            j += 1
        avg_rank = 0.5 * ((i + 1) + j)
        pos_in_tie = sum(order[k][1] for k in range(i, j))
        pos_rank_sum += pos_in_tie * avg_rank
        i = j
    return (pos_rank_sum - n_pos * (n_pos + 1) / 2.0) / float(n_pos * n_neg)


def evaluate_metrics(logits_list, targets, temperature=1.0):
    n = len(targets)
    if n == 0:
        raise ValueError("cannot evaluate empty dataset")
    log_loss = 0.0
    brier = 0.0
    correct = 0
    focal_log_loss = 0.0
    focal_brier = 0.0
    focal_pos = 0
    p0s = []
    y_bins = []
    focal_bins = [[0, 0.0, 0.0] for _ in range(10)]
    for logits, y in zip(logits_list, targets):
        probs = softmax(logits, temperature)
        p_y = max(1e-12, min(1.0, probs[y]))
        log_loss -= math.log(p_y)
        brier += sum((probs[c] - (1.0 if c == y else 0.0)) ** 2 for c in range(NUM_SEATS))
        if max(range(NUM_SEATS), key=lambda c: probs[c]) == y:
            correct += 1
        p0 = max(1e-12, min(1.0 - 1e-12, probs[0]))
        yb = 1 if y == 0 else 0
        focal_pos += yb
        focal_log_loss -= math.log(p0) if yb == 1 else math.log(1.0 - p0)
        focal_brier += (probs[0] - yb) ** 2
        p0s.append(probs[0])
        y_bins.append(yb)
        b_idx = min(9, int(probs[0] * 10))
        focal_bins[b_idx][0] += 1
        focal_bins[b_idx][1] += probs[0]
        focal_bins[b_idx][2] += float(yb)
    ece = sum(abs(p_sum - y_sum) for count, p_sum, y_sum in focal_bins if count > 0) / n
    pos_rate = focal_pos / float(n)
    if 0.0 < pos_rate < 1.0:
        focal_base_ll = -(pos_rate * math.log(pos_rate) + (1.0 - pos_rate) * math.log(1.0 - pos_rate))
    else:
        focal_base_ll = 0.0
    return {
        "rows": n,
        "logLoss": log_loss / n,
        "brier": brier / n,
        "top1Accuracy": correct / n,
        "focalPositiveRate": pos_rate,
        "focalLogLoss": focal_log_loss / n,
        "focalBaseLogLoss": focal_base_ll,
        "focalBrier": focal_brier / n,
        "focalAuroc": focal_auroc(p0s, y_bins),
        "focalEce": ece,
    }


def _golden_section_min(loss_fn, lo=0.25, hi=5.0, steps=40):
    phi = (math.sqrt(5.0) - 1.0) / 2.0
    a, b = lo, hi
    c = b - phi * (b - a)
    d = a + phi * (b - a)
    fc = loss_fn(c)
    fd = loss_fn(d)
    for _ in range(steps):
        if fc < fd:
            b, d, fd = d, c, fc
            c = b - phi * (b - a)
            fc = loss_fn(c)
        else:
            a, c, fc = c, d, fd
            d = a + phi * (b - a)
            fd = loss_fn(d)
    return 0.5 * (a + b)


def fit_temperature(val_logits, val_targets, log_priors=None, lo=0.25, hi=5.0, steps=40):
    """Golden-section search minimizing prior-preserving multiclass validation log-loss over T > 0."""
    priors = [0.0] * NUM_SEATS if log_priors is None else list(log_priors)

    def loss(t):
        shift = (t - 1.0)
        shifted = [[z[c] + shift * priors[c] for c in range(NUM_SEATS)] for z in val_logits]
        return evaluate_metrics(shifted, val_targets, t)["logLoss"]

    return _golden_section_min(loss, lo=lo, hi=hi, steps=steps)


def _fit_binary_intercept(z0s, y_bins, t, steps=12):
    """Exact Newton solve for Platt intercept beta minimizing binary log-loss of sigmoid(z0 / T + beta)."""
    inv_t = 1.0 / float(t)
    scaled = [z * inv_t for z in z0s]
    beta = 0.0
    for _ in range(steps):
        g = 0.0
        h = 0.0
        for s_z, yb in zip(scaled, y_bins):
            p = _sigmoid(s_z + beta)
            g += p - yb
            h += max(1e-9, p * (1.0 - p))
        step = g / h
        beta -= max(-2.0, min(2.0, step))
        if abs(step) < 1e-10:
            break
    return beta


def fit_focal_platt(val_logits, val_targets, lo=0.25, hi=5.0, steps=40):
    """Fit 2-parameter Platt calibration (temperature T, intercept beta) minimizing binary focal log-loss."""
    y_bins = [1 if y == 0 else 0 for y in val_targets]
    z0s = [logits[0] for logits in val_logits]

    def loss(t):
        beta = _fit_binary_intercept(z0s, y_bins, t)
        inv_t = 1.0 / float(t)
        total = 0.0
        for z, yb in zip(z0s, y_bins):
            p = max(1e-12, min(1.0 - 1e-12, _sigmoid(z * inv_t + beta)))
            total -= math.log(p) if yb == 1 else math.log(1.0 - p)
        return total / float(len(y_bins))

    best_t = _golden_section_min(loss, lo=lo, hi=hi, steps=steps)
    best_beta = _fit_binary_intercept(z0s, y_bins, best_t)
    return best_t, best_beta


def compute_sample_weights(rows, weight_by_game=False, *, weighting=None, focal_boost=1.0):
    """
    Return normalized sample weights (mean 1.0).

    - 'uniform': equal weight per snapshot row.
    - 'game': uniform total weight per game so long games do not dominate.
    - 'deck-balanced': per-game weighting rebalanced inside each deck to an exact 25%/75%
      win/loss split so deck-identity proxies have zero marginal gain (no Simpson's paradox),
      optionally boosting focal-deck mass by focal_boost.
    """
    mode = weighting if weighting is not None else ("game" if weight_by_game else "uniform")
    if mode not in ("uniform", "game", "deck-balanced"):
        raise ValueError(f"unknown weighting mode: {mode}")
    if focal_boost <= 0.0:
        raise ValueError(f"focal_boost must be positive: {focal_boost}")
    n = len(rows)
    if n == 0:
        return []
    if mode == "uniform":
        return [1.0] * n
    keys = [r.get("game_id", r["block_id"]) for r in rows]
    counts = Counter(keys)
    raw = [1.0 / counts[k] for k in keys]
    if mode == "deck-balanced":
        by_deck_y = defaultdict(float)
        deck_is_focal = defaultdict(bool)
        for w, r in zip(raw, rows):
            deck = r.get("deck", f"seat-{r.get('observer_seat', 0)}")
            yb = 1 if r["target"] == 0 else 0
            by_deck_y[(deck, yb)] += w
            if r.get("observer_seat") is not None and r.get("observer_seat") == r.get("focal_seat"):
                deck_is_focal[deck] = True
        balanced = []
        for w, r in zip(raw, rows):
            deck = r.get("deck", f"seat-{r.get('observer_seat', 0)}")
            yb = 1 if r["target"] == 0 else 0
            mass = by_deck_y[(deck, yb)]
            deck_mult = float(focal_boost) if deck_is_focal[deck] else 1.0
            target_mass = (0.25 if yb == 1 else 0.75) * deck_mult
            balanced.append(w * target_mass / max(1e-12, mass))
        raw = balanced
    scale = n / sum(raw)
    return [w * scale for w in raw]


def _fit_pure_tree(xs, grads, hess, max_depth, min_samples_leaf, l2_reg, max_thresholds=16):
    """Fit one shallow Newton-step regression tree (pure Python, zero dependencies)."""
    n_features = len(xs[0])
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
        for f_idx in range(n_features):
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


def train_pure_gbdt(train_x, train_y, *, objective="multiclass", sample_weights=None,
                    n_estimators=20, max_depth=3, learning_rate=0.1,
                    min_samples_leaf=5, l2_reg=1.0):
    """Zero-dependency 4-class softmax or binary-focal GBDT trainer exporting VALUE_GBDT_V1 trees."""
    n = len(train_x)
    weights = [1.0] * n if sample_weights is None else list(sample_weights)
    if objective == "binary-focal":
        y_bin = [1 if y == 0 else 0 for y in train_y]
        w_pos = sum(w for w, yb in zip(weights, y_bin) if yb == 1)
        w_tot = sum(weights)
        p_init = max(1e-6, min(1.0 - 1e-6, w_pos / w_tot))
        b0 = math.log(p_init / (1.0 - p_init))
        raw = [b0] * n
        trees = []
        for _ in range(n_estimators):
            probs = [_sigmoid(z) for z in raw]
            grads = [weights[i] * (probs[i] - y_bin[i]) for i in range(n)]
            hess = [weights[i] * max(1e-6, probs[i] * (1.0 - probs[i])) for i in range(n)]
            tree = _fit_pure_tree(train_x, grads, hess, max_depth, min_samples_leaf, l2_reg)
            tree["value"] = [v * learning_rate if f < 0 else 0.0
                             for f, v in zip(tree["feature"], tree["value"])]
            tree["classIndex"] = 0
            trees.append(tree)
            for i in range(n):
                node = 0
                while tree["feature"][node] >= 0:
                    node = tree["left"][node] if train_x[i][tree["feature"][node]] <= tree["threshold"][node] else tree["right"][node]
                raw[i] += tree["value"][node]
        return [b0, NEG_LN_3, NEG_LN_3, NEG_LN_3], trees

    w_counts = [sum(weights[i] for i in range(n) if train_y[i] == c) for c in range(NUM_SEATS)]
    w_tot = sum(weights)
    base_scores = [math.log(max(1e-6, c) / w_tot) for c in w_counts]
    raw = [list(base_scores) for _ in range(n)]
    trees = []
    for _ in range(n_estimators):
        probs = [softmax(r, 1.0) for r in raw]
        for cls in range(NUM_SEATS):
            grads = [weights[i] * (probs[i][cls] - (1.0 if train_y[i] == cls else 0.0)) for i in range(n)]
            hess = [weights[i] * max(1e-6, probs[i][cls] * (1.0 - probs[i][cls])) for i in range(n)]
            tree = _fit_pure_tree(train_x, grads, hess, max_depth, min_samples_leaf, l2_reg)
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


def _remap_trees(trees, feature_indices):
    if feature_indices is None:
        return trees
    for tree in trees:
        tree["feature"] = [int(feature_indices[f]) if f >= 0 else -1 for f in tree["feature"]]
    return trees


def _verify_exported_probs(base_scores, trees, sample_x, expected_probs, *, binary=False):
    """Fail loudly if exported VALUE_GBDT_V1 trees diverge from the training library's predictions."""
    probe = {"baseScores": base_scores, "trees": trees}
    for row_idx, (x, exp) in enumerate(zip(sample_x, expected_probs)):
        got = softmax(predict_logits(probe, x), 1.0)
        if binary:
            diff = abs(got[0] - float(exp))
            if diff > 1e-5:
                raise ValueError(f"exported binary tree mismatch on row {row_idx}: got={got[0]} expected={exp}")
        else:
            for c in range(NUM_SEATS):
                diff = abs(got[c] - float(exp[c]))
                if diff > 1e-5:
                    raise ValueError(
                        f"exported multiclass tree mismatch on row {row_idx} class {c}: got={got[c]} expected={exp[c]}"
                    )


def train_lightgbm(train_x, train_y, *, objective="multiclass", sample_weights=None,
                   feature_indices=None, full_sample_x=None,
                   n_estimators=80, max_depth=4, learning_rate=0.05,
                   min_samples_leaf=20, l2_reg=1.0, colsample_bytree=1.0,
                   subsample=1.0, seed=42):
    import lightgbm as lgb
    import numpy as np

    x_arr = np.asarray(train_x, dtype=np.float64)
    w_arr = None if sample_weights is None else np.asarray(sample_weights, dtype=np.float64)
    common = dict(
        n_estimators=n_estimators,
        max_depth=max_depth,
        learning_rate=learning_rate,
        min_child_samples=min_samples_leaf,
        reg_lambda=l2_reg,
        colsample_bytree=colsample_bytree,
        subsample=subsample,
        subsample_freq=1 if subsample < 1.0 else 0,
        random_state=seed,
        verbosity=-1,
    )
    verify_x = train_x if full_sample_x is None else full_sample_x
    if objective == "binary-focal":
        y_bin = np.asarray([1 if y == 0 else 0 for y in train_y], dtype=np.int64)
        clf = lgb.LGBMClassifier(objective="binary", **common)
        clf.fit(x_arr, y_bin, sample_weight=w_arr)
        dump = clf.booster_.dump_model()
        trees = _remap_trees(
            [_export_lgbm_tree(info["tree_structure"], 0) for info in dump["tree_info"]],
            feature_indices,
        )
        base_scores = [0.0, NEG_LN_3, NEG_LN_3, NEG_LN_3]
        check_n = min(16, len(train_x))
        expected = clf.predict_proba(x_arr[:check_n])[:, 1]
        _verify_exported_probs(base_scores, trees, verify_x[:check_n], expected, binary=True)
        return base_scores, trees

    clf = lgb.LGBMClassifier(objective="multiclass", num_class=NUM_SEATS, **common)
    clf.fit(x_arr, np.asarray(train_y, dtype=np.int64), sample_weight=w_arr)
    dump = clf.booster_.dump_model()
    trees = _remap_trees(
        [_export_lgbm_tree(info["tree_structure"], t_idx % NUM_SEATS)
         for t_idx, info in enumerate(dump["tree_info"])],
        feature_indices,
    )
    base_scores = [0.0] * NUM_SEATS
    check_n = min(16, len(train_x))
    expected = clf.predict_proba(x_arr[:check_n])
    _verify_exported_probs(base_scores, trees, verify_x[:check_n], expected, binary=False)
    return base_scores, trees


def train_sklearn(train_x, train_y, *, objective="multiclass", sample_weights=None,
                  feature_indices=None, full_sample_x=None,
                  n_estimators=60, max_depth=3, learning_rate=0.08,
                  min_samples_leaf=20, subsample=1.0, seed=42):
    import numpy as np
    from sklearn.ensemble import GradientBoostingClassifier

    x_arr = np.asarray(train_x, dtype=np.float64)
    w_arr = None if sample_weights is None else np.asarray(sample_weights, dtype=np.float64)
    clf = GradientBoostingClassifier(
        n_estimators=n_estimators,
        max_depth=max_depth,
        learning_rate=learning_rate,
        min_samples_leaf=min_samples_leaf,
        subsample=subsample,
        random_state=seed,
    )
    verify_x = train_x if full_sample_x is None else full_sample_x
    if objective == "binary-focal":
        y_bin = np.asarray([1 if y == 0 else 0 for y in train_y], dtype=np.int64)
        clf.fit(x_arr, y_bin, sample_weight=w_arr)
        if list(clf.classes_) != [0, 1]:
            raise ValueError(f"expected binary classes [0, 1] in training split, saw {list(clf.classes_)}")
        p_init = float(clf.init_.predict_proba(x_arr[:1])[0, 1])
        b0 = math.log(max(1e-12, p_init) / max(1e-12, 1.0 - p_init))
        lr = float(clf.learning_rate)
        trees = []
        for stage in clf.estimators_:
            t = stage[0].tree_
            feat = [int(f) for f in t.feature]
            thr = [float(x) if f >= 0 else 0.0 for f, x in zip(feat, t.threshold)]
            left = [int(x) for x in t.children_left]
            right = [int(x) for x in t.children_right]
            val = [float(t.value[i, 0, 0]) * lr if feat[i] < 0 else 0.0 for i in range(len(feat))]
            trees.append({"classIndex": 0, "feature": feat, "threshold": thr,
                          "left": left, "right": right, "value": val})
        _remap_trees(trees, feature_indices)
        base_scores = [b0, NEG_LN_3, NEG_LN_3, NEG_LN_3]
        check_n = min(16, len(train_x))
        expected = clf.predict_proba(x_arr[:check_n])[:, 1]
        _verify_exported_probs(base_scores, trees, verify_x[:check_n], expected, binary=True)
        return base_scores, trees

    clf.fit(x_arr, np.asarray(train_y, dtype=np.int64), sample_weight=w_arr)
    if list(clf.classes_) != [0, 1, 2, 3]:
        raise ValueError(f"expected all 4 seat classes in training split, saw {list(clf.classes_)}")
    priors = clf.init_.predict_proba(x_arr[:1])[0]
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
    _remap_trees(trees, feature_indices)
    check_n = min(16, len(train_x))
    expected = clf.predict_proba(x_arr[:check_n])
    _verify_exported_probs(base_scores, trees, verify_x[:check_n], expected, binary=False)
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


def _fold_binary_platt(model, temp, beta):
    """Fold Platt (1/T, beta) into class-0 baseScore and leaves so softmax([z/T+b, -ln3, -ln3, -ln3], 1)[0] == sigmoid(z/T+b)."""
    inv_t = 1.0 / float(temp)
    model["baseScores"][0] = model["baseScores"][0] * inv_t + float(beta)
    model["baseScores"][1] = NEG_LN_3
    model["baseScores"][2] = NEG_LN_3
    model["baseScores"][3] = NEG_LN_3
    for tree in model["trees"]:
        tree["value"] = [v * inv_t if f < 0 else 0.0
                         for f, v in zip(tree["feature"], tree["value"])]
    model["temperature"] = 1.0


def _infer_contract(train_rows, val_rows, explicit=None):
    if not train_rows or not val_rows:
        raise ValueError("train_rows and val_rows must both be non-empty")
    if explicit is not None:
        contract = explicit
    elif train_rows[0].get("contract"):
        contract = train_rows[0]["contract"]
    else:
        width = len(train_rows[0]["features"])
        if width == V2_FEATURE_COUNT:
            contract = CONTRACT_VERSION_V2
        elif width == V1_FEATURE_COUNT:
            contract = CONTRACT_VERSION_V1
        else:
            raise ValueError(f"cannot infer feature contract for feature length {width}")
    expected_names = feature_names_for_contract(contract)
    expected_len = len(expected_names)
    for row in (*train_rows, *val_rows):
        if len(row["features"]) != expected_len:
            raise ValueError(f"feature length {len(row['features'])} disagrees with {contract} ({expected_len})")
    return contract, expected_names


def _filter_focal_rows(rows):
    focal = [r for r in rows if r.get("observer_seat") is not None and r.get("observer_seat") == r.get("focal_seat")]
    return focal if focal else rows


def train_and_export(train_rows, val_rows, *, contract=None, backend="auto", objective="multiclass",
                     weight_by_game=False, weighting=None, focal_boost=1.0,
                     feature_set="all", calibrate_on="auto",
                     n_estimators=20, max_depth=3, learning_rate=0.1,
                     min_samples_leaf=5, l2_reg=1.0, colsample_bytree=1.0, subsample=1.0,
                     blend_mode="PROB_CENTERED", blend_weight=400.0,
                     calibrate=True, seed=42, metadata=None):
    if objective not in ("multiclass", "binary-focal"):
        raise ValueError(f"unknown objective: {objective}")
    if calibrate_on not in ("auto", "all", "focal"):
        raise ValueError(f"unknown calibrate_on: {calibrate_on}")
    resolved_contract, feature_names = _infer_contract(train_rows, val_rows, explicit=contract)
    feature_indices = resolve_feature_indices(resolved_contract, feature_set)
    use_subset = len(feature_indices) != len(feature_names)
    resolved_weighting = weighting if weighting is not None else ("game" if weight_by_game else "uniform")
    resolved_cal_on = ("focal" if resolved_weighting == "deck-balanced" else "all") if calibrate_on == "auto" else calibrate_on

    chosen = resolve_backend(backend)
    full_train_x = [r["features"] for r in train_rows]
    train_x = [[x[i] for i in feature_indices] for x in full_train_x] if use_subset else full_train_x
    train_y = [r["target"] for r in train_rows]
    sample_weights = compute_sample_weights(
        train_rows, weight_by_game=weight_by_game, weighting=resolved_weighting, focal_boost=focal_boost,
    )

    if chosen == "lightgbm":
        base_scores, trees = train_lightgbm(
            train_x, train_y, objective=objective, sample_weights=sample_weights,
            feature_indices=feature_indices if use_subset else None,
            full_sample_x=full_train_x if use_subset else None,
            n_estimators=n_estimators, max_depth=max_depth, learning_rate=learning_rate,
            min_samples_leaf=min_samples_leaf, l2_reg=l2_reg,
            colsample_bytree=colsample_bytree, subsample=subsample, seed=seed,
        )
    elif chosen == "sklearn":
        base_scores, trees = train_sklearn(
            train_x, train_y, objective=objective, sample_weights=sample_weights,
            feature_indices=feature_indices if use_subset else None,
            full_sample_x=full_train_x if use_subset else None,
            n_estimators=n_estimators, max_depth=max_depth, learning_rate=learning_rate,
            min_samples_leaf=min_samples_leaf, subsample=subsample, seed=seed,
        )
    elif chosen == "pure":
        base_scores, trees = train_pure_gbdt(
            train_x, train_y, objective=objective, sample_weights=sample_weights,
            n_estimators=n_estimators, max_depth=max_depth, learning_rate=learning_rate,
            min_samples_leaf=min_samples_leaf, l2_reg=l2_reg,
        )
        if use_subset:
            _remap_trees(trees, feature_indices)
    else:
        raise ValueError(f"unknown backend: {chosen}")

    model = {
        "schemaVersion": SCHEMA_VERSION,
        "featureContract": resolved_contract,
        "featureNames": list(feature_names),
        "numClasses": NUM_SEATS,
        "temperature": 1.0,
        "blendMode": blend_mode,
        "blendWeight": float(blend_weight),
        "baseScores": base_scores,
        "trees": trees,
    }
    cal_rows = _filter_focal_rows(val_rows) if resolved_cal_on == "focal" else val_rows
    cal_x = [r["features"] for r in cal_rows]
    cal_y = [r["target"] for r in cal_rows]

    val_logits_uncal = [predict_logits(model, x) for x in cal_x]
    uncal_val = evaluate_metrics(val_logits_uncal, cal_y, 1.0)
    beta = 0.0
    if objective == "binary-focal":
        if calibrate:
            temp, beta = fit_focal_platt(val_logits_uncal, cal_y)
            _fold_binary_platt(model, temp, beta)
        else:
            temp = 1.0
        val_logits_cal = [predict_logits(model, x) for x in cal_x]
        train_logits_cal = [predict_logits(model, x) for x in full_train_x]
        cal_val = evaluate_metrics(val_logits_cal, cal_y, 1.0)
        train_metrics = evaluate_metrics(train_logits_cal, train_y, 1.0)
    else:
        w_tot = sum(sample_weights)
        log_priors = [
            math.log(max(1e-6, sum(sample_weights[i] for i in range(len(train_y)) if train_y[i] == c)) / w_tot)
            for c in range(NUM_SEATS)
        ]
        temp = fit_temperature(val_logits_uncal, cal_y, log_priors=log_priors) if calibrate else 1.0
        if calibrate:
            for c in range(NUM_SEATS):
                model["baseScores"][c] += (temp - 1.0) * log_priors[c]
        model["temperature"] = temp
        val_logits_cal = [predict_logits(model, x) for x in cal_x]
        train_logits_cal = [predict_logits(model, x) for x in full_train_x]
        cal_val = evaluate_metrics(val_logits_cal, cal_y, temp)
        train_metrics = evaluate_metrics(train_logits_cal, train_y, temp)

    late_pairs = [(z, y) for z, y, r in zip(val_logits_cal, cal_y, cal_rows) if r.get("turn", 0) >= 20]
    if late_pairs:
        late_p0 = [softmax(z, model["temperature"])[0] for z, _ in late_pairs]
        late_yb = [1 if y == 0 else 0 for _, y in late_pairs]
        cal_val["focalTurn20Auroc"] = focal_auroc(late_p0, late_yb)

    model["training"] = {
        "backend": chosen,
        "objective": objective,
        "weighting": resolved_weighting,
        "weightByGame": resolved_weighting != "uniform",
        "focalBoost": float(focal_boost),
        "featureSet": feature_set,
        "activeFeatureCount": len(feature_indices),
        "calibrateOn": resolved_cal_on,
        "calibratedTemperature": temp,
        "calibratedIntercept": beta,
        "nEstimators": n_estimators,
        "maxDepth": max_depth,
        "learningRate": learning_rate,
        "minSamplesLeaf": min_samples_leaf,
        "l2Reg": l2_reg,
        "colsampleBytree": colsample_bytree,
        "subsample": subsample,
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
    parser.add_argument("--observer", choices=("all", "focal"), default="all",
                        help="keep all 4 seat perspectives or only the focal seat")
    parser.add_argument("--objective", choices=("multiclass", "binary-focal"), default="multiclass",
                        help="4-seat softmax or focal-win binary GBDT folded into VALUE_GBDT_V1")
    parser.add_argument("--weighting", choices=("uniform", "game", "deck-balanced"), default=None,
                        help="row weighting: uniform, per-game, or deck-balanced (25%% win rate per deck)")
    parser.add_argument("--weight-by-game", action="store_true",
                        help="alias for --weighting game")
    parser.add_argument("--focal-boost", type=float, default=1.0,
                        help="extra relative mass for the focal deck under --weighting deck-balanced")
    parser.add_argument("--feature-set", choices=("all", "compact-v2"), default="all",
                        help="all contract features or compact-v2 (53 permutation-invariant columns)")
    parser.add_argument("--calibrate-on", choices=("auto", "all", "focal"), default="auto",
                        help="validation rows used for Platt/temperature calibration (auto -> focal for deck-balanced)")
    parser.add_argument("--backend", choices=("auto", "lightgbm", "sklearn", "pure"), default="auto")
    parser.add_argument("--val-fraction", type=float, default=0.20)
    parser.add_argument("--n-estimators", type=int, default=60)
    parser.add_argument("--max-depth", type=int, default=4)
    parser.add_argument("--learning-rate", type=float, default=0.05)
    parser.add_argument("--min-samples-leaf", type=int, default=20)
    parser.add_argument("--l2-reg", type=float, default=1.0)
    parser.add_argument("--colsample-bytree", type=float, default=1.0)
    parser.add_argument("--subsample", type=float, default=1.0)
    parser.add_argument("--blend-mode", choices=("PROB_CENTERED", "LOGIT_CENTERED"), default="PROB_CENTERED")
    parser.add_argument("--blend-weight", type=float, default=400.0)
    parser.add_argument("--no-calibrate", action="store_true")
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    rows, stats = load_verified_snapshots(args.runs, arms=args.arms, observer=args.observer)
    train_rows, val_rows, splits = split_by_block(rows, val_fraction=args.val_fraction)
    train_blocks = sorted(b for b, s in splits.items() if s == "train")
    val_blocks = sorted(b for b, s in splits.items() if s == "val")
    model = train_and_export(
        train_rows,
        val_rows,
        contract=stats["contract"],
        backend=args.backend,
        objective=args.objective,
        weight_by_game=args.weight_by_game,
        weighting=args.weighting,
        focal_boost=args.focal_boost,
        feature_set=args.feature_set,
        calibrate_on=args.calibrate_on,
        n_estimators=args.n_estimators,
        max_depth=args.max_depth,
        learning_rate=args.learning_rate,
        min_samples_leaf=args.min_samples_leaf,
        l2_reg=args.l2_reg,
        colsample_bytree=args.colsample_bytree,
        subsample=args.subsample,
        blend_mode=args.blend_mode,
        blend_weight=args.blend_weight,
        calibrate=not args.no_calibrate,
        seed=args.seed,
        metadata={
            "arms": args.arms,
            "observer": args.observer,
            "ingestionStats": stats,
            "trainBlockCount": len(train_blocks),
            "valBlockCount": len(val_blocks),
        },
    )
    sha = write_checkpoint(model, args.output)
    summary = {
        "output": str(args.output.resolve()),
        "sha256": sha,
        "featureContract": model["featureContract"],
        "featureSet": model["training"]["featureSet"],
        "activeFeatureCount": model["training"]["activeFeatureCount"],
        "backend": model["training"]["backend"],
        "objective": args.objective,
        "observer": args.observer,
        "weighting": model["training"]["weighting"],
        "focalBoost": args.focal_boost,
        "calibrateOn": model["training"]["calibrateOn"],
        "trees": len(model["trees"]),
        "temperature": model["temperature"],
        "calibratedTemperature": model["training"]["calibratedTemperature"],
        "trainBlocks": len(train_blocks),
        "valBlocks": len(val_blocks),
        "valMetrics": model["training"]["valMetricsCalibrated"],
    }
    print(json.dumps(summary, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
