# Current execution plan

This file controls work selection under the
[five-feature roadmap](../Simulation-Learning-Roadmap.md) and
[planning rules](Plan-Governance.md). It is not a list of automatically authorized
implementation work.

## Current authorization envelope

**F4-E3-T1 challenge-pod thresholds locked & F5-E1-T1 pilot stack delivered.**
The owner froze the current Forge AI + Flat MC defaults (`FLAT_MC_PRUNING=true`,
`4+2` rounds) on the Doctor/Yasmin challenge pod, locked the two-stage F4
thresholds (32–64 block dev screen; ~636-block `+8pp` held-out confirmation
with exploratory mixture primary, V1 alongside, `>=90%` complete blocks and
`<=1%` missing/arm) in [Commander-Outcome-Analysis.md](Commander-Outcome-Analysis.md#prospective-challenge-pod-thresholds-selected-f4-e3-t1),
and authorized [Pilot-Charter-Value-Estimator-V1.md](Pilot-Charter-Value-Estimator-V1.md)
(`VALUE_STATE_V1`, 72 permitted features, 4-seat GBDT win-probability model
scored in-process in pure Java, additive blend inside
`FlatMonteCarloPicker.scorePosition`). Delivered and verified:
1. **`F4-E4-T4-ST5` / `F4-E1-T9-ST1` (complete):** bounded opt-in `--workers N`
   in `campaign.py` + `M/MV` arm wiring in `schedule.py`, `run_slot.py`, and
   `CommanderBenchmarkChild` (`207` Python benchmark tests OK, `2/2` inspection).
2. **`F2-E1-T9` (complete):** shared pure-Java `ValueStateFeatures` extractor
   + opt-in `MAIN2` `CommanderValueSnapshotWriter` (`3/3` isolation/rotation tests).
3. **`F5-E2-T1` (complete):** pure-Java `ValueModel` GBDT JSON loader/scorer +
   `FlatMonteCarloPicker.scorePosition` additive blend and fallback/parity tests
   (`36/36` Java tests, `0` Checkstyle violations).
4. **`F5-E3-T1` (complete):** offline Python trainer, temperature calibrator,
   `VALUE_GBDT_V1` exporter, `prepare_pilot_run.py`, and live Java-vs-Python
   numerical parity test (`<=1e-6`, `tools/value-pilot/`).
5. **`F5-E4-T1` Stage 2 screen-v1 (complete — operational pass, strength flat; Stage 3 held):**
   - 160-block WSL2 dev collection (`1,280` slots, `H/M`, `--workers 3`, `360s/420s`):
     `1,273` verified `NORMAL` winning games (`H`: `28/637` = `4.40%`, `M`: `31/636` = `4.87%`,
     `<0.7%` missing/arm).
   - First 32-block Stage 2 dev screen (`M/MV` with pooled `value-v1-d6.json`, `256` slots):
     `MV` completed `128/128` (`100%`, `0` timeouts/errors), `M` `127/128`, paired starts
     `128/128` agreed; wins `6/128` (`MV`) vs `7/127` (`M`), `diffWinner=56/127`.
   - **Root cause (diagnosed via sensitivity probe):** Pooling all 4 seats without deck
     identity caused **cross-deck Simpson's paradox**: because Doctor/Yasmin uniquely uses
     impulse exile and wins `~4.8%` vs opponents `~95%`, `value-v1-d6.json` learned an
     inverted penalty on `own_exile_playable_count` (`0->0.3355`, `1->0.1637`, `≈ -290` pts)
     and `s0_creature_power_sum` (`2->0.5394`, `10->0.3093`), while ignoring
     `s0_commanders_in_play`.
6. **`F5-E3-T2` (complete):** added `--observer focal` filtering, `--objective binary-focal`
   (folded into `VALUE_GBDT_V1` with zero Java changes), `--weight-by-game`, exact
   2-parameter Platt / prior-preserving calibration (fixing imbalanced focal calibration
   drift), `focalAuroc`/`focalLogLoss` vs baseline reporting, export parity self-checks,
   and `inspect_model.py` sensitivity/sign-warning/deck-win/screen CLI (`7/7` value-pilot
   tests including live Java `ValueModel` parity + `207/207` benchmark tests).
   Focal-only `value-v1-focal-bin.json` on the existing 1,273 WSL2 games reached
   `focalAuroc = 0.7314`, `focalLogLoss = 0.1503` (baseline `0.1660`), `focalEce = 0.0042`,
   `0` sign warnings; pod breakdown confirmed Y'shtola `57.0%`, Atarka `28.3%`,
   Emmara `10.1%`, Doctor/Yasmin `4.6%`.
7. **`F2-E1-T9` defect fix (complete):** empirical audit of all `44,863` focal snapshots
   revealed `s{k}_commanders_in_play` was `0` on every row because `Player.getCommanders()`
   retains pre-zone-change `Card` references after `Command -> Stack -> Battlefield` casts
   create new `Card` instances (`GameAction.java:207`). Fixed `ValueStateFeatures.extract`
   to count live battlefield commanders directly via `c.isCommander()` and added a real
   cast-path + `GameCopier` regression test (`8/8` Java tests, `0` Checkstyle violations,
   `7/7` Python parity tests).
8. **`F2-E1-T10` / `F5-E2-T2` / `F5-E3-T3` (`VALUE_STATE_V2`, complete):**
   - Extended `ValueStateFeatures` to `VALUE_STATE_V2` (`116` features = `72` V1 prefix +
     `4 × 7` per-seat combat & non-combat engine trackers [`cmd_casts`, `nonland_mv_sum`,
     `mana_rocks_dorks`, `noncreature_permanents`, `creatures_with_counters`,
     `untapped_blocker_power`, `untapped_tap_abilities`] + `16` permutation-invariant
     opponent & table-relative standing features).
   - Preserved strict backward compatibility for `VALUE_STATE_V1` (`72`) in `ValueModel`,
     `schema.py`, `dataset.py`, `train.py`, and `inspect_model.py` (with physically
     consistent Block-C recomputation during V2 sensitivity sweeps and mixed-contract
     rejection).
   - Verified `9/9` Java tests (`ValueStateFeaturesTest` + `ValueModelTest`, including
     eliminated-player `GameCopier` 116-feature bit-for-bit parity and live V1 + V2
     Commander search steering), `0` Checkstyle violations, `7/7` Python value-pilot tests
     (including live Java `ValueModel.class` parity `<= 1e-6` for both V1 and V2), and
     `207/207` benchmark tests (`skipped=2`).
9. **`F5-E3-T4` (complete — V2 160-block collection, 5-fold CV, and Recipe 7 trainer):**
   - Completed 160-block WSL2 `VALUE_STATE_V2` collection (`1,273 / 1,280` verified winning
     games; pod win rates: Y'shtola `55.6%`, Atarka `28.9%`, Emmara `10.4%`, Doctor/Yasmin `5.0%`).
   - 5-fold block CV evaluated strictly on out-of-fold Doctor/Yasmin focal rows proved monotonic
     gains from V1 (`AUROC=0.6317`, `Turn>=20=0.7208`, `focalLL=0.2093`) → V2 focal-only
     (`0.6469` / `0.7431` / `0.2066`) → V2-compact + strong reg (`0.6640` / `0.7620` / `0.2049`) →
     **Recipe 7: `V2-compact` (53 permutation-invariant features) + deck-balanced 4-seat
     weighting (`25%` per deck, `2x` focal boost) + focal Platt calibration**
     (`AUROC=0.6697`, `Turn>=20=0.7730`, `focalLL=0.2014` vs baseline `0.2201`, all 7 combat +
     non-combat engine + opponent-threat logit signs properly oriented, zero Simpson's paradox).
   - Wired `--weighting deck-balanced`, `--focal-boost`, `--feature-set compact-v2` (with exact
     tree split-index remapping back to canonical `VALUE_STATE_V2` `0..115` and post-fit export
     verification), `--calibrate-on focal`, `--colsample-bytree`, and `--subsample` into
     `tools/value-pilot/` with zero Java changes required (`8/8` value-pilot tests including live
     compiled Java `ValueModel.class` parity `<= 1e-6`, `207/207` benchmark tests).
10. **Next (`F5-E4-T1` Stage 2 screen-v2):** train `value-v2-compact-bal.json` on the existing
    160-block V2 data, inspect sensitivity via `inspect_model.py`, and run a 32-block fresh
    Stage 2 `M/MV` screen before deciding on Stage 3 (~636 blocks) or V3 upgrades.
    *(Planned future candidates if Stage 2 needs further lift: **`F2-E1-T11` (`VALUE_STATE_V3`)**
    recording a variable-length `commanders[]` array in snapshots plus fixed-width set/role
    commander aggregates [`commanders_total`, `in_play_ratio`, `cmd_in_play_mv_sum`,
    `cmd_in_play_tap_abilities`, `cmd_min_zone_tax`, `cmd_max_casts`] so partner/multi-commander
    decks transfer cleanly across rule changes; and enabling `FlatMonteCarloPicker.chooseAttack`
    for combat vs. tap-ability trade-offs.)*

**F1-E2-T1 complete for optional permanent sacrifice.** The owner selected a reusable design for
optional choices during resolution, starting with sacrifice. The [ST1 architecture](Optional-Resolution-Choices.md)
and [F2-E3-T3 visibility review](Optional-Resolution-Choices.md#visibility-and-binding-review)
are complete for design. [ST2](Optional-Resolution-Choices.md#writer-and-reader-contract)
specifies diagnostic capture and strict decoding, including refusal of
dependent answers when pool visibility is uncertain. [ST3](Optional-Resolution-Choices.md#native-operation-review)
delivers the first adapter and strict reader. [ST5](Optional-Resolution-Choices.md#interruption-review)
separates interrupted projections from recording closure. [ST4](Optional-Resolution-Choices.md#live-trace-review)
verified the full and filtered streams on the original Isshin seed.
The replay adds no new sample. Gameplay and model permissions are unchanged.

**F4-E2-T1-ST3 decision.** The owner accepted separate
[challenge and balanced pods](Commander-Corpus-and-Rotation.md#benchmark-purpose).
Keep the owner's Doctor/Yasmin list as the first learning target. Familiar
challenge matchups can support development without proving comparable power.

1. **ST3 history review complete for both purposes.** The
   [owner history review](Commander-Corpus-and-Rotation.md#owner-history-review)
   confirmed no additional reported runs. Keep the original 70 effective seeds in
   development. ST3 pinned the [challenge lineup and partition rules](Commander-Corpus-and-Rotation.md#doctor-challenge-lineup-and-partition-contract).
   ST14 delivered [joint preflight](../../../tools/commander-benchmark/README.md#check-a-proposed-doctor-challenge-split)
   for calibration and evaluation proposals. Actual allocation awaits
   study size and operating limits. Resource and completion checks
   remain with F4-E4. No held-out execution is selected.
2. **Balanced pods, development screen complete.** ST15 retained all
   [48 controls](Commander-Corpus-and-Rotation.md#matched-screen-results)
   across six new seeds. This brought the inventory to 76 effective seeds.
   ST16 and ST17 checked initial deals and kept hands despite wall timeouts.
   One normal finish cannot establish comparable power.
3. **F4-E2-T1-ST18 complete for standard Commander.** Verified redraws
   and bottomed cards from zone changes. All 24 paired comparisons stand.
4. **F4-E4-T1-ST18 complete.** The [startup review](Commander-Runner-Qualification.md#matched-screen-startup-review)
   recovered time before trace creation. Both tier 1 games reached their
   game deadline. Keep the reference settings.
5. **F4-E4-T1-ST19 complete.** Both [untraced CLI games](Commander-Runner-Qualification.md#completion-without-full-tracing)
   reached the game deadline. The six diagnostic launches add no samples.
6. **F4-E4-T1-ST21 complete.** The [player deadline audit](Commander-Runner-Qualification.md#player-deadlines-in-the-matched-screen)
   found no confirmed independent decision timeout. Keep the five-second
   player session limit unchanged.
7. **F4-E4-T1-ST20 complete.** Both [wider deadline replays](Commander-Runner-Qualification.md#wider-game-and-process-deadlines)
   finished normally with 180 seconds for gameplay and 240 seconds for
   the process. Keep the original outcomes and defaults unchanged.
8. **F4-E4-T1-ST3 development pair reviewed.** Both [dedicated games](Commander-Runner-Qualification.md#dedicated-child-under-wider-deadlines)
   reached the 180-second game limit. The process limit shortened neither
   game. Outcomes and search counts remain unknown. Calibration stays open.
9. **F4-E4-T1-ST23 and ST22 complete.** The [clean build](Commander-Runner-Qualification.md#compiled-baseline-correction)
   corrected a stale classpath. [Turn observations](Commander-Runner-Qualification.md#turn-progress-under-the-game-deadline)
   reached turns 34 and 40. Both games timed out. All 16 observed
   searches fell back to heuristics.
10. **F4-E4-T1-ST25 complete.** [Separated test deadlines](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st25--separate-completion-and-interruption-test-deadlines)
    so a short supervisor window does not mask terminal conflicts.
11. **F4-E4-T1-ST24 complete.** The [second candidate](Commander-Runner-Qualification.md#why-the-picker-returned-too-slow)
    exceeded the projected time allowance on all 16 observed searches.
12. **F4-E4-T1-ST26 complete.** The [timed replay](Commander-Runner-Qualification.md#cost-of-a-second-candidate)
    found the first attempt consumed 97.3% of picker time through the
    second check. Four of 12 produced scores. No second candidate ran.
13. **F4-E4-T1-ST27 complete.** The [stage profile](Commander-Runner-Qualification.md#first-rollout-stage-costs)
    measured 14 first attempts, including five scored and nine cut short.
    Copying and simulated follow-up play together took 84.3% of their time.
14. **F4-E4-T1-ST28 complete.** [JFR follow-up review](Commander-Runner-Qualification.md#follow-up-play-and-deadline-checks-with-jfr)
    separated phase advancement and resolution from AI evaluation waits.
    Neither replay reached a second candidate. Preserve current deadlines.
15. **F4-E4-T1-ST29 complete.** [Game copy samples](Commander-Runner-Qualification.md#game-copy-samples)
    place about 68% of copy samples in printed card construction in both runs.
16. **F4-E4-T1-ST30 complete.** [The heuristic control](Commander-Runner-Qualification.md#replacement-effect-lookup-with-and-without-monte-carlo)
    reproduced the replacement lookup cost. Startup reduced the available
    game window to 173 seconds. ST3 retains process headroom calibration.
17. **F4-E4-T1-ST32 complete.** [The caller review](Commander-Runner-Qualification.md#which-replacement-queries-repeat)
    confirmed repeated predictions in land planning. No engine change.
18. **F4-E4-T1-ST31 complete.** [The alternate copier](Commander-Runner-Qualification.md#printed-card-copy-fidelity)
    failed 13 of 26 tests. Keep the factory path.
19. **F4-E4-T1-ST33 complete.** [Review of 42 recorded decisions](Commander-Runner-Qualification.md#should-copying-count-against-the-rollout-budget)
    supports keeping copy time charged to the decision.
20. **F4-E4-T1-ST34 complete.** The [isolated planner trial](Commander-Runner-Qualification.md#reusing-one-land-prediction)
    preserved nine decisions and reduced planner predictions from 154 to 78.
21. **F4-E4-T1-ST35 complete.** The [printed card preparation review](Commander-Runner-Qualification.md#printed-card-preparation-in-rollout-copies)
    found little benefit in more parsing caches. Retain the current factory.
22. **F4-E4-T1-ST36 complete.** The [repeated comparison](Commander-Runner-Qualification.md#repeated-land-planner-comparisons)
    matched 72 choices. Planning improved, game timing was mixed. Keep
    the shipping planner unchanged.
23. **F4-E4-T1-ST38 complete.** [Restored face-down exile visibility](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st38--restore-face-down-exile-visibility-in-copied-games)
    and explicit permissions in the copied game. All 38 focused tests passed.
24. **F4-E4-T1-ST37 complete.** The [view review](Commander-Runner-Qualification.md#card-view-updates-during-rollout-copies)
    found no duplicate full updates. Mana display work also constructs
    abilities. Retain the existing initialization.
25. **F4-E4-T1-ST39 deferred.** [Separate display and ability costs](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st39--separate-mana-display-cost-from-ability-construction)
    only if further ST3 calibration warrants it. Prioritize a fresh
    comparison of the two pilot settings on the corrected build.
26. **F4-E4-T1-ST40 complete.** Both [corrected games](Commander-Runner-Qualification.md#dedicated-pair-after-the-exile-fix)
    finished on Codex. The Doctor used rollout results on 17 of 29 searches.
27. **F4-E4-T1-ST42 complete.** [Compare searches by turn and mode](../../../tools/commander-benchmark/README.md#compare-searches-before-and-from-a-turn)
    from existing progress records, including interrupted games.
28. **F4-E4-T1-ST41 complete.** [Late searches across seats](Commander-Runner-Qualification.md#late-searches-across-seats)
    showed 4/17 late decisions by rollouts in the three complete pairs.
    Both seat 4 games reached the gameplay limit.
29. **F4-E4-T1-ST43 complete.** The [maximum-X stress check](Commander-Runner-Qualification.md#maximum-x-during-mass-removal)
    found multi-second payments on a large synthetic board.
30. **F4-E4-T1-ST44 complete.** [Copied play regression](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st44--verify-fallback-after-an-unsuccessful-copied-play)
    verified heuristic fallback even with a payable alternative.
31. **F4-E4-T1-ST45 complete.** [Repeated maximum-X calls](Commander-Runner-Qualification.md#repeated-maximum-x-payment-checks)
    took 39.07 seconds in the original game during the seat 4 replay.
32. **F4-E4-T1-ST46 complete.** [Payment profile](Commander-Runner-Qualification.md#payment-profile-on-the-isolated-board)
    found 62 of 592 maximum-X samples checking evasion.
33. **F4-E4-T1-ST47 complete.** [Zero-damage evasion trial](Commander-Runner-Qualification.md#zero-damage-evasion-trial)
    preserved scores and source order with mixed timing. Keep the original.
34. **F4-E4-T1-ST48 complete.** [Second exposed assignment](Commander-Runner-Qualification.md#second-exposed-atarka-assignment)
    finished in both arms. Rollouts decided 5/6 late searches.
35. **F4-E4-T1-ST49 complete.** [Second Atarka rotation](Commander-Runner-Qualification.md#second-atarka-rotation)
    finished seven of eight games. The seat 3 candidate timed out.
36. **F4-E4-T1-ST50 complete.** [Slow-turn review](Commander-Runner-Qualification.md#search-activity-during-slow-turns)
    found a 52.24 s interval with no active search.
37. **F4-E4-T1-ST51 complete.** [Two turn profiles](Commander-Runner-Qualification.md#turn-profiles-for-the-second-seat-3-assignment)
    ended before the earlier slow turn. Keep the current limits.
38. **F4-E4-T1-ST52 complete.** [Vengeance cache correction](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st52--check-vengeance-replacement-cache-coherence)
    covers gaining and losing the subtype on a warmed state.
39. **F4-E4-T1-ST53 complete.** [Early zone exclusion](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st53--reject-irrelevant-static-abilities-before-zone-checks)
    changed random consumption in a custom condition. Reject that variant.
40. **F4-E4-T1-ST54 complete.** [Default battlefield lookup](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st54--preserve-condition-evaluation-in-zone-queries)
    keeps condition order and the next seeded draw intact.
41. **F4-E4-T1-ST55 complete.** [Commander presence checks](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st55--check-the-commander-property-cost-in-presence-tests)
    improved on all three isolated Lieutenant boards.
42. **F4-E4-T1-ST56 complete.** [Revised engine replay](Commander-Runner-Qualification.md#revised-engine-replay-of-the-seat-3-candidate)
    finished on turn 42. Retain the earlier timeout.
43. **F4-E4-T1-ST57 complete.** [Commander return check](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st57--classify-the-default-confirmation-warning)
    reproduced the generic warning without a timeout. Reference calibration
    under ST3 remains ahead of the deferred [F1-E2-T2 observation design](Feature-1-Subordinate-Choices.md#f1-e2-t2--identify-commander-return-choices).

**F4-E4-T1-ST3 initial development calibration batch complete.** The owner
approved the initial 32 games. Use regular Commander and the revised
ST56 engine. The Doctor/Yasmin list faces Atarka, Emmara and Y'shtola.
Keep the challenger pod and development partition separate from
balanced-pod qualification and held-out results.

1. ST58 complete. Verified the engine, decks, host limits and settings.
2. ST59 complete. Audited history, drew four development blocks and reserved
   them before launching either arm.
3. ST60 complete. Ran the 32 assignments serially. Verified
   all parent receipts without replacing any results.
4. ST65 complete. [Optional wait classification](../../../tools/commander-benchmark/README.md#check-ai-evaluation-timeouts)
   distinguishes logged rollout and main-loop callers before ST61.
5. ST61 complete. Compared paired costs and separated worker waits.
6. ST62 complete. Reconciled all 308 search returns and first-attempt costs.
7. ST66 complete. Reviewed five logged waits. ST67 combat prediction
   investigation is deferred pending evidence of material impact.
8. ST63 complete. Retain the existing single-worker development limits.
9. ST64 complete. [Feasibility review](Commander-Outcome-Analysis.md#four-block-feasibility-review)
   compares 7–14 day schedules. Four effective seeds leave broad uncertainty.

**F4-E4-T1-ST68 complete.** The [fixed check](Commander-Outcome-Analysis.md#fixed-reliability-results)
missed the 90% block floor. All 232 receipts verified, 224 games finished
and 22 of 29 blocks completed. The [capacity estimate](Commander-Runner-Qualification.md#fixed-reliability-campaign)
includes the eight game timeouts.

**F4-E4-T1-ST69 complete.** The [interruption review](Commander-Runner-Qualification.md#interrupted-games-and-search-decisions)
found recurring predicted combat in three interrupted blocks and
1,247 time stops across 2,003 searches in finished games.

**Development follow-up reviewed.** ST67 replayed 0/0 candidate with
timing off and on, then 9/3, 10/0 and 25/2 candidate and both 28/2
arms with timing. Retain original outcomes and limits. ST70 used
existing snapshots. ST5 and ST6 used synthetic trials.

1. F4-E4-T1-ST67 complete. [Timed worker observations](Commander-Runner-Qualification.md#combat-prediction-in-spell-evaluations)
   show substantial prediction costs even when worker waits succeed.
2. F4-E4-T1-ST70 complete. [First-attempt costs](Commander-Runner-Qualification.md#cost-of-search-time-stops)
   show time stops across all 110 finished candidate games.
3. F4-E3-T1-ST5 complete. The [sensitivity study](Commander-Outcome-Analysis.md#low-win-sensitivity)
   shows substantial power loss with unequal missingness.
4. F4-E4-T1-ST71 complete for design. The [caller review](Commander-Runner-Qualification.md#combat-prediction-callers-and-state-lifetime)
   found that identical collection references can represent different choices.
5. F4-E3-T1-ST6 [decision support](Commander-Outcome-Analysis.md#completion-and-detection-probability)
   complete. Retain V1. Choose the primary interval, desired sensitivity
   and acceptable missingness with the owner before confirmation.

**F4-E4-T5 selected first.** [Adaptive search budgeting](Adaptive-Search-Budgeting.md)
has the ST1 contract, [ST2 picker measurement](Adaptive-Search-Budgeting.md#f4-e4-t5-st2--picker-evidence-review)
and [ST3 replay review](Adaptive-Search-Budgeting.md#f4-e4-t5-st3--development-replay-review).
[ST4a–c](Adaptive-Search-Budgeting.md#st4c--replay-and-gap-review)
reconciled skipped searches, controller selections and internal play
results. Leave the ST4d loyalty policy proposal separate.
[ST5a](Adaptive-Search-Budgeting.md#st5a--first-simulated-follow-ups)
measured admitted first-attempt follow-ups. [ST5b](Adaptive-Search-Budgeting.md#st5b--matched-replay-results)
completed four matched development runs.
[ST5c](Adaptive-Search-Budgeting.md#st5c--proposed-bounded-comparison-trial)
proposes a one-choice horizon with carryover in two-line MAIN searches.
The [equal-time review](Adaptive-Search-Budgeting.md#st5c--equal-time-trial-decision)
led to the [ST5d.1 common clock trial](Adaptive-Search-Budgeting.md#st5d1--common-clock-diagnostic).
No bounded deadline exceeded the balance, but three turns still ran
over during engine work. [ST5d.2a complete](Adaptive-Search-Budgeting.md#st5d2a--guarded-rollout-diagnostic).
All six late guarded attempts stopped without a score. The
[workload probe](Adaptive-Search-Budgeting.md#st5d2a-follow-up--search-cost-without-local-time-limits)
found completed first pairs in all ten interrupted calls.
[Four further games](Adaptive-Search-Budgeting.md#four-game-results)
produced 74 paired recommendations. In 12 of 35 wider paired
searches the selected option came after the first two. The
[ST5d.2d.1 Commander pilot](Adaptive-Search-Budgeting.md#commander-convergence-results)
measured intermediate rankings and recommendations. All 20 choices
in one game stayed fixed from round two onward. The
[controlled cost check](Adaptive-Search-Budgeting.md#controlled-battlefield-cost)
found different costs for equal board sizes. Keep composition and
phase attribution with ST5d.2c. A
[constructed stress case](Adaptive-Search-Budgeting.md#hidden-draw-sensitivity-and-pruning)
reproduced a pruning reversal at equal sample limits.
[ST5d.2d.2 complete on fresh streams](Adaptive-Search-Budgeting.md#results-on-fresh-streams).
Delaying pruning until round four reduced reversals from five to
two in 160 searches at a 20-round cap. Agreement reached 82.5% in
that condition. [ST5d.2d.3 complete on two sensitive positions](Adaptive-Search-Budgeting.md#st5d2d3--sensitivity-at-20-and-50-rounds).
Without pruning, 50 rounds produced 90% agreement at six hits and
45% at five. Preserve defaults. Keep the stopping rule offline.
Use the [decision repeatability targets](Adaptive-Search-Budgeting.md#decision-repeatability-targets)
of at least 85% initially and 90% ideally. Prefer a longer planned
evaluation when the extra time buys meaningful repeatability. Keep copied-play
failures under ST4e and time outside search under ST73.
[ST5d.2b.1 timing test complete](Adaptive-Search-Budgeting.md#st5d2b1--retrospective-timing-test).
At 900 ms, projection and carryover each fit nine observed scored
pairs. [ST5d.2b.2 complete for live allocation](Adaptive-Search-Budgeting.md#st5d2b2--live-first-pair-allocation).
Projection scored four of seven eligible pairs and carryover two
of seven in different game paths.
[ST5d.2b.3 complete for the short horizon](Adaptive-Search-Budgeting.md#st5d2b3--one-follow-up-per-option).
All eligible live follow-ups were passes. ST5e needs actual sequences
of spells. [ST5d.2c.1 complete for wider coverage](Adaptive-Search-Budgeting.md#st5d2c1--breadth-before-depth).
At 900 ms the eventual pick still lacked a score in 18 of 35 wider
calls. A cumulative equal split raised this to 32. Keep broader
allocation off. [ST5d.2c.2 complete for low turn balances](Adaptive-Search-Budgeting.md#st5d2c2--low-turn-balances).
Six calls below 200 ms scored nothing.
[ST5d.2c.3 complete for guarded operations](Adaptive-Search-Budgeting.md#st5d2c3--operation-timing-and-copied-worker-waits).
Fourteen attempts crossed a deadline in two normal games. No linked
worker waits timed out.
[ST5d.2c.4 complete for the minimum trial](Adaptive-Search-Budgeting.md#st5d2c4--minimum-remaining-turn-time).
Only two searches were declined, both on one turn. Keep the rule
opt-in. [ST5d.2c.5 complete for caller analysis](Adaptive-Search-Budgeting.md#st5d2c5--locate-residual-costs-by-rollout-caller).
Two advances accounted for 68.5% of observed turn excess. [ST5d.2d.4 complete for early margins](Adaptive-Search-Budgeting.md#st5d2d4--early-margin-and-later-switches).
Only six of 80 searches qualified for early stopping. [ST5d.2d.5 complete for the draw model](Adaptive-Search-Budgeting.md#st5d2d5--draw-distribution-and-expected-repeatability).
The modeled five-hit position misses 85% agreement even at 1,000 rounds.
[ST5d.2c.6 complete for existing profiles](Adaptive-Search-Budgeting.md#st5d2c6--existing-profiles-and-nested-phase-work).
No recorded profile identifies the cost inside either recent advance.
[ST5d.2d.6 complete for bonus sensitivity](Adaptive-Search-Budgeting.md#st5d2d6--sensitivity-to-the-heuristic-bonus).
Opposite policies can both produce 95% agreement. Preserve the
default. [ST5d.2c.7a complete for offline joins](Adaptive-Search-Budgeting.md#st5d2c7a--offline-advance-marker-qualification).
[ST5d.2c.7a.1 complete for the reversed repeat](Adaptive-Search-Budgeting.md#st5d2c7a1--reverse-the-recording-order).
[ST5d.2c.7b.1 complete for fixed caller samples](Adaptive-Search-Budgeting.md#st5d2c7b1--attribute-fixed-caller-samples).
[ST5d.2c.7b.2a complete for progress linkage](Adaptive-Search-Budgeting.md#st5d2c7b2a--progress-and-turn-linkage).
[ST5d.2c.7b.2b complete for live diagnostics](Adaptive-Search-Budgeting.md#st5d2c7b2b--live-advance-profiles).
[ST5d.2c.8 complete for nested work](Adaptive-Search-Budgeting.md#st5d2c8--inside-attacker-selection-and-state-checks).
[F4-E4-T1-ST72a complete for forecast coverage](Commander-Runner-Qualification.md#st72a--combat-forecast-inputs-and-measurement-coverage).
[ST72b complete for fixed counters](Commander-Runner-Qualification.md#st72b--fixed-combat-prediction-counters).
[ST72c complete for fixed overhead](Commander-Runner-Qualification.md#st72c--fixed-forecast-measurement-cost).
[ST5d.2c.9 complete for defender selection](Adaptive-Search-Budgeting.md#st5d2c9--defender-selection-inside-advances).
ST72d completed fixed rating and blocker comparisons. Live use remains deferred.
[ST5d.2c.10 complete for static work](Adaptive-Search-Budgeting.md#st5d2c10--static-recalculation-during-state-checks).
Defer ST5d.2c.11 pending a state and trigger fidelity study.
[ST72d.1 complete for board ratings](Commander-Runner-Qualification.md#st72d1--board-rating-requests-and-computations).
[ST72d.2 complete for controller boundaries](Commander-Runner-Qualification.md#st72d2--rating-lifetime-at-controller-boundaries).
[ST72d.3 complete for native cache population](Commander-Runner-Qualification.md#st72d3--native-forecast-producer-before-simulated-combat).
[ST72d.4 complete for the disposable refresh](Commander-Runner-Qualification.md#st72d4--scoped-rating-refresh-experiment).
[ST72d.5a complete for late publication](Commander-Runner-Qualification.md#st72d5a--publication-during-copied-defender-selection).
[ST72d.5b complete for payments and costs](Commander-Runner-Qualification.md#st72d5b--copied-declaration-cost-and-fidelity).
[ST72d.5b.1 complete for random drift](Commander-Runner-Qualification.md#st72d5b1--random-consumption-during-recalculation).
[ST72d.5c complete for downstream readers](Commander-Runner-Qualification.md#st72d5c--downstream-rating-reuse-and-scheduling).
[ST72d.6 complete for worker measurements](Commander-Runner-Qualification.md#st72d6--worker-measurement-cost).
[ST72d.7 complete for callback CPU](Commander-Runner-Qualification.md#st72d7--worker-cpu-time-and-order-effects).
Keep PR-024 separate and the probe offline.
[ST73a complete for the original four turns](Commander-Runner-Qualification.md#st73a--existing-evidence-for-turns-outside-search).
[ST73b complete for marked turns](Commander-Runner-Qualification.md#st73b--recorded-games-with-turn-clocks-and-evaluation-waits).
[ST73c complete for the timeout hypothesis](Commander-Runner-Qualification.md#st73c--priority-samples-and-the-mana-sorting-hypothesis).
[ST73d complete for replacement callers](Commander-Runner-Qualification.md#st73d--callers-of-replacement-lookup).
[ST73e complete for repeated entry checks](Commander-Runner-Qualification.md#st73e--repeated-land-entry-questions).
[ST73f complete for single-choice land reuse](Commander-Runner-Qualification.md#st73f--single-choice-land-reuse-experiment).
[ST73g complete for timing design](Commander-Runner-Qualification.md#st73g--measurement-design-for-time-outside-search).
[ST73h complete for closed interval accounting](Commander-Runner-Qualification.md#st73h--closed-turn-accounting).
[ST73i.1 complete for the capture adapter](Commander-Runner-Qualification.md#st73i1--disposable-original-turn-capture).
[ST73i.2 complete for fixed fidelity and cost checks](Commander-Runner-Qualification.md#st73i2--fixed-turn-fidelity-and-recording-cost).
[ST73j complete for diagnostic readiness design](Commander-Runner-Qualification.md#st73j--commander-diagnostic-readiness).
[ST73k complete for offline V11 capture integration](Commander-Runner-Qualification.md#st73k--offline-v11-capture-integration).
[ST73l complete for mixed search and original turns](Commander-Runner-Qualification.md#st73l--mixed-search-and-original-turns).
[ST73m complete for frozen input preflight](Commander-Runner-Qualification.md#st73m--frozen-input-preflight).
[ST73n complete for both diagnostic pairs](Commander-Runner-Qualification.md#st73n--paired-development-turn-diagnostics).
[ST73o complete for priority call concentration](Commander-Runner-Qualification.md#st73o--priority-call-concentration).
[ST73p complete for read-only timing divergence review](Commander-Runner-Qualification.md#st73p--comparable-calls-before-divergence).
[ST73q complete for priority measurement gaps](Commander-Runner-Qualification.md#st73q--inside-original-priority-selection).
[ST73r complete for offline skip timing bounds](Commander-Runner-Qualification.md#st73r--bounds-for-unordered-skip-reasons).
[ST73s.1 complete for fixed worker timing](Commander-Runner-Qualification.md#st73s--original-controller-and-evaluation-worker-timing).
ST73s.2 and ST73s.3 complete for interval accounting, fixed behavior and cost.
ST73s.4 complete for offline wait attribution.
[ST73t complete for one Commander pair](Commander-Runner-Qualification.md#st73t--commander-evaluation-worker-timing).
[ST73u complete for offline controller timing](Commander-Runner-Qualification.md#st73u--locate-remaining-controller-time).
[ST73v complete for archived priority profiles](Commander-Runner-Qualification.md#st73v--priority-paths-in-archived-profiles).
[ST73w complete for fixed-position enumeration](Commander-Runner-Qualification.md#st73w--fixed-ability-enumeration-timing).
[ST73x complete for within-build measurement](Commander-Runner-Qualification.md#st73x--within-build-enumeration-cost). No further games selected.
[ST73y investigation complete, prototype deferred](Commander-Runner-Qualification.md#st73y--incremental-ability-inventory-investigation).
[ST73z complete for fixed controller CPU](Commander-Runner-Qualification.md#st73z--fixed-controller-cpu-and-jvm-warmup).
[ST74.1 complete for warmup design and offline calibration](Commander-Runner-Qualification.md#st74--warmup-and-measurement-reliability).
[ST74.2 complete for repeated fixed turns](Commander-Runner-Qualification.md#st742b--repeated-fixed-turns).
Behavior matched. Timing remains inconclusive.
[ST74.3 complete for offline design, ST74.4 proposed before timing rules changes](Commander-Runner-Qualification.md#st743--lower-variance-measurement-design).
Defer nested timers. [ST5e.1–3 complete for the 450/750 ms trial](Adaptive-Search-Budgeting.md#st5e3--matched-decision-budget-trial).
[ST5e.4 complete for the later calls](Adaptive-Search-Budgeting.md#st5e4--later-searches-on-the-same-turn).
[ST5e.5a complete on two boards](Adaptive-Search-Budgeting.md#st5e5a--fixed-spell-repeatability). [ST5e.4a complete for saved overruns](Adaptive-Search-Budgeting.md#st5e4a--attribute-overrun-and-later-call-pressure). [ST5e.5b complete for single-round sensitivity](Adaptive-Search-Budgeting.md#st5e5b--one-round-override-sensitivity). [ST5e.4b.1 complete for offline feasibility](Adaptive-Search-Budgeting.md#st5e4b1--later-call-feasibility).
[ST5e.5c complete for the margin replay](Adaptive-Search-Budgeting.md#st5e5c--separate-the-one-round-margin-from-sample-depth).
[ST5e.4b.2 design complete](Adaptive-Search-Budgeting.md#st5e4b2--turn-allowance-comparison-design).
[ST5e.3a verified home isolation](Adaptive-Search-Budgeting.md#st5e3a--verify-trial-home-isolation).
[ST5e.5d.1 complete on disjoint samples](Adaptive-Search-Budgeting.md#st5e5d--check-retention-and-overrides-against-later-draws).
[ST5e.5d.2 complete for Commander evidence](Adaptive-Search-Budgeting.md#st5e5d2--commander-evidence-review).
[ST5e.5d.3 verified the disjoint sample design](Adaptive-Search-Budgeting.md#st5e5d3--disjoint-sample-design). [ST5e.4b.3 verified 2, 3, 4 and 5 seconds](Adaptive-Search-Budgeting.md#st5e4b3--four-turn-allowances). [ST5e.4b.4 verified eight games](Adaptive-Search-Budgeting.md#st5e4b4--eight-commander-launches). [ST5e.4b.5 complete on fixed positions](Adaptive-Search-Budgeting.md#st5e4b5--controlled-repeatability-under-turn-pressure). [ST5e.4c.1 reviewed the eleven fallbacks](Adaptive-Search-Budgeting.md#st5e4c1--four-second-fallback-review). [ST5e.4c.2 verified 750 and 1,500 ms requests at 4 s](Adaptive-Search-Budgeting.md#st5e4c2--base-request-at-four-seconds). [ST5e.4c.3 verified four games](Adaptive-Search-Budgeting.md#st5e4c3--live-base-request-comparison). [ST5e.4c.4 verified 128 measured searches](Adaptive-Search-Budgeting.md#st5e4c4--matched-requests-after-warm-up). [ST5e.4c.5 reviewed both pauses](Adaptive-Search-Budgeting.md#st5e4c5--slow-streaks-with-limited-turn-balances). [ST5f.1–2a verified two research games and opt-in preparation](Adaptive-Search-Budgeting.md#st5f--research-timing-across-games). [ST4e.1–3 verified two more research games, ST4e.4–7 verified including V15 live timing](Adaptive-Search-Budgeting.md#st4e--copied-action-reliability). [ST5f.3e fixed positions verified through ST5f.3e.6a, ST5f.3c.2 verified for equal 90 s focal ceilings, ST5f.3d verified for one pair. ST5f.3e.6b design complete, ST5f.3e.6c verified through .3 on 7/3, .6d deferred. ST5f.3f and .1 verified, ST5e.5d.4a–c verified (native parity green), ST4d/ST4d.1 fallback hardening verified, ST4e.5/5a exile copy fixes verified, rollout/buildCandidates revalidation RNG leaks and targetVariants exit snapshot fixed, and Doctor 6/2+7/3 pruning ON (4+2) vs OFF (6) parity verified 34/34 (2.3×–2.4× search speedup)](Adaptive-Search-Budgeting.md#st5f3--matched-strategy-comparisons). [Native selector feasibility and numeric verification](Adaptive-Search-Budgeting.md#st5e5d4a--native-selector-feasibility). Defer ST5e.4c.6, ST4e.5b and ST4d sum-vs-mean. Retain live ST5e.5d.4 and ST5e.5e with ST74.4 pending sampling/resource decisions. Preserve production defaults.
Keep the allowance identical across
deck strategies. ST5e needs matched comparisons and rotated focal
decks before broader claims. Preserve defaults and the original campaign.
F4-E4-T1-ST72 retains combat attribution. F4-E3-T1-ST6 remains open before confirmation.

**F4-E4-T1-ST16 complete for optional WSL instructions.** The
[local run guide](../../../tools/commander-benchmark/Windows-Local-Runs.md)
covers the quiet challenge pair, the rest of its rotation, a separate
normal-use repeat and packaging existing results. F4-E4-T1-ST3 reviewed the
[mixed-load rotation](Commander-Runner-Qualification.md#wsl-challenge-rotation-under-mixed-load).
All eight slots completed on WSL, counting Run A once. A game may have
been open during A and the operator used the PC during B. Both games in the
[Run C repeat](Commander-Runner-Qualification.md#wsl-everyday-use-repeat)
completed on A's assignments. A remains unconfirmed as a quiet baseline.
The repeat adds no new seed or scheduled slot. No fresh seed, calibration
campaign or policy evaluation is selected. The challenge split work above
can proceed independently of these optional uploads.

**F4-E4-T1-ST17 Windows sample reviewed.** The
[process check](../../../tools/commander-benchmark/Windows-Local-Runs.md#optional-windows-process-check)
identified sustained activity in three optional applications. Keep the
completed rotation and repeat intact. ST3 identified two repackaged copies
of the original eight games. ST16 added a [fresh quiet pair](../../../tools/commander-benchmark/Windows-Local-Runs.md#fresh-quiet-pair-after-a-completed-rotation)
procedure. ST3 verified the [fresh pair and extended rotation](Commander-Runner-Qualification.md#fresh-wsl-pair-and-extended-rotation).
All 18 local executions finished on one development seed. One Monte Carlo
winner changed across identical assignments. The operator confirmed quiet
conditions for the six later games. Combined with the fresh seat 1 pair,
they cover all eight assignments in 231.09 seconds, excluding Run C.

1. F4-E1-T9 defines the [native policy comparison](Commander-Pod-Comparison.md).
2. F4-E3-T1-ST1 delivers the [paired win and uncertainty specification](Commander-Outcome-Analysis.md). ST2 now reports from parent-verified V1 summaries. The development parent now produces verified evidence. Numeric study targets remain.
3. F4-E4-T1-ST1 delivers the [runner and resource calibration design](Commander-Runner-Qualification.md). ST2 now binds actual seat, start and search evidence. Reference-machine calibration remains.
4. F4-E4-T3-ST1 delivers the [strict child and disposition contract](Strict-Benchmark-Child-Contract.md). ST3 now has a real Linux direct-child/descendant termination boundary. ST2 qualifies the native worker boundary with a real forked-JVM exit. ST3 integrates the development child and durable attempt receipts. ST4 verifies loss of the slot supervisor under a live outer owner. ST5 now censors completions first observed after deadline even if the child exited cleanly. A dedicated service passed the WSL2 supervisor-loss probe. Manager loss and cross-boot recovery remain outside scope.
5. F4-E2-T1-ST1 delivers the [corpus and seat schedule](Commander-Corpus-and-Rotation.md). ST2 now materializes and validates the paired schedule. ST3 owns corpus and seed selection for each purpose.

### Design decisions before further qualification

F4-E3-T1-ST3 records the [one- to two-week planning estimate and yield goals](Commander-Outcome-Analysis.md#planning-an-evaluation-for-a-weekly-pod).
F4-E3-T1-ST4 delivered a [paired interval review](Commander-Outcome-Analysis.md#paired-block-interval-review)
using 22 synthetic scenarios and two earlier development blocks. Correlation
and loss of candidate wins materially reduced detection. Retain V1 and
measure these risks during ST3 calibration before selecting a method.
F4-E2-T1-ST3 now has a [bracket and deck profile review](Commander-Corpus-and-Rotation.md#bracket-and-deck-profile-review).
The [December 14 review](Commander-Corpus-and-Rotation.md#december-2026-expectations-and-pod-selection)
found zero Game Changers in each pinned list. Record the intended pod
experience, flag list conflicts and examine actual play before selection.
Legacy numeric minima cannot settle the bracket. Keep the Forge rules and
generation changes separate from this design review.
F4-E4-T4-ST1 defines [file-based campaign progress](Commander-Campaign-Lifecycle.md)
and the boundary with F4-E4-T3 service recovery. ST2 delivered the
[serial development controller](Commander-Campaign-Lifecycle.md#serial-development-review).
ST3 managed admission passed the combined WSL2 check.
F4-E2-T1-ST3 delivered a [personal turn review](Commander-Corpus-and-Rotation.md#personal-turns-at-elimination).
All twelve prior traces reconcile, including five games with eliminations
before timeouts. The [independent rotations](Commander-Corpus-and-Rotation.md#independent-heuristic-rotations)
covered the remaining opponent orders. Both seeds are reserved. Six
games finished, all won by Dragon decks. Two timed out. Keep the lists
provisional. Two failed March of the Multitudes payments prompted T11.

**F4-E1-T11 Complete (scoped).** [Convoke planning](../Upstream-PR-Candidates.md#pr-014--shared-tap-costs-during-convoke)
now reserves the creatures used to reduce mana requirements. The native
regression failed before the fix. All 82 selected Java cases passed.
The [two diagnostic replays](Commander-Corpus-and-Rotation.md#convoke-payment-review)
use the same development seed. Preserve the earlier outcomes.

**F4-E1-T12 native correction complete.** [Repeated play permissions](../Upstream-PR-Candidates.md#pr-015--repeated-play-permissions-in-ai-candidates)
affected average rotation 0. The [separate replay](Commander-Corpus-and-Rotation.md#permission-replay)
verified all three decisions. Keep its changed winner separate.
**F4-E1-T12-ST1 Complete (scoped).** The native commander effect produced
four options for two partners before the fix. Afterward both partners
were playable once and an unrelated card remained unavailable. The
[command-zone audit](../assessments/F4-E2-T1/clash-command-groups.json)
found no repeated groups among 854 observed in the second block.

**Current, F4-E2-T1-ST3.** The [Clash selection decisions](Commander-Corpus-and-Rotation.md#clash-development-and-field-testing)
resolve the intended experience. Keep the previous pod for regression.
The six completed games in the two earlier precon blocks all went to Dragon decks.
They provide no strength estimate for the replacement lists.

1. **F4-E2-T1-ST6 Complete (scoped).** [Sixteen lists](../assessments/F4-E2-T1/clash-2026-12-18/README.md)
   passed native inspection with matching printings. Treat the original and
   plane-free Doctor lists as the same regular pool in the ST3 split audit.
   The first-run regression is unchanged.
2. **In progress, F4-E2-T1-ST3.** Review development play with fixed opponents.
   [First Clash block](Commander-Corpus-and-Rotation.md#first-matched-clash-block)
   complete. Eight normal results with all 12 opposing hands matched.
   Y'shtola won five and Emmara was first eliminated seven times. Keep the
   pod provisional. The [second block](Commander-Corpus-and-Rotation.md#reversed-clash-lineup)
   reversed neighbors on T12. Six games finished, two timed out.
   **F4-E1-T13 Complete (scoped).** The [native forecast fix](../Upstream-PR-Candidates.md#pr-016--doubling-from-attack-triggers)
   passed 124 cases. **F4-E1-T13-ST1 Complete (scoped).** The solo attack
   correction passed 126 cases. The [replay](Commander-Corpus-and-Rotation.md#thrakkus-forecast-review)
   retained both warning pairs. **F4-E1-T13-ST2 Complete (scoped).** The
   trigger preparation correction passed 127 cases. Both Thrakkus triggers
   resolved again without the warnings. The [ST3 pilot review](Commander-Corpus-and-Rotation.md#pilot-and-matchup-review-across-the-clash-blocks)
   flagged Surge of Brilliance. **F4-E1-T14 Complete (scoped).** Passed the 202-case gate
   with the [forecast correction](../Upstream-PR-Candidates.md#pr-017--surge-of-brilliance-before-casting).
   The [replay](Commander-Corpus-and-Rotation.md#surge-forecast-review)
   reached the mana check. Neither game cast Surge.
   **ST3 combined build review complete (scoped).** The [owner controls](Commander-Corpus-and-Rotation.md#combined-build-owner-controls)
   yielded one win for each opponent and one unknown. Keep the pod for
   familiar development play. Before selecting an evaluation pod, prioritize
   the timeout and exposure review below over changing opponents.
   **F4-E2-T1-ST7 Complete (scoped).** The [activity report](../../../tools/commander-benchmark/README.md#compare-observed-activity)
   matched an independent count across all 32 seats in the eight earlier
   controls. Removing the extra fields and restoring the version reproduced
   the archived report exactly. Yasmin had ten attacks and four activations.
   The benchmark suite passed 73 tests with two live service checks skipped.
   Review actual plays separately since counts omit unchosen alternatives.
   **F4-E2-T1-ST8 Complete (scoped).** The first owner trace confirmed
   Forest and Rockfall Vale played from exile after Yasmin's activations
   (play events 2753 and 5441). Spell counts alone missed both. All 245
   earlier control land plays reconciled by origin, including three from
   exile and one from the library. The 13 control and turn tests passed.
   **ST3 local exposure review complete (scoped).** The
   [inventory audit](Commander-Corpus-and-Rotation.md#local-exposure-audit-after-the-owner-controls)
   verified all 20 controls, four replays and the original Doctor pool.
   All 12 families are known. The subsequent owner history review
   covers both purposes. Balanced pods still require power qualification.
   **F4-E4-T1-ST3 and ST11 Complete (scoped).** The
   [paired owner check](Commander-Runner-Qualification.md#paired-owner-deadline-block)
   verified four matched completions with full game windows. Keep limits.
   **F4-E1-T16 Complete (scoped).** Backported upstream #13303. All 125
   game simulation tests passed including surviving commander damage.
   **F4-E1-T17 Complete (scoped).** Copied stack cleanup passed 139 cases.
   **F4-E1-T15 native repair complete.** All 442 selected cases passed.
   **F4-E4-T1-ST12 Complete (scoped).** [Search review](Commander-Runner-Qualification.md#search-fallback-review)
   verified 91 returned decisions. Two replays finished with zero picker
   failures. **ST13 Complete (scoped).** The [progress review](Commander-Runner-Qualification.md#rotation-2-progress-review)
   recorded 33 turns without a repeated timeout. Preserve both attempts.
   **F4-E2-T1-ST3 fixed-pod review complete (scoped).** The [seat and
   phase review](Commander-Corpus-and-Rotation.md#fixed-pod-review-after-the-deadline-block)
   retains the familiar pod for development. **F4-E2-T1-ST9 Complete (scoped).**
   The [sequencing review](Commander-Corpus-and-Rotation.md#precombat-decisions-before-an-uncast-doctor)
   found Rogue's Passage tapped its target for mana. **F4-E1-T18**
   protected the attacker in planning and execution. **T18-ST1 Complete (scoped).**
   Signet ordering and actual payment passed the 446-case gate.
   **F4-E2-T1-ST10 Complete (scoped).** The [repaired block](Commander-Corpus-and-Rotation.md#repaired-owner-block)
   completed four control and two search games. **F4-E4-T1-ST14 Complete (scoped).**
   The [worker report](Commander-Runner-Qualification.md#native-evaluation-timeout-review)
   found one worker sample in 16 logs. **F4-E4-T1-ST15 Complete (scoped).**
   [Nested deadlines](Commander-Runner-Qualification.md#nested-deadline-review)
   can diverge across worker threads. **F4-E1-T19 Complete (scoped).**
   The spell worker and timed wait now respect the earlier deadline.
   **F4-E1-T19-ST1 Complete (scoped).** The attack pool now shares the
   same limit as its wait. All 576 selected tests passed.
   **F4-E2-T1-ST11 Complete (scoped).** The [combat review](Commander-Corpus-and-Rotation.md#flying-pressure-in-the-fixed-pod)
   found persistent unblocked attacks on Emmara and the Doctor.
   **F4-E2-T1-ST12 Complete (scoped).** The [Isshin comparison](Commander-Corpus-and-Rotation.md#isshin-matchup-check)
   produced three complete pairs and one interrupted game. F1-E2-T1
   addresses the missing optional sacrifice decision.
   **F4-E2-T1-ST13 Complete (scoped).** [Opening comparisons](Commander-Corpus-and-Rotation.md#initial-deals-and-kept-hands)
   matched all initial deals but 34 of 36 kept hands across unchanged seats.
   **F4-E2-T1-ST3 lineup review complete (scoped).** [Keep Atarka for
   regression and Isshin as a separate comparison](Commander-Corpus-and-Rotation.md#fixed-lineup-recommendation-after-isshin).
   The current development block is closed. ST3 retains the prospective
   split check and the separate balanced-pod review.
   Keep F4-E4-T1-ST3 completion checks separate from matchup selection.
   The Fandaniel gap led to the F1-E2-T1 design above.
   Hardware retesting and formal campaigns remain deferred.
3. **F4-E2-T2 Planned** extends testing to rotating opponents and separately
   reserved families. F4-E3-T2 owns the later matchup and card analysis.
   Both need a defined field and sampling plan before use.

The separate multiplayer display issue belongs to
[PR-013](../Upstream-PR-Candidates.md#pr-013--multiplayer-outcome-text-assumes-two-players).
No formal campaign, hardware retest or learner is selected.

### Recovery review and next implementation

1. **F4-E4-T3-ST6 Complete (scoped).** [Service recovery](Strict-Benchmark-Child-Contract.md#recovery-evidence-review)
   now reconciles published games with frozen assignments, release and child
   evidence. Interrupted recovery preserves the original failure receipt.
2. **F4-E4-T4-ST4 Complete (scoped).** The [receipt inventory](Commander-Campaign-Lifecycle.md#receipt-inventory-review)
   prevents replay after losing the latest game directory. Tests also cover
   edited CPU time and failure to publish the checksum.
3. **F4-E4-T3-ST4 Complete (scoped).** The [deployment probe](Strict-Benchmark-Child-Contract.md#live-service-qualification-review)
   now verifies the detached process and continues under the original plan.
   The operator's WSL2 result passed all six checks at `c77e3117ccf`.
   Cloud remains unable to run a live user service.
   F4-E4-T1-ST3 retains investigation of completion variability. A repeat of
   development seed 12051302 under the new receipt inventory reached its
   candidate gameplay limit and completed the control. Both reports agreed
   after restart. This diagnostic adds no new seed or calibration evidence.

### Deployment and study gates

The [development rotation review](Commander-Rotation-Development-Review.md)
reconciles all 16 assignments. F4-E4-T1-ST5 now preserves an observed
first turn across timeout and is verified in a real killed game. F4-E2-T1-ST3 now exposes native list conformance and has checked all four
development lists. The final split audit remains open for both purposes. The remaining gates, in dependency order, are:

1. **F4-E4-T4-ST3 Complete (scoped).** [Managed sessions](Commander-Campaign-Lifecycle.md#managed-campaign-review)
   passed all ten checks on the reviewed WSL2 stack. The eleven reported
   source digests match `9106df41001`. **F4-E4-T4-ST5 Complete (scoped).**
   [Publication tests](Commander-Campaign-Lifecycle.md#checksum-publication-review)
   preserve the original receipt across interrupted checksum publication.
2. **F4-E2-T1-ST4 Complete (scoped).** The [control review](../../../tools/commander-benchmark/README.md#review-heuristic-pod-rotations)
   matches full heuristic traces to the development schedule. Tests cover
   shuffled files, shared commander names, foreign or duplicate games,
   timeouts, missing rotations and controller attribution. The first two
   actual traces matched in reverse input order with six missing rotations.
   ST3 retains the power decision and full evidence review.

   **F4-E2-T1-ST5 Complete (scoped).** The control review records
   positive combat hits on the global turn of each elimination. It counts
   recipient turns begun since each source's latest observed battlefield
   entry. Tests cover reentry, missing entry and separate recipients. In
   order 1 rotation 2, Flameblast Dragon entered and damaged Emmara on
   global turn 27. By its hits on the Doctor on turn 30, the Doctor had
   begun one intervening turn. Assess the wider board separately under ST3.

   F4-E2-T1-ST3 records the purpose, matchup rationale, rules snapshot,
   immutable splits and effective-seed exclusions. A balanced-pod claim
   also requires a comparable-power rationale for all four lists.
   The development pod passed Forge format checks. Its power has not been established.
   The [first traced power review](Commander-Corpus-and-Rotation.md#development-power-review)
   retained this provisional pod. Inspection V3 and execution V2 now bind
   inspected printings to actual registrations. All four lists reloaded with
   matching inventories under rotation. Recovery checks for release before
   crediting an interrupted start. Legacy V1 behavior remains covered.
   F4-E4-T1-ST7 distinguishes failed CLI runs even with tracing off.
   The [varied-neighbor review](Commander-Corpus-and-Rotation.md#varied-neighbors)
   found two natural wins and six timeouts. The [pinned replays](Commander-Corpus-and-Rotation.md#pinned-development-replay)
   completed seven of eight. Retain all original dispositions and both
   seeds in development. The launchers and background workloads differed.
   F4-E1-T10 corrected Double inputs to the native creature-target filter
   after PR-012 reproduced missed lethal with two different creatures.
   The [corrected rotation review](Commander-Corpus-and-Rotation.md#corrected-heuristic-rotations)
   verified all eight starts and five wins. The replay matched the earlier
   outcomes without the Double warning. The two Dragon lists took four wins.
   The [independent controls](Commander-Corpus-and-Rotation.md#independent-heuristic-rotations)
   added two fresh seeds and two unknowns. The convoke replays address
   payment behavior only. Keep these lists for development and preserve
   all earlier results separately. Further hardware testing is deferred by user direction.
   The [seed inventory](Commander-Corpus-and-Rotation.md#retained-seed-inventory)
   now reserves 69 seeds, including both paired owner blocks. Local history review found 23 additional exposures
   and reserved the fresh rotation. Preflight checks gzip traces and every
   V1/V2 export input. Externally retained histories and empty outputs still
   require source review before freezing any evaluation split.
   F4-E2-T1-ST3 rules snapshot review found that an edited card script
   can leave the deck, artwork and Commander.txt digests unchanged.
   First-run configurations now pin eight shipped resource trees across
   inspection and normal play. Tests cover content edits, additions,
   deletions, renames, refusal before launch and invalidation after play.
   File-only configurations retain their earlier checks. Campaign provenance
   must still account for local inputs and edits between scans.
3. F4-E4-T1-ST3: calibrate that matchup on the [selected Codex allocation](Commander-Runner-Qualification.md#resource-calibration) with
   repeated development blocks, running one game at a time. ST6 now records actual OS/JVM resource views.
   F4-E4-T1-ST8 now captures visible cgroup v2 quotas at launch. Nested
   limits, unsupported hosts and service helpers masking child peak RSS
   were tested. This host currently matches the reference allocation.
   F4-E4-T1-ST9 now summarizes [costs by arm and observed host](Commander-Runner-Qualification.md#development-cost-report).
   The first pinned pair reconciled with its original receipts and retained
   three missing slots per arm. Mixed outcomes, absent process evidence and
   inconsistent clocks are covered. ST9 retains concurrent worker abandonment
   and deadline expiry as one disposition with an observed clock.
   F4-E4-T1-ST10 now records [preparation, native gameplay and cleanup](Commander-Runner-Qualification.md#timing-boundaries).
   One corrected control completed normally. Interrupted and legacy receipts
   retain unknown match durations. End-to-end setup and reference calibration
   still require separate measurements. On resuming calibration, distinguish
   native evaluation timeouts from game deadlines across completed and
   interrupted runs. PumpAllAi appeared in two stack samples during one
   timeout. Check recurrence before considering changes to combat prediction.
4. F4-E3-T1: predeclare the minimum useful improvement, precision, reliability
   and affordable block count using those measurements before held-out execution.

Keep design deliveries separate from qualification of the actual runner. The
accepted execution scope is benchmark-only game abandonment with external
per-game supervision. F2-E1-T8 owns additional opponent-belief inputs. F5 still
requires a separately selected family and objective. Development/calibration
material, including the Doctor Who deck, stays outside held-out seed evidence.

## Historical completion records

Planning consolidation is **Complete (scoped)**: the feature/epic designs,
completed-work mapping, governance and work-item template are delivered.
The user's instruction to continue following the documentation selected
**F2-E3-T1 — Complete (scoped)**, a design/source audit. The subsequent instruction
to continue selects its proposed draw-count scope as a **working design scope**
and the bounded design batch **F2-E1-T2 → F2-E2-T2 → F2-E4-T2**, with a separate
review/commit for each. That batch completed the input/eligibility designs and
recorded a blocker in F2-E2-T2's then-restricted semantic proposal.
The subsequent continuation selected F2-E2-T2 to resolve the semantic blocker
at the design level. Its [request-only scope decision](Draw-Count-Request-Scope-Decision.md)
is **Complete (scoped), revised design**: both routes were compared and the
request-only partially observed contract is the working design. Dependent
input/eligibility specifications and implementation prerequisites are reconciled.
The preceding continuation selected **F2-E3-T2-ST1 — Complete (scoped)**,
interface/version design only. The [interface contract](Draw-Count-Interface-Version-Contract.md)
specifies the engine-owned request/controller seam, planned V30/V31 profiles,
reader migration, hand-limit placement, acceptance cases and implementation
order. V30, F2-E1-T3 V31 inputs and F2-E4-T3 scoped family export are now
**Complete (scoped)**. The [F2 completion review](Draw-Count-Family-Completion-Review.md)
checks each epic against the initial DRAW_COUNT_REQUEST_V1 contract; generic
readiness remains false and broader families are outside this completed scope.

The user's instruction to continue through the list includes bug/gap review and
reprioritization after each item. **F4-E1-T2 is Complete (scoped)**, the newly
identified existing OptionalDraw heuristic audit, before freezing that baseline:
reproduce native unlimited-hand/overflow behavior, check current upstream/PRs,
and make any confirmed, unsuperseded correction with actual selector tests in
its own commit. This is baseline correctness, not a benchmark campaign. F3-E1-T2-ST1–ST7 source
inventory and **F3-E2-T1-ST1–ST5** combat design are Complete (scoped).
The [combat wire/implementation contract](Combat-Wire-Implementation-Contract.md)
defined diagnostic V2, fixed limits and then-Planned runtime T2–T6; the
latest continuation now selects the implementation sequence above. **F3-E3-T1-ST1–ST3** reactive design is now Complete
(scoped), including ST6's prior-inventory repair. The [reactive lifecycle contract](Reactive-Lifecycle-Wire-Contract.md)
defines Planned runtime tasks and later F2-E1-T5 learning inputs. **F3-E4-T1-ST1–ST3** mulligan design is now Complete (scoped), after the
shared context, cancellation inventory and receipt/count design repairs.
All three F3 diagnostic family contracts now have bounded implementation tasks.
F1-E4-T5-ST2 is the shared engine-seam prerequisite before combat/mulligan runtime
work; **F1-E4-T5-ST2** shared seam is now Complete (scoped), with 128
selected Java cases passing. Combat runtime is now In progress under the latest continuation; other
family runtime batches remain Planned. F4-E1-T1 charter design may
proceed alongside it. No new coverage family implementation, learner, training
run, campaign or deferred optimization is selected by this completion.

Maintain separate increments, actual-module tests and current/prior-scope repairs
before later work. Broader changes require their own concrete plan item and
acceptance; newly found gaps are assigned and reprioritized before implementation.

The earlier design-audit scope was the family/boundary inventory, readiness matrix,
bounded first-scope recommendation, draft input/action contract and owned gaps
specified in [F2-E3-T1](Feature-2-Training-Contract.md#f2-e3-t1-audit-and-specify-the-next-training-contract-slice).
The [audit/proposal](Training-Contract-Audit.md) satisfies that task's four design
subtasks and exit criteria. Existing producer/consumer source and fixtures are
evidence, not a new training campaign. F4-E1-T1 remains a candidate; neither this
audit nor the selected dependency designs automatically activated it or F2-E3-T2;
the later continuations explicitly selected the V30 batch.

The earlier completed selection was repository planning/documentation: define the five features,
explain the epics contributing to each, backfill existing completed stories/tasks
with evidence, and establish how future work is selected and decomposed.
That earlier hierarchy-consolidation selection included no runtime feature
implementation, profiling/benchmark campaign, model/framework selection, training
run or external ticket creation.

This hierarchy-consolidation work is plan maintenance, not a sixth product
feature or completion of F2's model-facing contract. The resulting feature/epic
designs describe proposed work as well as delivered work; neither implies
implementation or user acceptance of every unresolved design choice.

## Proposed next work, pending selection

| Order | Story/task | Deliverable | Execution boundary |
| --- | --- | --- | --- |
| Completed implementation batch | F2-E3-T2-ST2 / F2-E3-T2-ST3 in [Feature 2](Feature-2-Training-Contract.md) | Implement compatible V30 native draw witness and reader/report support, with own gap review and separate commits. | Complete (scoped). Producer/reader compatibility validated before publication. No new streams consumed by an old reader. Follow the completed ST1 API/wire/dispatch contract. |
| Completed initial-family batch | F2-E1-T3, then F2-E4-T3 in [Feature 2](Feature-2-Training-Contract.md) | V31 chooser hand-limit capture/reader, then opt-in scoped eligibility/derived export with actual tuple validation. | Both Complete (scoped); required inputs, tuple validation and actual family artifacts pass. Separate owners/commits. No global readiness flip, learner or benchmark campaign. |
| Newly prioritized baseline audit, after F2 export | F4-E1-T2 in [Feature 4](Feature-4-Learning-Benchmarks.md) | Reproduce/audit OptionalDraw unlimited-hand and arithmetic behavior; check upstream before selecting a policy fix. | Complete (scoped): native policy fixed, 471 Java cases pass, scoped upstream/PR review found no superseding branch. Keep corrected baseline identity distinct. |
| New adjacent-policy audit, before affected baseline | F4-E1-T3 in [Feature 4](Feature-4-Learning-Benchmarks.md) | Audit RepeatDraw and DrawAi finite-hand assumptions with actual caller/unit tests before selecting a correction. | Complete (scoped): native RepeatDraw and DrawAi hand/X corrections, regression evidence and upstream review delivered; source identities stay distinct. |
| Parallel design candidate | F4-E1-T1 in [Feature 4](Feature-4-Learning-Benchmarks.md) | Versioned benchmark-charter proposal: comparison arms, corpus/budgets, dependencies and open decisions. | Design only; seeded test evidence can be reused, but no experiment campaign or hold-out data selection is silently finalized. |
| Completed family designs | F3-E2-T1 / F3-E3-T1 / F3-E4-T1 in [Feature 3](Feature-3-Decision-Coverage.md) | Combat, reactive and mulligan diagnostic contracts, each with bounded runtime tasks and owned broader gaps. | Design complete (scoped). Shared engine seam is the next implementation prerequisite; family recording activation is separate. |
| Last | F5-E1-T1 in [Feature 5](Feature-5-Narrow-Learned-Pilot.md) | Bounded pilot/objective proposal once prerequisites are available. | Blocked/planned; no learner, neural framework or model authority is selected now. |

F2's initial family and F4-E1-T2 are complete (scoped). F3 inventory and combat
and reactive/mulligan designs are complete (scoped). Runtime family recording
follows the latest selected implementation sequence; shared seam and combat
engine ingress are complete (scoped).
Starting a selected task must
update this file with its ID, scope, dependencies and acceptance/evidence links.
The user may authorize a bounded group of already specified tasks; that does not
remove the gap review between them or authorize a later feature automatically.

## Explicitly unscheduled work

The [CPU reassessment](../Simulation-Observation-CPU-Reassessment.md) keeps new
CPU/JIT diagnostics deferred. Independent-host replay, exact transient peaks and
conditional construction/ordering optimization remain in F2-E6 with their resume
conditions. They are not additional gates requiring unbounded research before
the next learning-contract design.

Broader hidden/history/control knowledge, larger/concurrent retention scopes and
other currently unsupported families retain explicit feature ownership. Do not
make a missing-data or fallback decision on their behalf while implementing an
unrelated task.

## Completion record for this planning increment

Delivered five feature files and the central epic index; assigned existing
COV/HARD/OPT capabilities to primary stories/tasks; defined future decomposition
and execution boundaries; linked the plan from project documentation and the
scoped agent instructions. Validation comprises local path/anchor and parent-ID
checks, whitespace review and independent scope/dependency/ownership review.
Review findings about duplicate ownership, mandatory baseline assumptions and
design-versus-implementation completion were reconciled. No production code,
training readiness, experimental corpus, model choice or external ticket changed.

## Required completion record for selected work

Record: task ID and scope; changed contracts/artifacts; acceptance results;
evidence/commit links; current-scope defects fixed; remaining gaps and owners;
and whether the next task is still within the selected envelope. Update the
feature/epic status only to the degree supported by that record.

## F2-E3-T1 completion record

Delivered [Training-Contract-Audit](Training-Contract-Audit.md): actual
family/boundary/version inventory (ST1), per-family readiness matrix (ST2),
conditional self up-to draw-count recommendation (ST3), draft input/action and
eligibility requirements, positive/negative example specifications and owned
follow-ups (ST4). Source baseline and hashes are pinned in the
[audit receipt](../assessments/F2-E3-T1/source-audit.json).

Validation: 94 existing Python prompt/numeric/choice/export tests pass; local
documentation links/anchors, hierarchy parents and whitespace are checked.
Java source/tests were inspected, not rerun; no new full games, benchmarks,
runtime schemas, learner or training readiness changed. The design review
distinguishes conditional confirmation, requested versus actual draw counts,
parentless choice closure and optional outcome linkage.

No violation of the existing runtime contract was established. Missing typed
draw semantics/applicability and resolving proof belong to F2-E2-T2;
field/hand-limit meaning to F2-E1-T2; domain/binding implementation to F2-E3-T2;
versioned eligibility/compatibility and any required outcome join to F2-E4-T2.
F3/F4/F5 dependencies retain the primary homes listed in the audit. Input capture
implementation stories must be specified after the missing fields are designed.

The subsequent continuation selected the dependency design batch above, using
the recommendation as its working scope. Runtime implementation remains outside
that batch. F2 remains In progress,
F3/F4 planned and F5 last/blocked; F1's scoped completion is unchanged.

## F2-E1-T2 completion record

Delivered [Draw-Count-Input-Contract](Draw-Count-Input-Contract.md): per-field
permission/timing/representation, feature versus metadata exclusions,
local-reference/collection semantics, initial missingness rules and tagged
LIMITED/UNLIMITED hand-limit meaning. Source baseline is pinned in the design;
existing player/view code independently stores and exposes the unlimited flag.
Review resolved inactive numeric maxima, hidden ordering and range/feature
conflation. Local links/anchors, hierarchy IDs and whitespace are validated;
no runtime change or new game/test result is claimed for this documentation task.

The concrete missing capture is assigned to F2-E1-T3 (Planned, not selected),
dependent on capability/version placement. Effect/applicability and eligibility
remain assigned to the next two designs in the selected batch. F2-E3-T2 and F5
implementation remain outside that batch.

## F2-E2-T2 original audit and blocker record

This is the historical restricted-scope checkpoint, superseded for the current
design by the request-only resolution below. The original source findings and
lack of proof are retained; they are not retroactively certified.

Delivered [Draw-Count-Semantics](Draw-Count-Semantics.md) and
[source inventory](../assessments/F2-E2-T2/source-inventory.json): native
confirmation/limit/request/draw order, units/affected-role meaning, resolving
root/wrapper distinctions and nine literal card-source candidates in eight
files. No source occurrence is claimed as an eligible runtime example.

At this checkpoint the task remained **Blocked** on its own acceptance: permitted inputs
cannot prove absence of custom replacements/linked payoffs, and inspecting the
full engine replacement list for gating could leak hidden information. A useful
positive supported population and native wrapper proof are not established.
Resume by explicitly selecting a public semantic-proof design or revising the
scope's guarantees to a request-only partially observed contract. Neither route
is automatically chosen. The gap stays with F2-E2-T2; F2-E3-T2 remains blocked.

Validation is source/hash inventory, equal-number/different-effect and wrapper
counterexample review, local links/IDs and whitespace. No runtime tests, games,
schemas or readiness changes were needed for this documentation increment.
F2-E4-T2 may continue within the selected design batch to define conservative
rejection and version/lifecycle handling. Its completion cannot certify the
blocked semantic predicate or a positive learning population.

## F2-E4-T2 completion and batch review

Delivered [Draw-Count-Eligibility](Draw-Count-Eligibility.md): capability/version
tuple requirements, ordered family refusals, original stream validity versus
input/action eligibility versus learning-target eligibility, actual-chooser
identity, optional outcome association, missingness/censoring and compatibility.
Positive cases are explicitly conditional on a future certified semantic profile;
all current rows remain outside the proposed family capability.

Validation: source/validator/fixture review, documentation links/anchors,
hierarchy IDs/parents and whitespace. No new runtime test/game/benchmark is
claimed. Gap review retained the blocked semantic predicate, missing hand-limit
capture and unchanged source-wide unknown invocation counts. A native return
does not become actual draw success or an optimal action; a parent's winner
cannot be borrowed for a different chooser or a parentless choice.

The three-item batch has been processed with separate commits and gap review:
**F2-E1-T2 Complete (scoped); F2-E2-T2 Blocked; F2-E4-T2 Complete (scoped)**.
The E2 acceptance gap was not transferred elsewhere to claim completion.
F2-E1-T3 and F2-E4-T3 now own concrete capture/reader implementation needs, both
Planned and not selected. F2-E3-T2 stays blocked on the semantic decision and
settled capability/wire design. No implementation/readiness change is active.

At that checkpoint, next was a decision on F2-E2-T2's two resume routes, not automatic code,
training or a benchmark campaign. F2 remains In progress; F3/F4 Planned and F5
last/blocked. The completed design artifacts do not complete those features.

## F2-E2-T2 request-only resolution and gap review

Delivered [Draw-Count-Request-Scope-Decision](Draw-Count-Request-Scope-Decision.md),
route comparison, explicit guarantee/scope changes, same-entry native witness
requirements, revised positive/negative specifications and synchronized input,
semantic, eligibility and feature documents. F2-E2-T2 is **Complete (scoped),
revised design**. The original “no replacements/linked payoffs” predicate remains
unproved; this resolution retires that requirement instead of claiming its proof.

The current contract covers one actual conditional native draw-count request at
a time, including wrapped/subability/repeated/multi-recipient paths when each
request has its own correct witness/view/lifecycle. It does not certify outer
plans, historical knowledge, actual draws, optimal actions or objective sufficiency.
No hidden replacement query or new model permission is introduced.

Validation: native caller/overload/root-wrapper source review at `5d8aff5d9a0`,
documentation link/anchor/hierarchy and whitespace checks, plus current-status
and old-restriction reconciliation. No new runtime tests, games, benchmark or
capability certification is claimed. All current exports remain trainingReady=false.

Remaining work: **F2-E3-T2-ST1** is the concrete next design candidate for the
typed carrier/controller seam and profile/wire/consumer placement. Its ST2/ST3
implementation/compatibility work stays Planned, as do F2-E1-T3 hand-limit
capture and F2-E4-T3 scoped reader/export. They are not an automatically selected
batch. F4/F5 still decide the population, objective and usefulness before any
learning claim. F2 remains In progress; F1/F3/F4/F5 statuses are unchanged.

## F2-E3-T2-ST1 completion and gap review

Delivered [Draw-Count-Interface-Version-Contract](Draw-Count-Interface-Version-Contract.md):
engine-owned NumberChoiceContext / chooseNumberWithContext, original plain/map
dispatch and conservative subclass fallback, same-entry typed witness and its
freshness limits, planned V30 receivedParameters kind and V31 chooserHandLimit,
reader permission/refusal/version checks, exact opt-in derived-row schema,
all-artifact publication requirements and implementation/test ownership.
Source revision/hashes are pinned in the
[source receipt](../assessments/F2-E3-T2-ST1/source-inventory.json).

Design review resolved double recording versus legacy virtual dispatch, lack of
typed subclass coverage, COMPLETE diagnostics with refused policy projection,
inactive numeric hand limits, V30's missing required hand-limit input, and the
difference between synchronous argument binding and future model-result freshness.
Unsupported custom AI typed capture remains explicit; it does not block native
controller scope. Default/legacy diagnostic and invocation meanings are retained.

Validation: source inspection/hash receipt, documentation links/anchors,
hierarchy IDs, illustrative JSON syntax and whitespace. No runtime tests,
games or performance/certification claims are made for this documentation task.
Current code still emits V29 with trainingReady=false.

Next candidate is a bounded **F2-E3-T2-ST2/ST3 V30 implementation batch**, with
separate commits and gap review; both are Ready, not selected. Follow with the
separately owned V31 F2-E1-T3 and derived F2-E4-T3 only when selected and their
dependencies pass. No new design-only prerequisite is left for the native V30
batch. F2 remains In progress; other feature statuses are unchanged.

## F2-E3-T2-ST2 producer completion

Implemented the engine-owned typed request and additive controller entry; preserved
plain/map/non-AI/custom subclass dispatch; bound the exact chooser/ability/range;
shared the perspective precheck without another admission ticket; passed the
recorder's captured stage explicitly; and emitted V30 parameters only under the
declared rules/resolution permission. No new IDs, source slots or budgets.

Validation: 128 focused Java cases (including 15 new draw-request cases) and
425 broader input/choice/recorder/accounting cases pass. Runs overlap and are not
summed. Real direct/wrapped/subability/opponent resolution, adjusted draw limits,
confirmation/zero skips, exact dispatch, invalid metadata, bypass work, observed
returns, failure identity and three added projection-field charges are exercised.
[Evidence](../assessments/F2-E3-T2-ST2/validation.json). Source/gap review found no
remaining producer-scope defect. This is not a full-reactor or timing claim.

At that checkpoint ST3 followed before publication; no new stream was consumed
by the old exporter. Subsequent ST3 review found a receiver-ownership defect: an
unregistered native controller could borrow the current controller perspective.
The [separate producer follow-up](../assessments/F2-E3-T2-ST2/ownership-followup.json)
passes the actual receiver explicitly and checks original/current ownership
before reading typed metadata. Its regression fails before the fix; 441 selected
Java cases, including 16 draw-count cases, pass afterward. No remaining producer
scope defect was established. V31 hand-limit capture/derived eligibility stay
unselected.

## F2-E3-T2-ST3 reader completion and batch review

Implemented strict V30 native receipt/role/range and own-entry policy validation,
including specific diagnostic permission refusals, coverage denominators and
profile/report inheritance. Added five reader/export unit methods; all 476 Python
tests pass. Thirty saved absent/V1–V29 streams retain 209 byte-identical artifact
files; the pre-change reader refuses V30. [Evidence](../assessments/F2-E3-T2-ST3/validation.json).

Three smoke games (new draw-heavy mirror, its pre-change seven-class overlay
control, simple decks) finish NORMAL. The new mirror records 12 complete native
receipts and 12 permitted parameter projections. Full/filtered datasets, choices,
examples and validation match; source provenance/count reports may differ. Its
1,630 normalized engine events match the control, including two initial shuffles
before GAME_STARTED. Recorded callback-accounting counts and native numeric
counts match the control, with zero reported observation failures in that scope.
Raw artifacts are archived losslessly with hashes; excerpts are not whole games.
A [fourth smoke execution](../assessments/F2-E3-T2-ST3/owner-fixed-validation.json)
repeats the draw mirror with the ownership-fixed producer: NORMAL, 12 received/
permitted requests, the same 1,630 engine facts/order, matching callback counts,
zero reported callback observation failures and matching full/filtered data files.
Earlier receipts retain their original producer provenance.

Review fixed standalone-versus-nested option-shape handling and required the
new projection's numeric prompt; permission-refusal exceptions remain specific
to the new kind. No remaining current-scope defect was established. This is
correctness evidence, not a timing-neutrality/strength/certification claim.

The selected V30 ST2/ST3 batch is complete with separate commits. Current
producers emit V30; old data/readiness meanings and limits remain unchanged.
The [runtime contract](../Simulation-Native-Draw-Request-Input.md) links actual
output and validation. Next bounded candidate is **F2-E1-T3**, planned V31
chooser hand-limit capture plus reader support; it is Ready, not selected.
F2-E4-T3 derived eligibility/export follows required inputs/tuple validation.
No V31 fields, --family option, global readiness flip, learner, benchmark or
deferred optimization was added in this batch. F2 remains In progress.

## F2-E1-T3 completion, gap review and reprioritization

Delivered [V31 hand-limit capture and reader/report support](../Simulation-Chooser-Hand-Limit-Input.md),
with exact signed LIMITED/UNLIMITED tags, current native-request permission,
entry freezing, two/three-unit charges, inactive-getter exclusion and whole-view
failure isolation. Budgets, numeric callbacks and engine ordering are unchanged.
Validation: 460 selected Java cases (19 new), 480 Python tests (four new methods),
223 byte-identical files from 32 historical streams, old-reader refusal and a
NORMAL real draw mirror with 12 hand-limit inputs. The 1,630 normalized engine
facts/order match the V30 control; full/filtered data files and observed callback
counts match, with zero failures reported in that recorded scope.
[Receipts](../assessments/F2-E1-T3/validation.json) pin sources/logs/scope.

Review repaired a test-fixture ownership issue (shallow player spying copied
zones) using real registered-player construction, and corrected an assumption
that a negative hand maximum would make the unchanged heuristic draw three.
No remaining V31 module defect was established. The existing OptionalDraw
source concern is newly owned by **F4-E1-T2 / PR-007**: audit unlimited-hand and
integer arithmetic behavior before freezing that baseline. It is prioritized
after F2 scoped export and before finalizing the comparator charter; no hidden
policy fix is mixed into capture.

Next is selected **F2-E4-T3**, scoped tuple/provenance validator and opt-in
family ledger/export, preserving generic trainingReady=false and default bytes.
Actual certification requires producer/consumer evidence; no fake positive flag.
No learner, benchmark campaign or deferred optimization is selected.

## F2-E4-T3-ST1 implementation decision review

Delivered the [bounded implementation plan](Draw-Count-Export-Implementation.md),
with exact registered tuple, CLEAN_FULL_REVISION_V1 provenance, gate mapping and
separate row-validator, CLI/publication and real-population validation increments.
This closes an implementation-design gap: no dirty-build proof flag is inferred
from an arbitrary hash. Profile/revision declarations remain traceability, not
cryptographic attestation. Reviewed against the existing design and actual V31
receipt; local links/hierarchy and whitespace checked. No runtime export change.

Selected next: **F2-E4-T3-ST2**. ST4 must retain zero-accepted sample findings and
prove a genuine positive population before any such claim; partial root bindings
must not be silently repaired. F4-E1-T2 remains before baseline finalization.

## F2-E4-T3-ST2 validator review and immediate ST5 repair

Implemented the exact tuple's scoped row validator, ordered refusals, strict
allowlist and retained-row manifest counting. Nine unit methods run the actual
module on validated lifecycles: native parentless/subability values, invalid
returns, legacy/provenance, operation mismatch, partial input/bindings, censored
closure, generic/nonresolution callbacks, required-evidence failures and exact
source/count accounting. The authentic clean V31 stream gives 12 retained,
8 accepted and 4 refused for incomplete stack inputs/bindings.
[Evidence](../assessments/F2-E4-T3/validator-validation.json).

New current-item bug **F2-E4-T3-ST5** was prioritized immediately: the producer
emits engineDirty as string "false"; the first predicate incorrectly required
boolean false. A fixture copied from an actual RUN_STARTED receipt fails before
the correction and passes afterward. The implementation contract now states
the exact native wire literal; unknown/boolean/dirty flags remain refused.
No remaining validator defect was established. No hidden data, source-wide
coverage inference, fake certificate or teacher policy change was introduced.

Selected next: **F2-E4-T3-ST3**, opt-in CLI/library artifacts and transactional
publication; ST4 follows with actual full/filtered export and compatibility checks.

## F2-E4-T3-ST3 integration review

Delivered [opt-in family export](../Simulation-Draw-Count-Family-Export.md) through
library and CLI, validated spool traversal, exact optional artifact names,
manifest/counts, validate-only reporting and all-artifact transactional checks.
497 Python tests pass, including eight new actual export/CLI/publication methods.
[Evidence](../assessments/F2-E4-T3/export-validation.json). Tests cover unchanged
general bytes under opt-in, refusal/invalid-return retention, empty legacy ledger,
duplicate run/input and optional-file collision, staging failure, last-file race
rollback and source mutation after validation. No remaining integration defect
was established. No generic readiness or teacher-policy change.

Selected next: **F2-E4-T3-ST4**, actual full/filtered artifacts, positive/refused
rows, default/historical compatibility and final certification scope review.

## F2-E4-T3-ST6 current/prior-scope repair

ST4 review found a row could borrow the V31 profile while declaring chooserKind
OTHER. Added **ST6**, prioritized it before continuing ST4, and explicitly require
AI at the own-entry gate. The new actual-validator regression fails before the
fix; all 498 Python tests pass afterward. [Evidence](../assessments/F2-E4-T3/non-ai-chooser-validation.json).
Refused diagnostics remain intact, input/action stay null, and no engine behavior,
wire version, source-wide inference or generic readiness changes. ST4 resumes
with final-source full/filtered checks; parent completion is still pending.

## F2-E4-T3-ST4 and initial F2 completion review

Actual clean-producer output yields 12 retained requests: 8 eligible and 4 refused
for incomplete stack inputs/bindings. Full/filtered ledgers match byte for byte;
all general files match before/after opt-in and the pre-family exporter. Thirty-two
historical streams retain 223 exact artifacts. The final non-AI-fixed source
reproduces the same manifests and exact ledger bytes. Game NORMAL; 1,630 normalized
engine facts/order and callback counts match V31 control, including both pre-start
shuffles and zero reported observation failures in the recorded callback scope.
[Final receipts](../assessments/F2-E4-T3/completion-validation.json).

All 498 Python tests pass; V31's 460 selected Java cases remain the producer
checks. ST5 and ST6 defects were repaired before parent completion. No remaining
initial-family defect was established. [The feature-gate review](Draw-Count-Family-Completion-Review.md)
closes F2 only for DRAW_COUNT_REQUEST_V1's declared partial-observation input/action
contract. General trainingReady stays false; no teacher optimality, outcome label,
complete opportunity count or learner is claimed.

Reprioritized next: F4-E1-T2 existing OptionalDraw baseline audit, then F3-E1-T2
branch/decision coverage inventory. F4 charter design can proceed in parallel;
benchmark campaigns and F5 runtime work remain behind their design/dependency gates.

## F4-E1-T2 native OptionalDraw correction and review

Pinned master `517475bb4b3` still has the defective OptionalDraw formula. Scoped
PR searches and four relevant patches did not supersede it. Native selector
regressions fail 4 of 11 cases before correction; all 471 selected Java cases
pass after ignoring inactive maxima for unlimited players and using wide finite
arithmetic until the final clamp. Existing min/library and Laboratory Maniac
behavior is retained; no new RNG, events or recording paths.
[Source/test/upstream evidence](../assessments/F4-E1-T2/validation.json); PR-007
is updated, not submitted. No upstream runtime or strength/game result is claimed.

Review found adjacent RepeatDraw/DrawAi hand-limit assumptions with different
actual units/callers. Added **F4-E1-T3**, prioritized before any benchmark using
those paths. Do not apply a count formula to repeat/assessment decisions without
reproduction and current upstream review. No remaining OptionalDraw numeric
scope defect was established. Next selected design: **F3-E1-T2**, branch/entry
inventory; F4 charter and adjacent audit retain their separate design gates.

## F3-E1-T2-ST1 combat inventory review

Delivered [combat boundary inventory](Combat-Boundary-Inventory.md) and pinned
[source manifest](../assessments/F3-E1-T2/combat-sources.json) at `66d2a0a5ff2`.
Classified five initial callbacks plus orderBlocker and exert/enlist children;
audited overrides/prediction/search, timeout completion, costs/team repair,
engine retries/commit, legacy-order bypasses and damage defer/null-key meaning.
Found shared callbacks reused by Camouflage and noncombat damage effects, so
phase or method-name inference cannot establish the original request family.

New design gaps assigned to F3-E2-T1-ST1 (origin/actor contract), ST2 (staged
assignments/commit/costs) and ST3 (order/insertion/allocation algebra), before
combat instrumentation. No runtime bug was established or new recording added.
Validation is method/caller/source-hash, local link/hierarchy and whitespace review;
no coverage-only test or game is needed for this source-only task.

Current/prior defects found in this inventory are design gaps owned above;
those designs are not implemented by inventory work. Selected next is
**F3-E1-T2-ST2**, response/pass branch inventory, then ST3 mulligans and ST4 shared
identity/closure/export requirements. Parent F3-E1-T2 remains In progress; F3
runtime implementation remains Planned.

## F3-E1-T2-ST2 reactive inventory review

Delivered [reactive branch inventory](Reactive-Boundary-Inventory.md) and pinned
[source receipt](../assessments/F3-E1-T2/reactive-sources.json). Classified actual
priority ingress and null/list execution, guarded/early/own-stack/combo passes,
policy directives, full-simulation/heuristic/reactive MC modes, opponent/combat/
end-step windows, candidate targeting/filters, searched hold, failure/timeout and
later execution. Existing recorder/reader accept only the main-phase parent type;
widening that guard alone would mislabel reactive data.

Assigned design gaps to F3-E3-T1-ST1 (ingress/actor/window/pass algebra), ST2
(candidate legality/planning/search/fallback), ST3 (parent/child/execution IDs and
versioned consumer migration), before reactive recording. Source/method/caller,
links/hierarchy and whitespace checked; no runtime bug or new runtime tests/games
are claimed. No candidate pool or hint becomes a legal action mask.
Selected next: **F3-E1-T2-ST3** mulligan inventory, then ST4 shared requirements.

## F3-E1-T2-ST3 mulligan inventory and gap review

Delivered [mulligan procedure/mutation inventory](Mulligan-Boundary-Inventory.md),
[source receipt](../assessments/F3-E1-T2/mulligan-sources.json) and snapshot of
existing open PR #12713. Reviewed all five rules, keep/no-ask and smart/fallback,
batch mutation, total/remaining counts and later movement/finalization.

Fixed a current design assumption now: normal mulligans occur after GAME_STARTED,
before Play, so start mapping normally exists; phase and source ability can be
absent. Keep pre-start shuffles and event order. Do not create fake spell/card
sources to fit current standalone schema. Assigned F3-E4-T1-ST1 counts/procedure,
ST2 source-free identity/closure, ST3 safe inputs/batch/consumer design.

The known London keep-count concern has an existing upstream fix proposal;
**F4-E1-T4** owns recheck, actual-module reproduction and appropriate backport
before that baseline. No duplicate implementation or PR is made here. Validate
source/methods/links/hierarchy/whitespace; no runtime test/game claim for this
source-only item. Next selected: **F3-E1-T2-ST4**, shared contract requirements.

## F3-E1-T2-ST4 shared requirements and inventory exit review

Delivered [shared boundary requirements](Coverage-Shared-Boundary-Requirements.md)
and [source receipt](../assessments/F3-E1-T2/shared-sources.json). Reconciled
original-controller/copy/prediction guards, source-free questions, non-atomic entry
clocks, composite mutation, IDs/lifetime/action aliases, native deadline/fallback,
close fencing, fixed budgets/accounting, actual post-start pre-play mulligans and
strict new-version/default/full-filtered consumer requirements.

All four source inventory subtasks are Complete (scoped). Reviewed source hashes,
method/caller anchors, local links/hierarchy and whitespace. No runtime change,
new unit test/game, schema allocation or F3 implementation claim. No remaining
inventory defect was established. Common source/origin proposal has one primary
owner, F3-E2-T1-ST1; other family designs depend on it rather than duplicating a
registry. Specific contracts remain under the named F3-E2/E3/E4 design subtasks.

Next selected: **F3-E2-T1**, starting ST1 common origin/actor/source-free proposal,
then ST2 staged assignments/commit and ST3 order/allocation semantics. F4-E1-T3
adjacent policy audit and F4-E1-T4 existing London PR review precede affected
baselines; charter remains separate. No learner/campaign/optimization is active.

## F3-E2-T1-ST1 combat origin/actor/source-free design review

Delivered [origin and actor contract](Combat-Origin-Actor-Contract.md) with pinned
[source receipt](../assessments/F3-E2-T1/origin-sources.json). Select an additive
engine-owned declaration request, default original virtual dispatch and exact
native shared-helper observation; caller/receiver/subject/current Combat/origin
checks precede new capture work. Initial own ordinary nonteam scope is explicit;
copy/prediction, unknown subclasses and effect reuse gain no inferred permission.

Selected a strict V2 standalone capability/source-free shape proposal rather than
fake spell IDs or silently optional V1 fields. Legacy V1 stays exact; new readers
must declare/validate the new capability and preserve old bytes. No runtime API,
profile number, model permission or implementation is delivered by this design.
Reviewed caller/method/version/source constraints, local links/IDs and whitespace;
no runtime tests/games are needed for the documentation-only slice. No remaining
ST1 design defect was established. ST2 still owns attempt/cost/repair/commit
witnesses and exact result/association shapes; ST3 owns order/insertion/allocation.
The carrier is not asynchronous policy authority. Selected next: **F3-E2-T1-ST2**.

## F3-E1-T2-ST5 prior-inventory repair found during ST2 design

Added/prioritized ST5 before continuing the combat stage contract. The original
inventory missed explicit native parallel forced-attack handling: withDeadline
catches expiry and returns zero, timed invokeAll results are ignored, interruption
restores the flag, and Combat's synchronized closed fence prevents late mutation
before executor shutdown. Updated combat/shared requirements; source is unchanged.
[Receipt](../assessments/F3-E1-T2/worker-sources.json). No runtime bug/new unit test
or game is claimed. Observer hooks cannot go inside worker mutation locks or
capture root/game frames in worker tasks. F3-E2-T1-ST2 must use explicit worker
outcome facts or declared unknowns, not outer return/elapsed time, and preserve
the native fence/deadline/wait behavior. Inventory repair Complete (scoped),
ST2 assignment/commit design resumes with this corrected prerequisite.

## F3-E2-T1-ST2 staged assignment/commit design review

Delivered [assignment and commitment contract](Combat-Assignment-Commit-Contract.md)
and [source receipt](../assessments/F3-E2-T1/assignment-sources.json), after ST5's
parallel inventory repair. Native callback terminal is separate from later
cost/repair/retry/commit. Worker outcomes need actual primitive source facts,
not outer return/zero/elapsed-time guesses; preserve native join/closed fences.

Selected transient typed emission context and default observer hooks, never a
live Combat/Player request on asynchronous view-only UI events. Existing EventBus
events/order stay unchanged. An original-owner single pending frame binds exact
request identity, resolves before collector locks and retires at attempt/game
close; it is not a global registry or future policy authority. Stage admission,
work, callback accounting and engine evidence retain distinct scopes/unknowns.
No runtime APIs, fields, versions, tests or games are implemented/claimed.

Review found a combined-specification gap: scoped source/result proposals do not
by themselves define exact wire/budget/worker evidence/implementation acceptance.
Added **F3-E2-T1-ST4**, required before code, after ST3 order/allocation. No
remaining ST2 staging/lifetime design defect was established. Source/caller/event
payload, hash, links/hierarchy and whitespace checked. Selected next ST3.

## F3-E2-T1-ST3 ordering/insertion/allocation design review

Delivered [result contract](Combat-Ordering-Damage-Contract.md) and pinned
[source receipt](../assessments/F3-E2-T1/ordering-damage-sources.json). Full order,
constrained insertion and allocation are separate questions. Snapshot before
native sorting; preserve exact returned objects/results. DEFER/null map differs
from MAP/empty map and null-key DEFENDER; missing capture has its own tag. Actual
actor/origin/strike step, native application and later damage/reward stay distinct.
Internal helper ordering and noncombat reuse gain no fabricated combat question.

Source/caller/result/consumer constraints, hashes, local links/hierarchy and
whitespace checked; no runtime tests/games or new data/schema are implemented.
No remaining ST3 design defect was established. Exact combined record/row shape,
worker evidence and capture bounds remain **F3-E2-T1-ST4**, selected next before
implementation stories or coding. Source-wide unique-action counts stay unknown
without an explicit engine witness; no parent/association is inferred by card ID.


## F3-E2-T1-ST4 and combat design exit review

Delivered [combat wire/limits/implementation contract](Combat-Wire-Implementation-Contract.md)
and [source receipt](../assessments/F3-E2-T1/wire-sources.json). F3-E2-T1 is
Complete (scoped), design only. Selected COMBAT_DIAGNOSTICS_V1 uses strict V2
source-free alternatives; native terminal and later evidence are separate.
Defined per-question/shared work, evidence/item/worker bounds, primitive worker
freeze/cancellation unknowns, transient observer APIs, and actual existing
choiceDatasetSchemaVersion/manifest migration. No runtime schema is activated.

Review found current collector treats every non-STARTED record as terminal and
full/filtered captures skip different engine events. Assigned explicit evidence
receipt counters/validation and same-emission commit context, not inferred
index/card links. Reconciled the row proposal with actual choices.jsonl and
manifest.json: preserve V1 rows, add V2 rows/container declaration only for V2
sources; no invented standalone choice manifest. Native null ordering results,
worker in-flight missingness and capped evidence are explicit. Source receipts,
local links/anchors/hierarchy and whitespace checked; no runtime tests/games
claimed for this source/design item.

New runtime tasks **F3-E2-T2–T6** are Planned with distinct deliverables,
dependencies and actual-module acceptance. **F2-E1-T4** owns safe combat learning
inputs/actions/eligibility; initial combat diagnostics deliberately omit
inputContext rather than borrowing the draw-only profile. These are newly owned
gaps, not implemented capabilities. Next design candidates are F3-E3-T1-ST1
reactive ingress/pass, its remaining subtasks, then F3-E4-T1 mulligans. F4 audits/
charter remain separate; no learner, runtime batch or campaign is selected.


## F3-E3-T1 selected design batch

Under the user's continued-list instruction, select F3-E3-T1-ST1 → ST2 → ST3
with gap review and a separate commit for each. ST1–ST3 are Complete (scoped), design only; see the completion records below.
ST1 acceptance covered actual engine
priority ingress, original actor/window, null/empty/timeout/wait/hold semantics,
unsupported paths and prospective module acceptance. Dependencies are completed
F3 inventory and common ownership/transport findings from F3-E2-T1; these do not
force a combat wire shape onto a reactive parent. ST2 owns candidate provenance
and planning; ST3 owns versioned parent/child/action/lifecycle/consumer design.
No reactive recording implementation, learned policy or campaign is selected.


## F3-E3-T1-ST1 ingress/pass design review

Delivered [reactive ingress/pass contract](Reactive-Ingress-Pass-Contract.md)
and [source receipt](../assessments/F3-E3-T1/ingress-sources.json). Defined actual
post-state-based/event/stash ingress and one additive typed callback, original
actor/window separate from turn/search mode, legacy own-main empty-stack
coexistence and unsupported simulation/control/copy scope. Native null pass,
complete empty list, nonempty/prefix list, early/armed timeout, exception and
engine exits have distinct meanings. Causes require actual branch evidence;
stale search/config is not SEARCH_HOLD. No new wire/API is implemented.

Reviewed real caller/list iteration, native early/armed paths, ownership/clock
and future module acceptance; hashes/links/hierarchy/whitespace checked. No
runtime tests/games claimed or remaining ST1 design defect established. ST2
candidate/planning/cause evidence remains next; ST3 owns exact parent/action/
child/work/consumer contract and implementation tasks. Existing legacy capture
is not widened or relabeled by this design.


## F3-E1-T2-ST6 prior-inventory repair before reactive candidate design

Added/prioritized ST6 and completed the [worker inventory repair](Reactive-Boundary-Inventory.md#st6-inventory-repair-threaded-heuristic-evaluation-and-inner-failures):
real FutureTask worker, partial caught expiry, timed-get failure returning empty,
cancel/join/stop limits and existing legacy evaluationDecision ownership. An
outer normal return does not prove no inner evaluation failure or worker exit.
No native code changed or runtime defect claimed. Source/hash/link/ID/whitespace
checks pass; no runtime test/game claimed. ST2 candidate/primitive buffer and ST3
parent/child/close fences own observation work. New F4-E1-T5 owns separate native
lifecycle reproduction/upstream audit before affected baselines. ST2 resumes;
this concern does not authorize rewriting native interruption or deadlines.


## F3-E3-T1-ST2 candidate/planning design review

Delivered [candidate contract](Reactive-Candidate-Contract.md) and
[source receipt](../assessments/F3-E3-T1/candidate-sources.json), after ST6 repair.
Defined observed native source/check/opinion versus legal-domain meaning,
alternate-cost/target working-state mutation, current search versus fallback,
scalar-only detached worker prefix and no new reactive root on workers.
Reactive worker children are explicitly unsupported under a primitive scoped
planning-suppression marker; legacy main-phase and real execution remain their
own paths. No additional policy checks/selector calls are permitted.

Review found the final own-stack veto can supersede earlier hold evidence and
inner evaluation failure may produce outer normal null or a partial play.
Refined/reconciled ST1 cause enum and exact precedence; retained independent
native status and intermediate outcomes. No runtime code/test/game or confirmed
engine defect claimed. Hashes, links/IDs and whitespace checked. ST3 owns exact
schema/work/closure/action/child/consumer acceptance and concrete implementation
items, including the separately owned broader worker-child lineage follow-up.


## F3-E3-T1-ST3 and reactive design exit review

Delivered [reactive parent/lifecycle contract](Reactive-Lifecycle-Wire-Contract.md)
and [source receipt](../assessments/F3-E3-T1/lifecycle-sources.json). F3-E3-T1 is
Complete (scoped), design only. Strict reactive decisionSchemaVersion=2 keeps
legacy own-main V1 unchanged, preserves native null/non-null/empty/prefix and
outer/inner status distinctions, and uses bounded detached evidence. Existing
action tracker receives a narrow prepared input with all-or-none complete aliases
and unknown target origins, not a second registry or worker root. Defined exact
caps/shared admission, scoped unsupported planning children, separate fixed root
ledger, known-header old-reader refusal and mixed legacy dataset migration.

Review resolved concrete legacy assumptions (empty list as pass, full List.copyOf,
recorder-coupled action preparation, worker children without a truthful owner,
legacy exporter field access and publication versus receipt). No runtime source,
API, schema, test or game is changed/claimed. Source hashes, links/IDs and
whitespace checked; remaining implementation is owned by Planned **F3-E3-T2–T5**;
**T6** owns broader planning-child lineage. **F2-E1-T5** owns safe reactive learning
inputs/action semantics/eligibility; **F4-E1-T5** owns native worker lifecycle audit
before affected baselines. All preserve completed draw-family scope.

The selected reactive design batch is complete with separate reviews/commits.
Next design candidate: **F3-E4-T1** mulligan procedure, identity and input/consumer
contracts. Combat/reactive runtime batches, learning-input expansions, learner
and benchmark campaign remain separately planned, not silently activated.


## F3-E4-T1 selected design batch

The user's continuation selects ST1 procedure/count/force semantics, ST2
source-free pre-play identity/lifetime, then ST3 diagnostic inputs/results and
strict consumer migration. Scope is ordinary original native own-controller
Constructed/Commander under the actual configured built-in rule. Preserve
native questions, short-circuiting, count arguments, mutation and events.
Runtime instrumentation and policy fixes remain separately owned. Dependencies:
completed F3 inventories and combat/reactive common ownership findings. Evidence
will pin actual source, validate links/hierarchy and review executable acceptance;
no documentation-only runtime test is required. ST1–ST3 are now complete
(scoped), as recorded below.


## F3-E4-T1-ST1 procedure/count/force design review

Delivered [mulligan procedure contract](Mulligan-Procedure-Contract.md) and
[source receipt](../assessments/F3-E4-T1/procedure-sources.json). All five native
rules, actual effective rule/free/redraw/first-player roles, single existing
short-circuit check, raw count timing, London post-bottom keep and Houston
no-keep-question batch are explicit. No extra rule/count getter is permitted to
fill forced metadata. Native return and later redraw/movement/finalization stay
separate. Additive provenance preserves original dispatch/mutation.

Review assigned a new standard-bottom land accounting source concern to
**F4-E1-T6**, separate from existing F4-E1-T4 London keep-count PR. No runtime bug
or fix claimed; native reproduction/upstream review precedes classification and
affected baselines. Hashes/links/hierarchy/whitespace checked; no tests/games
claimed for this design. ST2 source-free lifetime follows before ST3 wire/input.


## F1-E4-T5-ST1 shared-context repair before mulligan lifetime design

Mulligan ST2 review found combat-specific observer/Game method names would grow
with each family. Added/prioritized **F1-E4-T5**, shared typed transient context
extension, and completed its [ST1 design](Engine-Observation-Context-Contract.md).
One typed engine context boundary and two default observer hooks preserve legacy
functional dispatch, null/noop/failure/close and original EventBus delivery.
Combat contracts now depend on this shared owner instead of implementing another
family-specific hook. No runtime defect, API or schema change claimed.

Source/hash/link/hierarchy/whitespace checks pass; no documentation-only test/game
added. ST2 implementation is Planned before dependent recording. F3-E4-T1-ST2
resumes now; family-specific lifetime/results/consumers remain their owners.


## F3-E1-T2-ST7 prior-inventory repair before mulligan lifetime design

Added and prioritized [ST7](Mulligan-Boundary-Inventory.md#st7-inventory-repair-post-mulligan-finalization-after-cancellation):
perform runs post-mulligan routines even after runPlayerMulligans returns for
game-over. Final-hand/scry facts can therefore follow outcome; GameAction still
guards the transition to Play. This is a source qualification, not a demonstrated
engine defect or permission to change native order. ST2 lifetime and ST3 consumer
censoring own handling. Source/hash/link/ID/whitespace checks pass; no runtime
test/game claimed. ST2 resumes with the corrected premise.


## F3-E4-T1-ST2 source-free lifetime design review

Delivered [mulligan lifetime contract](Mulligan-Lifetime-Contract.md) and
[source receipt](../assessments/F3-E4-T1/lifetime-sources.json), after shared seam
and ST7 inventory repairs. Actual post-start mapping/pre-play gate, absent
phase/source, exact request identity, one pending native/engine frame and no
fake forced parent are explicit. A false keep closes as MULLIGAN_SELECTED
before redraw can ask bottom; it does not certify redraw completion. Move routine
return versus actual destination, final-hand versus Play, callback terminal
versus later error, and GAME_OUTCOME versus capture cutoff stay separate.

Forced/final-hand procedure facts have no selector result/choice count. Shared
engine contexts keep live requests out of UI events and resolve before collector
locks. Isolated observation failure cannot trigger native smart fallback. Native
closure and post-outcome censoring source/links/hashes/hierarchy/whitespace checked;
no implementation/tests/games claimed. ST3 exact wire/input/result/consumer and
implementation planning remains next; no prior/current lifetime defect remains
unassigned in this scoped proposal.


## Prior design repairs before F3-E4-T1-ST3 wire consolidation

Corrected ST1's completed-redraw wording: native timesMulliganed increments
before mulliganDraw, so bottom entry can include an unfinished redraw. Raw
counter/argument remain unchanged; no runtime policy fix is claimed.

Added/prioritized **F3-E2-T1-ST5**, [shared evidence-receipt design repair](Combat-Wire-Implementation-Contract.md#st5-review-repair-shared-source-free-evidence-receipts).
Use one proposed fixed choiceEvidence ledger field for declared source-free
V2 EVIDENCE rather than combat-only naming; finite enabled boundary catalogs
separate combat and mulligan callbacks. Forced/final procedure facts remain
outside callback/evidence receipts. Existing runtime V1 is unchanged. Link/ID/
source/hash/whitespace checks pass; no tests/games needed for these design fixes.
Mulligan ST3 resumes; future paired implementation owns real reconciliation tests.


## F3-E4-T1-ST3 and mulligan design exit review

Delivered [mulligan wire/implementation contract](Mulligan-Wire-Implementation-Contract.md)
and [source receipt](../assessments/F3-E4-T1/wire-sources.json). F3-E4-T1 is
Complete (scoped), design only. Strict V2 keep/bottom records retain raw argument,
effective rule/native counter roles, pre-mutation diagnostic hand references,
boolean/null/empty/prefix/batch return and actual smart/fallback path. Engine
routine returns do not become destination success; forced/final scalar facts
have no fake choice ID, callback count or training label. Explicit shared work,
evidence cap/receipt, post-outcome censoring and transactional artifacts preserve
native/legacy behavior and keep final mirror out of privileged live-hand capture.

Prior defects repaired first: shared API naming, post-cancellation finalization,
native counter timing and cross-family evidence ledger. Remaining runtime tasks
are **F3-E4-T2–T5** Planned; **T6** owns broader transaction/planning children;
**F2-E1-T6** owns safe model inputs/actions/eligibility; **F4-E1-T4/T6** own native
policy audits before affected baselines. Source/hash/link/hierarchy/whitespace
checks pass; no runtime tests/games, new capability or readiness change claimed.

All three F3 family designs are now complete scoped proposals. Next prerequisite
for concrete coverage implementation is shared seam **F1-E4-T5-ST2**, followed by
the separately bounded family ingress/producer-consumer stories; a F4 charter
remains an independent design item. No learner or campaign is active.


## F1-E4-T5-ST3 design repair and selected ST2 implementation

Pre-implementation review found ST1's sealed context root would require future
family classes/stubs before the shared seam could compile independently. Added
and prioritized **ST3**, now Complete (scoped): method-free engine-owned marker
root, family-owned closed variants, no Game family switch, and unknown metadata
unsupported. [Revised contract](Engine-Observation-Context-Contract.md).

The latest continued-list instruction selects **F1-E4-T5-ST2**: implement only
EngineObservationContext, additive default observer methods, Game's event/context
and context-only forwarding, and shared existing failure isolation. No rule
caller, AI family recorder, schema, training permission or policy is activated.
Meaningful actual Game/observer tests must cover plain/default/custom dispatch,
null/context-only/no-UI-post, exact object/order, failure removal/close and first
health error, Error propagation, subscription/closure and copy independence.
Run focused engine tests and relevant existing trace/retirement regressions;
review gaps before selecting later ingress work. Shared seam is now current.


## F1-E4-T5-ST2 shared seam implementation review

Implemented the method-free context marker, additive default observer/event/
context-only entry points and the existing shared RuntimeException failure
handler. No engine family caller, AI recorder/schema/profile/budget/policy or
run-status behavior is activated. No Game field stores a context; EventBus gets
the original event once; default legacy observers receive it once. Runtime
failures retain first health/close evidence; Error identity remains unchanged.

Final validation: **128 selected Java cases pass**, zero failures/errors/skips:
11 new actual Game boundary cases plus 117 trace/startup/publication/accounting/
retirement cases. [Receipt](../assessments/F1-E4-T5/validation.json) pins tested
source/test/log hashes. Initial fixture-only Localizer failure was corrected;
intermediate 127-case run overlaps the final run and is not summed. Review found
the original trace shuffle/start test needed a contextual path; parameterized
that actual collector unit and retained exact pre-start indices/order. No current
seam defect remains unassigned. Whitespace/links/hierarchy pass. No full-game,
whole-reactor-test, memory-peak or timing claim; no coverage-percentage claim.

F1-E4-T5 is Complete (scoped). Next concrete prerequisite is **F3-E2-T2** combat
request/controller ingress with no recording activation, followed by separately
paired producer/consumer work. Other family runtime and F2 input/eligibility
expansions retain their explicit dependencies; F4 audits precede affected
benchmarks, and no learner/campaign is selected.


## F3-E2-T2 selected combat ingress implementation

- Parent: F3-E2, initial combat diagnostics. Status: In progress.
- Contribution: native engine origin/chooser/subject/argument witnesses and additive
  virtual compatibility, before any recorder/version activation.
- Dependencies: completed F3-E2-T1 and F1-E4-T5. Versions remain unchanged.
- Deliverable: pure final declaration/order/damage requests plus closed native
  context variants; six additive base controller entries; actual PhaseHandler
  attack/block declaration call sites carry fresh exact requests. Ordering/damage
  caller migration/application stays with F3-E2-T5, after paired recording support.
- Acceptance: real phase/controller units prove actual actor and subject, one
  legacy/default/custom/native callback, original input mutation and return/error
  identity, null/mismatched metadata not changing native behavior, constructor
  purity and no new records/events/budget or AI dependency in engine.
- Validation: real native phase fixtures and actual base/controller dispatch;
  existing trace/startup/order/closure regression set. Pin exact tested sources.
- Gap boundary: no AI observation wrapper, engine continuation, new schema or
  serialized live references; those are T3/T4/T5 responsibilities.

Subtasks: **F3-E2-T2-ST1** pure requests/context/default entries; **ST2** phase
caller integration and actual native/compatibility tests; **ST3** final regression,
source/evidence and gap review. Complete as one bounded task commit after review.


## F3-E2-T2 combat ingress implementation and gap review

ST1–ST3 Complete (scoped). Implemented pure final declaration/order/damage
requests, closed native context variants and six additive controller defaults.
Actual PhaseHandler attack/block points construct fresh requests with resolved
chooser and original subject. No constructor probes/copies or validation; no
new rule events, AI dependency, recorder, schema, policy, deadline or budget.
Ordering/damage caller migration remains explicitly T5 rather than bypassing
paired recording readiness. Plain effect/predicted helpers remain plain.

Final **155 selected Java cases pass** (27 new combat, plus existing engine/
trace/startup/publication/retirement units), zero failures/errors/skips.
[Receipt](../assessments/F3-E2-T2/validation.json) pins tested sources/logs.
Actual phase fixtures verify own/delegated actors and exact declared-event
sequence; real legacy overrides verify mutation/return/error identity once;
native AI insertion preserves prior relative order. Review strengthened insertion
to assert real mutation and mismatched metadata to throw if probed/copied.
No current ingress defect remains unassigned. Source/link/ID/whitespace checks
pass; no full-game/performance/coverage-percentage claim.

Next **F3-E2-T3** paired source-free V2 support: strict consumer first, then
bounded original-owner producer/frame/shared work, receipt/collector integration
and activation only after both sides pass. T4 continuation and T5 other callers
remain separate items; no planning gap is used as a premature blocker.


## F3-E2-T3 selected paired implementation batch

- **F3-E2-T3-ST1 — Complete (scoped):** strict combat V2 reader, finite evidence/
  receipt validation, spooled mixed-row export/report/manifest and real-module
  malformed/lifecycle/transaction/legacy compatibility tests. Production remains
  V1 until later producer activation; consumer lands first.
- **F3-E2-T3-ST2 — Complete (scoped):** bounded shared-work permit and original-controller
  source-free frame/lifecycle, with actual unit budget/sampling/closure/dispatch
  behavior and no retained published engine references.
- **F3-E2-T3-ST3 — Complete (scoped):** exact-native declaration observation, accounting V2,
  collector receipt/close and header activation after both sides pass.
- **F3-E2-T3-ST4 — Complete (scoped):** real full/filtered examples, old-reader refusal,
  legacy artifact comparison, final scope/gap review before T4 native evidence.
- **F3-E2-T3-ST5 — Complete (scoped), design clarification:** a saturated
  shared admission counter already has COUNTER_OVERFLOW status, but proposed P
  reasons omitted that cause. Add explicit COUNTER_OVERFLOW missingness (no wrap,
  relabeled sampling/budget reason or model-profile change). Finish with the
  first strict consumer acceptance; preserve existing V1 behavior.

Reuse the existing native hash-admission algorithm via a small pure receipt
module rather than fabricating an inputContext to validate diagnostic admission.
All protocol/body/state validation must precede all-artifact publication. Existing
V1 rules/profiles and default artifacts stay unchanged; no optional learned
input/action projection is introduced.

## F3-E2-T3-ST1 consumer completion and review

Strict source-free combat V2 parsing, admission, six family sums, bounded stage/
worker/engine evidence, separate evidence receipts, spooled mixed-row export and
manifest/report support are complete. **515 Python tests pass.** Real historical
compatibility checks compare 33 streams and **230 artifact files byte-for-byte**
against the prior committed reader; old-reader V2 refusal is verified before
publication. [Receipt](../assessments/F3-E2-T3/consumer-validation.json) pins
sources, logs and artifact hashes. V1-only output remains identical; producer
still emits V1. ST5 adds explicit counter-overflow diagnostic missingness.

Review found and repaired an introduced consumer acceptance defect: a later
damage close could contradict a native DEFER/MAP or prior observed consumption.
A regression failed before the fix and passes for captured/unavailable results.
Other tests exercise actual exporter rollback/input protection, malformed sums,
separate evidence delivery, mixed versions, prefixes and worker uncertainty.
No current consumer defect remains unassigned. Runtime examples and paired
activation remain ST3/ST4, engine checkpoints T4 and actual order/damage callers
T5. Next is ST2; no model contract/readiness or campaign is introduced.

### F3-E2-T3-ST2 selected acceptance and bounded-source repair

Deliver a package-private diagnostic capture permit/frame using the original
controller's existing state/admission, 512 question work units and 128-item
prefixes; freeze only primitive maps/lists and release request/controller refs
on retirement. No source publication/header activation in this increment. Test
actual shared budget/tickets, sampling, exact cap, binding failures and closure.

**F3-E2-T3-ST6 — Complete (scoped), dependency repair:** existing Combat.getAttackers,
getBlockers and reverse/band getters copy or scan unbounded collections. Add
two synchronous read-only assignment visitors, with a caller work check before
each traversal/read, no snapshot allocation, rule evaluation, mutation, sorting,
AI dependency or retained callback. This belongs to current diagnostic capture
and is completed with ST2 before any recorder uses it. Verify real multi-edge
combat, native order, no mutation and early stop; never label a copied full
collection bounded merely because later serialization is capped.

The original-controller frame must distinguish native completion from engine
close, match requests by identity, prohibit nested replacement, and retire
without synthetic engine success or late optional reads. Later native heuristic
work must run under the existing planning marker to avoid labeling hypothetical
subchoices RULES_STATE; concrete wrapper/accounting/close integration is ST3.

## F3-E2-T3-ST2 capture completion and review

Shared original-player admission/work permit and native request-identity frame
are complete for declarations, with explicit native-finished versus retired
lifetimes, 512-question/128-item bounds, charged entry/binding/projection reads
and detached immutable values. ST6 supplies charged native assignment visitors;
existing gameplay getters/algorithms/events are unchanged. Supported guards
exclude replacement/custom/copied/delegated/team/variant/mismatched/closed paths
before state/tickets. Retirement clears all live fields without engine getters.

**113 selected Java cases pass**, including the new real capture/traversal tests.
[Receipt](../assessments/F3-E2-T3/capture-validation.json) pins sources and log.
Tests exercise multi-edge bands, actual block subject/turn, shared counters/
budget exhaustion, sampled/overflowed zero-work paths, large-combat prefix, LKI
refusal, visible getter failure and retirement during an admitted getter.
Review added separate outer-container charges, excluded unsupported variants
and hardened concurrent retirement. No current capture defect is unassigned.

Source publication, pending-frame nesting/supersession/collector retirement and
configuration remain **ST3**, rather than claiming a standalone helper already
activates those behaviors. Runtime examples remain ST4; native checkpoints and
continuation T4; order/damage use of this permit stays T5. Production remains V1.

### F3-E2-T3-ST3 selected scope

Connect exact-native declaration wrappers to one pending original-controller
frame, preserving legacy virtual dispatch/callback/return/error once. Configure
only from trace setup; unsupported typed ingress is omittedUnsupported, nested
requests cannot replace an active native frame, later valid requests retire an
unfinished engine attempt as censored. Retire on controller replacement, direct
Game observation close and collector finish, outside collector locks. Run native
heuristics under the existing planning marker; do not propagate frame/Game to
workers. Publish detached V2 starts/native terminals only in this increment.

Activate choice container 2/combat capability 1/accounting 2 only together with
the passed consumer. Keep V1 row shapes unchanged; add separate evidence attempt/
return/collector receipts without counting evidence as callback terminals. Test
actual native declarations, subtype fallback/errors, nesting/closure/replacement,
source-versus-delivery accounting and paired full/filtered header/output. T4
still owns real stages/worker/engine continuation; a native return without close
remains explicitly censored. ST4 owns actual export examples/compatibility.

## F3-E2-T3-ST3 producer completion and review

Exact-native attack/block contextual wrappers, original-owner pending frame,
shared ID namespace, V2 detached starts/native terminals and planning-basis
scoping are complete. Trace setup selects choice 2/combat 1/accounting 2
together. Separate evidence publication/receipt counts do not inflate terminals.
Collector replacement, direct observation closure and execution finish retire
frames without late getters or synthetic success, outside publication locks.

**201 selected Java cases pass**, zero failures/errors/skips, including valid
engine-context subtype dispatch, actual native declarations, native exception
identity (even secondary observer Error), nested omission, supersession, frame
release, planning-child restoration, V2 receipts/saturation and full/filtered
choice equality with shuffles before GAME_STARTED. The
[receipt](../assessments/F3-E2-T3/producer-validation.json) pins exact tested sources.
The existing V1-aggregate collector fixture was updated to select its actual V2
ledger; a legacy aggregate deliberately cannot claim complete V2 scope.
Review strengthened subtype fixtures to use real original-controller factories
and valid requests. No current producer defect remains unassigned.

Next **ST4** validates actual seeded full/filtered game exports and old-reader
refusal against this clean producer. Missing engine close is still censored;
T4 stages/workers/engine continuation and T5 ordering/damage callbacks are
explicitly outstanding. No combat model inputs, learner or readiness activated.

## F3-E2-T3-ST4 actual validation and task completion

Clean producer `3c6f598f4a4` ran one native seeded Constructed green/red game
(seed 12111), normal outcome. Both stream representations pass the strict
consumer: **13 attack / 5 block roots**, 226 callback starts and native terminals,
zero source observation failures and complete source accounting. Decision,
choice, example and structural-validation artifact bytes match full/filtered.
Old reader refuses capability 2 before artifacts; pre-start shuffle order remains.
All 18 diagnostic roots are correctly censored for unobserved engine close.
[Receipt](../assessments/F3-E2-T3/actual-artifact-validation.json) pins revision,
archives, source/artifact hashes, logs, counts and limits;
[actual examples](../assessments/F3-E2-T3/actual-declaration-examples.json) include
nonempty native attack and block returns. Exact consumer source hashes still
match the completed 33-stream/230-artifact legacy byte receipt. No repeated
historical campaign, strength comparison or readiness claim is inferred.

T3 is **Complete (scoped)**. Review found no new runtime/consumer defect in the
actual game; reconciled stale feature-index status and producer availability
prose. Missing stage/worker/engine continuation evidence is the already selected
**F3-E2-T4**, not a reason to fabricate closes. Actual order/damage callers remain
T5 and initial combat-manifest review T6. Continue T4 next under current authority.

## F3-E2-T4 selected decomposition

- **F3-E2-T4-ST1 — Complete (scoped):** retain the exact declaration request only
  through its native engine attempt; emit cost/repair/retry/commit/close contexts
  at actual continuation points. The collector prepares bounded detached facts
  before its monitor, writes an existing declared event first, then its evidence
  before original bus delivery. Separate receipt accounting; no event recursion.
  Match request identity/current owner and actual event family/subject, cap all
  nonclosing evidence at 16 and reserve the observed close. Preserve native
  exceptions even if error-close observation also throws. Test real phase,
  multi-opponent actors, same-valued distinct requests, wrong-event/foreign
  contexts, caps/budget, source failure and exact original event ordering.
- **F3-E2-T4-ST2 — Complete (scoped):** actual native declaration stage/expiry/search/
  repair checkpoints, scoped to the original engine-thread frame; no heuristic
  rerun or added rule computation. Test real native branches and bounded stages.
- **F3-E2-T4-ST3 — Complete (scoped):** primitive first-64 worker prefix with five shared
  units reserved per slot; actual withDeadline RETURNED/EXPIRED/THREW updates,
  existing join/fence freeze/cancellation receipt, no new waits/worker Game or
  root references, late-update guards and existing deadline/RNG behavior.
- **F3-E2-T4-ST4 — Complete (scoped):** final real-game full/filtered validation and task
  review, including intentional partial/unknown coverage and stage/worker cases.

ST1 supports declaration continuations only; actual ordering/damage application
remains T5. Model inputs, legal-action generation and teacher-quality labels stay
unsupported. A close is emitted only at an observed native path, never inferred
from a terminal or fabricated on retirement. Ordinary nonteam phases retain one
request locally; unsupported team/override/effect paths must never borrow it.

## F3-E2-T4-ST1 engine continuation completion and review

Native PhaseHandler cost, repair, retry/cancel/error and paired commit/close
contexts now keep exact local request provenance through the actual attempt.
Collector freezes bounded detached facts before its monitor, captures the
original declared event first and writes evidence before original bus delivery,
without recursively firing an event. The source shares the 16-plus-actual-close
prefix with later native stages, counts separate receipts, and retires live
fields at the actual close even if start publication was unavailable.

Validation: **217 main Java cases + 34 additional native regressions** pass;
the continuation unit was then recompiled/run independently (6/6), adding the
real Propaganda decline case, for **252 unique cases**.
[Receipt](../assessments/F3-E2-T4/engine-evidence-validation.json) pins final
sources and the exact runs. No coverage-percentage claim is made. Actual
phase tests cover multi-opponent actor separation, retry with same-valued fresh
requests, cancel/error paths, cost decline/repair to an empty committed attack,
original event order and no bus-posted evidence. Tests also cover bounded/
sampled/exhausted snapshots, source failure, omission saturation and retirement.

Review repaired duplicate error-close after observed committed-close failure,
retention when no start could publish, and a demonstrated cross-game metadata
collision: equal player IDs alone no longer pair events; native PlayerView
identity and exact request both match. Native exceptions retain identity even
if error-close observation throws. No current ST1 defect is unassigned.
Next **ST2** adds actual native stages, with worker observations still ST3 and
final real-game artifacts ST4. Ordering/damage stays T5; no model/readiness flip.

### F3-E2-T4-ST2 ownership clarification before hooks

Native helpers must match pending request subject, Combat identity and attack/
block origin, on the original native thread while its actual callback is active.
A nested unsupported typed invocation cannot borrow the outer frame's stage
owner. Reuse the one pending frame with a temporary engine-thread-only primitive
active flag, saved/restored around each original callback (including suppressed
nested calls). No additional pending frame, ThreadLocal root, engine Game field
or worker frame is introduced; retirement prevents restoring stale ownership.

SEARCH_NOT_REPLACED is emitted only after actual entered search computes its
existing unchanged branch; SEARCH_REPLACED snapshots only after the native
changed-branch application returns. Expiry before that remains OUTER_EXPIRED,
not successful replacement. Other points describe actual procedure checkpoints,
not a new claim that an assignment is legal or changed. Unsupported team
rollback and copied/predicted combat remain outside current family coverage.
Test actual normal/expired attack/block paths, shared cap, wrong-thread/helper/
nested suppression, restoration and native branch outcomes; do not rerun search
to produce a diagnostic. Worker receipts remain ST3.

ST2 review also found a prior capture guard conflation: interrupt prevented
fixed native terminals/closes and would hide ST3's interrupted-worker receipt.
The demonstrated regression emitted a start but lost the native return. Repair
within ST2: interrupt stops optional work/graph freezing, with INTERRUPTED
missingness, while an admitted open question can still publish fixed lifecycle
facts. Closed/retired ownership still prevents publication; an already interrupted
new question remains unadmitted and spends no ticket/work. This is diagnostic
lifecycle correctness, not a new model permission or cleared native interrupt.

Native-stage ownership also keeps one primitive native-thread ID on the original
controller, reset on retirement. Foreign threads reject before taking its monitor
or reading the pending frame; a test holds that monitor while a foreign helper
returns. The frame's own thread/subject/origin/Combat checks remain the final
guard. No Thread object, worker task, Game or frame is newly retained by workers.

### New native result gap and priority update

**F4-E1-T7** is Ready and selected immediately after current ST2, before worker
ST3, in its own commit. A real lethal-attack fixture (recording=false) returns
`wins`, decided=true, attackers=null and applies zero attackers. Current
upstream's pinned picker blob still drops that mapping even after newer
win-confirmation changes; recent/open FlatMC PR checks found no superseding
fix in that scoped review. The [feature task](Feature-4-Learning-Benchmarks.md#f4-e1-t7-preserve-a-winning-monte-carlo-attack-result)
defines exact native correction/meaningful tests and unchanged algorithm bounds;
[PR-008](../Upstream-PR-Candidates.md#pr-008-winning-monte-carlo-attack-mapping)
records later submission review. This is a native baseline bug; do not label the
recording layer defective or hide it by manufacturing SEARCH_REPLACED evidence.
ST2 now uses a separate nonlethal native improvement to validate replacement
checkpoint timing. The lethal result gets its own native regression/fix.

## F3-E2-T4-ST2 native stage completion and review

Actual heuristic/banding/search/outer expiry, feasibility, required-block fallback
and native legality-repair checkpoints now emit bounded detached assignment
facts. Search unchanged is observed only after entered search; replacement is
frozen after native application. Original callback, timeout arm/disarm, policy
branches and rule evaluation are unchanged. Scope uses original thread, subject,
origin/Combat identity and a saved primitive native-active flag; nested
unowned callbacks cannot borrow it. Foreign threads reject before locking or
reading the pending frame. Retirement prevents stale restoration.

**262 selected Java cases pass**, zero failures/errors/skips, including nine
new stage cases: real normal/expired attack/block, actual entered unchanged and
nonlethal replacement search, nested restoration, foreign-thread/working-combat
rejection and shared stage/engine cap.
[Receipt](../assessments/F3-E2-T4/native-stage-validation.json) pins final sources.
An additional failed-before/pass-after interruption regression repairs prior
lifecycle suppression while preserving no optional reads or cleared interrupts.
The existing bus assertion now specifically rejects recursively posted ENGINE
evidence; detached native stage events use the source's existing choice path.

A lethal search fixture independently exposed the native missing winning-attack
payload, reproduced with recording disabled. **F4-E1-T7 is selected next**,
separate from this recording commit, with
[pinned upstream/source review](../assessments/F4-E1-T7/supersession-review.json)
and PR-008; no superseding fix was found in the scoped current source/PR review.
Then resume ST3 primitive worker receipts and ST4 actual artifacts. No current
recording defect remains unassigned; no policy/readiness/benchmark claim.

## F4-E1-T7 selected implementation

In progress after completed combat stage ST2. Scoped upstream/source review is
complete; current pinned master still omits the early winning attack mapping.
Add real public chooseAttack regressions for empty/nonempty starting mappings
and actual refinement applying the chosen original-card/defender map, all with
recording disabled. First reproduce against the unchanged native picker, then
copy the candidate mapping on that one early return just as the ordinary return
already does. Reuse native target/winning-spell and attack suites for regression;
keep win confirmation, rollout count, budgets, RNG and policy rules unchanged.
Commit this native result fix separately; then resume worker ST3.

## F4-E1-T7 correction completion and review

The native early winning return retains candidate.attackers, matching ordinary
result transport. Three new real regressions failed before and pass after: empty/
nonempty picker input returns exact original-card/defender mapping without
mutating combat, and actual native refinement applies its winning attack with
recording disabled. **32 selected Java cases pass**, including existing native
attack/target/winning-spell and combat-stage/continuation checks.
[Validation](../assessments/F4-E1-T7/validation.json) and
[scoped supersession review](../assessments/F4-E1-T7/supersession-review.json)
pin sources, logs and limits. The policy algorithm, win confirmation, RNG,
samples, budgets and legality/fallback computations are unchanged; native
behavior is corrected because its selected mapping now reaches its caller.

F4-E1-T7 is **Complete (scoped)**. PR-008 remains a potential submission, not
a published PR. Corrected/unfixed baseline source identities must remain distinct.
No current correction defect remains unassigned. Resume selected
**F3-E2-T4-ST3** primitive worker evidence next, then ST4 actual artifacts/T5.

## F3-E2-T4-ST3 selected implementation acceptance

Keep an engine-thread enrollment builder separate from the primitive-only sink
and slots. Only the builder may temporarily borrow the existing frame/permit;
slots cannot reach it. Lazily allocate the sink after the first atomic five-unit
reservation from both the existing game share and question allowance. At most
64 actual submission-order slots; no new ticket/budget/refund. A failed five-unit
reservation does not discard capacity still usable by smaller graph reads.
The recorder may retain one primitive sink solely to close it on retirement.

The actual withDeadline wrapper records start and final RETURNED/EXPIRED/THREW
outside Combat locks, preserving original integer return, arm/disarm/exception
and interrupt behavior. Unenrolled tasks receive no slot/sink/frame reference.
After existing invokeAll, combatClosed fence and shutdown, freeze primitive
slots and close them before cancellation reads; inspect at most the enrolled
returned-list prefix with isCancelled, outside the primitive monitor. No get,
new wait, join, executor, task, RNG or mutation fence. Builder references release
after freeze/retirement and no Future/task is retained by recorder/sink/slot.

Interrupted invokeAll has no returned list: cancellation is null, waitInterrupted
true and coverage PREFIX/INTERRUPTED, even if every observed slot is terminal.
For native invocation failure with no returned list and no caught interrupt,
close the sink and omit optional receipt rather than invent cancellation or an
in-flight reason; native ERROR remains unchanged. An unexpected cancellation
getter failure closes/omits the receipt and becomes visible observation health.
Zero enrolled slots omit WORKERS and retain unknown worker coverage. Prefix
reason BUDGET_EXHAUSTED covers either question or game allowance; exact native
task count comes from the already-built task list. Fixed/prepaid receipts and
terminals can publish under interrupt while optional graph reads remain blocked.

Tests must exercise actual deadline wrapper zero-versus-expiry/throw/interrupt
behavior, enrollment/shared bounds, late/retired slots, cancellation overlap,
interrupted/null-list freeze, source health, primitive-only reachability and
actual forced-attack integration. Full/filtered actual artifacts remain ST4.

## F3-E2-T4-ST3 worker completion and review

Native forced-attack submission now enrolls the first affordable 64-slot prefix,
charging five existing shared/question units atomically per slot. A distinct
engine-stack builder may borrow the frame; worker slots reach only primitive
sink state. The actual withDeadline wrapper records returned/expired/threw
outcomes outside Combat locks, preserving native return/exception/interrupt and
deadline restoration. Existing invokeAll, combatClosed fence and shutdown order
are unchanged. Primitive state freezes/closes after that fence; only enrolled
returned futures' isCancelled values are read, outside the primitive lock.

**294 broad Java cases pass**. The final worker unit was independently compiled/
run **19/19**, adding one sampling boundary for **295 unique cases**.
[Receipt](../assessments/F3-E2-T4/worker-validation.json) pins exact final sources
and both logs. Tests exercise real wrapper return-zero versus expiry/errors,
cancellation overlap, interrupted real invokeAll with null cancellation, native
terminal under interrupt, five-unit/global/question boundaries, no unenrolled
future reads, no Future.get, source health, retirement/late updates, primitive
reachability and actual native forced-attack integration. No new test is a
coverage-only mirror of the implementation.

Review fixed overlapping enrollment replacing the sole retirement sink, partial
chunk reservations wasting usable work, and unnecessary player traversal for
receipt counters. Sampling/off/unowned paths keep no sink or new ticket/work.
Unknown native invoke results omit the optional receipt; observer getter failure
is visible health. Native worker return/cancellation does not certify strategic
quality or that every engine mutation finished. No current ST3 defect remains
unassigned. Next **ST4** validates clean-source actual full/filtered artifacts
and closes T4's scoped gate; order/damage stays T5, final combat manifest T6.


## F3-E2-T4-ST4 actual validation and task completion

T4 is **Complete (scoped)**. Clean producer `db9c2f4875c` ran one native
Constructed green/red game, seed 12111, heuristic AI, normal completion.
[Receipt](../assessments/F3-E2-T4/actual-artifact-validation.json) and
[actual examples](../assessments/F3-E2-T4/actual-examples.json) preserve hashes,
counts, source accounting and full/filtered validation. All 18 declaration roots
have actual committed closes; 126 evidence records reconcile with source and
collector, and 13 worker batches contain 34 returned workers. There are no
missing publications or observer failures. Data/choices/examples/validation
bytes agree across full and filtered exports. The pre-V2 reader refuses the
capability before artifact publication; unchanged consumer source hashes still
match the historical 33-stream/230-file compatibility receipt.

Two diagnostic roots truthfully have QUESTION_LIMIT stage snapshots under the
unchanged 512-unit allowance; neither loses its known actual close. This is a
bounded-capture limitation, not a reason to expand the budget. Rare expiry,
interruption, cancellation, failure and changed-search cases are covered by
actual-unit fixtures, not claimed in this heuristic game. After removing only
new observation rows and eventIndex, all fields and relative order of 661 native
engine events equal the earlier producer's same-case recording, including
shuffles before GAME_STARTED. This is one observed case, not a general seeded
determinism, CPU or strength result. No training readiness/model input is added.

Review found no unassigned T4 defect. Actual order/insertion/damage callers and
application remain **F3-E2-T5**, selected next; final combat branch manifest and
exit review remain **F3-E2-T6**. Broader model eligibility stays F2-E1-T4.

## F3-E2-T5 selected decomposition and acceptance

Selected under F3 → F3-E2, after completed T3/T4; delivers diagnostic choices
and their actual consumption, not a combat policy/input/action contract.

- **F3-E2-T5-ST1 — Complete (scoped):** original-controller finite-family admission,
  bounded pre-mutation order/insertion/damage request snapshots and return-aware
  sequence/null/map/defer capture. Add contextual exact-native wrappers sharing
  the existing helpers; unknown subclasses call their original virtual once.
  Validate actual units for received aliases, mutations/return identity,
  null/empty/null-key/negative/unencodable amounts, prefixes and charged iterator
  boundaries, sampling/off/copy/delegated/replacement bypass, exception identity
  and retirement. No actual Combat caller migration in this increment.
- **F3-E2-T5-ST2 — Complete (scoped):** migrate actual Combat order/insertion/damage
  questions, preserving bypasses and internal helper calls; capture exact
  request Application/Close through the collector. Validate legacy/direct paths,
  actual stored order/map and defer/requeue, first/normal step, source failures,
  request identity, and original engine behavior. No new retry grouping inferred.
- **F3-E2-T5-ST3 — Complete (scoped):** clean-source actual full/filtered artifacts plus
  focused rare-path fixtures, strict consumer/old-reader checks, gap/exit review.
  Final broader branch manifest remains T6.

Use the existing six-family V2 wire and fixed 512-unit/128-item bounds. A native
map entry whose Integer amount is null cannot be encoded as int32: represent
that capture conservatively as UNSUPPORTED (a retained prefix may precede it),
never fabricate zero or replace the native map/its later native behavior. This
is a projection limit within the existing result algebra, not a schema change.
Scalar binding failure refuses the whole projection; partial list coverage is
explicit. No late traversal, list size/copy/sort to establish completeness,
new registry, admission budget, legal mask, model permission or training readiness.


ST1 pre-commit review clarified that Combat ordering helpers also serve late
combat effects (including insertion after damage starts). Own-control ordering
therefore accepts actual combat phases, not only DECLARE_BLOCKERS; noncombat
phases still refuse capture. Damage keeps the exact caller step/phase gate.
This follows the existing actual-Combat question scope, with no effect-resolution
allocation or delegated-control expansion. Verify late ordering explicitly.


## F3-E2-T5-ST1 capture completion and review

The finite-family recorder now captures actual received ordering/insertion and
damage arguments, before mutation, and freezes the actual returned sequence/
null/map/defer value before returning the original object. It reuses the native
methods, shared admission/work state, one pending original-controller frame and
source-free V2 shapes. Collection traversal charges before iterator creation,
probe, advance, binding and append; no size scan/copy/sort proves completeness.
Unencodable null Integer amounts become an explicit unsupported prefix, while
native invalid representable amounts remain unchanged. No Combat caller changed.

[Receipt](../assessments/F3-E2-T5/capture-validation.json): **367 Java cases
pass** (11 engine, 356 desktop), including 36 new actual module/unit cases.
Fixtures exercise native helpers, sentinels/invalid returns, exact dispatch and
exception/return identity, capture failure health, prefix/budget/sampling/closure
and unsupported metadata, late insertion and first-strike/blocker roles.
Review fixed fixture prerequisites rather than changing native allocation, and
clarified late-combat ordering scope. Existing declaration/stage/worker/engine
regressions pass. No current ST1 defect remains unassigned. Actual Combat caller
migration/application/close is **ST2**, selected next; actual artifacts remain
ST3, broader combat manifest T6, and model-facing permission remains F2-E1-T4.


## F3-E2-T5-ST2 engine application completion and review

Actual Combat full orders, insertion and attacker/blocker damage questions now
supply exact typed requests. Local request/close flags cover native consumption;
no new persistent engine registry exists. Existing direct/small/nonlegacy paths
and plain allocation helper/effect calls stay as before. Application follows
actual order storage, complete map consumption or attacker removal/requeue;
first/normal and attacker/blocker roles are explicit. Native failure closes ERROR
without replacing the throwable; consuming a close before publication prevents
an observer Error from fabricating a second close. The collector accepts the
finite request family and writes detached evidence without recursive EventBus.

[Receipt](../assessments/F3-E2-T5/application-validation.json): **386 Java cases
pass** (11 engine, 375 desktop). Actual engine fixtures cover bypasses, insertion,
multiple-attacker ownership, first/normal map application, defer/requeue, invalid
null ordering/map consumption, native error identity and close failures. The
native-AI collector fixture has nine roots across all three order kinds and
damage, each with application/close; full/filtered choices agree and all 18
engine evidence receipts reconcile. Source units reject equal-but-distinct
requests, incompatible/duplicate or pre-return application and preserve return
identity without new graph reads.

Review reproduced and repaired the unknown-result cleanup gap: a prepared native
frame with no published start could remain on a DEFERRED close. The red unit
passed 40/41 before the repair; the final run passes it and releases all borrowed
references without publishing an orphan. Synthetic null-order/blocker-null-map
fixtures preserve native failures; they are not an established native AI defect
or a new upstream PR candidate. No current ST2 defect remains unassigned.

Selected next **ST3** actual clean-source exports/compatibility. Final combat
manifest, censored cutoffs and explicitly unsupported nested/delegated/copy/effect
branches remain T6; existing reentrancy refuses a second frame and never replaces
an active native owner. That is an explicit diagnostic limitation to report,
not authority for another registry or implicit child joins. Model scope remains F2.


## F3-E2-T5-ST3 actual artifacts and task completion

T5 is **Complete (scoped)**. Clean producer `ff2db0ee596` ran the same seeded
native green/red game, normal completion: 32 combat roots (18 declarations,
14 allocations), 154 reconciled evidence records, zero missing closes or source
failures. Its two fixed-question stage prefixes remain explicit. All original
661 engine-event fields/order equal T4's same-case trace after eventIndex
projection. This observed equality does not establish general determinism.

A separate [controlled native fixture](../assessments/F3-E2-T5/NativeCombatArtifact.java)
produces nine roots: full blocker/attacker order, late insertion and six actual
allocations across both sides and first/normal steps. All have native terminals
and observed applied closes. The harness deliberately ends at that diagnostic
cutoff, invokes the existing administrative draw finalizer and game-finished
event, and records TIMEOUT, without a wall-clock expiry or winner claim. All nine
rows stay censored. Initial attempts correctly refused missing fixture deck names
and missing administrative completion; the final fixture supplies truthful
metadata/events rather than relaxing validation. Production finishNormal already
aggregates TIMEOUT correctly; no reporting fix was necessary.

[Receipt](../assessments/F3-E2-T5/actual-artifact-validation.json) and
[actual examples](../assessments/F3-E2-T5/actual-examples.json) pin producer,
commands, source, archives and hashes. Full/filtered data/choices/examples/
validation bytes agree within each case. Both old-reader refusals happen before
artifacts; unchanged consumer sources retain the historical 33-stream/230-file
byte receipt. **515 Python tests pass**; preceding 386 Java cases remain the
runtime evidence. These are one normal game and one diagnostic fixture in two
representations each, not four games, a strength result or CPU benchmark.

Review found no unassigned current T5 defect. Final broader combat manifest,
unsupported/reentrant branches, Commander and cutoff/lifetime exit review remain
**F3-E2-T6**, selected next. No combat training eligibility or model authority.

## F3-E2-T6 selected decomposition and acceptance

Selected under F3 → F3-E2 after complete T3/T4/T5, to close the initial combat
**diagnostic** epic against its declared branch/resource/lifetime contract.

- **F3-E2-T6-ST1 — Complete (scoped):** reconcile a source/test/artifact manifest for
  each six-family branch and shared ownership/bounds/error/retirement seam.
  State actual coverage, refused paths, partial/unknown evidence and owned gaps;
  repair any current/prior-scope defect before progressing. This is an audit,
  not another capability or model projection. Source hashes and actual test
  method/receipt links must support conclusions.
- **F3-E2-T6-ST2 — Complete (scoped):** clean-source regular Commander Doctor Who/Ur-Dragon
  diagnostic smoke, one seed, full/filtered, existing heuristic baseline and a
  bounded game timeout. Preserve deck files and recording settings. Validate
  actual status/accounting/closures and refusal/eligibility behavior without a
  strength claim; combine existing Constructed/controlled/rare-unit evidence,
  not an invented large campaign. No Planechase, learned pilot or benchmark arm.
- **F3-E2-T6-ST3 — Complete (scoped):** resolve manifested current-scope gaps, publish final
  combat scoped exit/limitations, reconcile hierarchy/docs, and select/decompose
  F3-E3-T2 next. Broader reactive/mulligan children remain their named tasks.

Initial unknowns include actual Commander shape/termination, coverage of rare
native branches outside focused fixtures and explicitly unsupported nested
questions/delegated control/copies/plain effect reuse. They cannot be promoted
into legal masks, absence-of-choice, learning rows or performance conclusions.


## F3-E2-T6-ST1 manifest audit completion and review

The [initial combat manifest](Combat-Diagnostic-Completion-Manifest.md) reconciles
all six actual boundaries, native stages/engine continuations, source-free sums,
current/unsupported perspectives, exact identity, bounds and retirement, worker
primitive ownership, failure visibility, original events and reader/export
compatibility. [Source receipt](../assessments/F3-E2-T6/manifest-review.json) pins
reviewed production and meaningful actual-unit fixtures. Existing scoped receipts
remain evidence; no new runtime test or CPU/strength result is claimed here.
No unassigned current-scope defect was established. Wider model permissions,
quality/campaign claims and reactive/mulligan runtime retain their named owners.
Selected next **ST2** is the bounded actual regular Commander smoke; ST3 then
reconciles final exit, including any new current-scope gaps revealed by that run.


## F3-E2-T6-ST2 Commander completion and review

Clean producer `20056acc1d5` ran one regular two-player Commander game, seed 12112,
Doctor Who versus Ur-Dragon, heuristic AI and 90-second cap; it completed normally.
Deck files/hashes are unchanged. Source/command review confirms ordinary Commander
registration/rules rather than Planechase; the Doctor deck's stored planes do not
activate that variant. [Receipt](../assessments/F3-E2-T6/commander-validation.json)
and [bounded example](../assessments/F3-E2-T6/commander-bounded-example.json) retain
actual evidence. Ten attack roots have 80 reconciled evidence records and actual
committed closes, zero source failures/missing publications, and no censored roots.
One result and two stage evidence groups hit QUESTION_LIMIT; completeness remains
explicit and trainingReady remains false. Full/filtered data agree and both old
readers refuse before publication. **58 health/sink/run-status Java cases pass**
in a separate focused selection; do not add overlapping cases to the earlier
386 as a new unique total.

No block/damage callbacks entered in this game. Their absence is not actual
Commander coverage of those branches; the manifest retains the other actual
engine/controller fixtures and shared-source audit. Five legacy adapter entries
are known UNCLASSIFIED/UNSUPPORTED omissions before source visibility, as required
by existing F2-E5-T2. They are not combat omissions or observer failures; revealing
hidden boundary names to classify them would violate that contract. No new
current-scope defect was established. This is one diagnostic game, not a policy,
CPU, fairness or win-rate conclusion. Final **ST3** reconciles scoped combat exit.


## F3-E2-T6-ST3 and initial combat epic exit

T6 and F3-E2 are **Complete (scoped), initial COMBAT_DIAGNOSTICS_V1**.
The [final manifest](Combat-Diagnostic-Completion-Manifest.md) reconciles six
native families, actual stages/consumption, fixed admission/work/evidence/worker
bounds, exact identity/retirement, source and subscriber/sink failures, separate
receipts, historical/strict consumer behavior and actual Constructed/Commander/
controlled-cutoff artifacts. No current-scope defect remains unassigned.
Completion retains all documented unexercised/unsupported/partial branches;
it grants no model projection, comprehensive legal mask or benchmark/policy
claim. F2-E1-T4, F4 and F5 retain those outcomes. Source/test/artifact review is
sufficient for this documentation exit; no coverage-only test was created.

Selected next **F3-E3-T2**: read/reconcile its current source and completed
reactive ingress/candidate/lifecycle contracts, define the bounded contextual
request/default/native/caller increment and behavior tests before editing. No
reactive capability/header or recorder activation until paired T3 acceptance.
Then follow T4 actual evidence and T5 manifest, and the named mulligan runtime
items. Existing user authorization removes routine review pauses, not the need
for concrete scope, meaningful tests and per-item gap/commit review.

## F3-E3-T2 selected implementation acceptance

Owner F3 → F3-E3, after complete reactive ingress/candidate/lifecycle designs and
initial combat exit. Deliver one bounded additive ingress increment, without
reactive recording/header/ledger or policy activation:

- Engine-owned pure PriorityDecisionRequest in the phase package, with fixed
  ENGINE_PRIORITY origin and received Game/PhaseHandler/chooser/turn/phase refs.
  Constructor performs no getters, validation, iteration or copies; each actual
  mainLoopStep callback gets a fresh identity at its original call point.
- Base contextual controller entry calls the original virtual once; unknown AI
  subclasses preserve that fallback. Exact native AI forwards the carrier to
  one shared native AiController implementation; old plain entries keep behavior.
  No ambient context, global registry, extra decision record, deadline or RNG.
- Preserve state checks → priority event → stash → selection → original execution
  and repeat/rollback/priority behavior. Null and empty/nonempty lists retain exact
  object/element semantics; native RuntimeException/Error retain identity.
- Meaningful real PhaseHandler/base/custom/native units cover actor versus turn,
  repeated questions, mutations, list sentinels/members, original event/stash and
  no-priority/game-over bypasses. Mismatched/null/foreign/copy metadata remains an
  inert carrier for now; later T3 validates scope before optional capture.
- Recheck existing own-main selection/action behavior with focused native/action
  units. Source receipt and post-change gap review precede the separate commit.
  Paired reactive producer/consumer/action support is T3; source evidence T4,
  manifest T5, broader planning lineage the separate later T6 design.


## F3-E3-T2 ingress completion and review

The engine-owned PriorityDecisionRequest is pure borrowed synchronous metadata.
Actual mainLoopStep passes a fresh request after its original priority event and
stash. Base/custom controller dispatch and unknown AI/controller-brain subclasses
call the original virtual once. Exact native entry shares the original selector
body, preserving abandonment/capture/deadline/publish/finally order; the request
is inert until paired reactive recording is implemented. No request registry,
ThreadLocal, family header, ledger, policy or input permission was activated.

[Receipt](../assessments/F3-E3-T2/ingress-validation.json): **128 broad Java cases
pass** (11 engine, 117 desktop). The final ingress unit independently passes
28/28, adding one real native premain-wait case for **129 unique cases**. Tests
run actual PhaseHandler event/stash/callback/returned-list iteration, repeated
fresh identities, current chooser versus turn, empty/null/multiple lists,
exceptions, native 999/no-priority/game-over boundaries, original controller and
brain subclass dispatch, native land/main-phase V1 recording and copied/foreign/
mismatched/plain metadata. The native wait returns null without a reactive record.
Review corrected fixture-only final-method/AI-role assumptions and added the
unknown brain fallback. Existing publication/action/execution/output behavior
passes. No current T2 defect remains unassigned.

Selected next **F3-E3-T3** must be decomposed before implementation: strict V2
reader/ledger/artifacts first, narrow existing action preparation input, bounded
native parent/lifetime and paired collector/header activation, then actual
compatibility/closure review. Preserve every V1 path/byte shape. Exact versions
must be reconciled with now-deployed combat container/accounting V2; source-point
candidate/stage/worker and planning-child integration remain T4. No model inputs,
learner, campaign or broader planning-child lineage is authorized by this seam.

## F3-E3-T3 selected decomposition and current version reconciliation

Owner F3 → F3-E3. T2 is complete; use the completed reactive ingress/candidate/
lifecycle contract and initial diagnostic permission only. The deployed producer
currently declares choice container 2, combat capability 1 and observation
accounting 2; decisionEventSchemaVersion is 1. Paired reactive activation will
add decisionEventSchemaVersion=2, reactivePrioritySchemaVersion=1 and separate
priorityObservationAccountingSchemaVersion=1. Existing header/row versions stay
unchanged for legacy-only sources. The strict reader must also permit the designed
reactive-only choice-2/accounting-1 combination without claiming combat support.

- **F3-E3-T3-ST1 — Complete (scoped):** strict reactive V2 parent/projection/native-return/
  stage/worker/action-link validation, separate root-ledger validation/reporting,
  mixed decision dataset/manifest migration and legacy-only example handling.
  Preserve legacy validation/rows/bytes. Validate actual parser/export modules
  for null/empty/prefix/nonempty returns, unknown data, mismatched aliases and
  native/inner outcomes, real action association, accounting/saturation/cutoffs,
  malformed mixed inputs/transaction refusal, old-reader refusal and historical
  compatibility. Producer/header remain unactivated in this increment.
- **F3-E3-T3-ST2 — Complete (scoped):** narrow immutable prepared-action input to the existing
  tracker, bounded actual alias list and explicit empty target provenance for
  reactive actions; preserve generation/prepare/claim/commit/rollback/retirement,
  exact immediate-original mappings and legacy preparation. Test actual tracker/
  execution behavior, including synchronous observers and unstarted-only rollback.
- **F3-E3-T3-ST3 — Selected next:** bounded original native reactive capture/frame,
  pre-mutation entry, exact null/non-null/exception/outer-expiry publication and
  all-or-none aliases; separate root ledger and collector/run closure/receipts.
  Activate paired headers only after reader and action support pass. Reuse the
  shared admission/game budget and fixed reactive limits; no model view. Before
  T4 probes, unsupported candidate/stage/worker capture remains explicitly
  unavailable and unobserved null causes UNKNOWN, never fabricated empty work.
- **F3-E3-T3-ST4 — Planned:** actual clean-source full/filtered/legacy compatibility
  and publication/lifetime/rollback review, repair current/prior defects, assign
  remaining source-point/candidate/worker/planning-child work to T4 and final
  broader manifest to T5. No policy, learner, benchmark or wider lineage authority.

Each increment gets its own reviewable commit. Planning/execution children keep
current semantics until the scoped T4 integration; no retained recorder callback,
ambient request, extra deadline/wait/RNG, partial alias registration or implicit
visibility permission may be introduced to complete this item.


## F3-E3-T3-ST1 strict consumer completion and review

The strict reader now accepts only the declared reactive V2 parent, independent
native/inner outcomes, bounded diagnostic projections, full-or-unavailable action
aliases and separate root ledger. Mixed dataset/manifest rows are versioned;
legacy validation/rows/examples stay intact, reactive examples are excluded and
outcome eligibility/label always refused. Reactive-only choice container 2 may
use standalone accounting V1; combined combat retains its own accounting V2.
No native producer/header or reactive recording is activated by this increment.

[Receipt](../assessments/F3-E3-T3/consumer-validation.json): **530 Python tests
pass**, including 15 new actual parser/export units. They verify null versus
empty/partial/unknown, native timeout versus inner failures, binding/alias/Unicode/
cap/type errors, actual execution and explicit unknown targets, root receipts/
saturation/cutoffs, no-start cancellation, mixed legacy/capabilities and atomic
late-input refusal. Full/filtered parent/action/data/receipt comparisons agree.
**37 prior inputs produce 258 byte-identical artifacts** against `ef3ecf67be2`
(33 historical plus four actual combat/Commander inputs). Previous readers refuse
new null/linked/combat-combined fixture headers before artifacts.

Review reproduced a bare reactive parent ID being accepted as unsupported planning
lineage (12/13 red cases passed); the repaired consumer now requires an actual
started action and no invented candidate/assessment linkage. Complete alias fields
also reject bool-as-int identity equality independently. Unknown target origins
remain unknown rather than borrowing legacy pools. No current ST1 defect remains
unassigned. New-family fixtures are synthetic protocol evidence, not actual
reactive game output. Selected next **ST2** is the narrow existing tracker input;
ST3 owns paired native/collector activation, T4 actual source/worker/planning-child
integration and T5 the broader manifest. General learning permissions stay with F2.

## F3-E3-T3-ST2 selected adapter acceptance

Add a package-private immutable prepared-action input, built by a bounded
coordinator-only builder from already captured primitive identity/kind fields and
actual alias instances. It generates parent:index action IDs, holds at most 64
bindings and explicit fresh empty target provenance per binding, and refuses the
whole input on invalid/null/over-cap enrollment. It accepts no native return list,
recorder, callback/provider, Game, task or Future argument. Source capture owns
its existing budget and lifetime; builder/adapter adds no engine identity/target/
view getters to recover missing fields.

A narrow overload on the existing tracker consumes this input into its existing
PreparedSelection/Registration protocol. Preserve legacy prepareSelected exactly,
original scope generation and lock order, commit-before-publication, immediate-
original alias matching, started-only ownership, unstarted-only rollback and
retirement. Tests must use the actual tracker and native execution/stack/target
behavior, plus bounded builder immutability/refusal, mutable native-list isolation,
stale/competing prepare/commit, synchronous observer start and mixed V1/new-input
supersession. No reactive recorder/header activation in this increment; ST3 owns
all-or-none publication and unavailable-link fallback when preparation is refused.

## F1-E1-T2-ST1 prioritized publication-Error repair

During selected F3-E3-T3-ST2 adapter review, the existing V1 publisher was found
to roll back unstarted registrations only for RuntimeException. Its publication
contract also requires cleanup when an emitter Error escapes. Prioritize this
bounded follow-up under completed F1 → F1-E1 → F1-E1-T2, before continuing ST2.
Reproduce with the actual publisher/tracker, both wholly unstarted and a batch
whose first action was synchronously started. Preserve exact original Error
identity/propagation and started ownership, remove only the failed batch's
unstarted aliases, and leave normal/RuntimeException publication unchanged.
This is observational lifecycle repair, not a native policy or schema change.


F1-E1-T2-ST1 is **Complete (scoped)**. The actual publisher regression reproduced
both retained-alias cases (25/27 passed before repair). A minimal Error cleanup
branch now removes only unstarted registrations and rethrows the exact Error;
started ownership remains. [Receipt](../assessments/F1-E1-T2/emitter-error-validation.json)
records 27 fixed publication plus 93 relevant selection/action/output cases.
The same 133-case run includes 13 pending adapter cases, deliberately excluded
from this repair's 120-case total and separate commit. No native policy/schema
changes or upstream gameplay defect is claimed. Resume selected F3-E3-T3-ST2.


## F3-E3-T3-ST2 bounded tracker input completion and review

AiPreparedActions is a coordinator-built, immutable bounded metadata/alias input;
it accepts no native return list or recorder/provider. At most 64 bindings have
fixed captured long identities/kinds, generated parent:index IDs and private
fresh empty provenance. Invalid/null/over-cap enrollment refuses the whole batch;
finish/refusal releases builder refs. The existing tracker's narrow overload
builds its ordinary attempts without extra engine getters, then uses unchanged
scope generation/commit/rollback/retirement and immediate-original matching.
Legacy preparation remains unchanged. No new tracker or runtime activation.

[Receipt](../assessments/F3-E3-T3/prepared-actions-validation.json): **133 selected
Java cases pass**, including 13 adapter cases. The latest adapter class separately
passes 13/13 with an additional assertion that an externally seeded provenance
snapshot cannot contaminate an input/attempt; this is the same 133 unique cases.
Actual native spell execution stacks/resolves with the prepared identity and
unknown target origins. Other tests verify immutable/capped whole-batch refusal,
no prepare-time getters, long metadata, native-list mutation isolation, stale and
competing generations, empty claims, synchronous started ownership/rollback,
sibling-grant/copy refusal and shared legacy/new-input supersession.

Review fixed the prior publication-Error defect first in separate F1-E1-T2-ST1
commit `35fe80f60ab`, then resumed this increment. Private empty provenance is
snapshotted for each prepared attempt; no recorder callback/root frame is retained
by the new API. No current ST2 defect remains unassigned. The 64 bound is not
proof of native completeness or permission to register a prefix. Selected next
**ST3** owns bounded source capture/lifetime, all-or-none refused-link fallback,
root/collector closure and paired headers; source-point/worker/planning-child
integration remains T4, actual broad manifest T5. No model permission is added.


## F3-E3-T3-ST3 selected implementation increments

ST3 is **In progress**. Complete separately reviewed increments under this same
subtask: (1) disabled fixed-size reactive source/root ledger, (2) bounded borrowed capture
foundations, (3) original native callback/frame/all-or-none publication lifetime,
(4) collector/run closure and paired capability activation. No header or native
reactive recording activates before all three sides are ready. ST4 still owns
actual full/filtered artifacts and the scoped exit review; T4 owns native
candidate/stage/worker probes and planning-child suppression.

The first increment must distinguish eligible entry, native callback outcome,
prepared parent, publication attempt/return and actual collector receipt. It must
partition omissions exactly once, saturate longs visibly, freeze detached
snapshots, reject updates after close and expose in-flight/replaced/unaccounted
scopes without retaining Game/controller/request/parent history. Actual unit tests
exercise these lifecycle/aggregation/cutoff behaviors and independent receipt
failure cases. Capture foundations must share the existing State admission/work,
charge optional getters/containers, refuse partial aliases, and release borrowed
references on retirement. They remain inactive until the native/collector increment.


## F3-E3-T3-ST3 root-ledger increment review

The inactive fixed-size reactive ledger is delivered. Its source scope partitions
prepared versus unsupported/closed/failure omissions once, keeps native outcome,
publication return and actual collector receipt independent, and freezes late
updates at closure. Detached snapshots aggregate without engine reads; open,
in-flight and explicitly replaced scopes remain incomplete; counters saturate
with a visible flag. [Validation receipt](../assessments/F3-E3-T3/root-ledger-validation.json):
88 selected Java cases pass, including 11 new ledger lifecycle/aggregation units.
No current ledger defect remains after review. Native/collector/header activation
is still absent. ST3's bounded capture foundation is next, followed by native
publication and paired collector activation; ST4/T4 retain their artifact/probe
gates. This increment does not close ST3 or expand model permissions.


## F3-E3-T3-ST3 capture-foundation increment review

The inactive bounded borrowed capture is delivered with strict original ingress/
authority checks, immutable entry facts, one shared State ticket/share, charged
512-unit question work and bounded native iteration. It keeps null, observed
empty, full ordered, unknown first member and partial prefixes distinct; partial
returns refuse all aliases. Retirement/control/interrupt/other-thread fences stop
optional getters and retirement clears all borrowed engine/State references.
Unexpected getter expiry is an observation-health failure, not native AI_TIMEOUT.

[Receipt](../assessments/F3-E3-T3/capture-validation.json): 112 selected Java cases
pass; the final 42 capture cases recompile/run actual final source and add three
invalid-first-member checks, for **115 unique cases**. Native stack, land/spell/
ability binding, long identity, an infinite native list, shared budget/sampling
and retirement/ownership behavior are exercised. No current capture defect
remains after review. Native callback/frame/all-or-none publication and paired
collector activation remain ST3; source probes/planning-child suppression remain
T4. Next within ST3 is the independently testable inactive parent-publication
coordinator, then its native lifetime and collector/run integration.


## F3-E3-T3-ST3 parent-publication increment review

The inactive V2 publication coordinator freezes native return/status and bounded
metadata, closes selection capture, claims publication separately, and uses the
existing tracker generation/prepare/commit/rollback protocol. Failed full
registration emits an already detached unavailable-link parent; partial captures
never enroll aliases. Null/empty/error/prefix remain distinct, missing causes and
source probes stay unknown/unavailable, and no model observation is created.

[Receipt](../assessments/F3-E3-T3/publication-validation.json): 137 selected Java
cases pass; final 17 actual coordinator units add a sampled-parent test and
reference-release assertions, for **138 unique cases**. Real synchronous spell
execution/resolution and unknown target provenance, runtime/fatal observers,
registration failure/refusal, stale generation, close during getter and duplicate/
reentrant/foreign-thread publication are tested. An initial assertion about
started-only references was a fixture error and is not a production regression.
Review leaves no current coordinator defect unassigned.

**ST3 remains In progress.** Next integrate the original native callback lifetime
(including early legacy-capture expiry, native/error identity, single active
original-owner frame and retirement), with setup disabled by default until paired
collector/run integration activates the new capabilities. Keep original arm/
disarm/session boundaries and native event ordering. Actual source probes and
planning-child suppression stay T4; actual artifacts stay ST4.


## F3-E3-T3-ST3 prioritized exact-brain capture repair

Native integration review reproduced a prior capture-foundation ownership gap:
replacing the AiController behind the same PlayerControllerAi still allowed
optional reads. The capture now binds that exact brain identity and clears it
on retirement. [Receipt](../assessments/F3-E3-T3/brain-ownership-validation.json):
the BRAIN lifetime fence fails against the previous compiled capture; a separate
source integration case also failed against the then-uncommitted native hook.
Both pass with **168 selected Java cases**, including 43 capture units. This
repair is committed separately before completing native integration. The native
frame's own active-source brain gate and publication-timing review remain with
the following ST3 increment; no collector/header activation is implied.


## F3-E3-T3-ST3 native-lifetime increment review

Explicitly configured native reactive lifetime is delivered; trace/CLI setup and
headers remain inactive. The original session preserves abandonment, original
legacy capture, begin/arm, native callback/publication and disarm/end ordering.
One original-owner/brain frame borrows entry before selector mutation. Eligible
unsupported calls still execute once and retain their actual virtual return/
exception. Normal null/list, early/armed expiry and native RuntimeException/Error
remain distinct; observation failures use health, preserve native throwable
identity, and cannot emit a second native-error parent after a completed return.

[Receipt](../assessments/F3-E3-T3/native-validation.json): **168 selected Java cases
pass**, and the final **30 native units** add an actual nested callback after that
run, for **169 unique cases**. Native spell selection/execution, unchanged V1
land selection, both subclass dispatches, unsupported scope accounting, exact
identity, early expiry, optional expiry, fatal publication, nested generations
and blocked-policy/blocked-entry closure are exercised. Cutoff release is checked
before unblocking the borrowed getter; worker-thread native timer cleanup is
asserted on that thread.

Review repaired exact-brain capture ownership first in separate `d65dcbadcd9`. It
also reproduced native RuntimeException/Error publication occurring after timer
cleanup (70/72 red cases passed); publication now occurs at the original armed
terminal point. Assertions inspect captured timing outside subscriber callbacks,
so suppression of a secondary observation error cannot hide a failed assertion.
Final source/units pass; no current native defect remains unassigned.

**ST3 remains In progress. Selected next is collector/run pairing:** bounded
original ledgers and independent actual-written-parent receipt, normal/control/
observer cutoff, closed-snapshot run aggregation, V2/reactive/root capability
headers and real collector/run tests. Activate the new producer only with those
sides ready. ST4 owns actual full/filtered artifacts/reader compatibility; T4
owns candidate/stage/worker probes and planning-child suppression, then T5 exit.


## F3-E3-T4-ST1 prerequisite selected before paired activation

Paired ST3 collector/run code and five new actual-module cases pass within 111
selected Java cases; all 530 Python cases pass. Review identified an activation
dependency: without primitive suppression, reactive original/evaluation-worker
planning callbacks may fall through the legacy standalone recorder as RULES_STATE.
The lifecycle/candidate contracts explicitly prohibit that initial-family claim.

Select **F3-E3-T4-ST1 — primitive planning-child suppression** now, before shipping
ST3 paired activation. It depends on the completed inactive native lifetime, not
the remaining activated collector. T4's later source/candidate/stage/worker-receipt
probes still depend on completed T3 and remain separate work. This repairs the
implementation ordering; no broader planning-child authority is selected.

Deliver a coordinator/finally and actual evaluation-worker/finally primitive
marker, with no Game/request/ID/recorder/provider on the marker or new worker
capture. AiChoiceRecorder must count entered/omittedUnsupported and call the
original callback once, with no optional ability/options/input/selection getters
or new child parent. Restore nesting, native RuntimeException/Error identity,
ordinary execution/resolution and legacy main-phase recording. Preserve native
arm/get/cancel/join/stop/deadline/RNG behavior exactly. Tests must exercise real
choice callbacks, actual native main/evaluation-worker paths, exceptions/nesting/
cleanup and unchanged unmarked capture, not just the flag accessor. Commit and
review this prerequisite separately, then resume ST3 collector/run activation.

The current ST3 collector review also repaired failed-finalization root receipt
loss: closed source/receipt snapshots are merged even when a subscriber/finish
failure is raised, keeping actual-written-parent counts honest while retaining
the primary failure and incomplete scope. Standalone accounting semantics stay
unchanged; actual artifact validation remains ST4.


## F3-E3-T4-ST1 completion and review

The primitive suppression prerequisite is **Complete (scoped)**. Supported reactive
native planning and its actual evaluation worker carry only a boolean restriction;
finally restores nesting/removes it before publication or later execution. The
standalone recorder counts unsupported planning callbacks and their actual outcome
once without ability/options/input/selection projection or a guessed parent.

[Receipt](../assessments/F3-E3-T4/planning-suppression-validation.json): **167 Java
cases pass**, including ten actual-module units for native coordinator/evaluator,
exceptions/nesting, pooled-thread cleanup and ordinary capture. Against actual
HEAD coordinator/recorder source, **nine of ten fail**; the unmarked worker control
passes. Review of the whitespace-independent evaluator diff confirms original
arm/get/cancel/join/stop/deadline/RNG operations and native loop order unchanged.
No current suppression gap remains unassigned. Runtime T4 candidate/stage/worker
receipts and T6 broader planning-child lineage remain separate; no model input
authority or learner is added.

Resume **F3-E3-T3-ST3 collector/run activation**, then ST4 actual native artifacts.
Collector/run worktree checks are supporting evidence in the combined test run,
not part of this prerequisite commit or a claim of activation.


## F3-E3-T3-ST3 saturated-cutoff repair selected

Final ledger review reproduced an earlier-scope gap: entered=finished=Long.MAX_VALUE
can conceal a newly entered callback still in flight at close. The existing
overflow flag prevents exact derived counts, but the contract also requires
scopeComplete=false for an in-flight source. The new actual ledger regression
fails against HEAD (11/12 cases pass). Before paired activation, track current
in-flight scope count independently of historical saturating totals, with fixed
primitive storage, exact-once exit and unchanged frozen wire keys. No per-question
registry, source object or new schema is permitted. This repair stays under the
existing ST3 source-ledger owner and gets its own commit/review.


The ST3 saturated-cutoff repair is **Complete (scoped)**. Its
[receipt](../assessments/F3-E3-T3/saturated-cutoff-validation.json) records the
11-pass/one-failure red ledger run, then twelve passing ledger cases within
133 selected Java cases. Independent fixed-size in-flight accounting prevents
saturated historical equality from claiming a completed cutoff; exact-once exit
and frozen late updates remain intact. Wire keys and native behavior are unchanged.
No current ledger gap remains unassigned; resume the separate paired activation.


## F3-E3-T3-ST3 paired activation completion and review

ST3 is **Complete (scoped)**. Collector setup enables original native reactive
recording with bounded source ledgers, separate actual-written-parent receipts,
control/game/observer retirement and closed-snapshot run aggregation. Headers
declare V2/reactive/root capabilities together. V1 main-phase parents remain V1;
only actual V2 parents count toward the root receipt. Failed-finalization snapshots
retain already-written receipts without replacing the primary failure or claiming
a complete scope. No engine event or native policy ordering changed.

[Receipt](../assessments/F3-E3-T3/paired-activation-validation.json): **133 selected
Java cases and all 530 Python cases pass**. Five new collector/run units exercise
actual native reactive/V1 parents across full/filtered and decision-only outputs,
pre-start shuffle ordering, honest timeout reporting, benign cleanup/replacement,
subscriber/write failure and receipt preservation after failed finalization.
Existing source/accounting cap tests also verify at most sixteen reactive source
ledgers plus receipt. Planning suppression and saturated-cutoff repair were
completed in separate prerequisite/fix commits before activation. No current
paired implementation defect remains unassigned.

Select **F3-E3-T3-ST4** next: clean-source actual normal Constructed and regular
Commander games plus bounded rare native lifecycle fixtures; source/command/hash
receipts, full/filtered dataset/choice/validation consistency, actual V2 parent/
action/cutoff counts, old-reader refusal before artifacts and scoped gap review.
Distinguish real games from controlled native fixtures and administrative timeout
finalization from actual wall-clock expiration. Unobserved source checks/stages/
workers/pass causes stay unavailable/unknown; they remain the subsequent T4 work.
This does not close T3's artifact gate, reactive epic, F3 or any learning feature.


## F3-E3-T3-ST4 actual validation completion and review

ST4 and T3 are **Complete (scoped)**. The
[artifact review](Reactive-Paired-Artifact-Review.md) and
[receipt](../assessments/F3-E3-T3/actual-validation.json) pin clean producer
`30f329665de`, exact commands/decks/hashes, two normal heuristic games (282
Constructed plus 288 regular Commander reactive parents), six successful linked
actions with stack resolution and explicit unknown target origins. All reactive
rows stay diagnostic/outcome-ineligible/trainingReady=false and excluded from
examples. Existing 51/59 V1 parents remain their family; pre-start shuffle order
and complete root source/receipt cutoffs agree with actual records.

Six additional controlled native fixtures distinguish wait, outer expiry, native
error, budget prefix, unsupported request and optional observation failure. Seven
full/filtered pairs export with four byte-identical core artifacts and matching
reactive/root audits. The observation-failure pair is deliberately refused before
artifacts because failed finalization left no execution finish; policy remains
COMPLETED and the raw receipt still records its one written parent. All sixteen
streams are refused by the pre-reactive reader at the header. Inputs/outputs are
losslessly archived after SHA verification. No new implementation defect remains
unassigned. This is diagnostic smoke/fixture evidence, not a benchmark, actual
wall-clock timeout, native empty-return witness or broader branch guarantee.

Select **F3-E3-T4-ST2 — coordinator stages/pass causes** next. First recheck actual
source against the candidate/lifecycle contracts and record the bounded native
point inventory/acceptance before editing. Deliver charged coordinator-only typed
stages (32 cap) and actual known null-cause facts on the existing 512-unit/shared
permit, with no new model input, inferred legal check, re-evaluation, deadline,
RNG, worker root/provider or native policy change. Preserve sampling/unavailable/
prefix/retirement and existing all-or-none aliases. Test the actual branches,
exception/closure/nesting and meaningful recorder units. Candidate/check and
worker receipts stay later T4 increments, then T5 final branch/coverage manifest.
T6 lineage, F2 reactive input authority and F4 worker-termination audit remain
separate; do not expand them while closing this item.


## F3-E3-T4-ST2 source recheck / bounded implementation plan

The [coordinator stage plan](Reactive-Coordinator-Stage-Plan.md) and
[source inventory](../assessments/F3-E3-T4/coordinator-source-inventory.json) recheck
actual native wait/shortcut/config/search/target/recheck/veto points. Explicit
coordinator Invocation arguments avoid nested attribution and worker root/provider
capture. The planned 512/32 bounds, partial-wiring missingness, current-result
reason limit and final null-cause precedence are fixed before implementation.
No source/worker legality check is repeated or inferred.

Execute the plan's three separately reviewed increments: typed bounded storage
and units; native coordinator wiring; actual branch/artifact validation and gap
review. Candidate/check/worker receipts remain subsequent T4 work, with broader
input/lineage/worker-policy owners unchanged. Design review found no need to widen
the V2 schema, model authority, engine API or native policy. Implementation begins
with the bounded storage increment.


## F3-E3-T4-ST2 bounded storage increment completion/review

Typed coordinator stage storage and fixed native-cause metadata are delivered;
native source wiring is still absent. The
[receipt](../assessments/F3-E3-T4/coordinator-storage-validation.json) records
128 broad Java cases plus fifteen final storage cases (four additional sampled/
status cases), **132 unique cases**. Actual capture/parent units exercise exact
point/body order, immutable sealing, partial wiring, exact row cap, Unicode reason
limits, shared/question work, thread/retirement fences, known sampled causes and
native status overrides. No model input or schema field changes.

Review ensured empty unsupported snapshots also seal, and a refused larger
reservation leaves smaller remaining capacity usable by returned-action capture.
No budget is refunded/reset; row limits remain local and source/worker/root
references are not added to native workers. No current storage defect remains
unassigned. The next independent ST2 increment is explicit native coordinator
wiring, followed by actual artifacts/gap review. Unwired/default projections stay
unsupported; do not interpret the storage delivery as complete source coverage.


## F3-E3-T4-ST2 coordinator wiring increment completion/review

Explicit coordinator hooks are delivered with 236 passing Java cases and
530 passing Python cases. The [wiring receipt](../assessments/F3-E3-T4/coordinator-wiring-validation.json)
distinguishes actual native paths from controlled search/availability helpers.
Current search facts, actual target/recheck outcomes, known wait/hold/veto and
direct fallback null causes are recorded; unobserved worker-to-null causes remain
UNKNOWN. Stage RuntimeException/optional expiry goes to health while native
policy continues; a failed setup cannot retry into a false complete history.

Whitespace-independent source review found no native predicate/check/RNG/worker/
deadline reordering or extra evaluation; original exceptions, return values and
publication timing pass existing regression tests. Native workers retain no new
root/provider. No unassigned current-scope implementation defect remains.
ST2 stays In progress: select its clean-source actual paired-artifact gate next,
including heuristic and MC games, strict reader comparison, actual stage/cause
examples and source-witness limitations. Remaining T4 candidate/check/worker
receipts and T5 final manifest retain their owners.


## F3-E3-T4-ST2 actual artifact completion/review

ST2 is **Complete (scoped)**. The [actual review](Reactive-Coordinator-Artifact-Review.md)
records 842 reactive parents/eight successful linked actions in three normal
games, eight accepted full/filtered pairs, one intentionally refused incomplete
pair and eighteen old-reader refusals. Both repeated heuristic seeds preserve
reactive returned metadata and native event-type ordering, including pre-start
shuffle order. MC artifacts now contain current search/target facts. Unknown
worker-to-null causes stay UNKNOWN. The controlled six-unit fixture correctly
spends its shared allowance on a stage prefix before returned metadata; native
execution still succeeds without invented aliases. No new implementation defect
remains unassigned. Remaining natural shortcut/fallback/recheck/hold witnesses
belong to final T5; candidate/check/worker evidence remains T4.

Select **F3-E3-T4-ST3 — remaining candidate/worker implementation design** next.
Recheck current source and exact V2 row/procedure shapes, explicitly decompose
coordinator candidate capture, reserved detached worker banks/drain and native
procedure/final-null causality into bounded independently reviewed increments.
Fix ownership, ordering, reservation/exhaustion, precharged identity/check reads,
late-close and observation-failure handling before implementation. No ambient
root/worker provider, extra native check, join, wait, cancellation, RNG, deadline
or model view is authorized. This design is within the remaining selected T4
envelope; it does not activate training, broader lineage or worker-policy repair.


## F3-E3-T4-ST3 design completion/review and ST4 selection

The [remaining candidate/worker plan](Reactive-Candidate-Worker-Implementation-Plan.md)
rechecks actual exclusion, counter check, offered-list, stable recheck, spell-face,
late affordability and native FutureTask/get/cancel/join/stop source behavior.
ST3 is **Complete (scoped), design only**. It preserves V2 exact shapes and
512/64/32/8/16/192 bounds, explicit coordinator ownership, root-free reserved worker
sinks, no locks over getters, late-close rejection and fixed worker health flags.
The design distinguishes direct check facts from compound opinions and binds
final-null causes to the exact helper result, never an ambient last error.

The review assigned three bounded remaining runtime increments: ST4 coordinator
candidate storage/points; ST5 detached worker bank/lifetime/procedure receipts;
ST6 worker assessments/checks/exact causality plus clean-source actual gate.
Each gets independently reviewed commits, with current/prior defects repaired
before advancing. Select **F3-E3-T4-ST4** now under that plan. Its initial candidate
projection remains explicitly partial/unsupported across unwired worker points;
no false full-scope claim or new model/native policy authority is allowed.


ST3 documentation review repaired missing feature-file entries for its new ST4,
ST5 and ST6 subtask IDs. The feature hierarchy now owns each full ID before
runtime implementation; link/anchor/parent-ID validation passes. This is a plan
consistency repair under ST3, without changing its runtime or authority boundaries.


## F3-E3-T4-ST4 inactive candidate storage increment completion/review

Typed 64-row coordinator candidate storage is delivered, still unwired to native
selection/parent publication. The [storage receipt](../assessments/F3-E3-T4/candidate-storage-validation.json)
records 130 broad Java cases plus twelve final focused cases, **131 unique**.
Tests verify original 64-bit IDs, repeated ordered assessments, missing paired
identity, explicit opinion/check facts, immutable sealing, actual work/iterator
bounds, independent row cap, foreign thread and in-flight closure/failure.
Review added a selection-open gate so a read finishing after capture closes
cannot commit or add late health, even before root retirement. No new native
policy/evaluation/worker/model path is introduced or claimed.

ST4 remains In progress. Next wire the explicitly owned coordinator candidate
points and parent projection, keeping worker scope partial/UNSUPPORTED. Validate
actual short-circuit checks, stable native recheck opinions, offered-prefix
behavior and legacy/native identity before its separate commit. ST5/ST6 still
own detached worker/procedure/assessment/causal evidence; T5 owns final manifest.


## F3-E3-T4-ST4 coordinator wiring increment completion/review

Coordinator candidate points and parent projection are delivered with
[260 passing Java cases and 530 Python cases](../assessments/F3-E3-T4/candidate-wiring-validation.json).
Actual native policy/skipped exclusions, counter check short circuit/target-before-
cost/cleanup, offered prefix and native stable recheck opinion are exercised.
A controlled native cost mutation proves original pre-operation identity remains
bound. Review introduced detached single-use slots to repair late identity
binding; slots cannot cross candidate scopes, duplicate rows or resume after
sealing. No slot/root is captured by a worker/rollout. Generic filter checks stay
UNKNOWN; explicit counter short-circuit tails retain actual NOT_REACHED facts.

No new native predicate, target/cost evaluation, RNG, deadline, wait/cancel/join
or engine order is introduced. Native/legacy tracker/collector regression tests
pass. Storage uses the same 512/shared allowance; its coordinator scope/slot
allocation is charged, with no refund/new ticket. No current implementation bug
remains unassigned. Candidate coverage stays partial/UNSUPPORTED across unwired
HEURISTIC workers. ST4 remains In progress for its final clean-source actual
paired smoke/export/ordering gate. ST5/ST6 and final T5 manifest retain their
existing responsibilities; do not claim a complete observed candidate scope yet.


## F3-E3-T4-ST4 actual gate completion and prior-design repair priority

ST4 is **Complete (scoped)**. The [actual candidate review](Reactive-Candidate-Artifact-Review.md)
records 392 natural candidate rows (390 Commander policy exclusions, two MC
offered rows), 842 reactive parents/eight successful linked actions, eight
accepted full/filtered pairs, one intentionally refused incomplete pair and
eighteen old-reader refusals. Repeated heuristic return metadata and native
event-type ordering match the prior coordinator producer. Candidate projections
stay explicitly partial/unavailable across remaining heuristic/worker scope.
No current coordinator runtime bug remains unassigned.

Before ST5, repair **F3-E3-T4-ST3**: its HEURISTIC inventory omitted direct
coordinator chooseCounterSpell alternate-cost/opinion work. Recheck callers,
bind the omitted source to ST6 and define its pre-bound identity/check scope.
Reconcile partial-coverage disclosures and the procedure-only ST5 activation
phase; no raw scalar slots should be reserved for still-unwired assessments.
This is a prior design repair inside selected T4, with no new schema/model or
native policy. Complete/review/commit the repair before selecting ST5 runtime.


## F3-E3-T4-ST3 prior-design repair completion / ST5 selection

The [source/phase repair](Reactive-Candidate-Worker-Implementation-Plan.md#st3-prior-design-repair-direct-counter-source-and-staged-worker-activation)
is Complete (scoped), design only. Direct chooseCounterSpell HEURISTIC work is
explicitly assigned to ST6 with pre-bound coordinator identity and shared explicit
root-free check state. Existing prediction/unowned calls stay unobserved. The
actual evaluation-helper caller inventory is pinned before ST5 wiring.

The repair fixes procedure-only ST5 staging: inactive bank/pool first, native
procedure activation with zero unwired scalar slots second, then clean-source
paired gate/review. It fixes 32 per-bank control units and future twelve-unit
scalar reservations inside the existing 512/share, with no unused-slot refund or
new quota. Whole-lambda outcome includes original cleanup; no receipt guesses
get ERROR before get, and worker observation failure stays separate. Link/ID/
source/ownership review passes. No current design defect remains unassigned.

Select **F3-E3-T4-ST5** now under that repaired plan. Implement/review/commit its
inactive bounded detached storage and lifecycle units first, then native
procedure wiring and actual gate separately. ST6 remains the later raw
assessment/check/causal integration; T5/T6/F2/F4 ownership is unchanged.


## F3-E3-T4-ST5 inactive worker storage increment completion/review

Inactive bounded pool/bank/sink storage is delivered with
[278 passing Java cases](../assessments/F3-E3-T4/worker-storage-validation.json),
including eighteen actual module cases and real FutureTask/latch collaborators.
The primitive/detached sink retains no native graph, root, State, Throwable or
provider; cutoff finishes during a blocked getter, and late optional failure
cannot commit/report health. Open optional RuntimeException/expiry is a separate
flag: the controlled task result and native terminal fact remain intact until
coordinator health reporting. These storage cases do not claim native evaluator
timeout/stop/cleanup branch witnesses.

Review fixed final snapshot work charging and preserved the original capture-
failure reason when get is missing. Tests preserve the existing sticky/no-reset
capture invariant. Shared reservations retain 32 control plus twelve per scalar,
16/192 total scalar and eight bank bounds, with zero scalar reservation in the
procedure-only mode, no refund/recycling and no extra admission. No current
storage defect remains unassigned. Existing native code/parent messages are
unmodified; ST5 stays In progress for its next separate native procedure-only
wiring/test increment and clean-source actual gate. ST6/T5 scope is unchanged.


## F3-E3-T4-ST5 required prior-scope factory lifetime repair

Native procedure wiring review reproduced a prior stage/candidate lifetime defect:
optional factories ran under the recorder lock, so game cutoff waited for a
paused factory. The [repair receipt](../assessments/F3-E3-T4/factory-lifetime-repair.json)
records two failing native latch cases and **282 passing Java cases** after
repair, using the last committed native sources without worker activation.

Factories now reserve/allocate outside the lifetime lock and recheck before
binding, so cutoff completes first and late results/health/parents are discarded.
Their first refusal remains final for that question; clearing an interrupt cannot
create a late complete-empty history. Actual refusal reasons are retained even
when a later smaller reservation clears the capture's shared hint. Stage ST2 and
candidate ST4 are the prior owners; this required repair is independently
committed before resuming current ST5 native procedure activation. No schema,
model, native policy or worker-termination behavior changes in this repair.


## F3-E3-T4-ST5 native procedure-only wiring completion/review

Explicit native helper/task/get/cleanup recording is delivered with
[294 unique Java cases and 530 Python cases](../assessments/F3-E3-T4/worker-wiring-validation.json).
293 broad Maven cases plus eleven final native cases cover actual worker/get
return/expiry/error, whole-lambda cleanup failure, timed get/stop, get/join
interruption, fixed-field missingness, late completion, setup health and original
error preservation. The native task captures only the detached Sink; main-phase/
unowned wrappers and original native scheduling/checks/deadlines/waits remain
intact. No scalar slots or heuristic assessment probes are activated.

No current procedure-only defect remains unassigned. The prior factory cutoff
repair is separately committed and applies to the new one-shot worker factory.
ST5 remains In progress for its clean-source actual full/filtered/fixture/export
and compatibility gate next. Stage/candidate/worker meanings remain separate;
final-null worker attribution stays later ST6.

New source review assigns a required ST6 prerequisite: Game recording/copy flags
do not themselves deliver a detached bank invalidation signal. Before raw worker
identity/check reads are enabled, design/implement/test a primitive permission
cutoff across actual flag/control/collector transitions, without a worker Game/
owner/provider reference or native cancellation change. Current procedure-only
banks read no engine identity graph; this prerequisite belongs before ST6 scalar
activation, not a false current full-coverage claim. T5/T6/F2/F4 ownership remains.


## F3-E3-T4-ST5 actual gate completion / ST6 prerequisite selection

ST5 is **Complete (scoped), procedure-only**. The
[actual worker review](Reactive-Worker-Artifact-Review.md) records 735 natural
procedure receipts across 842 reactive parents in three normal games, eight
successful linked actions, eight accepted full/filtered pairs, one deliberately
refused incomplete pair and eighteen old-reader refusals. Repeated heuristic
return metadata and native event-type order match the previous candidate
producer; pre-start shuffle order and root receipts remain complete. Get/worker
RETURNED is the natural witness here; rare error/expiry/interruption/timeout/
stop boundaries retain their controlled native unit ownership. No current
procedure-only defect remains unassigned.

Select **F3-E3-T4-ST6**, initially its primitive permission cutoff design and
implementation prerequisite. Recheck actual Game recording/copy setters,
controller transitions (including event-suppressed control changes), collector/
game close and copy construction. Define a read-only monotonic primitive token
with no outward engine reference, invalidated before authority changes and never
revived for an old frame. Fix exact issuance/lifetime/reservation and no-root
worker integration before code. Validate disable/re-enable, copy/control/close
and blocked getter cases. Preserve native engine operations and event order;
no new cancellation, wait, deadline, model view or training is selected.

Commit/review that prerequisite separately before enabling any worker scalar
identity/check read. Then ST6's explicit direct-counter and worker assessment/
check/causal integration and clean-source actual gate may proceed under the
repaired plan. T5 final manifest, T6 lineage, F2 model authority and F4 worker
termination remain distinct.


## F3-E3-T4-ST6 permission prerequisite design completion

The [permission plan](Reactive-Worker-Permission-Plan.md) and
[source receipt](../assessments/F3-E3-T4/worker-permission-design.json) define a
root-free read-only monotonic recording/control token before any worker graph
read. Actual recording/copy/close and base/controller-map mutators (including
event=false) are inventoried; GameCopier creates independent objects. Epoch
identity avoids another counter. Token ownership is lazy, lifecycle locks hold
only private scalar/map work, and native events/views/control/cancellation order
remain unchanged. Old frames cannot reacquire a new token after revoke/restore.

Design is Complete (scoped), not runtime delivery. Select its separate engine
token implementation/lifecycle-unit increment first, then capture/sink integration
and blocked-getter/interrupt/get-failure tests, then review before scalar source
activation. Core authority metadata introduces no new view, quota, ID or ticket.
The concrete plan fixes positive/no-op and conservative map-mutation boundaries;
procedure-only native capture remains zero-scalar through this prerequisite.


## F3-E3-T4-ST6 engine permission increment completion/review

The [engine-token receipt](../assessments/F3-E3-T4/worker-permission-engine-validation.json)
records **302 passing Java cases**, including eight lifecycle units on actual
Game/Player/copy/control methods. Read-only tokens contain only a volatile
boolean; engine owners invalidate before recording/copy/close/control changes.
Old tokens never reopen, issuance is lazy, noops keep the token, event-suppressed
control changes are covered and actual copy/control/event behavior is preserved.
No new native strategy/check/RNG/wait/cancel/deadline or wire/model authority is
introduced. No current engine-token defect remains unassigned after review.

The prerequisite stays In progress: select its capture/sink integration increment
next, with blocked getter, disable/re-enable, copy/control/close, stale publication,
monotonic interruption and failed-get scalar cutoff tests. Keep the same
State/ticket/budgets and root-free sink graph; scalar source activation remains
a later separate increment after this prerequisite's own review.


## F3-E3-T4-ST6 capture/sink permission increment completion/review

The [integration receipt](../assessments/F3-E3-T4/worker-permission-integration-validation.json)
records **314 passing Java cases**, including twelve actual integration cases,
and **530 passing Python cases**. Original capture epochs and detached sinks now
check read-only recording/control tokens without retaining new engine roots.
Blocked getters cannot proceed/commit/report late health across actual recording,
copy, control or observation-close transitions. Old epochs stay closed across
restoration; actual fresh chooser questions keep the next admission ordinal and
run each native callback once. Scalar interruption is monotonic and failed get
closes optional reads before the unchanged native cancellation/join/stop; native
terminal facts remain independent of scalar cutoff.

Review found and repaired a late optional RuntimeException after scalar cutoff:
the regression fails on the previous catch (eleven pass/one fail), then passes
when failure admission checks scalar readability. No current integration defect
remains unassigned. No new work allowance, ticket, ID, schema or model authority;
production worker scalar source probes remain disabled.

Select the prerequisite's clean-source actual paired game/fixture/export/ordering
review next before closing it and enabling ST6's separately reviewed direct
counter/worker assessments/checks/causal integration. T5/T6/F2/F4 owners remain
unchanged.


## F3-E3-T4-ST6 permission prerequisite actual exit / direct heuristic selection

The [exit review](Reactive-Worker-Permission-Review.md) and
[actual receipt](../assessments/F3-E3-T4/worker-permission-actual-validation.json)
complete the primitive permission prerequisite: three normal games, 842 reactive
parents, 735 procedure receipts/eight successful linked actions, eight strict
full/filtered export pairs, one expected incomplete pair refusal and eighteen
old-reader refusals. Both repeated heuristic games preserve exact native return/
entry/alias fields and native event-type order, including pre-start shuffles.
No current prerequisite bug remains unassigned; production scalar probes are
still disabled and candidate scope is partial.

Select ST6's [direct coordinator counterspell increment](Reactive-Heuristic-Integration-Plan.md)
next: explicit null-isolated Invocation, prebound repeated/alternative identities,
root-free fixed check state, native spell/nonspell/late-cost facts and unchanged
native loop/cleanup/ranking/error behavior. Charge the additional bounded state
from the same allowance before optional work. Actual module acceptance and gap
review precede its own commit. Worker scalar/drain and exact causal integration
remain subsequent separate increments, then ST6 actual gate and T5 manifest.


## F3-E3-T4-ST6 direct coordinator increment completion/review

[330 passing Java cases](../assessments/F3-E3-T4/direct-heuristic-validation.json)
include sixteen actual direct-counter module cases: real alternative/repeated
Force of Will expansion, native Stifle hold, explicit public caller and isolated
null wrapper, spell/nonspell and late-cost checks, cleanup/error identities and
optional refusal/health. Direct HEURISTIC identities bind before the existing
per-assessment native mutation, opinions/checks come from actual once-only calls,
and no procedure receipt is invented for this coordinator-only loop. The shared
root-free check state introduces no engine/root/provider reference.

Review conservatively charges sixteen extra fixed state units before optional
allocation/identity, from the existing allowance; no new ticket/work budget or
model authority. No current direct-counter defect remains unassigned. Native
worker scalar sources are still disabled and candidate scope stays partial.

Select the concrete detached worker scalar/drain reservation design next under
[ST6's staged integration plan](Reactive-Heuristic-Integration-Plan.md), fixing
parent-wide capacity, prefix ordering, prepaid merge/cutoff/error and unused
reservation behavior before code. Then independently review source activation,
exact null causality and the actual ST6 gate; T5/T6/F2/F4 ownership is unchanged.


## F3-E3-T4-ST6 worker scalar design completion / inactive bridge selection

The [scalar plan](Reactive-Worker-Scalar-Plan.md) and
[design receipt](../assessments/F3-E3-T4/worker-scalar-design.json) fix the native
source/reservation/drain scope before activation. One parent candidate prefix
reserves only successfully precharged bank capacity; coordinator-only tokens
never enter a worker. Sixteen twelve-unit slots/192 units, 32 control units/eight
banks and 512/shared work stay unchanged. No coordinator identity charge/getter
or work admission is repeated on merge. Unused reservations do not recycle,
pending/missing banks cannot look complete or silently omit a source prefix,
and only sealed detached typed scalar state reaches native checks.

Select the inactive typed-state/prepaid candidate bridge increment next, with
actual pool/sink/candidate ordering, zero-work merge, unused reservation, scope/
double/cutoff/immutability/missingness tests and existing regression checks.
Production stays bank(false) through that independent review/commit. Native
source activation, per-helper causal design/integration and the ST6 actual gate
remain subsequent increments; broader owners/permissions are unchanged.


## F3-E3-T4-ST6 inactive scalar bridge completion / native activation selection

The [bridge receipt](../assessments/F3-E3-T4/worker-bridge-validation.json) records
339 full selected reactor cases and ten final focused bridge cases, including one
additional health-once regression (340 unique). Prepaid bounded worker facts map
to the same candidate prefix/ordinals without new identity reads/admission/work;
unused capacity is not recycled, pending or missing source work cannot look
empty/complete or allow later out-of-order points, and foreign/double/sealed/
revoked merges refuse. Existing direct/native/permission/factory/retained-graph
regressions pass. Fixed worker failure reports coordinator health exactly once.

No current inactive bridge defect remains unassigned. The sealed scalar interface
permits only detached fixed implementations and reuses worker state without a
wrapper/root. Production still requests bank(false); no worker scalar event
source has been enabled by this inactive delivery.

Select native source/merge activation next under the
[concrete scalar plan](Reactive-Worker-Scalar-Plan.md): explicit coordinator binding,
per-expanded-ability prebound facts and reached native checks/skips/opinion/finally,
original helper-boundary drain/merge, meaningful actual FutureTask/native/cutoff/
legacy tests and gap review before its own commit. Candidate scopes remain
partial. Exact per-helper null causality/design and the final actual ST6 gate
remain separate; T5/T6/F2/F4 owners are unchanged.


## F3-E3-T4-ST6 native scalar source completion / actual source review selection

The [native scalar receipt](../assessments/F3-E3-T4/worker-scalar-native-validation.json)
records 353 full selected reactor cases plus 26 final focused cases (355 unique,
fifteen new scalar-native cases). Explicit native expanded-ability assessment,
reached checks/skip/opinion/finally and prepaid coordinator merge are active.
Actual partial expiry versus failed-get discard, repeated/alternative identities,
native work past the sixteen-row cap, late affordability/cleanup, optional health,
unowned context and legacy/cutoff/native error behavior pass. Compiled lambda
parameters confirm no new reactive root, Bank/token, State/provider or Throwable
capture. No current native-source bug remains unassigned after review.

Candidate scopes stay partial; final-null helper relationships remain UNKNOWN
until their own integration. Select a bounded clean-source intermediate actual
source/export/order review next: normal heuristic/MC Constructed and regular
Commander plus controlled native fixtures, strict paired export/old-reader gates,
pre-start shuffle order and honest source/budget/missingness counts. Compare native
behavior to the last procedure-only producer, documenting allowed observation
capacity differences. This catches natural source gaps before the exact causal
design/implementation and final ST6 actual gate; it does not close T4 or replace
T5's final manifest. Existing broader owners/permissions are unchanged.


## F3-E3-T4-ST6 intermediate actual scalar gate completion / causal design selection

The [actual source review](Reactive-Worker-Scalar-Artifact-Review.md) and
[receipt](../assessments/F3-E3-T4/worker-scalar-actual-validation.json) validate three
normal games, 842 parents, 4,120 candidate rows/3,728 HEURISTIC rows, 735 procedure
receipts and eight successful linked actions. Sixteen Commander roots reach
PREFIX_LIMIT; candidate scope stays partial. Both repeated heuristic games retain
exact return/entry/alias fields and native event order. MC output differs under
its native time budget; no equivalence/strength/CPU claim. Pre-start shuffles,
eight strict paired exports, expected incomplete refusal and eighteen old-reader
refusals pass. No current scalar-source defect remains unassigned.

New inventoried limitation: candidates lack a wire helper ordinal. **F3-E3-T5**
must record that consumers cannot uniquely partition all HEURISTIC rows among
helpers/direct work; a future required model-facing join is **F2-E3, Planned**,
with contract design before any new ID/field/readiness. Current diagnostic scope
does not promise that join and remains valid; no unplanned schema change is selected.

Select exact current-helper causal design next before runtime. Recheck final
ordinary selection, reactive config fallback/empty offered pool, earlier before-
land/ETB helper failures, partial expiry/get discard and later search hold/
fallback/veto. Define explicit current call/result tokens, normal exhaustion and
unknown/admission/lifetime/work conditions without ambient last-worker cause,
extra native getter/check/call/wait or new root in the worker. Then causal runtime/
meaningful native tests and final clean-source ST6 gate precede T4 completion and
T5's manifest. Broader owners/permissions remain unchanged.


## F3-E3-T4-ST6 exact causal design completion / inactive foundation selection

The [causal plan](Reactive-Evaluation-Causality-Plan.md) and
[source receipt](../assessments/F3-E3-T4/evaluation-causality-design.json) pin five
explicit caller roles and exact call/bank/result witnesses. Preliminary nulls
cannot assign a later final cause; incomplete prior evidence only refuses normal
exhaustion. Failed get discards approvals but can leave discovery extras, so a
private fixed extra-offered flag/known terminal and competing-source guards are
required. Existing single isEmpty/addAll booleans are reused once, with no new
native checks/reads/waits or root passed to the worker. Unknown, partial expiry,
normal empty, fallback, later filtering/error/hold/veto and outer status stay
separate. No schema/ID/model/native-policy/allowance change is selected.

Select the inactive causal token/factory increment next: at most five three-unit
one-shot tokens from the same 512/shared allowance, root-free fixed state,
original scope/role/bank/end/result ownership and negative preliminary guard.
Reserve/create outside the lifetime lock and refuse paused late binding/retry.
Actual module/ownership/normal-versus-partial/discovery/unknown/cutoff tests and
existing regressions precede its separate commit. Native caller/discovery-fact
activation and final actual ST6 gate remain subsequent increments; T5/T6/F2/F4
owners remain unchanged.


## F3-E3-T4-ST6 inactive causal foundation completion / native integration selection

The [foundation receipt](../assessments/F3-E3-T4/evaluation-foundation-validation.json)
records **379 passing Java cases**, including 24 causal module/lifetime cases.
Actual recorder/pool/token ownership and controlled primitive facts distinguish
current normal/partial/failed/unknown results, preliminary incompleteness,
discovery/competing sources, role/root/bank identity, duplicate/retroactive fills
and immutable publication. Three-unit one-shot factory bounds use the original
State/ticket. Actual game close bypasses a paused factory, rejects late binding/
retry and epoch restoration cannot reopen authority. Original Invocation optional
expiry is health while its parent stays COMPLETED/UNKNOWN. Token graph contains
no native/root/Bank/Sink/provider/Throwable. No current foundation bug is unassigned.

Production causal callers remain inactive. Select their separate integration next
under the [causal plan](Reactive-Evaluation-Causality-Plan.md): explicit roles and
bank/end/result witnesses, existing single isEmpty/addAll booleans, fixed private
discovery fact at original extra-add branches, negative preliminary guard and
actual later-filter/error/hold/fallback/veto precedence. Preserve native operations,
results/errors, interruption and old wrappers; meaningful actual native/FutureTask
and refusal/legacy tests plus gap review precede the next commit. Final strict
ST6 artifacts/T4 exit and T5 manifest remain later; broader owners are unchanged.


## F3-E3-T4-ST6 causal integration completion / final actual gate selection

[404 passing Java cases](../assessments/F3-E3-T4/evaluation-native-validation.json),
including 25 actual causal caller/FutureTask/fault cases, and 530 Python cases
validate explicit current role/bank/result witnesses. Earlier before-land/ETB
failures never become later final causes; partial approval/get discard,
interruption, fallback, retained discovery/filtering, later caught error/hold/
search fallback and final veto remain distinct. Existing boolean results are
reused once, native operations/results/errors remain unchanged and compiled
lambda parameters have no new root/token/provider capture.

Review found and repaired new metadata fault containment before commit: four
optional bind/observe/result/disposition Expired cases falsely became native
AI_TIMEOUT. Negative proof is 21 pass/four fail; all pass after coordinator health
containment, preserving native evaluation once and COMPLETED/UNKNOWN. No current
causal integration bug remains unassigned. No schema/helper ID/model/allowance or
native worker termination change is introduced; candidate scope remains partial
across omitted native policy/legality and compound/discovery/shortcut internals.

Select final clean-source strict ST6 actual game/fixture/export/old-reader/native
ordering gate next, then T4 scoped acceptance/gap review before T5's broader
manifest. Compare known new pass causes honestly while retaining identical
heuristic native returns/engine order and pre-start shuffles; do not require
wall-time MC equivalence or invent rare natural failure witnesses. The missing
wire helper ordinal remains T5 inventory/F2 future contract, not an implicit ID.


## F3-E3-T4/ST6 final actual exit / T5 manifest selection

The [final source review](Reactive-Source-Completion-Review.md) and
[actual receipt](../assessments/F3-E3-T4/evaluation-actual-validation.json) complete
ST6 and T4 to the selected diagnostic scope. Three normal games retain 842
parents, 4,120 candidate rows, 735 procedure receipts and eight linked successes.
Actual null causes are 740 scoped native NO_APPROVED_CANDIDATES, 31 WAIT_FOR_MAIN
and 63 OWN_STACK_NO_RESPONSE. Sixteen Commander roots reach the declared prefix.
Both heuristic seeds retain exact returns/aliases/entry fields/native event order;
pre-start shuffles remain ordered. Eight controlled fixtures include paired inner
ERROR/EXPIRED versus outer COMPLETED, administratively finalized without claiming
natural wall-clock timeout. Ten full/filtered exports agree, the incomplete pair
is still refused and all 22 old-reader streams refuse. No current source/runtime
bug remains unassigned; 404 Java/530 Python gates remain green.

Candidate projections stay partial across intentionally omitted policy/legality/
compound/discovery/shortcut internals. Per-row helper join, broader model inputs,
planning-child lineage and unsafe native worker termination retain T5/F2/T6/F4
owners. Completing selected hooks does not upgrade any of those meanings.

Select **F3-E3-T5-ST1** now: create the final source/branch/witness, consumer/
compatibility, ledger/work/reservation, retained-graph/cutoff/control/copy/late-
worker and outcome/eligibility manifest. Own exact natural versus controlled
module/paired versus unwitnessed branches; link source/test/artifact revisions,
commands and actual bounds without new CPU/strength/all-policy claims. Recheck
actual entry/shortcut/alternate/skip/normal/error/expiry/cancel/unknown/hold/
fallback/veto and schema/status/order/lifetime evidence. Fix any demonstrated
current/prior-scope defect before proceeding, assigning remaining scope/decision
conditions rather than inventing an implemented/legal domain from a green count.
This is manifest/review work; no new runtime scope or model is selected by it.

**F3-E3-T5-ST2** follows ST1: final scoped initial REACTIVE_PRIORITY_DIAGNOSTICS_V1
exit/hierarchy/gap disposition and next concrete mulligan selection. Keep T6
broader lineage and F2/F4/F5 authorities separate. Both subtasks have their own
review/commit; update the feature/epic registry and roadmap at final exit.


## T5-ST1 audit finding / selected T4-ST6 positive-shortcut validation follow-up

Source/test inventory found that successful BEFORE_LAND and ETB_COUNTER_RETURN
were implemented but lacked direct native-caller regressions proving immediate
return. Existing helper-positive and preliminary-failure/later-success cases do
not exercise those early-return continuations. This is a current/prior T4
validation gap, not a new policy/schema feature; fix it before continuing T5-ST1.

Select a tests-only T4-ST6 follow-up: drive the actual configured original caller,
real worker and those two native early branches with controlled fixed policy.
Assert exact target selected instance/card, one target assessment, one owned
worker receipt, reached shortcut stage, no subsequent heuristic/search helper,
nonnull/native COMPLETED and null passCause. Preserve original affordability/
cleanup and all existing checks; no production change or game gate rerun is
needed if this changes only tests. Run appropriate focused/native regressions,
review and commit separately, then resume T5-ST1's manifest. Keep other unwitnessed
branches honestly assigned in the manifest rather than inventing natural coverage.


## T4 positive-shortcut follow-up completion / T5-ST1 resumed

The [follow-up receipt](../assessments/F3-E3-T4/shortcut-followup-validation.json)
records **406 passing Java cases**, including two added actual configured caller/
worker positive BEFORE_LAND/ETB_COUNTER_RETURN regressions. Exact selected native
instance/card, real affordability/cleanup, one target assessment/worker receipt,
reached shortcut stage and immediate return without a later helper are preserved.
Parent stays COMPLETED/NONNULL_LIST with null cause. No current shortcut validation
gap remains unassigned. All production hashes still match final actual producer
ed60922ec5f, so no redundant game gate was run for this tests-only repair.

Resume selected F3-E3-T5-ST1 manifest/review, keeping the completed T4 runtime and
explicit unexercised/native-scope limits distinct. ST2 final family/hierarchy
review and next concrete mulligan selection follow that manifest's own exit.


## F3-E3-T5-ST1 manifest completion / ST2 final family review selection

The [final diagnostic manifest](Reactive-Diagnostic-Completion-Manifest.md) and
[machine review receipt](../assessments/F3-E3-T5/manifest-review.json) complete ST1:
exact source/consumer seams, natural/controlled-module/paired/unwitnessed branch
matrix, independent root/child/collector/status semantics, logical work/storage/
retained-graph/authority/close bounds, strict version/mixed/export/eligibility
and reproduction limits. The eight-case native fixture source is now preserved
alongside the receipt. Current production still matches actual ed60922ec5f;
406 Java/530 Python evidence applies at its declared revisions without a new
runtime/performance/whole-policy claim.

The audit's positive before-land/ETB native early-return test gap was repaired
under T4 before completing the manifest. No current initial-scope defect remains
unassigned. Unwitnessed cards/branches/corpus, per-row helper join, broader model/
policy/legality completeness, planning lineage, unsafe native worker termination,
performance envelope and charter/campaign limits have named owners/conditions.
They are explicit excluded/deferred scope, not secretly completed features.

Select **F3-E3-T5-ST2** next: check initial REACTIVE_PRIORITY_DIAGNOSTICS_V1 epic
acceptance against the manifest, disposition current versus later gaps, update
feature/roadmap/task status to scoped initial delivery and select/decompose the
next concrete F3-E4 mulligan runtime item from its completed contracts. Preserve
T6 planning lineage and F2/F4/F5 authorities. This is final review/design selection;
no new runtime/learner/campaign is selected until the next owned item is concrete.


## F3-E3-T5-ST2 completion / F3-E4-T2 selection

The [final reactive manifest](Reactive-Diagnostic-Completion-Manifest.md) supports
initial F3-E3 Complete (scoped): actual supported window/return/status/cause,
observed-versus-legal alternatives, real action ownership, explicit omitted
planning children, repeated/cancel/control/lifetime/order and version/resource
acceptance have declared evidence and limitations. ST2 found no additional
current-scope defect. F3 remains In progress. T6/F2/F4/F5 retain the manifest's
separate owners and conditions; there is no new model/campaign authority.

Select **F3-E4-T2** under Feature 3 / Epic 4. Its contribution is trustworthy
engine provenance for later source-free keep/bottom recording. Dependencies are
the completed shared engine seam and three completed mulligan design contracts.

Included: a pure final request/immutable procedure snapshot containing the actual
built-in rule instance, subject/chooser, first-player role, free flag, native
counter, origin and unmodified received count/view; additive base/controller
entries delegating to the existing virtual native callback once; service KEEP
and London/Houston BOTTOM construction at the original callback points; typed
borrowed context variants for the later engine-evidence adapter. Initialization
binds the effective instantiated rule, including the existing default. Standalone
or custom rules without service provenance remain unsupported/null-context.
Metadata construction must not query rule/card/hand/score/phase or global state.

Excluded: recorder/collector/reader activation, capability headers or new trace
messages, engine continuation/fact emission (T4), policy/count corrections, hand
snapshots, planning children, learning inputs and outcomes. Native exception,
return/view aliases, mutation, short-circuit/getter/RNG/callback and engine event
ordering remain exact. Context carriers are synchronous borrowed metadata, never
EventBus events or a retained registry. Existing plain virtual calls remain plain.

Acceptance/validation: actual service and all five built-in rules; starting-player
rotation/free/counter snapshots; London repeated paid redraw/raw keep count and
free zero bottom; Houston no keep question plus actual three-card bottom; native
canMulligan short circuit and skipped count getter; base/custom/AI dispatch once,
null/empty/mutating views and RuntimeException/Error identity; cancellation after
keep result and unchanged finalization/event order. Carrier purity and absence of
new records/capabilities are checked. Use meaningful actual-module Java tests and
existing shared/reactive/combat regressions; preserve source/commands/results in
a receipt. Review T2 before selecting/decomposing T3; any earlier-scope defect is
fixed first, broader omissions retain the already named tasks.


## F3-E4-T2 completion / F3-E4-T3-ST1 selection

[Ingress receipt](../assessments/F3-E4-T2/ingress-validation.json): 405 passing
Java cases, including 36 actual service/rule/controller cases. Native short
circuit, receiver/count order, all-rule roles/free/counter snapshots, paid/free
London bottom/keep timing, Houston forced bottom, Original/Paris/Vancouver
procedures, finalization/scry/cancellation, aliases/mutation and exact original
throwables are preserved. Metadata uses the instantiated effective rule despite
later global changes. No producer/capability/continuation emission is enabled.
No current-scope defect remains; default enum fallback is honestly source-reviewed.

Select **F3-E4-T3**, Feature 3 / Epic 4, in three dependency-ordered increments:

- **F3-E4-T3-ST1 — strict consumer and artifact migration (current).** Implement
  MULLIGAN_DIAGNOSTICS_V1 keep/bottom V2 lifecycle, procedure facts, actual rule/
  role/count/projection/result/policy-path/evidence checks, bounded diagnostic
  batch validation, shared accounting family extension and transactional
  mulligan-procedure-facts.jsonl export/report/manifest. Dispatch by declared
  family before combat or V1 fields. Keep native invalid/null batches parseable
  with diagnostic issues, partial membership/count unproven, no training/examples
  or reward. Validate known participant/start identity and post-outcome/cutoff.
  Accept only paired explicit mulligan choice/procedure versions with container/
  accounting V2. Producer headers/recording remain unchanged. Meaningful Python
  lifecycle/malformed/order/receipt, legacy/mixed/full-filtered, no-file validation,
  protected-input/output, last-file-race rollback and SQLite spool tests are the
  acceptance gate; fixtures are synthetic consumer evidence, not actual games.
- **F3-E4-T3-ST2 — inactive bounded source/frame.** After ST1 review, implement
  original exact-owner pre-play request gates, one shared admission/512 work,
  bounded 64-item entry/result refs and 16+close evidence, one callback/pending
  frame, identity/permission/retirement/failure isolation. Preserve native smart
  catch/standard behavior; no observation-induced fallback, replay, late reads or
  publication. Native module tests must prove actual pre-mutation alias handling,
  sampled/prefix/invalid/empty/null results and blocked close/control races.
- **F3-E4-T3-ST3 — paired activation gate.** After both halves pass, enable actual
  headers/controller/collector/shared source+writer receipts together; validate
  real full/filtered native artifacts, strict historical-reader refusal and legacy
  bytes/transactions. Do not advertise an unimplemented capability. T4's policy
  stages and engine close/move/forced/final facts remain later native evidence;
  absence at this stage is explicit UNKNOWN/censored, never successful startup.

Each increment is reviewed/committed independently; repair current/prior-scope
bugs before advancing and assign remaining gaps. No new model input, objective,
policy correction, database, benchmark campaign or broader lineage is selected.


## F3-E4-T3-ST1 completion / prior combat authority follow-up selection

[Consumer review](Mulligan-Consumer-Review.md): 553 Python cases pass, including
23 new actual parser/export/spool cases. Forty-three historical streams retain
300 byte-identical artifacts against f7071c8ef44; six synthetic future-family
headers refuse the old reader before artifacts. London KEEP's historical count
is not an additional bottom request. Strict native scalar clocks, family routing,
partial/invalid batch diagnostics, separate procedure facts/receipts and all-file
transactions are reviewed; no current consumer defect remains. Runtime source/
headers still await T3-ST2/ST3, native facts/paths T4 and actual manifest T5.

Source preparation identified a possible earlier-scope revival gap. Select a
bounded **F3-E2-T3-ST2 follow-up** before T3-ST2: reproduce temporary recording
or controller change/restoration on the actual combat capture, including a
blocked optional getter; check shared work and late health/publication behavior.
If confirmed, bind capture to the existing one-way Game/Player permission tokens
rather than re-reading/restoring authority. No new permission mechanism, budget,
policy/check/RNG behavior, public schema, native worker control or model input.
Native callbacks continue exactly; refusal after cutoff is observation-only.
Validate actual capture/recorder/concurrency with existing combat/permission and
new focused regressions, record red/green/source evidence, review and commit
separately. Repair any demonstrated current/prior-scope issue before resuming
F3-E4-T3-ST2's already specified inactive source/frame scope.


## Prior combat authority follow-up completion / F3-E4-T3-ST2 resumed

The [follow-up receipt](../assessments/F3-E2-T3/permission-followup-validation.json)
confirms the old combat restoration bug: 48 cases had nine failures, then all 48
pass with existing one-way Game/Player tokens bound once to each capture. The
broader gate passes 539 Java cases (11 game / 528 desktop). Native callbacks and
exact returned objects remain unchanged; after old-token revocation there is no
resumed optional work, late health or terminal publication. Noops stay open and
fresh questions retain the same State/share/next admission. Copy refusal already
worked. No remaining demonstrated current/prior-scope defect; historical artifact
claims remain pinned to their original producers, with the correction recorded.

Resume **F3-E4-T3-ST2** under its existing inactive-source contract. Execute a
bounded capture-core increment first: exact built-in rule/received origin/role/
count/view and original current controller/brain/format/team/pre-play gates;
unsupported/off/copied/foreign/plain work consumes no State admission or optional
hand traversal. Supported callbacks share one original State ticket and at most
512 optional work/64 items, charged before operations, without retries/refunds.
Use monotonic Game/Player permissions, no borrowed spell/phase or model context;
freeze pre-mutation own hand/batch refs only. Separate closed callback snapshots
from the remaining admitted engine continuation permit and authoritative
retirement, including stage exit, interruption, failed getters and blocked close.
Keep metadata/result/health missingness distinct and release live refs on retire.

Meaningful source-core unit acceptance: real original game/controller/engine
request carriers, KEEP and London/Houston BOTTOM, null/empty/ordered/prefix/foreign/
stale refs, exact-cap and local/shared budget, sampled admission, one ticket/no
reset, capture before native view mutation, actual authority changes/restoration,
noops and blocked returned/throwing getter retirement with no late work/health.
No recorder/headers/collector/configuration path is activated by this core commit.
Review it before the remaining ST2 recorder/pending-frame/native callback adapter,
then ST3 paired activation. Native policy stages/planning/continuation/facts remain
T4; actual whole-game manifest T5 and learning/native policy audits F2/F4.

ST2 source-core boundary detail before implementation: validate service-owned rule
metadata through one final constant-time field-identity check on AbstractMulligan;
never re-run canMulligan/tuck counts or scan Game.getCardState (that method traverses
all zones). This rejects standalone/foreign/stale procedure snapshots before
State admission. Request/view identity plus same-game/non-LKI received card refs
are diagnostic binding, not a legality scan. Fixed original participant IDs are
required transport; optional hand/result reads alone use the shared work permit.

Capture-core review requires two same-item hardening checks before commit: a
same-game/non-LKI object with a received card's ID must not borrow that original
instance's membership, and result capture must not permit an unfrozen entry hand
to be filled after native mutation. Reproduce both against the actual core, then
bind at most 64 exact entry instances by already-read ID during the callback,
without a whole-game scan or identity-hash guess. Clear these bounded live refs
on callback close/retirement; result-first capture closes an unclaimed entry.
Keep both fixes in the current ST2 core owner before proceeding to its recorder.

One final same-core lifetime repair: retaining the request only for later matching
also retains its entire native hand view after the callback. Replace that retained
reference at callback close with an intrinsic root-free identity token on the
final request carrier (same constructor/accessors; no public wire ID/key/version
change). Each request owns its own non-reusable empty token; equal-valued distinct
requests cannot match it. Keep native request fields only during callback capture,
clear the bounded instance bindings and request at callback close, and clear the
token at retirement. Contexts remain borrowed synchronous metadata; no new
registry, hash-based identity guess, policy or permission mechanism is introduced.


## F3-E4-T3-ST2 capture-core completion / remaining frame increment selection

[Core review](Mulligan-Capture-Core-Review.md): 579 selected Java cases pass,
including 40 actual core cases. Three precommit review gaps were repaired before
activation: same-ID other instances cannot borrow received membership; result-first
capture cannot fill a late entry; callback close releases the whole native request/
hand and bounded instance bindings while retaining exact root-free question
identity. All gates/budgets/authority/retirement/failure qualifications and actual
versus unwitnessed boundaries are recorded. No demonstrated current-core defect
remains. Runtime headers/controller/collector/ledger remain unchanged.

Select the remaining **ST2 recorder/pending-frame/native adapter increment** now.
Use one per-original-owner observation object and at most one active callback/
pending frame. Reserve a root-free lease under its lifetime guard; create core/
metadata outside locks; bind only the still-current open lease. Retirement must
bypass paused getters/factories and reject late binding. Do not overwrite an active
or reentrant question. A later actual independent callback may retire a finished
pending frame without inventing the missing engine close.

Wrap the actual native keep/bottom callback once outside its existing smart-policy
catch. Preserve boolean/view/null/alias/mutation/original Throwable and existing
RNG/check/getter order. Prepare immutable source-free STARTED and native terminal
with UNKNOWN policyPath until actual T4 hooks exist; finish callback capture in
finally and retain only bounded pending identity/permit. No new choice ID/association
if STARTED publication failed or was retired. Distinguish source event return from
collector write receipt and close without synthetic success. Use existing choice
namespace and shared typed accounting with finite mulligan boundaries; no new
registry/model/input/worker root. Source/metadata Runtime failures go to health,
never native smart fallback or callback replay; original native failure dominates
secondary observation errors. Use actual native methods and meaningful
publication/factory/sink/retirement/reentrancy/unsupported tests, including the
still-outstanding perspective/format matrix, before committing this increment.

Keep production controller/configuration/header activation deferred to ST3; an
explicit inactive adapter may be driven directly by module tests. Native policy
path/planning/engine continuation/forced/final facts remain T4 and actual full-game
manifest T5. ST2 itself is not complete until its recorder/frame acceptance passes.

The remaining ST2 frame increment starts with a separate small shared-accounting
prerequisite: expose a general source-free V2 factory, retain combatDiagnostics as
a compatibility alias, and extend its fixed finite catalog with exactly
MULLIGAN_KEEP_HAND/MULLIGAN_BOTTOM_BATCH. Legacy V1 stays unchanged; untouched
zero cells remain omitted so old snapshot bytes do not change. The ledger catalog
is not runtime family activation or a header permission. Validate actual new
boundary balances, mixed combat/legacy counts, shared evidence receipts, saturation,
closed-ledger behavior and old-API snapshot bytes in isolated ledger units before
the recorder uses it. Keep this dependency in its own reviewed commit.


## ST2 shared-accounting prerequisite completion

[Accounting receipt](../assessments/F3-E4-T3/accounting-validation.json): 225
selected Java cases pass, including four pure ledger units. sourceFreeDiagnostics
selects the existing V2 shared ledger; combatDiagnostics remains a compatibility
alias. Exactly two mulligan names extend the fixed source-free catalog. V1, absent
cells, active ordering, evidence/collector semantics, merging, saturation and
closure remain intact. Three old-API snapshots are byte-identical under same-JVM
isolated loaders; no cross-JVM Map.of order guarantee is inferred. No runtime
messages/headers or model/policy/budget change. No current prerequisite defect
remains; continue the already selected ST2 recorder/frame/native adapter, keeping
source/lease/factory/native/publication retirement acceptance separate from ST3
activation and T4/T5 evidence/games. This dependency is committed independently.

Recorder implementation detail after the accounting gate: the inactive
AiMulliganObservation instance owns one original controller, the shared V2 ledger,
a root-free preparation lease and one pending frame. It is driven explicitly by
module tests, without attaching to production controller/configuration paths.
A pure preflight rejects unsupported/plain requests without disturbing a finished
pending association; the actual core factory rechecks authority before admission.
Factory and snapshot work stay outside lifetime locks. A lease snapshots existing
read-only Game/Player permissions so restoration cannot rebind an old preparation.
Native callbacks use the original supplied boolean/view boundary once, with
callback-only elapsed timing; metadata Runtime failures remain outside native
smart-policy catches. No new planning ThreadLocal is added: policy stages and the
existing primitive planning classification remain the later T4 native-hook work.

## F3-E4-T3-ST2 completion / planning prerequisite selection

The [recorder review](Mulligan-Recorder-Review.md) closes ST2 **Complete (scoped),
inactive** with 629 Java cases, including 46 recorder cases. Actual native return,
failure, smart catch isolation, source health/receipt distinction, no missing
start/terminal association, reentrancy/replacement, root-free lease and paused
retirement, restoration and Commander/participant/perspective gates pass. No
demonstrated current-ST2 defect remains. No controller/configuration/header has
been activated; T3 itself still needs ST3 actual recording/exports.

Review moves one existing T4 responsibility before ST3 activation: select
**F3-E4-T4-ST1, primitive planning suppression prerequisite**, now. Supported
native keep/bottom scoring is planning within one diagnostic question; it must
not emit nested hypothetical choices once enabled. Reuse AiPlanningSuppression's
boolean classification, with finally restore around only the native callback;
no Game/request/owner in a new ThreadLocal, no nested State/admission or new input
profile. Preexisting planning cannot create a fresh mulligan question. Supported
prepared callbacks remain classified if STARTED publication fails; retirement
cannot clear the marker while native code still runs. Unsupported/unconfigured
calls preserve their existing unmarked behavior; an outer restriction is never
lifted. Validate actual nested selector no-getter/no-admission behavior, real
native return/Runtime/Error/fallback, missing-start and cutoff paths, then ordinary
capture after cleanup. Keep this prerequisite in its own reviewed commit. It
does not add native policy stages, worker lineage or engine facts; those remain
T4 after paired ST3 activation. ST3 remains next after this acceptance gate.

## Planning prerequisite completion / ST3 paired activation selected

F3-E4-T4-ST1 is **Complete (scoped), inactive**:
[receipt](../assessments/F3-E4-T4/planning-suppression-validation.json), 58 focused
cases (11 red before the change) and 679 selected Java cases pass. Existing
primitive suppression covers keep/bottom nested selectors, original native
return/failure, missing start/retirement, outer-marker refusal and cleanup into
ordinary capture. It retains existing UNCLASSIFIED/omittedUnsupported child
accounting, no inferred child denominator or lineage. No demonstrated current
defect remains. The source remains inactive; no production capability is claimed.

Select **F3-E4-T3-ST3 paired activation**, now. Configure the inactive observer
explicitly for original participant controllers before recording, sharing the
already selected source-free V2 ledger. Contextual keep/bottom entry delegates
the existing virtual native method exactly once; plain/base/custom dispatch
retains its behavior and unsupported capture gates. Add both mulligan family
header versions together with their supported choice/accounting container, on
full and filtered streams. Keep current clocks/ordering; no native engine fact
or policy stage is fabricated. Callback terminals remain diagnostic/censored
without the later T4 actual engine close. No new input profile/model authority.

Collector direct close, execution cutoff, control replacement and failed writes
must retire the mulligan preparation/frame outside getter/factory work; actual
successful writes alone create receipts. Verify actual source -> collector ->
writer -> reader/export, full/filtered equality and decisions-only operation,
native null/alias/failure identity, missing-start/control/paused cutoff, receipt
balances and healthy/failed run status. Run clean-source seeded heuristic games
and focused native ingress fixtures, compare original engine event sequence
against the pre-activation source (including shuffles before GAME_STARTED), and
check old-reader header refusal before artifacts plus historical compatibility.
Record source/artifact hashes and actual/unwitnessed limits; review/repair before
closing this increment. T4 owns native stage/continuation/forced/final facts and
T5 the final all-rule/rare-path manifest; do not conflate this gate with either.

ST3 abort-path review identifies a prior shared-ledger loss under existing
**F2-E5-T2** accounting: finishGame merges standalone/source-free snapshots only
after healthy finalization, whereas reactive receipts already merge in finally.
Select a bounded prerequisite follow-up now: reproduce with an actual combat
producer and failing subscriber, retain closed source/write receipts even when
finalization fails, preserve the original failure and run ABORTED status, and
keep scope incomplete rather than certifying successful capture. Verify normal/
timeout/failure finalization remains single-counted. Use the existing finite
ledger; no schema, event/order, callback/native policy or denominator expansion.
Commit separately before resuming ST3 activation. No new mulligan producer or
header is needed to reproduce/validate this earlier-scope defect.

The F2-E5-T2 [follow-up receipt](../assessments/F2-E5-T2/abort-accounting-validation.json)
confirms this defect (22 cases/one red) and closes the bounded repair with 23
passing focused cases. Actual choice/write receipts survive failed finalization;
both ledgers are attempted independently, original/secondary failure identities
and ABORTED status remain visible, scope stays incomplete, and normal/timeout/
exception/idempotence units remain single-counted. Validation compiles the Run
source without pending mulligan headers; no new activation is needed. No remaining
demonstrated current-scope defect. Commit this prerequisite separately, then
resume the already selected F3-E4-T3-ST3 paired activation and broader actual gate.

## ST3 paired source/module increment completion / actual gate

The [activation review](Mulligan-Activation-Review.md) records **802 Java / 553
Python** cases and ten final native controller/collector/writer module cases.
Four strict module streams export with paired artifact equality and old-reader
refusal at the actual mixed header. Setup shares one ledger without reset;
direct/control/execution/failed-writer cutoff retires native frame roots, native
virtual methods remain single calls, and subscriber failures retain actual
receipts/ABORTED status through the separately repaired F2-E5-T2 prerequisite.
No demonstrated current source/module defect remains. The initial compatibility
guard already explicitly refuses the new family; retain container 2 and both
family version-1 keys. No new protocol/profile/policy or worker is introduced.

Commit this independently reviewable paired source/module increment now, with
ST3/T3 still In progress. Then run the already selected clean-source actual gate:
two seeded heuristic games against saved pre-activation controls, actual full/
filtered strict exports and old-header refusal, immutable diagnostic examples/
receipt/source hashes, honest missing native policy/engine evidence, and exact
original engine sequence comparison including pre-GAME_STARTED shuffles. Reuse
the unchanged reader's historical compatibility evidence at its pinned scope;
do not silently repin historical game artifacts. Review/repair before closing
ST3/T3; later T4/T5/T6 and F2/F4/F5 remain separate.

## ST3/T3 actual completion / native policy stages selected

The [actual activation receipt](../assessments/F3-E4-T3/actual-activation-validation.json)
closes ST3/T3 **Complete (scoped)**: clean producer cc5e79d1a94, two NORMAL
heuristic games/four natural London KEEP callbacks, controlled actual native
BOTTOM, eight strict accepted/old-header-refused streams, three paired artifact
comparisons and 1,267 exact original engine events versus pre-activation controls,
including shuffles before GAME_STARTED. Initial gates pass 802 Java / 553 Python;
ten native module cases pass again clean. Reader code is unchanged since ST1's
pinned 43-stream/300-artifact historical gate. No demonstrated current defect.
Natural BOTTOM/all-rule/deadline witnesses, known policy path and actual engine
close/procedure facts are not claimed. Current rows remain censored/diagnostic.

Select **F3-E4-T4-ST2 actual native policy stages**, now. Begin with a bounded
native source/binding inventory and concrete implementation plan, then implement
against it. The two existing PlayerControllerAi native methods must emit actual
SMART/STANDARD/SMART_FALLBACK stages and retain the final path on their terminal,
without extra useSmartMulligan/deck-plan/score/count queries or policy/RNG changes.
Metadata Runtime/Expired must not reach the existing smart catch or replay native
work; original native failures dominate secondary observation failures. Direct
plain or nested native calls, STARTED/EVIDENCE subscriber reentrancy, foreign
threads and an old completed pending frame cannot claim the actual invocation.
Use a bounded one-use original native invocation binding, no global registry or
new Game/request/owner ThreadLocal. Preserve subclass virtual behavior and finally
release callback-only ownership. No new public IDs/keys/version/profile/budget.

Policy evidence uses the existing 16-optional-fact/17-including-close envelope,
same original 512 optional work/shared admission, consecutive ordinals and shared
evidence/writer receipts. A fixed known native path may survive optional evidence
missingness, but no event/health/work may revive after retirement or failed start.
Only native callback execution may supply the path; UNKNOWN remains honest when
not witnessed. Validate actual smart/standard/fallback/error keep and bottom,
native versus observer Runtime/Expired, missing-start/writer/sink/cutoff, one-use/
reentrant/publisher/foreign-thread binding and ordinary post-cleanup behavior.
Review/repair and commit this increment separately. Remaining T4 engine close,
move-routine and scalar forced/final facts require their own concrete selection;
T5/T6/F2/F4/F5 remain unchanged. Stage facts alone cannot close an engine operation.

ST2's [native boundary/implementation plan](Mulligan-Native-Policy-Plan.md) records
the exact keep/bottom query/try/catch/standard source points, one-use private
root-free native method permit, callback-only thread/family ownership and finally
cleanup, prepaid eight-unit optional rows under the existing allowance, failure/
publication retirement semantics and actual-module acceptance. Implement against
this inventory before any engine/procedure-fact work. This adds no wire IDs,
versions, profile, extra native queries or native policy changes.

## Native policy source/module increment completion / actual gate

The [native policy review](Mulligan-Native-Policy-Review.md) records **838 Java
cases**, including 35 native policy and 11 collector cases. Actual standard/smart/
fallback/error/native-versus-observer Expired behavior, exact returns/queries,
one-use thread/family/publisher/nested ownership, optional cutoff/exhaustion and
writer receipts pass. The source review confirms native method bodies are
unchanged after removing observation wrappers/hooks. A review-found validation
gap (explicit native Expired versus observer Expired) is closed in this increment.
No demonstrated current source/module defect remains. Callback elapsed time
includes inline hook overhead, with no pure-policy CPU claim.

Commit this bounded source/module increment independently with ST2 still In
progress. Then execute its clean-source actual gate: actual native controlled
SMART/fallback/error fixtures plus the two seeded heuristic controls, paired
full/filtered strict exports/known path evidence/receipts, old-reader refusal,
original native event order and source/artifact hashes. Do not overwrite the
historical T3 UNKNOWN-path producer/examples. Review before closing ST2 or
selecting later T4 engine/procedure-fact work; no engine close, new input profile,
learner/objective, policy fix or benchmark claim is authorized by stage facts.

## Native policy actual completion / engine continuation selected

F3-E4-T4-ST2 is **Complete (scoped)** after its
[clean-source receipt](../assessments/F3-E4-T4/native-policy-actual-validation.json):
838 Java cases, eleven module cases rerun clean, two NORMAL natural SMART-keep
games, controlled actual standard/smart/native-Expired fallback/Error, sixteen
accepted/old-header-refused streams, seven paired artifact comparisons and
1,267 original engine events equal to T3 controls. No current demonstrated defect
or unassigned current gap remains. Timing/controlled-collaborator/administrative-
timeout qualifications and original producer pins remain explicit; all current
mulligan rows are censored without actual engine close.

Select **F3-E4-T4-ST3 actual engine close and move-routine continuations**, now.
First inventory exact MulliganService/London/Houston source positions and native
receiver/count/view/iterator/error order in a bounded implementation plan. Use
the already typed borrowed contexts and intrinsic request identity, no new public
keys, registry, profile or budget. Observe actual true-keep routine return,
false-keep branch before redraw (closing before London bottom), callback or
continuation Error/Runtime, post-ask cancellation, moveToLibrary return and actual
foreach exhaustion. No move destination, future library order, full redraw
transaction or forced human/AI question is inferred.

Keep callback-closed snapshots separate from the still-original continuation
permit: same admission/512 allowance, bounded per-card optional facts and reserved
mandatory actual close, no late hand repair or revived permission. A missing
start/terminal cannot acquire an orphan close; actual matching close must still
release native roots. Preserve native primary Throwable over secondary observer
errors, all method/query/iterator counts and original rules event sequence.
Collector prepares detached facts outside publication locks and records only
successful writes as receipts. Actual close retires only that frame, allowing
the next independent native question on the same original State.

Meaningful acceptance: actual all-rule service paths, London false keep -> bottom,
Houston bottom without a keep parent, zero/free/signed count, null/alias/mutating
iterator, real move routine/returned value versus destination, native callback/
continuation failures and cancellation, missing publication, sampled/exhausted
prefix/close, control/restoration/cutoff and paused returned/throwing metadata.
Validate actual controller/service/collector/reader plus original event-order
controls; review current/prior bugs before committing. **F3-E4-T4-ST4** scalar
forced/final procedure facts is Planned afterward, with no live hand traversal
for decisions-only output. T5/T6/F2/F4/F5 keep their prior scope.

The [continuation source plan](Mulligan-Continuation-Plan.md) fixes the actual
service/London/Houston context positions, native evaluation and failure ordering,
callback-versus-continuation permit/identity/bounds and real module acceptance.
Execute ST3 in two reviewed increments: typed native engine ingress first (no
trace close before its bridge), then original-frame/collector/reader consumption
and paired actual gate. Neither increment activates ST4 procedure scalars or a
new input/profile/denominator/learning authority.

Current ST3 ingress review item — **keep completed batch publication outside
native error handling** (In progress): a fatal observer error on BatchIterated
was caught as a native bottom-loop error and produced a second Close(ERROR).
Reproduce against actual London/Houston, then move successful exhaustion-context
publication outside the native callback/iteration catch. Native ask/iterator/move
errors still receive exactly one ERROR; original primary failure identity and
secondary observer suppression remain unchanged. Complete this current-item
repair and behavior tests before the ingress commit or source bridge.

## ST3 engine ingress completion / original-frame bridge resumed

The [ingress review](Mulligan-Continuation-Ingress-Review.md) closes this increment
with 68 focused / **870 Java** cases, including 32 new actual service/rule/action
cases. The current review item is Complete: two red London/Houston cases show
fatal completed-batch publication wrongly produced a second ERROR; the successful
publication is now outside the native catch. All original native/secondary failure,
callback/iterator/move, all-rule/free/cancel/off and returned-value contracts pass.
No demonstrated current ingress defect remains. The native engine retains only
its one borrowed request during actual continuation; no observer registry/history.

Commit the reviewed ingress increment independently. **ST3 remains In progress**:
the current collector ignores these contexts, so no new trace close/move facts
are claimed yet. Resume its already selected original-frame/collector/reader
bridge under the continuation plan: pure identity matching and release even if
publication cannot occur, separate callback-closed versus continuation allowance,
bounded original-thread/permitted move projections and mandatory actual close,
real source/write receipts, source failure/cutoff behavior and paired actual/
event-order acceptance. Do not activate ST4 forced/final scalars during this work.

## ST3 original-frame bridge source/module gate

The [continuation bridge review](Mulligan-Continuation-Bridge-Review.md) records
the completed source/module increment: **901 Java cases**, including 23 new
continuation units and eight actual service/collector cases. Twelve dirty-source
fixture streams export successfully; all four derived artifacts match for six
full/filtered pairs. Exact intrinsic identity, original remaining allowance,
reserved close, callback snapshot closure, root release even without publication,
reentrancy/cutoff and actual failed-write receipts pass. No current demonstrated
defect remains. **ST3 remains In progress** until the selected clean-source
actual/module/export/native-order gate; ST4 scalar facts are not yet activated.

## ST3 complete / ST4 selected

**F3-E4-T4-ST3 is Complete (scoped)** after its
[clean-source actual receipt](../assessments/F3-E4-T4/continuation-actual-validation.json):
producer `a28bb983c56`, eight actual module cases, two NORMAL games, sixteen
accepted/old-header-refused streams, eight equal full/filtered artifact sets,
and all 1,267 original native events equal to the policy-stage control (including
pre-start shuffles). Each question has its actual engine close; normal natural
rows lose operation censoring, while trainingReady stays false. Fixtures retain
their controlled-policy/administrative-timeout qualifications. No demonstrated
current defect remains.

Select **F3-E4-T4-ST4 — forced/final scalar procedure facts**, under the
[bounded plan](Mulligan-Procedure-Facts-Plan.md). Capture actual no-ask forced
selection and mirror final-hand event scalars without live hand traversal for
decisions-only output. These records have no choice ID, admission, callback/
evidence receipt or inferred selection/outcome. Review source/modules and then
clean-source paired/export/order evidence before completion. T5 final manifest
follows only after T4 completion; broader lineage and learning remain separate.

ST4 precommit review repair — **original startup permission must precede write**
(In progress). The paused GAME_STARTED writer regression fails (11 cases: ten
pass, one fails): disable/restore during that write lets later scalar publication
borrow a new permission. Pin the original permission before writing; retain it
after successful startup mapping without reacquiring after a cutoff. Complete
this ST4 repair and regression before its source commit or actual gate.

## ST4 scalar source/module completion / actual gate

The [scalar review](Mulligan-Procedure-Facts-Review.md) records **924 Java and
553 consumer tests** passing. A new paused-startup writer regression reproduced
permission acquisition after a disable/restore cutoff; pinning the original
permission before writing fixes it. The review repair is Complete; no current
demonstrated defect remains. Twelve new ingress and eleven collector cases test
actual units, including no live-card walk for decisions-only output, non-AI
participants, both fact-write failures and post-outcome finalization. Thirteen
dirty-source streams export with six matching five-artifact pairs. **ST4 remains
In progress** until its selected clean-source actual/module/game/export/order
gate. No choice IDs/admission/receipts, policy or learning authority were added
to procedure facts. T5 final manifest follows separately.

## ST4/T4 complete / final mulligan manifest selected

**F3-E4-T4-ST4 and T4 are Complete (scoped)** after the
[clean-source actual receipt](../assessments/F3-E4-T4/procedure-actual-validation.json):
producer `8b3eb81cc61`, nineteen real module cases, two NORMAL games, seventeen
accepted/old-header-refused streams, eight matching five-artifact full/filtered
sets and all 1,267 original native events equal to ST3 controls. Forced Houston
selection precedes its independent bottom question; final mirrors retain actual
event scalars and post-outcome censoring. No current demonstrated defect remains.

Select **F3-E4-T5-ST1 — final initial mulligan manifest/epic review** (In progress),
under the [manifest plan](Mulligan-Manifest-Plan.md). Preserve producer pins and
natural/controlled/unwitnessed distinctions; audit exact scope, branch/receipt/
compatibility/bounds/retirement evidence. Close the validation gap of an actual
pre-start administrative TIMEOUT artifact (consumer-only absence tests already
exist), and reconcile the stale active-item pointers in the plan/feature index.
Any demonstrated source defect returns to its current/prior owner before exit.
T6 broader lineage and F2/F4/F5 learning/benchmark choices remain separate.

## T5 pre-start actual-module acceptance

F3-E4-T5-ST1 closes its identified pre-start validation gap at the module level:
three actual Game/run/collector cases (both/full-only/filtered-only) preserve
TIMEOUT, emit no invented start/question/procedure facts, allocate no input State,
retire native frames and keep zero observed receipts with unknown opportunities.
Four precommit streams export with absent start mapping and empty choices,
examples and procedure artifacts. The active-item pointers were reconciled in
the preceding plan update. No production change or current defect is required.
Commit this validation increment independently, then rerun clean-source artifacts
and finish the pinned source/witness/bounds/retirement/epic manifest. T5 remains
In progress; no broader lineage, learning or benchmark scope is activated.

## Initial mulligan/F3 diagnostic completion

**F3-E4-T5-ST1, T5 and initial F3-E4 are Complete (scoped)** after the
[final manifest](Mulligan-Diagnostic-Completion-Manifest.md) and
[receipt](../assessments/F3-E4-T5/manifest-review.json). The final source/witness/
transport/unknowns/bounds/retirement review found no unassigned current defect.
Three new actual pre-start cases/four clean accepted and old-header-refused
streams close the absence-validation gap; startup mapping and opportunities stay
unknown, with no example/choice/procedure invented. Production still matches
`8b3eb81cc61`: the 924-case Java gate and 553 consumer cases remain current;
three new focused cases are additional, not a fictional single-suite rerun.

F3's initial inventory/combat/reactive/mulligan diagnostic milestone is now
Complete (scoped). T6 broader lineage, F2 learning contracts, F4 baseline audits/
benchmark design and F5 objective/pilot retain their explicit owners. No current
recording defect blocks the next design work. **F4-E1-T1 benchmark-charter design**
is next in feature order; actual population/arms/resources/precision remain
choices, with no campaign or model authority inferred from diagnostic completion.

## F4-E1-T1 charter selection / ST1 complete

The already planned ST1→ST2→ST3 design sequence is selected after F3 completion.
[ST1 inventory](Benchmark-Evidence-Inventory.md) is Complete (scoped): current
CLI/profiles/controller overrides, existing two-player A/B harness and historical
cohort limits reviewed. Native draw/timeout/error conflation, still-timed fixed
option, observed start versus seat and per-participant activity/provenance gaps
have F4-E2-T1/F4-E3-T1/F4-E4-T1 owners. No new runtime bug is claimed reproduced
or fixed. **ST2 options are current**, followed by the ST3 versioned draft.
Population input is pending; no arm/deck/seed/budget/campaign/model is selected.

## F4 charter ST2 proposal complete / ST3 current

[Comparison options](Benchmark-Comparison-Options.md) completes F4-E1-T1-ST2
(scoped proposal): two-/four-player Commander versus Constructed population
choices, same-policy qualification then explicit native arms, common-limit versus
fixed-effort/preset resource interpretations, focal-seat/opponent attribution,
exposed historical data, independent blocks and honest censoring/stopping.
No settings or population are selected. Review closes label/authority ambiguity:
MC off can retain smart mulligans, per-player controls already exist, zero-exposure
assigned games stay in the population and the existing fixed option is still timed.
No new unowned design gap remains. **ST3 versioned charter draft is current**;
population input and later E2/E3/E4 prerequisites still block campaign execution.

## Benchmark charter proposal complete / dependent work waits on population

**F4-E1-T1-ST3 and T1 Complete (scoped), design proposal**: the
[versioned draft](Benchmark-Charter-Draft.md) and
[receipt](../assessments/F4-E1-T1/charter-review.json) state settings/claims,
status/resource/schedule requirements, D1–D9 choices and E2/E3/E4/native-baseline
prerequisites. Review found no unowned current design gap. Source findings are
not claimed as new runtime reproductions or silently fixed. No production, tests,
campaign, held-out set, numeric limits or learner changed in this design batch.

The next dependent step needs the user's population answer (two-player Commander,
four-player Commander or two-player Constructed), already requested. Campaign
readiness stays false; arm/opponent/runtime/precision/scoring decisions follow
explicitly. F4 is In progress; F5 stays last. Do not select a default because
the question has been pending. All completed work keeps separate commits.

## Adjacent draw audit: ST1 complete / ST2 selected

**F4-E1-T3-ST1 Complete (scoped)**: [RepeatDraw review](Repeat-Draw-Policy-Review.md),
[receipt](../assessments/F4-E1-T3/repeat-validation.json). Eighteen real native
cases produce thirteen failures before/pass after; **108 selected Java cases**
pass. Request/library repeat bounds, wide arithmetic and unlimited-hand invariant
are corrected while the original RNG draw and safe finite preference remain.
Current upstream retains the branch; scoped PR review found no supersession.
PR-009 logs the native-policy candidate, with no external submission or strength
claim. Review found no current ST1 defect.

**F4-E1-T3-ST2 is current**: actual DrawAi targeted/nontargeted/X/drawback/library/
life guards, finite/unlimited and signed arithmetic cases, followed by an own
regression-backed correction only where demonstrated. This remains independent
of pending D1 population and selects no campaign, corpus or learned policy.

ST2 current-item review gap — library refinement must not increase X or become
negative (In progress). The hand-limit audit also exposes a separate later
`numCards = librarySize - 1` assignment. It can raise an affordable X at short
library margins and become negative in a mandatory empty-library drawback.
Reproduce through actual Blue Sun's Zenith/DrawAi/cost helpers; cap that later
refinement at the already selected nonnegative X before closing ST2. Preserve
actual optional/mandatory, library/life and normal finite-hand branches.

## Adjacent draw audit complete / upstream mulligan baseline audit next

**F4-E1-T3-ST2 and T3 Complete (scoped)**: [DrawAi review](Draw-Ai-Hand-Limit-Review.md),
[receipt](../assessments/F4-E1-T3/draw-validation.json). Isolated primary native
cases show 17 failures in 32; the current-item later-library refinement gap shows
eight failures in 40 intermediate cases. All **40 new DrawAi cases and 148
selected Java cases** pass after correction. Unlimited-hand guards and finite
X arithmetic are repaired; later library safety cannot raise/negate selected X.
Old recording expectations are intentionally updated for actual 2→2 refinement,
with original entry, target reset and actual publication checks retained.

No current T3 defect remains. Upstream source/PR #11486/#12677 overlaps do not
supersede these corrections in the reviewed scope; PR-009/010 are local log
entries only. **F4-E1-T4 is next:** recheck/reproduce the existing upstream
London keep-count proposal, then backport the appropriate correction with
provenance and real native tests. T5/T6 and D1 keep their own dependencies; no
benchmark population, corpus or learner is inferred from these baseline fixes.

## Upstream mulligan backport source/module gate

F4-E1-T4 source/module increment is Complete (scoped):
[review](Mulligan-Keep-Count-Backport-Review.md),
[receipt](../assessments/F4-E1-T4/source-validation.json). Existing upstream
#12713 head `02022a35170d0616261e12690e5915e080eef900` supplies normalization
and companion tutor-storm behavior; local hooks/raw requests are preserved and
subtraction widened. Twenty failures in 55 pre-backport native cases reproduce
the problem; **369 Java cases** now pass. Two-redraw native/collector coverage
retains raw count two and five cards while scorers receive zero pending tucks.
Fifteen dirty-source exports/seven paired artifact sets agree. No current defect
remains. **T4 stays In progress** for committed clean-source export/old-header/
receipt gate. No duplicate upstream PR, corpus, campaign or learner is selected.

## Upstream keep-count backport complete / adjacent bottom audit prioritized

**F4-E1-T4 Complete (scoped)**: [clean-source receipt](../assessments/F4-E1-T4/actual-validation.json),
producer `c43ad1e28fd`, twenty clean actual module cases, two NORMAL exposed
regression games, nineteen accepted/old-header-refused streams and nine matching
five-artifact full/filtered sets. All 1,267 original native events equal the
continuation control for those two games; shuffles stay before GAME_STARTED.
The native loop/scorer/collector gate preserves raw count two/five cards with
zero internal pending returns. No demonstrated current defect remains. Old
artifacts keep producer pins; this is a new corrected baseline, not a campaign.

Reprioritize **F4-E1-T6 before T5**: standard-bottom arithmetic directly shares
the just-corrected mulligan baseline and should be qualified before the broader
worker lifecycle audit. T6 checks actual mutated-hand land counts, identities,
zero/full/large valid batches and upstream supersession, with its own plan,
regressions/review/commit. T5 follows separately; neither task answers D1 or
selects corpus/benchmark/model settings.

## Prior T4 review correction before continuing T6

Follow-up source/PR review found merged #13098 changes the engine keep caller
to pending-return count; controller-only inspection missed that supersession.
T4 receipts/review are corrected, including the mislabeled controller blob.
Retain the tested local controller compatibility fix under current v1 raw-total
semantics. **F3-E4-T7** owns canonical caller/trace contract migration before
implementation; **F4-E1-T8** owns additional upstream classic-keep policy review.
No duplicate upstream PR is proposed and no old producer artifact changes.

T6 source audit also confirms current upstream already has the correct remaining-
land tally in a nonmutating classic helper. Backport its tally only, preserving
current local input-view behavior, with native regressions/provenance. This closes
the prior review discrepancy; T6 remains current and T5 follows separately.
