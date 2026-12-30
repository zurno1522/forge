# Forge Commander Position-Value Pilot (`F5-E3-T1` / `VALUE_STATE_V1`)

Offline 4-seat softmax GBDT training, temperature calibration, and `VALUE_GBDT_V1`
JSON export for `FlatMonteCarloPicker.scorePosition`.

See [Pilot-Charter-Value-Estimator-V1.md](../../docs/Development/learning/Pilot-Charter-Value-Estimator-V1.md)
for the feature contract, blend formula, fallback guarantees, and two-stage F4 thresholds.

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

## 3. Train, calibrate, and export a `VALUE_GBDT_V1` checkpoint

```bash
python3 -B tools/value-pilot/train.py "$dev/runs" \
  --output "$dev/models/value-v1.json" \
  --arms all \
  --backend auto \
  --n-estimators 80 \
  --max-depth 4 \
  --learning-rate 0.05 \
  --blend-mode PROB_CENTERED \
  --blend-weight 400
```

- Only verified `NORMAL` games with a single winner enter training; timeouts,
  errors, and draws are excluded automatically.
- Splits are strictly block-level (80% train / 20% validation) and post-hoc
  temperature calibration is fitted on the validation blocks.
- Use `--arms candidate` to ablate `M`-only vs `H+M` (`--arms all`).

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
