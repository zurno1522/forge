# Forge Commander Position-Value Pilot (`F5-E3` / `VALUE_STATE_V2`)

Offline 4-seat softmax and binary-focal GBDT training, calibration, inspection, and
`VALUE_GBDT_V1` JSON export for `FlatMonteCarloPicker.scorePosition` (`VALUE_STATE_V2`
116 features, with full backward compatibility for `VALUE_STATE_V1` 72-feature checkpoints).

See [Pilot-Charter-Value-Estimator-V1.md](../../docs/Development/learning/Pilot-Charter-Value-Estimator-V1.md)
for the feature contracts, blend formula, fallback guarantees, and two-stage F4 thresholds.

## 1. Build & run tests (including live Java-vs-Python parity)

On WSL2 (after `git pull --ff-only origin goldfish-trace`):

```bash
mvn -B -pl forge-gui-desktop -am -Dtest=CommanderPodInspectionTest -Dsurefire.failIfNoSpecifiedTests=false test
python3 -B -m unittest discover -s tools/value-pilot -p "test_*.py"
```

Optional fast training backends for 100k+ rows on WSL2:

```bash
python3 -m pip install -r tools/value-pilot/requirements.txt
```

## 2. Collect fresh development snapshots on WSL2 (150–250 blocks)

Prepare fresh Doctor/Yasmin blocks (automatically excluding all prior exposed seeds,
enabling `-Dforge.benchmark.valueSnapshots=true`, and setting 360s/420s ceilings):

```bash
dev="$HOME/forge-value-collect"
python3 -B tools/value-pilot/prepare_pilot_run.py "$dev" --collect --blocks 160
python3 -B tools/commander-benchmark/campaign.py \
  "$dev/plan.json" "$dev/config.json" "$dev/runs" \
  --alpha 0.05 --workers 3
```

Press `Ctrl-C` anytime to drain in-flight games cleanly and resume later with
`--workers 1`, `2`, `3`, or `4`.

## 3. Train, calibrate, inspect, and export a `VALUE_GBDT_V1` checkpoint

For asymmetric pods (such as Doctor/Yasmin vs Atarka/Emmara/Y'shtola), train on all
4 seats with `--weighting deck-balanced --focal-boost 2.0 --feature-set compact-v2`
(exact 25%/75% win/loss weighting per deck kills cross-deck Simpson's paradox while
learning general Commander fundamentals from 20× more winning trajectories, and Platt
calibration is fitted automatically on focal validation rows):

```bash
python3 -B tools/value-pilot/train.py "$dev2/runs" \
  --output "$dev2/models/value-v2-compact-bal.json" \
  --arms all \
  --observer all \
  --objective binary-focal \
  --weighting deck-balanced \
  --focal-boost 2.0 \
  --feature-set compact-v2 \
  --calibrate-on focal \
  --backend lightgbm \
  --n-estimators 150 \
  --max-depth 3 \
  --min-samples-leaf 200 \
  --l2-reg 25.0 \
  --colsample-bytree 0.6 \
  --subsample 0.8 \
  --learning-rate 0.04 \
  --blend-mode LOGIT_CENTERED \
  --blend-weight 250
```

Inspect top splits, feature sensitivity signs, per-deck win rates, and paired screen outcomes:

```bash
python3 -B tools/value-pilot/inspect_model.py \
  --model "$dev2/models/value-v2-compact-bal.json" \
  --runs "$dev2/runs"
```

- Only verified `NORMAL` games with a single winner enter training; timeouts,
  errors, and draws are excluded automatically.
- Splits are strictly block-level (80% train / 20% validation). `binary-focal` fits
  2-parameter Platt calibration `(T, beta)` folded into `VALUE_GBDT_V1` (exact
  `sigmoid(z/T + beta)` in unchanged Java `ValueModel`); `compact-v2` remaps tree
  splits back into canonical `VALUE_STATE_V2` indices `0..115` with a post-fit parity check.
- Use `--arms candidate` to ablate `M`-only vs `H+M` (`--arms all`), or `--observer focal`
  for focal-only ablations.

## 4. Stage 2 development screen: Frozen Flat MC (`M`) vs `M+Value` (`M/MV`)

Prepare 32–64 fresh blocks strictly excluding the training blocks:

```bash
screen="$HOME/forge-value-screen"
python3 -B tools/value-pilot/prepare_pilot_run.py "$screen" \
  --evaluate --blocks 32 \
  --value-model "$dev/models/value-v1.json" \
  --exclude-plan "$dev/plan.json"
python3 -B tools/commander-benchmark/campaign.py \
  "$screen/plan.json" "$screen/config.json" "$screen/runs" \
  --alpha 0.05 --workers 3
```

Control runs frozen Flat MC (`M`); Candidate runs Flat MC + `ValueModel` (`MV`);
opponents stay fixed on `Default` heuristic. Only after Stage 2 validates learned
control, `<=1%` missing/arm, and the frozen `blendWeight` should Stage 3 held-out
confirmation (~636 fresh blocks, `+8pp` sensitivity) be opened.
