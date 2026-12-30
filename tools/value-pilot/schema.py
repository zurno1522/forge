"""VALUE_STATE_V1 feature schema and VALUE_GBDT_V1 model validation/inference (F5-E3-T1)."""
import json
import math

CONTRACT_VERSION = "VALUE_STATE_V1"
SCHEMA_VERSION = "VALUE_GBDT_V1"
NUM_SEATS = 4
UNIFORM_FOUR_SEAT_PROB = 0.25
UNIFORM_FOUR_SEAT_LOGIT = math.log(UNIFORM_FOUR_SEAT_PROB / (1.0 - UNIFORM_FOUR_SEAT_PROB))
PROB_EPS = 1e-6

_SEAT_SUFFIXES = (
    "in_game",
    "life",
    "max_cmd_dmg_taken",
    "poison",
    "hand_size",
    "graveyard_size",
    "lands_total",
    "untapped_mana_sources",
    "nonland_permanents",
    "creature_count",
    "creature_power_sum",
    "creature_toughness_sum",
    "evasion_power_sum",
    "commanders_in_play",
)

FEATURE_NAMES = (
    "turn_number",
    "is_own_turn",
    "active_seat_offset",
    "phase_code",
    "alive_players",
    "stack_size",
    "own_hand_nonland_count",
    "own_hand_avg_cmc",
    "own_hand_lands",
    "own_hand_creatures",
    "own_hand_instants_flash",
    "own_hand_sorceries",
    "own_hand_ramp_artifacts_enchantments",
    "own_hand_castable_now",
    "own_exile_visible_count",
    "own_exile_playable_count",
    *(f"s{k}_{suffix}" for k in range(NUM_SEATS) for suffix in _SEAT_SUFFIXES),
)

FEATURE_COUNT = len(FEATURE_NAMES)
assert FEATURE_COUNT == 72


def unique_fields(pairs):
    out = {}
    for key, value in pairs:
        if key in out:
            raise ValueError(f"duplicate JSON key: {key}")
        out[key] = value
    return out


def load_json(path):
    with path.open(encoding="utf-8") as stream:
        return json.load(stream, object_pairs_hook=unique_fields)


def validate_model(model):
    if not isinstance(model, dict):
        raise ValueError("model must be a JSON object")
    if model.get("schemaVersion") != SCHEMA_VERSION:
        raise ValueError(f"unsupported schemaVersion: {model.get('schemaVersion')}")
    if model.get("featureContract") != CONTRACT_VERSION:
        raise ValueError(f"unsupported featureContract: {model.get('featureContract')}")
    if tuple(model.get("featureNames", ())) != FEATURE_NAMES:
        raise ValueError("featureNames disagree with VALUE_STATE_V1")
    if model.get("numClasses") != NUM_SEATS:
        raise ValueError(f"expected numClasses=4, got {model.get('numClasses')}")
    temp = model.get("temperature")
    if not isinstance(temp, (int, float)) or not math.isfinite(temp) or temp <= 0:
        raise ValueError(f"temperature must be positive finite: {temp}")
    if model.get("blendMode") not in ("PROB_CENTERED", "LOGIT_CENTERED"):
        raise ValueError(f"unknown blendMode: {model.get('blendMode')}")
    weight = model.get("blendWeight")
    if not isinstance(weight, (int, float)) or not math.isfinite(weight):
        raise ValueError(f"blendWeight must be finite: {weight}")
    base = model.get("baseScores")
    if not isinstance(base, list) or len(base) != NUM_SEATS or not all(
        isinstance(x, (int, float)) and math.isfinite(x) for x in base
    ):
        raise ValueError("baseScores must be 4 finite numbers")
    trees = model.get("trees")
    if not isinstance(trees, list):
        raise ValueError("trees must be a list")
    for idx, tree in enumerate(trees):
        c = tree.get("classIndex")
        if type(c) is not int or not 0 <= c < NUM_SEATS:
            raise ValueError(f"trees[{idx}].classIndex out of range")
        feat, thresh, left, right, val = (tree[k] for k in ("feature", "threshold", "left", "right", "value"))
        n = len(feat)
        if n == 0 or any(len(arr) != n for arr in (thresh, left, right, val)):
            raise ValueError(f"trees[{idx}] node arrays must be non-empty and equal length")
        for f_idx, t_val, l_idx, r_idx, v_val in zip(feat, thresh, left, right, val):
            if not math.isfinite(t_val) or not math.isfinite(v_val):
                raise ValueError(f"trees[{idx}] contains non-finite value")
            if f_idx >= 0:
                if not 0 <= f_idx < FEATURE_COUNT or not (0 <= l_idx < n and 0 <= r_idx < n):
                    raise ValueError(f"trees[{idx}] invalid split index")
    return model


def evaluate_tree(tree, features):
    node = 0
    feat = tree["feature"]
    thresh = tree["threshold"]
    left = tree["left"]
    right = tree["right"]
    val = tree["value"]
    while feat[node] >= 0:
        node = left[node] if features[feat[node]] <= thresh[node] else right[node]
    return float(val[node])


def predict_logits(model, features):
    logits = [float(x) for x in model["baseScores"]]
    for tree in model["trees"]:
        logits[tree["classIndex"]] += evaluate_tree(tree, features)
    return logits


def softmax(logits, temperature=1.0):
    scaled = [x / temperature for x in logits]
    m = max(scaled)
    exps = [math.exp(x - m) for x in scaled]
    total = sum(exps)
    return [e / total for e in exps]


def predict_probabilities(model, features):
    return softmax(predict_logits(model, features), model["temperature"])


def delta_from_probabilities(model, probs):
    weight = float(model["blendWeight"])
    if weight == 0.0:
        return 0
    p0 = probs[0]
    if model["blendMode"] == "PROB_CENTERED":
        centered = p0 - UNIFORM_FOUR_SEAT_PROB
    else:
        clamped = max(PROB_EPS, min(1.0 - PROB_EPS, p0))
        centered = math.log(clamped / (1.0 - clamped)) - UNIFORM_FOUR_SEAT_LOGIT
    # Match Java Math.round(double): floor(x + 0.5)
    return math.floor(weight * centered + 0.5)
