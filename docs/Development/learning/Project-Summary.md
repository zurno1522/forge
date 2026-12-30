# Forge Commander learning project

Snapshot of `goldfish-trace` at `72ba76fea4c`. Use the [execution plan](Execution-Plan.md) for later decisions.

The goal is to learn how to pilot a Commander deck and eventually evaluate changes to the deck. The first target is The Thirteenth Doctor and Yasmin Khan in a regular four-player pod.

Feature 4 is active. Forge can record decisions, validate one narrow data export and compare its existing heuristics with Monte Carlo search. Search evaluates choices in copies of the current game. It does not learn from previous games. Feature 5 has no trained pilot yet.

| Feature | Scope | Epics | Items | Status |
| --- | --- | --- | --- | --- |
| F1 | Record subordinate choices | 4 | 13 | Delivered in scope |
| F2 | Define the training input and action contract | 6 | 27 | Delivered for one family |
| F3 | Expand decision coverage | 4 | 21 | Delivered for diagnostics |
| F4 | Establish learning benchmarks | 4 | 28 | In progress |
| F5 | Build a narrow learned pilot | 4 | 1 | Planned |

The register covers all 86 engineering or design tasks and four user stories across 22 epics. Each item appears once under its primary owner. The separate search breakdown expands F4-E4-T5. Subtasks and historical COV, HARD, OPT and PR references do not increase the total.

Delivered covers the named scope, including audits and experiments. Design complete covers a specification only. Partial records a completed subset. Planned and deferred items are outside the current implementation. Blocked means a prerequisite is missing. The tasks differ in size, so their count is not a completion percentage.

## Work ahead

| Owner | Stage | What remains |
| --- | --- | --- |
| F4-E4-T5-ST5f.3e.6c | Proposed next | Measure how often the approval limit hides unexplored entries in live games. Ten repeats hid another play in a fixture. Do not increase the limit from that example alone. |
| F4-E4-T5 and T1 | Search reliability | Check consistent choices on comparable positions with independent samples. The initial 85% and preferred 90% are repeatability goals. They say nothing about the chance of winning. |
| F4-E2-T1 and F4-E3-T1 | Before evaluation | Freeze deck revisions, matchup purpose, held-out seeds and a practical run size. Decide what win-rate improvement and missing-game rate are acceptable. The aim is a useful evaluation in one to two weeks when feasible. |
| F5-E1-T1 | Before learning | Choose one supported decision and justify its learning signal, fallback and evaluation criteria. A game win cannot tell us which individual actions were good. |

## First matched Commander pair

The first matched research pair used seed 4460490879017, block 6, rotation 2. Doctor/Yasmin started in seat three in both games. Atarka, Y’shtola and Emmara used heuristics. The focal player received 90 seconds per priority decision in both arms. Every opponent received five.

| Focal policy | Game | Process | Focal calls | Longest call | Winner |
| --- | --- | --- | --- | --- | --- |
| Monte Carlo | 54.32 s | 68.77 s | 427 | 6.014 s | Y’shtola |
| Heuristic | 23.14 s | 34.80 s | 300 | 0.291 s | Atarka |

Both games finished normally on build 67d276b8c82. The Doctor lost both. Each game used a fresh JVM home. This verifies assignment, timing and outcome collection on one seed. It cannot establish relative strength.

All 12 Monte Carlo searches compared scored alternatives. Eleven used pruning. The picker retained nine choices, changed one action and changed two targets. All 86 rollout attempts scored, with 157 copied follow-up decisions. The heuristic control performed no Monte Carlo searches.

The median time to score the first pair was 527 ms. The longest first pair took 2.64 seconds. Full searches took up to 5.73 seconds. Local search deadlines were off. The copied AI, game and process limits remained 2, 900 and 960 seconds respectively. Production settings were unchanged.

## F1 · Record subordinate choices

**Delivered in scope.** Follow a choice from the question Forge asked to the answer, the attempted action and the engine result. Coverage depends on the card and callback.

[Epic acceptance criteria and detailed subtasks](Feature-1-Subordinate-Choices.md)

### F1-E1 · Chooser and lifecycle

Identify who decided, when the choice began and how it ended.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F1-E1-T1 | Capture the chooser and stage | Delivered | Record original callbacks, including standalone choices, so the analyst can distinguish a return from a missing answer. |
| F1-E1-T2 | Close callbacks and publication correctly | Delivered | Keep assessment and parent records tied to the right invocation through errors, limits and publication. |

### F1-E2 · Targets, entities and modes

Recover the actual choices offered by the supported card effects.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F1-E2-S1 | Inspect target and entity choices | Delivered | Compare observed card, player, zone and ability options with the answer and subsequent targeting changes. |
| F1-E2-S2 | Inspect mode plans | Delivered | Track offered modes, order, repeats and stored selections so a revised plan remains distinguishable from its first draft. |
| F1-E2-T1 | Record optional choices during resolution | Delivered | Follow an optional sacrifice through the offer, refusal or selection, interruption and application. This supplies the first reusable adapter. |
| F1-E2-T2 | Identify commander return choices | Deferred | After calibration, separate the owner's decision to move a commander from the final destination. A generic confirmation warning cannot tell us the answer. |

### F1-E3 · Quantities and payments

Distinguish what the player proposed from what the game actually spent or applied.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F1-E3-S1 | Inspect numbers and X | Delivered | Connect the received range and chosen number to the eventual assignment. A final X value alone loses that history. |
| F1-E3-S2 | Inspect payments and repeated picks | Delivered | Retain successive selections, counts and discarded proposals so analysts can reconstruct relevant payment decisions. |

### F1-E4 · Execution links and trace integrity

Make the path from a recorded decision to an attempted play and resolution trustworthy.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F1-E4-T1 | Link actions to engine events | Delivered | Correlate decision, action, target and stack identities when proved. Distinguish a successful submission from a resolved effect. |
| F1-E4-T2 | Protect event and export integrity | Delivered | Preserve event order, copied identities and lifetimes. Handle missing piece types, surface subscriber failures and retain incomplete runs in validated exports. |
| F1-E4-T3 | Support long simulations | Delivered | Use signed 64-bit identifiers with their run and game scope to prevent ambiguity in long traces. |
| F1-E4-T4 | Snapshot text and numbers safely | Delivered | Protect Unicode boundaries and detach numeric values so later mutations cannot change the published record. |
| F1-E4-T5 | Carry engine context across callbacks | Delivered | Pass typed, short-lived request metadata to supported controllers so combat, priority and mulligans can share reliable origins. |

## F2 · Define the training input and action contract

**Delivered for one family.** The first supported export covers a player choosing how many cards to draw up to a limit. General exports still carry trainingReady=false.

[Epic acceptance criteria and detailed subtasks](Feature-2-Training-Contract.md)

### F2-E1 · Allowed observations

Specify what the chooser could know before acting and prevent hidden information from leaking into a model.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F2-E1-T1 | Capture a permitted view | Delivered | Separate visible information, partial observations and missing state at the original decision boundary. |
| F2-E1-T2 | Specify draw-count inputs | Design complete | Define the chooser's perspective and timing for a self-draw request before accepting examples. |
| F2-E1-T3 | Capture the effective hand limit | Delivered | Supply V31 hand-size restrictions, including unlimited hands, so the model can distinguish different draw situations. |
| F2-E1-T4 | Define combat inputs | Planned | Specify visible combat state, local identifiers and timing before attacker or blocker assignments change the board. |
| F2-E1-T5 | Define reactive inputs | Planned | Specify allowed stack information and response options before target planning. Exclude later results. |
| F2-E1-T6 | Define mulligan inputs | Planned | Limit learning to the player's permitted opening-hand view and relevant redraw rules. |
| F2-E1-T7 | Represent card and deck roles | Planned | Explore reusable roles and archetypes so a future pilot can recognize strategically similar cards and decks. |
| F2-E1-T8 | Represent opponent knowledge | Planned | Separate public commanders, agreed disclosures and fallible expectations from hidden deck lists and hands. |

### F2-E2 · Request meaning and constraints

Establish the exact question a recorded answer addresses.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F2-E2-T1 | Capture request context | Delivered | Record supported bounds, roles, payment constraints and progress so repeated prompts keep their original meaning. |
| F2-E2-T2 | Limit draw semantics to the request | Design complete | Define what the number means at choice time. Replacement effects can change how many cards are actually drawn. |

### F2-E3 · Action domains and bindings

Identify selectable options and their meaning before exposing them to a model.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F2-E3-T1 | Audit candidate decision families | Design complete | Compare visible inputs, action sets and missing evidence. Recommend one bounded draw family for initial implementation. |
| F2-E3-T2 | Bind the native draw request | Delivered | Emit and validate V30 proof of the caller, chooser and allowed range so an unrelated number choice cannot enter this family. |
| F2-E3-T3 | Review visibility during resolution | Design complete | Specify when a sacrifice pool or its answer must be withheld. Diagnostic capture alone confers no model access. |

### F2-E4 · Example eligibility and versions

Accept examples only when their meaning, provenance and compatibility can be verified.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F2-E4-T1 | Validate recorded decisions | Delivered | Check schema, identities, truncated sequences and legacy records so later tools can reject incompatible evidence. |
| F2-E4-T2 | Define family eligibility | Design complete | Specify capability versions and explicit refusal reasons for draw examples, with outcome association kept optional. |
| F2-E4-T3 | Export eligible draw examples | Delivered | Validate and publish the opt-in draw dataset and manifest together. The documented live check accepted eight requests and refused four. |

### F2-E5 · Coverage and availability

Make the evidence missing from a trace measurable.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F2-E5-T1 | Report input coverage | Delivered | Report observed components, omissions and unknowns by turn and decision boundary using explicit denominators. |
| F2-E5-T2 | Account for controller activity | Delivered | Reconcile original invocations with recorded parents, targets, searches and publication losses. |
| F2-E5-T3 | Bound admission over a game | Delivered | Provide the default prefix and optional deterministic sampling with V29 evidence of which records were admitted. |

### F2-E6 · Capture cost and ownership

Determine whether observation and export are practical without distorting game behavior.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F2-E6-T1 | Attribute capture costs | Delivered | Profile observation production and export stages to identify where the work occurs. |
| F2-E6-T2 | Batch string writes | Delivered | Reduce writer overhead while retaining identical bytes, Unicode handling and failure behavior. |
| F2-E6-T3 | Reuse detached data | Delivered | Reduce repeated copying of trusted immutable containers while protecting against later mutation. |
| F2-E6-T4 | Measure resource and lifetime checkpoints | Delivered | Measure CPU, memory ownership, shared objects and retirement at named boundaries. These measurements have a defined workload. |
| F2-E6-T5 | Separate CPU and JVM effects | Deferred | Reopen when matched workloads can answer a concrete question about compilation, warm-up or timing variability. |
| F2-E6-T6 | Repeat resource tests independently | Deferred | Use another host and runtime with the same controls before generalizing performance claims. |
| F2-E6-T7 | Design transient peak measurement | Deferred | Specify how to identify owners and live objects between snapshots before claiming an exact memory peak. |
| F2-E6-T8 | Reassess observation construction | Deferred | Revisit canonical ordering or construction only if a material gain can preserve visibility and output semantics. |

## F3 · Expand decision coverage

**Delivered for diagnostics.** Forge now records combat, responses and mulligans. Each family still needs its own permitted learning inputs and actions before it can train a pilot.

[Epic acceptance criteria and detailed subtasks](Feature-3-Decision-Coverage.md)

### F3-E1 · Decision boundaries

Locate the point where a genuine choice occurs and distinguish it from repair or automatic processing.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F3-E1-T1 | Inventory existing evidence | Delivered | Map controller entry points and final engine facts to expose which intervening decisions were missing. |
| F3-E1-T2 | Audit branches and define coverage | Delivered | Map fallbacks, bypasses, shared lifetimes and required witnesses for all three diagnostic families. |

### F3-E2 · Combat decisions

Explain how attack and block plans turn into declarations, ordered assignments and damage.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F3-E2-T1 | Design combat recording | Design complete | Define actors, requests, ordering, damage and commitment boundaries so the record can identify who made each decision. |
| F3-E2-T2 | Pass combat requests to controllers | Delivered | Introduce contextual entry points while preserving existing dispatch and behavior. |
| F3-E2-T3 | Record and consume combat events | Delivered | Pair the recorder and validated V2 reader so requests, returns and incomplete records survive export together. |
| F3-E2-T4 | Trace declarations and commitment | Delivered | Record assignment, search, timeout and repair stages through the engine's final attacker or blocker declaration. |
| F3-E2-T5 | Trace ordering and damage | Delivered | Relate order, insertion and allocation questions to applied damage while preserving the actual decision maker. |
| F3-E2-T6 | Verify combat coverage | Delivered | Reconcile real games, controlled edge cases, filtering and legacy compatibility. Record remaining coverage limits. |

### F3-E3 · Reactive priority

Distinguish a deliberate pass from a missing response, a failed evaluation or a rejected play.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F3-E3-T1 | Design response and pass records | Design complete | Define who owns a priority window, a search and its result when the stack or active player changes. |
| F3-E3-T2 | Pass priority context to controllers | Delivered | Introduce the engine request and preserve dispatch before activating the recorder. |
| F3-E3-T3 | Record response decisions | Delivered | Implement the V2 lifecycle, collector and strict reader so complete and interrupted decisions stay distinguishable. |
| F3-E3-T4 | Trace candidate evaluation | Delivered | Attribute actual heuristic checks, worker activity, candidate sources and search handoffs to the originating evaluation. |
| F3-E3-T5 | Verify reactive coverage | Delivered | Check real full and filtered artifacts, compatibility, branch witnesses and remaining gaps. |
| F3-E3-T6 | Extend nested planning history | Planned | Define how a nested planning choice can be attributed to a specific assessment and worker without guessing. |

### F3-E4 · Opening hands and mulligans

Explain why a player kept, redrew or placed cards on the bottom of the library.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F3-E4-T1 | Define pregame decisions | Design complete | Specify the hand request, redraw rule, count meaning and record lifetime before normal turns begin. |
| F3-E4-T2 | Pass mulligan rule context | Delivered | Supply built-in rule metadata to existing controller entry points while preserving behavior. |
| F3-E4-T3 | Record and validate opening choices | Delivered | Pair V2 capture and consumption, including game headers, interrupted starts and limits on recording copied planning. |
| F3-E4-T4 | Trace actual mulligan policy | Delivered | Record smart and fallback paths, redraw continuations, bottoming and observed procedure facts. |
| F3-E4-T5 | Verify mulligan coverage | Delivered | Check native games and rare rule paths, pre-start ordering, bounds and missing evidence against the declared scope. |
| F3-E4-T6 | Extend redraw and planning history | Planned | Connect later movements and nested choices to their exact cause where the engine can supply proof. |
| F3-E4-T7 | Migrate London keep counts | Planned | Version the upstream change from total cards to tuck to cards still pending, preserving the meaning of older trace files. |

## F4 · Establish learning benchmarks

**In progress.** Measure how reliably each strategy plays a four-player Commander pod, then compare outcomes under a declared schedule, time policy and uncertainty rule.

[Epic acceptance criteria and detailed subtasks](Feature-4-Learning-Benchmarks.md)

### F4-E1 · Baseline strategies and charter

Give a future learned pilot a credible comparison by specifying the experiment and checking native AI behavior.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F4-E1-T1 | Draft the benchmark charter | Design complete | Inventory existing evidence and propose comparison arms, population, resource controls and the claims the results could support. |
| F4-E1-T2 | Correct optional draw decisions | Delivered | Use the actual hand limit when evaluating an optional draw so a faulty baseline does not distort the first supported family. |
| F4-E1-T3 | Check repeated draw and X decisions | Delivered | Correct nearby repeat-count and draw heuristics, including a library-size check that could increase X. |
| F4-E1-T4 | Correct London keep-count handling | Delivered | Apply the compatible count fix while retaining the old trace meaning. F3-E4-T7 owns migration to the newer convention. |
| F4-E1-T5 | Audit evaluation worker lifetime | Delivered | Reproduce a worker mutating the game after a timeout. This establishes why the runner must contain failed games. |
| F4-E1-T6 | Correct bottomed land accounting | Delivered | Avoid subtracting selected lands twice when choosing multiple cards to put back. |
| F4-E1-T7 | Keep winning attack assignments | Delivered | Carry the selected attackers through an immediate simulated win so the controller can actually declare that attack. |
| F4-E1-T8 | Review upstream mulligan policies | Partial | Inventory upstream changes and qualify the free-artifact mana check. Other classic policy changes need separate review. |
| F4-E1-T9 | Design deck-aware comparisons | Design complete | Separate opponent strategy from time allowance and keep policies reproducible for a fixed four-player matchup. |
| F4-E1-T10 | Correct target-specific doubling | Delivered | Evaluate each target's current power or toughness so the heuristic estimates the actual pump effect. |
| F4-E1-T11 | Prevent double spending on convoke | Delivered | Reserve creatures already tapped for convoke when forecasting mana, including Jaspera Sentinel's additional tap cost. |
| F4-E1-T12 | Preserve distinct play permissions | Delivered | Remove duplicate expansions of one grant while retaining real alternative costs and independent permissions for exiled or commander cards. |
| F4-E1-T13 | Forecast attack-trigger doubling | Delivered | Apply Thrakkus-style boosts to affected attackers so combat predictions match the resolved stat changes. |
| F4-E1-T14 | Count the pending non-hand spell | Delivered | Include a qualifying Surge of Brilliance in its own draw estimate so library-risk checks use the right cast count. |
| F4-E1-T15 | Preserve land activators | Delivered | Evaluate conditional and reflected mana using the right player without changing the original lands' stored abilities. |
| F4-E1-T16 | Copy departed commander references | Delivered | Preserve identities and historical damage when a player leaves so a multiplayer rollout can still copy the board. |
| F4-E1-T17 | Clean up copied stacks on departure | Delivered | Resolve the correct host for a departing player's stack objects when the copied cast record is missing. |
| F4-E1-T18 | Protect the intended attacker | Delivered | Keep the Rogue's Passage target available to attack and account for mana filters when checking payment. |
| F4-E1-T19 | Propagate tighter AI deadlines | Delivered | Pass the earlier deadline to nested spell and attack workers so changing threads cannot silently extend a decision. |

### F4-E2 · Deck corpus and rotation

Prevent known games, deck revisions or favorable seating from biasing evaluation.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F4-E2-T1 | Separate development from evaluation | In progress | Pin decks, printings and seed history. Rotate seats, record who starts and audit overlap. The challenge pod is chosen. Balanced power and reserved evaluation assignments remain open. |
| F4-E2-T2 | Test transfer to different lineups | Planned | Freeze a comparable opponent pool, rotate matchups and reserve unseen families before making claims beyond one pod. |

### F4-E3 · Outcomes and uncertainty

Measure wins, reliability and uncertainty without rewarding failures or treating correlated games as independent.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F4-E3-T1 | Define scoring and study size | In progress | Score verified outcomes, keep unknowns in the bounds and compare paired seed blocks. Finalize meaningful improvement, tolerable losses and a feasible run size before confirmation. |
| F4-E3-T2 | Diagnose matchup and card effects | Planned | Break down results by pod and pilot. Require a controlled substitution to attribute a difference to a card. |

### F4-E4 · Campaign execution and evidence

Prove which code and strategy ran, how long each decision took and what happened to every scheduled game.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F4-E4-T1 | Qualify the runner and host | In progress | Pin builds, decks, policy assignments and budgets. Profile CPU, copying and long turns. Verify actual searches and refine feasible operating limits. |
| F4-E4-T2 | Design worker containment | Design complete | Choose how to isolate a game after an abandoned evaluation so a late worker cannot contaminate later games. |
| F4-E4-T3 | Enforce per-game isolation | In progress | Run supervised child processes, verify release and exit and preserve failures. Recovery passed on the reviewed WSL2 system. Wider host qualification remains limited. |
| F4-E4-T4 | Manage campaigns using files | Delivered | Pause and resume between games, verify receipts and refuse unsafe retries after supervisor loss. Restarting an in-flight game is outside scope. |
| F4-E4-T5 | Measure Monte Carlo decisions | In progress | Track competing scores, pruning, overrides, failed copies, skips and real costs. Compare strategies with the same focal ceiling before recommending production changes. |

## F5 · Build a narrow learned pilot

**In progress (charter complete; implementation authorized).** [Pilot-Charter-Value-Estimator-V1.md](Pilot-Charter-Value-Estimator-V1.md) defines the 4-seat Commander position-value GBDT pilot (`VALUE_STATE_V1`, 72 permitted features, additive blend inside `FlatMonteCarloPicker.scorePosition`, deterministic heuristic fallback). No trained weights or strength gain exist yet.

[Epic acceptance criteria and detailed subtasks](Feature-5-Narrow-Learned-Pilot.md)

### F5-E1 · Pilot scope and objective

Choose a learnable decision, allowed evidence and a success criterion tied to the benchmark.

| ID | Task or story | Status | Contribution |
| --- | --- | --- | --- |
| F5-E1-T1 | Define the pilot charter | Delivered (design) | Approved 4-seat Commander position-value GBDT pilot (`VALUE_STATE_V1`) inside `FlatMonteCarloPicker.scorePosition`, with frozen `M` vs `M+Value` challenge-pod arms and two-stage F4 qualification thresholds. |

### F5-E2 · Engine adapter and fallback

Delivered (`F5-E2-T1`). Pure-Java `ValueModel` GBDT JSON scorer inside `FlatMonteCarloPicker.scorePosition` with additive calibrated residual (`PROB_CENTERED` / `LOGIT_CENTERED`), deterministic fallback to pure heuristic (`weight = 0`) on corrupt/missing/mismatched checkpoint or non-4p Commander states, and `M/MV` wiring in `CommanderBenchmarkChild`.

### F5-E3 · Training and checkpoints

Delivered (`F5-E3-T1`). Offline Python 4-class softmax GBDT trainer (`lightgbm`/`sklearn`/zero-dep `pure`), block-level 80/20 split, temperature calibration, `VALUE_GBDT_V1` export, `prepare_pilot_run.py`, and live Java-vs-Python numerical parity test (`tools/value-pilot/`).

### F5-E4 · Qualification and rollout

Ready (`F5-E4-T1`). Run WSL2 collection (`150–250` fresh dev blocks via `prepare_pilot_run.py --collect` + `campaign.py --workers 3`), train `value-v1.json`, qualify on a `32–64` block Stage 2 `M/MV` dev screen, and open frozen ~636-block `+8pp` Stage 3 held-out confirmation if positive.

## F4-E4-T5 · Search work in detail

These are grouped milestones and open follow-ups within one task. The full experiment history is in the [search review](Adaptive-Search-Budgeting.md).

| Subtask | Status | Work | Finding or purpose |
| --- | --- | --- | --- |
| ST1–ST3 | Delivered | Define and verify comparison evidence | Check that competing lines both scored in a shared round. Counting rollout attempts alone can overstate coverage. |
| ST4a–c | Delivered | Trace recommendations to submissions | Separate unavailable searches, actual selection, later checks and submitted actions. |
| ST4d and ST4d.1 | Delivered (safety); policy deferred | Harden and test loyalty fallback | Skip `invalid`, `pruned` and zero-count lines and retain `bestDiff` across valid loyalty extras. Native tests pass. Leave raw sum `diff` vs mean `diff / pairs` open unless unequal pair counts appear. |
| ST4e.1–7 | Delivered | Check copied-game reliability | Reject failed simulated actions, timeouts and worker errors as scoring evidence. Preserve distinct failure reasons. |
| ST4e.5 and ST4e.5a | Delivered | Preserve foretold and plotted exile state | Restore `turnInZone` and copy plotted flags without firing `BecomesPlotted` triggers in `GameCopier.addCard`. |
| ST4e.5b | Deferred | Copy `exiledSA`, `prepared` and `turnInController` | Defer until a benchmark deck exercises warped, prepared or controller-turn-dependent cards. |
| ST5a–c | Delivered | Establish a common time policy | Measure follow-up work on copies and specify the same allowance across deck strategies. |
| ST5d | Delivered | Study depth, pruning and cost | Compare first pairs, later rounds, ranking changes and board complexity in bounded and deadline-free diagnostics. |
| ST5e.1–4c.5 | Delivered | Compare candidate budgets | Study 450, 750 and 1,500 ms requests and 2–5 second turn limits in separate trials. Retain the production defaults. |
| ST5e.4c.6 | Deferred | Test pause eligibility | When bounded testing resumes, separate clipped calls from genuinely slow searches before tuning the pause rule. |
| ST5e.5a–5d.3 | Delivered | Assess repeatability | Examine fixed positions, heuristic bonuses and independent sample design. Treat 85% as the initial agreement goal and 90% as preferred. |
| ST5e.5d.4a–c | Delivered | Verify native selection parity | Verify two-option numerics and native fixed-position exits (hold 0/1, target-override, two nonzero winners, early win, failures, pruning and majority veto). |
| ST5e.5d.4 and ST5e.5e | Deferred | Validate live repeatability | Live Commander experiment and separate warm-up streams with F4-E4-T1-ST74.4 await sampling/resource decisions. |
| Pruning parity, RNG and target fixes | Delivered | Isolate revalidation RNG and restore targets | Isolate rollout and `buildCandidates` revalidation RNG, restore `TargetChoices` on exit when `targetVariants > 0` and verify Doctor 6/2+7/3 pruning ON (4+2) vs OFF (6) parity 34/34 (2.3×–2.4× search speedup). |
| ST5f.1–2a | Delivered | Record research timings | Measure priority, search, rollout and copied decisions without local search deadlines. Keep the outer watchdogs. |
| ST5f.3a–b | Design complete | Plan matched strategy comparisons | Align absolute seats and seeds. The 29-block schedule preview checks assignments only. |
| ST5f.3c.1 | Delivered | Read earlier matched receipts | Keep incomplete pairs visible and label the original 5 versus 90 second setup as a combined strategy and clock comparison. |
| ST5f.3c.2 and .2a | Delivered | Equalize focal priority ceilings | Register the same focal seat under both policies, verify 90 versus 5 seconds by seat and isolate the game homes. |
| ST5f.3d | Delivered | Verify one matched pair | Run Doctor/Yasmin in seat three on one build. Verify the starting seat, actual policy, clocks and both results. |
| ST5f.3e.1 and .1a | Delivered | Protect different flashback payments | Keep printed and granted costs distinct even when cast descriptions match. |
| ST5f.3e.2 | Delivered | Apply the width limit after merging repeats | Prevent identical activations from crowding a different approved spell out of an overfull shortlist. |
| ST5f.3e.3 | Delivered | Check the revised shortlist in a game | The earlier V15 game produced 28 comparisons. It preceded the alternate-target repair and remains separate. |
| ST5f.3e.4 and .4a | Delivered | Compare targets for one ability | Let one play compare legitimate opposing targets. Preserve the shortcut for a single legal victim. |
| ST5f.3e.4b | Conditional | Measure target enumeration overhead | Check for additional work if target-heavy priority calls become slower. |
| ST5f.3e.5 | Delivered | Review guard ordering | The actual worker already rejected duplicate Isamaru. Both other creatures survived, so no guard change was warranted. |
| ST5f.3e.6 and .6a | Delivered | Demonstrate the approval cutoff | At the default width, ten repeat approvals could hide a later Assassin or a discovery option. The live frequency is unknown. |
| ST5f.3e.6b | Design complete | Define early-stop measurements | Count unseen entries separately from timed-out evaluations and distinguish raw approvals from discovery capacity. |
| ST5f.3e.6c | Delivered | Measure early stops in real games | Verified through `.3` on Doctor 7/3 (`V17`); `.6d` widening deferred until repeated early stops appear. |

## Source guide

- [Roadmap](../Simulation-Learning-Roadmap.md)
- [Execution plan](Execution-Plan.md)
- [Legacy work map](Legacy-Work-Map.md)
- [Search and worker reviews](Adaptive-Search-Budgeting.md)
- [Runner qualification](Commander-Runner-Qualification.md)
- [Deck selection and rotation](Commander-Corpus-and-Rotation.md)
- [Outcome analysis](Commander-Outcome-Analysis.md)
- [Matched pair report](../assessments/F4-E4-T5/research-matched.json)
- [Potential upstream work](../Upstream-PR-Candidates.md)
