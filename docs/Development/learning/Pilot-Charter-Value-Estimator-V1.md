# F5-E1-T1 · Pilot charter: 4-seat Commander position-value estimator (`VALUE_STATE_V1`)

Owner: **F5 → F5-E1 → F5-E1-T1** (charter & objective), paired with the
prospective **F4-E3-T1** challenge-pod thresholds and **F2-E1** scoped
observation contract for `VALUE_STATE_V1`.

Status: **Complete (scoped) for design; authorized for implementation.**
No trained weights or playing-strength claim exist until `F5-E2`, `F5-E3`,
and `F5-E4` complete and pass their acceptance gates.

## 1. Pilot scope and frozen baseline

| Dimension | Agreed contract |
| --- | --- |
| Decision family / component | Leaf position-value / 4-seat win-probability estimator inside `FlatMonteCarloPicker.scorePosition`. |
| Supported format & seats | 4-player regular Commander (`40` starting life, pickup information condition). Unsupported formats or player counts (`!= 4`) fall back to pure heuristic scoring. |
| Evaluation pod | Doctor/Yasmin challenge pod (`doctor-challenge-v1.json`): Doctor/Yasmin (focal) vs Atarka, Emmara, and Y'shtola on `Default` heuristic. Claims stay scoped to this pod. |
| Frozen Control arm (`M`) | Current Forge AI + Flat MC defaults (`FLAT_MC_PRUNING=true`, `4+2` rounds, verified `34/34` parity, no value model). |
| Candidate arm (`M+Value`) | Identical Forge AI + Flat MC defaults at the focal seat with a versioned `VALUE_STATE_V1` GBDT checkpoint loaded in-process. All 3 opponents remain fixed on `Default` heuristic. |
| Non-goals | Replacing the rules engine, altering card legality, exposing hidden opponent hands/libraries, online weight updates during play, or making field-wide/balanced-pod strength claims from this pod alone. |

## 2. Permitted observation contract (`VALUE_STATE_V1`)

A single pure-Java feature extractor in `forge-ai` (`ValueStateFeatures`)
computes the fixed-order numeric vector for **both** offline `MAIN2`
snapshot recording and live `FlatMonteCarloPicker.scorePosition` inference,
eliminating train/serve feature skew.

### Observer visibility rules
1. **Strictly permitted view only.** Only public zones (battlefield,
   graveyard, stack, command zone, face-up exile, public counters/life/turn)
   and the observing player's own private hand and castable face-down/impulse
   exile permissions (`canBeShownTo(observer)` / playable-from-exile checks)
   may be inspected.
2. **Forbidden fields.** Opponent hand card identities, any library contents
   or order (including own library), hidden face-down card identities not
   visible to the observer, game seeds, RNG state, internal entity IDs, and
   future/outcome fields are strictly excluded.
3. **Relative seat ordering.** Seat `0` is always the observing player
   (`simAi` at inference, or the recorded seat at snapshot time). Seats
   `1`, `2`, `3` are the remaining seats in clockwise turn order from the
   observer (including eliminated seats with `inGame = 0` and zeroed board
   stats so the 4-seat softmax vector has fixed width `4`).

### Feature vector specification (`VALUE_STATE_V1`, 72 features)

- **Global table context (8 features):**
  1. `turn_number`: current global turn count (clamped `[0, 100]`).
  2. `is_own_turn`: `1.0` if active player is observer, else `0.0`.
  3. `active_seat_offset`: clockwise distance `[0..3]` from observer to active player.
  4. `phase_code`: normalized phase bucket (`0`=pre-main1, `1`=main1, `2`=combat, `3`=main2, `4`=end).
  5. `alive_players`: number of players currently in game (`[1..4]`).
  6. `stack_size`: number of objects on the stack.
  7. `own_hand_nonland_count`: count of nonland cards in observer's hand.
  8. `own_hand_avg_cmc`: mean mana value of nonland cards in observer's hand (`0.0` if none).
- **Observer-private hand & exile-castable summary (8 features):**
  9. `own_hand_lands`: land cards in observer's hand.
  10. `own_hand_creatures`: creature cards in observer's hand.
  11. `own_hand_instants_flash`: instant or flash nonland cards in observer's hand.
  12. `own_hand_sorceries`: sorcery cards in observer's hand.
  13. `own_hand_ramp_artifacts_enchantments`: artifact/enchantment/planeswalker cards in observer's hand.
  14. `own_hand_castable_now`: nonland cards in hand with `CMC <= own_mana_sources`.
  15. `own_exile_visible_count`: observer-owned exile cards visible to observer (`canBeShownTo`).
  16. `own_exile_playable_count`: observer-owned cards in exile with an active play/cast permission for observer (e.g., foretold, plotted, impulse exile, suspend/adventure/paradox payoffs).
- **Per-seat public summary (4 seats × 14 features = 56 features, ordered clockwise `s0`..`s3`):**
  For each seat `k ∈ {0, 1, 2, 3}`:
  1. `s{k}_in_game`: `1.0` if player is still in the game, else `0.0`.
  2. `s{k}_life`: current life total (clamped `[-20, 200]`).
  3. `s{k}_max_cmd_dmg_taken`: maximum commander damage taken by this seat from any single commander (`[0, 40]`).
  4. `s{k}_poison`: poison counters (`[0, 20]`).
  5. `s{k}_hand_size`: public hand card count.
  6. `s{k}_graveyard_size`: public graveyard card count.
  7. `s{k}_lands_total`: lands on battlefield controlled by seat `k`.
  8. `s{k}_untapped_mana_sources`: untapped lands and mana-producing permanents on battlefield.
  9. `s{k}_nonland_permanents`: nonland permanents on battlefield.
  10. `s{k}_creature_count`: creatures on battlefield.
  11. `s{k}_creature_power_sum`: sum of net power of creatures on battlefield.
  12. `s{k}_creature_toughness_sum`: sum of net toughness of creatures on battlefield.
  13. `s{k}_evasion_power_sum`: sum of net power of creatures with flying, trample, menace, unblockable, or shadow.
  14. `s{k}_commanders_in_play`: count of seat `k`'s commanders currently on the battlefield (`0`, `1`, or `2` for partners).

*(Any change to feature count, order, or definition requires incrementing the contract identifier from `VALUE_STATE_V1` to `VALUE_STATE_V2`.)*

### Contract extension (`VALUE_STATE_V2`, 116 features — `F2-E1-T10`)

`VALUE_STATE_V2` preserves the exact 72 `VALUE_STATE_V1` features at indices `0..71`
(with `s{k}_commanders_in_play` counted directly from live battlefield `Card.isCommander()`
objects to avoid stale pre-zone-change references) and appends 44 permitted public features
balancing combat-centric and non-combat/engine-centric Commander decks:

- **Per-seat combat & non-combat engine summary (`72..99`, 4 seats × 7 features = 28 features):**
  1. `s{k}_cmd_casts`: total times seat `k` has cast their commander(s) (`[0, 20]`).
  2. `s{k}_nonland_mv_sum`: total mana value of nonland permanents on battlefield (`[0, 200]`).
  3. `s{k}_mana_rocks_dorks`: nonland permanents with mana abilities.
  4. `s{k}_noncreature_permanents`: nonland, noncreature permanents (artifacts, enchantments, planeswalkers, battles).
  5. `s{k}_creatures_with_counters`: creatures with counters on them.
  6. `s{k}_untapped_blocker_power`: sum of net power of untapped creatures.
  7. `s{k}_untapped_tap_abilities`: untapped, non-summoning-sick nonland permanents with a non-mana `{T}` activated ability.
- **Permutation-invariant opponent & table-relative standing (`100..115`, 16 features, over alive opponents `k ∈ {1, 2, 3}`):**
  `opp_max_life`, `opp_min_alive_life`, `opp_sum_life`, `opp_max_power`, `opp_sum_power`,
  `opp_max_evasion_power`, `opp_max_nonland_mv`, `opp_max_noncreature_permanents`,
  `opp_max_hand_size`, `opp_cmd_in_play_sum`, `s0_life_minus_opp_max`,
  `s0_power_minus_opp_max`, `s0_nonland_mv_minus_opp_max`, `s0_lands_minus_opp_max`,
  `s0_hand_minus_opp_max`, and `s0_life_share`.

`ValueModel` and `tools/value-pilot/` support both `VALUE_STATE_V1` (72) and
`VALUE_STATE_V2` (116) strictly by declared `featureContract`, rejecting mixed-contract
runs or out-of-range tree splits. `CommanderValueSnapshotWriter` emits `VALUE_STATE_V2`.

## 3. Training data, supervision objective, and splits (`F5-E3`)

- **Collection source:** ~150–250 fresh **Development** blocks (1,200–2,000 games) on the owner's local WSL2 PC using the frozen Doctor/Yasmin lineup (`H` and `M` arms), with per-slot isolation and immutable receipts.
- **Snapshot cadence:** Record one `VALUE_STATE_V1` snapshot per alive seat per turn upon entering `MAIN2` (matching `FlatMonteCarloPicker.scorePosition`'s primary evaluation phase). Tag each row with `blockId`, `slotId`, `arm`, `seed`, `turn`, `seatIndex`, `focalSeat`, and `winnerSeat` (joined only offline from the verified parent receipt).
- **Eligibility & censoring:** Only verified `NORMAL` games with a valid single winner seat enter training. Timeouts, process kills, worker errors, draws, and unverified attempts are strictly excluded.
- **Partitioning:** Split **by block** (80% train / 20% validation within Development) so games sharing a seed or deck rotation never straddle train and validation. Development blocks remain strictly disjoint from Calibration and Held-out Evaluation blocks.
- **Objective:** 4-class softmax cross-entropy predicting `[p_s0, p_s1, p_s2, p_s3]` (the probability that relative seat `0, 1, 2, 3` wins the game). This preserves multiplayer threat awareness (distinguishing which opponent leads) and avoids treating a game win as a label that every individual play was good. Track multiclass log-loss, Brier score, and reliability/calibration error on the 20% validation blocks, and ablate `M`-only vs `H+M` training subsets.
- **Iterative refresh (v2):** Only if v1 demonstrates positive validation calibration and dev-screen signal will a v2 policy-generated data refresh be authorized.

## 4. Model format, leaf blend, and safe fallback (`F5-E2`)

- **Model family:** Compact Gradient Boosted Decision Tree (GBDT) 4-class softmax ensemble trained offline in Python (LightGBM / scikit-learn `HistGradientBoostingClassifier`), exported to a versioned JSON artifact (`schemaVersion: "VALUE_GBDT_V1"`, `featureContract: "VALUE_STATE_V1"`, `featureNames`, `numClasses: 4`, `baseScores`, `trees`, `blendWeight`, `blendMode`, `temperature`, `checkpointSha256`, training manifest metadata).
- **Leaf integration in `FlatMonteCarloPicker.scorePosition`:**
  - Compute the existing heuristic position score `h = score.value + StrategicEvaluator.adjust(...) + holdAndRisk + selectionBonus`.
  - On supported 4-player Commander non-terminal states, run the pure-Java GBDT scorer on `ValueStateFeatures.extract(simGame, simAi)` to obtain calibrated probabilities `[p0, p1, p2, p3]` (with temperature scaling from the checkpoint).
  - Apply the additive calibrated residual:
    - `blendMode = "PROB_CENTERED"`: `h + round(blendWeight * (p0 - 0.25))`
    - `blendMode = "LOGIT_CENTERED"`: `h + round(blendWeight * (log(p0 / (1 - p0)) - log(0.25 / 0.75)))`
  - Preserve terminal `WIN_VALUE` / `LOSS_VALUE` checks, final clamping to `(LOSS_VALUE + 1, WIN_VALUE - 1)`, `heuristicBonus = 80`, and `PRUNE_MIN_GAP = 25`.
  - Because `FlatMonteCarloPicker` compares candidate `c` against heuristic candidate `0` on shared seeds, the paired score difference automatically incorporates `blendWeight * (p0(c) - p0(0))` (action win-probability lift over replacement) without a separate WAR model. Offline WPA/WAR reporting remains a separate v1.1/v2 diagnostic.
- **Strict fallback guarantees:**
  - Missing path, unreadable/corrupt JSON, unsupported `schemaVersion` or `featureContract`, feature-name mismatch, NaN/Inf weights, non-4-player game, non-Commander game, or any runtime exception during feature extraction/scoring cleanly falls back to `delta = 0` (exact frozen Flat MC baseline) and records fallback count/reason in diagnostics.
  - `blendWeight == 0.0` must reproduce frozen Flat MC decisions and next `MyRandom` draw identically.

## 5. Prospective F4 benchmark thresholds and two-stage qualification (`F4-E3-T1` / `F5-E4`)

| Gate | Scope & size | Statistical & operational criteria |
| --- | --- | --- |
| Stage 1 — Unit & parity gate | Java + Python test suites | `VALUE_STATE_V1` hidden-info isolation; Java-vs-Python numerical parity (`<= 1e-6` max probability delta); `blendWeight=0` exact baseline parity; corrupt/missing/non-4p fallback tests; parallel campaign recovery tests. |
| Stage 2 — Development screen | 32–64 fresh Development blocks (`256–512` games, `M` vs `M+Value`) | Verify end-to-end learned scoring activation, zero unexpected fallback, calibrated timeout ceilings (`<=1%` missing/arm), and pick `blendWeight` / `blendMode` before locking the held-out checkpoint. |
| Stage 3 — Frozen held-out confirmation | ~636 fresh Held-out Evaluation blocks (`5,088` games, `+8pp` sensitivity at `>=97%` power under `<=1%` missing/arm) | Primary interval: **exploratory mixture** (lower bound `> 0` required for a positive strength claim); conservative **V1** reported alongside. Operational floor: **`>=90%` complete blocks** and **`<=1%` missing per arm**. No outcome-driven peeking, retries, or checkpoint edits once opened. |

## 6. Execution plan and task breakdown

1. **F5-E1-T1 + F4 threshold lock (this document):** Record charter, `VALUE_STATE_V1` contract, and F4 thresholds across learning docs.
2. **F4-E4-T4-ST5 / F4-E1-T9-ST1:** Add bounded opt-in `--workers N` (default `1`) to `tools/commander-benchmark/campaign.py` and `M` vs `M+Value` arm configuration in `CommanderBenchmarkChild` / benchmark tools, preserving per-slot isolation, receipts, and pause/resume.
3. **F2-E1-T9 (scoped `VALUE_STATE_V1`):** Implement shared pure-Java `ValueStateFeatures` extractor and opt-in `MAIN2` snapshot writer with strict hidden-info isolation tests.
4. **F5-E2-T1:** Implement pure-Java `ValueModel` GBDT JSON loader/scorer, `FlatMonteCarloPicker.scorePosition` additive blend, diagnostic fallback accounting, and parity/fallback tests.
5. **F5-E3-T1:** Implement offline Python training, block-level 80/20 validation, calibration, JSON export, and Java-vs-Python parity test in `tools/value-pilot/`, plus WSL2 collection/training walkthrough.
6. **F5-E4-T1:** Run WSL2 dev collection, train v1 checkpoint, execute Stage 2 dev screen, and (if positive) open Stage 3 frozen held-out confirmation.
