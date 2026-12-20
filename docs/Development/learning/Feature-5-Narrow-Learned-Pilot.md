# F5: Build a narrow learned pilot

Status: **Planned**. No learned policy, trainer, model-serving adapter or accepted
learning improvement has been implemented. This document defines the feature's
epics; it does not select a model/framework, authorize training, change recording
schemas or make existing `trainingReady=false` exports eligible for learning.

## Outcome and place in the project

Make one explicitly supported decision type controllable by a versioned learned
policy in real Forge games, retaining engine legality checks and an existing-AI
fallback. Train and evaluate it under the earlier features' contracts, then state
whether it meets the predeclared criterion. A completed game proves integration;
it does not by itself prove stronger piloting or learning beyond the teacher.

F5 remains the last feature in the five-feature roadmap. Its implementation
depends on the applicable F2 training/action contract, the agreed earlier F3
coverage milestone and F4's accepted benchmark version. The [challenge pod](Commander-Corpus-and-Rotation.md#benchmark-purpose)
can support pilot development without a balanced-pod qualification.
Evidence from that pod supports a claim about that matchup alone.
A narrow pilot scope can use heuristic fallback for other decisions, but cannot quietly reorder the
project or declare those earlier features complete. Any change to the agreed
milestones belongs in the top-level plan before implementation.

Non-goals are solving every card or decision family, replacing the rules engine,
granting hidden-information access, inferring all legal actions from heuristic
candidate lists, updating weights silently during a game or promising a minimum
win-rate gain before the benchmark design exists.

The user's [current direction](Benchmark-Scope-Decisions.md) targets four-player
Commander and initially known decks/matchups, with winning as the best outcome
and interest in deck-aware advantage/transfer. This does not yet select a learned
family, architecture, card taxonomy or weighted reward. F2-E1-T7 owns proposed
representations; F4-E1-T9 owns native/comparator opponent strategy; F4-E3-T1 owns
benchmark outcome versus diagnostic value. F5-E1-T1 must justify any intermediate
training signal and check for proxy exploitation before training.

## Epic tree

### F5-E1: Bounded pilot scope and learning objective

Status: **Planned**; implementation is blocked by the earlier-feature contracts.

Contribution: select a learning problem small enough to implement and evaluate
honestly, with a stated source of supervision and a clear connection to piloting.

Deliverable: a pilot charter identifying one decision family, supported cards/
formats/perspectives, observation/action capability versions, native fallback
boundaries, inference limits, dataset requirements and the chosen objective.
Decide whether initial training imitates valid existing choices, learns a value
or policy from another justified signal, or uses an explicitly designed search/
reinforcement approach. Those are alternatives to evaluate, not a framework or
architecture silently chosen by this plan.

Acceptance: every training target has a documented meaning and source. A game
win is not a label that every chosen action was good. Existing Monte Carlo
summaries are not per-candidate target distributions. Imitating the current
heuristic may validate the pipeline without establishing improvement beyond it.
The supported action domain is authorized by F2; missing or diagnostic-only
alternatives are not invented. Required data gaps and resource constraints have
owners before implementation tasks become ready.

Dependencies: F2's scoped eligibility, bindings and action contract, applicable
F3 delivery, and F4's comparison/metric decisions.

#### F5-E1-T1: Define the pilot charter and objective

Status: **Blocked** by those dependencies. This is the only instantiated F5 task;
implementation stories and subtasks are not yet defined because their scope
depends on the family, objective, data and runtime decisions.

Task output: a reviewable selection rationale, supported/unsupported matrix,
data and objective specification, fallback/resource boundaries and benchmark
acceptance references. Record unresolved choices rather than filling them with
an assumed neural architecture, Python framework, training schedule or model
size. Completing this design task does not mean a model was trained or evaluated.

### F5-E2: Policy-to-engine adapter and fallback

Status: **Planned**.

Contribution: let a model participate in an actual engine decision without
weakening legality or making failures change game execution unpredictably.

Deliverable: a versioned inference request/result contract and runtime adapter
that use F2's permitted observations and authorized action domain. Specify
request lifetime, action-token mapping, model/checkpoint identity, supported
families, resource deadlines and behavior for unavailable input, unsupported
scope, stale or invalid results, inference failure and timeout. Transport and
in-process versus external serving remain decisions for this epic.

Acceptance: diagnostic IDs and privileged trace fields are not model features.
A returned token maps to the current request's engine operation; it cannot bind
to a stale decision or another game. Engine checks remain authoritative, and the
defined fallback produces one actual selection/execution rather than duplicating
an action or replaying a callback after side effects. A legal action can still
fail later; execution/resolution facts retain their current meanings. The run
records which policy actually controlled a decision and why fallback occurred,
with a deliberate schema/migration design for any new capability. Existing engine
event ordering, including pre-start shuffles, remains an acceptance requirement.

Dependencies: F5-E1, F2 action/observation capability and F1/F3 lifecycle evidence.
Detailed adapter stories are created after these inputs settle its boundaries.

### F5-E3: Training and checkpoint lifecycle

Status: **Planned**.

Contribution: make recorded experience cause an explicit, reproducible update
that can be loaded by a later game. Running more simulations alone does not
implement a learner.

Deliverable: a dataset-to-training design and then implementation for the chosen
objective, including versioned feature/label transforms, split/manifest bindings,
reproducible job settings, model/dependency requirements, validation/checkpoint
selection, resumability and checkpoint loading compatibility. Fix the policy for
a game or declared evaluation cohort; weight updates happen at explicit training
boundaries with recorded lineage. Resource limits must fit the chosen runtime.

Acceptance: only data eligible under the selected F2 capability enters training.
All decisions from a game retain their F4 partition, and validation/test roles
cannot be repurposed after outcomes are examined. Hidden state, later reveals,
outcomes and deck/build diagnostics cannot leak into policy inputs through a
transform. The objective handles partial/censored information as specified; no
inverse-sampling correction or counterfactual value is inferred from an admission
receipt or absent trace. Artifacts bind data/config/code/capability versions and
permit restoring the selected policy. A training loss change alone is not a
playing-strength result.

Dependencies: F5-E1 objective/data choices, F5-E2 inference compatibility and F4
partitions/selection protocol. No implementation task breakdown is authorized
by the presence of this epic description.

### F5-E4: End-to-end qualification and bounded rollout

Status: **Planned**.

Contribution: determine whether the learned component works safely in real games
and whether it meets the defined learning goal under the benchmark protocol.

Deliverable: staged qualification evidence for loading a known checkpoint,
supported choice execution, invalid/stale/timeout fallback, real-game completion
and the accepted held-out comparison. Report how often the model actually acts,
fallback frequency/reasons, execution results, observation eligibility, runtime
reliability and outcome metrics separately. Preserve model/data/engine versions
and raw experiment artifacts so another run can be assessed against the same
declared population.

Acceptance: actual model-controlled decisions and engine execution joins exist;
a requested pilot flag is insufficient. Unsupported decisions use the declared
fallback, with no disguised claim that the model pilots every aspect of a deck.
Tests exercise both learned selection and failure paths at the relevant unit;
whole-game results do not replace those unit checks. F4's budgets, seat rotation,
holdouts, censoring, uncertainty and success criteria control the comparison.
Inconclusive or worse results are retained and do not trigger selective retries
or automatic broader deployment. An experiment can finish without satisfying
its hypothesis. Only delivery scopes whose acceptance criteria are met may close;
if the pilot charter requires an improvement, an unmet threshold leaves that
criterion unresolved rather than being renamed a successful qualification.

Dependencies: delivered F5-E2/E3 and F4 baseline/analysis capability. Broader card,
format or decision support requires a new scoped story and relevant contract/
benchmark review, rather than silently widening the trained policy's authority.

## Existing foundations and ownership

[Decision/execution records](../Simulation-Decision-Records.md),
[permitted observation contracts](../Simulation-Observation-Contract.md),
[option-binding limitations](../Simulation-Context-Bindings.md), and the
[exporter's provenance/censoring behavior](../../../tools/decision-records/README.md)
are F1/F2 foundations. F3 supplies the agreed expanded recording families and
F4 supplies the learning experiment. Existing heuristic/Monte Carlo games and
profiling evidence do not complete any F5 epic; F5 currently has no completed
implementation stories/tasks to retroactively assign.

## Feature completion and handoff

F5 is complete for a declared pilot version when the scoped charter, adapter,
training/checkpoint path and qualification report meet their acceptance criteria,
including any required benchmark threshold, and remaining coverage/fallback
limits are explicit. Claim improvement only if the evidence meets that goal.
Do not change readiness globally or describe a narrow pilot as a generally
learned Magic AI. The next work remains the earlier features;
F5-E1-T1 becomes actionable only when its dependencies and execution-plan scope
are satisfied.
