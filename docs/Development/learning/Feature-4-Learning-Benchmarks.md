# F4: Establish learning benchmarks

Status: **In progress, native four-player development path delivered**. Existing seeded games and resource studies are supporting
evidence; a formal learning benchmark has not been delivered. This feature's
design may proceed alongside F2 and F3. This document defines the work and does
not select a corpus, authorize a campaign or report a learned-policy result.

## Outcome and contribution

Produce a versioned experiment protocol that can distinguish an improvement in
piloting from changes in decks, seats, opponent mix, resource allowance, capture
availability or timeout handling. It must first work with the existing pilot comparison arms selected by the
charter; heuristic and Monte Carlo configurations are available candidates, not
implicitly mandatory arms. F5 can later add a versioned learned-policy arm.

F2 owns model/schema/example validity. F4 owns experimental comparisons,
evaluation eligibility, metrics and claims. F5 owns the training objective and
policy update process. A valid input or a game win alone does not establish that
an individual choice was good, and a benchmark does not make current exports
training-ready. All existing exports remain `trainingReady=false`.

Non-goals are creating the learner, adding decision capture, changing capture
budgets, promising a strength gain, implementing another profiler or converting
historical regression runs into a held-out test set after examining their results.

## Dependencies and feature completion

The charter can be drafted now using the current simulation/export platform.
Actual campaign work requires resolved F4-E1/E2/E3 decisions, available validated
pilot settings, a named F2 capability where example-level metrics are used, and
the applicable F3 coverage scope. The complete F2/F3 feature need not be claimed
merely to compare existing pilots, but unsupported decisions must be explicit.
F5's evaluation requires its selected earlier-feature milestones; this parallel
design does not move F5 earlier in the project sequence.

F4 is complete for a declared benchmark version when its charter, partitions,
seat/budget schedule, eligibility rules, analysis and reproduction artifacts pass
their specified checks, and the existing baseline arms have an accepted report.
The report must retain inconclusive/negative findings and its population limits.
Future benchmark versions or broader deck/control claims are separately scoped.

## Epic tree

### F4-E1: Benchmark charter and baseline comparators

Status: **In progress: charter design delivered; decisions/baseline qualification remain**.

Contribution: establish what an experiment is trying to measure and which
comparisons can answer it. This prevents a faster or more permissive pilot from
being mistaken for a better policy.

Deliverable: a versioned charter naming the decision/format/deck population,
heuristic and optional Monte Carlo reference configurations, candidate-pilot
metadata requirements, resource comparison policy, success criteria, stopping
rule and unsupported claims. Four-player regular Commander is now the accepted
primary population in the [scope decisions](Benchmark-Scope-Decisions.md). Whether
Monte Carlo is a primary or secondary comparator and its exact configuration
remain open.

Acceptance: a reviewer can reconstruct every arm's settings and say which
comparison supports each proposed conclusion. Wall-clock limits, search effort,
inference allowance and fallback policy are specified independently. Historical
90-second heuristic/45-second Monte Carlo resource runs are not presented as an
equal-budget strength comparison. Pilot mode headers must be checked against
actual behavior, including actual rollouts where Monte Carlo is claimed.

Dependencies: current simulator/provenance capability; F2's supported family and
missing-data rules for family-specific analysis; F5 policy identity when added.

#### F4-E1-T1: Specify the versioned benchmark charter

Status: **Complete (scoped), reviewable design proposal**: [charter draft V1](Benchmark-Charter-Draft.md). Selected after initial F3 diagnostic completion; campaign readiness remains false.
It does not authorize game execution or a trained-policy comparison.

Scope: produce the first reviewable charter, an evidence inventory, a dependency
list and explicit unresolved choices. A draft may contain open decisions, but it
cannot be marked ready for campaign execution until the settings and acceptance
criteria are resolved. Do not choose a sample size or strength threshold merely
to fill a template; explain the precision/stopping objective.

Subtasks:

- **F4-E1-T1-ST1 — Complete (scoped):** [source/evidence inventory](Benchmark-Evidence-Inventory.md); inventory usable current pilot settings, provenance and
  historical cohorts; label their original purpose, ownership and limitations.
- **F4-E1-T1-ST2 — Complete (scoped), proposal:** [comparison options](Benchmark-Comparison-Options.md); propose the comparison arms, workload/participant scope and
  resource-policy choices, documenting tradeoffs and required decisions.
- **F4-E1-T1-ST3 — Complete (scoped), proposal:** [charter draft V1](Benchmark-Charter-Draft.md); assemble the versioned charter and its dependencies on
  F4-E2/E3, F2 and the applicable F3 milestone; record what prevents execution.

Done means the charter is reviewable and unresolved decisions are assigned. It
does not mean those decisions are resolved, a campaign ran, or F4 is complete.

#### F4-E1-T2: Audit the OptionalDraw heuristic's hand-limit behavior

Status: **Complete (scoped)**: native OptionalDraw correction and source/PR audit. Prioritize this corrected baseline before
freezing a draw-count heuristic baseline or finalizing that comparator's charter.
This does not block F2 input/export implementation.

Problem: [AiController.chooseNumber](../../../forge-ai/src/main/java/forge/ai/AiController.java)
uses `getMaxHandSize() + 2 - cardsInHand` for OptionalDraw without checking
isUnlimitedHandSize. Inactive stored maxima can therefore affect the heuristic
in unlimited states; signed-int32 addition can also overflow at large finite
maxima. F2 capture correctly records UNLIMITED without its inactive integer and
must preserve original policy behavior rather than repair the teacher implicitly.

Deliverable/acceptance: reproduce both cases through the actual native selector,
check current upstream/PRs, decide intended heuristic behavior, and implement any
selected fix with direct selector regressions and bounded/widened arithmetic.
Compare original/corrected baseline identities explicitly; a heuristic change is
not evidence that the observation exporter or a learned pilot improved play.
[Validation](../assessments/F4-E1-T2/validation.json) records four failures in
11 native cases before the fix and 471 selected cases passing afterward. Unlimited
requests ignore the inactive maximum; widened arithmetic clamps before narrowing.
Request minimum/library cap and Laboratory Maniac behavior are retained. Pinned
upstream master has the same defective branch; scoped PR search/patch review
found no superseding fix. Upstream runtime was not executed. [PR candidate PR-007](../Upstream-PR-Candidates.md#pr-007-optionaldraw-hand-limit-heuristic)
tracks possible upstream submission; no PR is created here.

#### F4-E1-T3: Audit adjacent repeat-count and draw-policy hand-limit handling

Status: **Complete (scoped), native RepeatDraw/DrawAi correction.** See the
[bounded plan](Adjacent-Draw-Policy-Audit-Plan.md). Prioritize before a
benchmark includes these affected policy paths. This is not part of the completed
OptionalDraw numeric fix and does not block F3's coverage inventory.

Problem/evidence: AiController's separate RepeatDraw branch still uses int hand
headroom plus engine RNG without the unlimited flag; Trade Secrets supplies
AILogic RepeatDraw through ChooseNumberEffect (default range 0..99). DrawAi's
play/target assessment also reads a finite computerMaxHandSize in several branches.
Those are distinct questions from the current draw-request count. Do not blindly
apply the OptionalDraw formula to number of repeats, two-sided draw effects,
life costs or playability.

Deliverable/acceptance: inventory actual callers/units and existing engine guards,
reproduce relevant unlimited/overflow/library cases through the real policy
modules, check current upstream/PR overlap (including PR #12677), settle intended
heuristics, and propose/implement only the demonstrated corrections with focused
regressions. Preserve actual request bounds and engine RNG use, or explicitly
version any intentional change. Record original/corrected baseline identities.
Native reproductions and both scoped corrections are now delivered; the linked
completion reviews and receipts qualify their evidence.
Dependencies: F2 request/unit distinctions, F4 comparator scope, and actual script
call paths. No learner, coverage recording or benchmark campaign is authorized.

#### F4-E1-T4: Review the existing London keep-count fix for the baseline

Status: **Complete (scoped), existing upstream proposal backport**.
[Selected plan](Mulligan-Keep-Count-Backport-Plan.md). Prioritize
before recording/benchmarking an affected mulligan-policy baseline.

Evidence: [F3's mulligan source audit](Mulligan-Boundary-Inventory.md) shows London
tucks before keep while passing a total tuck count, and current native keep
policy can count that removal again. Existing open
[PR #12713](https://github.com/Card-Forge/forge/pull/12713) proposes a correction;
its reviewed head is pinned in the [proposal receipt](../assessments/F3-E1-T2/mulligan-upstream-proposal.json).

Deliverable/acceptance: recheck merge/supersession and current patch, reproduce
with actual keep/rule modules, review London/Houston/Paris/free-count semantics
and the supplied regressions, then backport the appropriate existing fix with
provenance if still needed. Do not write a competing PR or silently reinterpret
old recorded counts. Validate actual policy behavior and unchanged unaffected
procedures; preserve original/corrected baseline identity. The original inventory was source-only; native reproduction/backport and clean
artifacts are now delivered in the completion receipt.

**F4-E1-T5 — Audit native evaluation-worker lifecycle before affected baselines**
— **Complete (scoped), native audit; containment defect open.** See the
[review](Evaluation-Worker-Lifecycle-Review.md) and [selected plan](Evaluation-Worker-Lifecycle-Audit-Plan.md). The [ST6 inventory repair](Reactive-Boundary-Inventory.md#st6-inventory-repair-threaded-heuristic-evaluation-and-inner-failures)
records partial worker expiry, timed get interruption/error/timeout, cancel/join
and potentially unsupported stop. Recheck upstream/current PRs; reproduce actual
native return, interruption, mutation/termination behavior with controllable
worker/unit fixtures before classifying defects or choosing a correction.
Observation close is not an engine mutation fence. Acceptance: source-pinned
caller/JDK matrix, actual reproduction or explicit nondefect disposition,
baseline applicability and a separately selected regression-backed patch if
needed. Do not add waits/change policy/deadlines inside an unrelated recorder
patch. This audit precedes affected benchmark claims, not reactive design.

#### F4-E1-T6: Audit standard mulligan-bottom land accounting

**Complete (scoped), targeted upstream arithmetic backport.** See the
[bounded plan](Standard-Mulligan-Bottom-Audit-Plan.md). The native standard bottom loop removes prior
selections from its received hand, then computes landsInHand.size minus selected
lands again. Reproduce actual batch choices/current-hand mutation with controlled
native hands and smart policy disabled; inspect upstream/current PRs before
classifying the arithmetic as a defect or choosing a fix. Cover multiple land
removals, mixed hands, zero/large counts and exact returned identities; do not
alter policy in a recording patch. Separate from London keep-count PR #12713.
Acceptance: source-pinned native reproduction or explicit nondefect disposition,
supersession review and own regression-backed fix only if confirmed. Prioritized
before affected mulligan baselines; does not block truthful diagnostic design.

#### F4-E1-T7: Preserve a winning Monte Carlo attack result

**Complete (scoped), native result correction.** Delivered immediately after
F3-E2-T4-ST2, before worker ST3/affected baselines.
The new actual-search stage fixture exposed an existing native defect with
recording disabled: a lethal attack produces reason `wins`, decidedByRollouts
true and attackers null, so AiController's refinement applies no attackers.
The immediate-win Result construction omits the candidate attacker mapping;
the ordinary selected-result return copies it. This is native result transport,
not missing trace metadata, a card script or learned policy.

Reproduction and diagnostic live in `/workspace/work/attack-search-wins-gap`.
Current upstream blob `4e6dd9b9dbb48f037eb069c946c4ed45ce8b7257` still omits
the mapping in its newer confirmed-win return. Scoped PR/source supersession
review is recorded with the task; no upstream runtime or exhaustive absence
claim is made. [PR-008](../Upstream-PR-Candidates.md#pr-008-winning-monte-carlo-attack-mapping)
tracks potential upstream submission; none is published.

Deliver a separately committed minimal correction: retain the selected attack
mapping on the early winning return, preserving chosen spell/target, win-detection,
RNG, deadlines, samples, legality/fallback and normal-return behavior. Use real
public picker/engine regressions proving exact original-card/defender mapping
and that an actual native refinement can apply it; include non-attack winning
result preservation where applicable. Pin source/test/review evidence and
original/corrected baseline identities. Do not fold this policy-result repair
into a recording commit or broaden it to upstream's newer win-confirmation policy.

F4-E1-T7 completion: all three real new regressions failed before/pass after;
[32 selected Java cases](../assessments/F4-E1-T7/validation.json) pass, including
existing winning-spell/target and native attack behavior. Early winning Result
now copies its selected attacker map just as the ordinary return does. Native
refinement applies it with tracing disabled. Preserve pre/post source identity
in future baselines. No current defect remains unassigned; no external PR or
benchmark campaign was created. Resume F3-E2-T4-ST3.

### F4-E2: Held-out corpus and seat design

Status: **In progress**.

Contribution: make results evaluate the intended generalization rather than
memorization, repeated-game leakage or a favorable starting position.

Deliverable: a versioned corpus manifest with canonical deck hashes, game-format
rules, opponent/deck assignments, game seeds, partition rules and seat/starting
player schedule. Separate training, model-selection validation and final test
roles. Keep every decision from one game in the same partition. Seed/deck-family
overlap must match the claim: a within-deck experiment and an unseen-deck test
are different evaluations, not interchangeable labels.

Acceptance: assignments are made before candidate results are inspected; duplicate
or overlapping game identities are detected; each tested pilot has the declared
balanced seat exposure. Multiplayer outcomes and rotated game blocks have an
explicit analysis unit. Reused seeds define a configuration block, not a promise
that different policies or deadline-driven Monte Carlo follow the same game.

Dependencies: F4-E1's population and comparator decisions. Detailed runner stories
are created after the manifest/schedule design is settled, not prefilled now.

### F4-E3: Evaluation eligibility, metrics and uncertainty

Status: **In progress**.

Contribution: ensure improvements are measured against the declared objective
without counting administrative outcomes, hiding unreliable runs or assigning
game-level success indiscriminately to individual decisions.

Deliverable: versioned analysis rules for valid/invalid runs, game completion,
normal outcomes, legitimate draws, interrupted games, administrative timeouts,
exceptions, post-outcome decisions and missing/unsupported decision scopes.
Report completion, timeout/error rates and observation availability alongside
strength metrics. Define decision-family metrics and fallback/inference coverage
separately from whole-game results. Multiplayer result scoring remains an
explicit charter decision; binary duel scoring cannot be silently reused.

Acceptance: administrative forced draws never become draw rewards. Censored
games remain visible in reliability denominators, with no silent conversion to a
normal win/loss or selective removal. If a competitive penalty for timeout is
chosen, report it as a declared experiment score separate from the recorded game
outcome. Specify uncertainty estimates and their sampling unit; decisions from
one game and seat-rotated blocks are not independent repetitions. Predeclare how
failed/rejected runs and diagnostic replays are retained; a longer successful
replay does not retroactively uncensor its original timeout.

Dependencies: F4-E1/E2 plus F1/F2's exporter status and eligibility contracts.
This epic consumes those contracts rather than duplicating their implementation.
It does not select F5's training objective or reward shaping.

### F4-E4: Reproducible campaign execution and reporting

Status: **In progress**.

Contribution: make an accepted comparison independently inspectable and prevent
changing source files, partial matrices or discarded failures from producing a
misleading success report.

Deliverable: an execution/materialization design and, after its task breakdown,
a runner/report path that binds commands, source/build state, engine and pilot
versions, deck/corpus manifests, model/checkpoint identity where present, raw
artifact hashes and every scheduled/completed/rejected case. Keep experiments
with profiling or special capture policies distinct from ordinary pilot games.

Acceptance: incomplete or failed schedules cannot claim full campaign success;
outputs validate before analysis; full/filtered representations agree on shared
facts without double-counting the same run. Reproduction instructions explain
environment/resource settings and sources of nondeterminism. Reports identify
the actual sample/population and distinguish compatibility evidence, throughput
evidence and playing-strength evidence. A baseline-only report must work before
a learned pilot is available.

Dependencies: the settled charter, corpus and analysis rules. Detailed execution
stories/tasks are deferred until those decisions determine the implementation.

## Existing work referenced by this feature

These are completed supporting artifacts with primary ownership elsewhere, not
new completed F4 tasks or evidence that these four epics are delivered:

| Existing work | Contribution to F4 | Primary home / limit |
| --- | --- | --- |
| [Decision export and status handling](../../../tools/decision-records/README.md) | Validated records, deck/run provenance, outcomes and censoring behavior. | F1/F2 recording/data contracts; it does not define a learning experiment. |
| [Native heuristic/Monte Carlo resource cohort](../Simulation-Native-Resource-Cost-Assessment.md) | Real pilot commands, rollout checks, normal/censored examples and measured resource scopes. | F2-E6 profiling support; unequal game limits and small cohorts do not establish an equal-budget strength benchmark. |
| [Controlled/native admission studies](../Simulation-Native-Admission-Assessment.md) | Preserved seeds/settings, complete/rejected cases, exact heuristic controls and explicit sampling limits. | F2-E5 admission work; these test observation availability, not held-out learning gains. |
| [CPU priority reassessment](../Simulation-Observation-CPU-Reassessment.md) | Keeps optimization research conditional on an actionable question. | F2-E6; unchanged-control timing variation remains unresolved. |

## Next handoff and open decisions

The next F4 work is **F4-E1-T1**, a design task. Resolve the format/deck population,
baseline configurations, budget comparison, precision/stopping objective and
whether multiplayer is in the first benchmark version. Then create the needed
F4-E2/E3 design tasks from those concrete decisions. Do not instantiate a large
campaign, implementation subtasks or a learned-policy success claim in advance.

## Charter source-review findings and concrete follow-ups

F4-E1-T1-ST1 inventories the existing per-player overrides and opt-in
FlatMonteCarloBenchmark; no missing-controller-API claim is made. Its native
draw/timeout/ExecutionException results all become -1 and then reported draws;
its fixed option increases millisecond ceilings rather than removing deadlines.
These are source findings, not newly reproduced runtime defects or a selected
policy patch. Keep their qualification in these concrete campaign prerequisites:

- **F4-E2-T1 — Design corpus partitions and seat/starting-player schedule**
  (In progress). **F4-E2-T1-ST1 Complete (scoped)** for the [corpus and rotation design](Commander-Corpus-and-Rotation.md). **F4-E2-T1-ST2 Complete (scoped)** for materialization/preflight over supplied deck/seed identities. **F4-E2-T1-ST3 In progress**. Native-format inspection and printing checks cover all four development lists.
  **F4-E2-T1-ST4 Complete (scoped)** for [matched control diagnostics](../../../tools/commander-benchmark/README.md#review-heuristic-pod-rotations).
  The tool verifies seat and seed coverage, tracks early land plays,
  commander-name casts and follow-up spells after sourced destruction.
  Build and printing proof still require launch records.
  **F4-E2-T1-ST5 Complete (scoped)** for combat damage on the global
  turn of elimination. Track recipient turns since each source entered
  to distinguish immediate damage from pressure by established creatures.
  ST3 retains the judgment of whether a win was predictable.
  The [personal turn review](Commander-Corpus-and-Rotation.md#personal-turns-at-elimination)
  reconciles first losses and personal turns across twelve development games.
  The [corrected rotation review](Commander-Corpus-and-Rotation.md#corrected-heuristic-rotations)
  records results by starter and winning deck. A separate first-run control
  verified eight shipped resource trees. The [independent controls](Commander-Corpus-and-Rotation.md#independent-heuristic-rotations)
  filled the remaining opponent orders. The [convoke replays](Commander-Corpus-and-Rotation.md#convoke-payment-review)
  reuse one of those seeds. The local inventory reserves 69 seeds including both paired owner blocks.
  **F4-E2-T1-ST6 Complete (scoped)** for [manual development snapshots](../assessments/F4-E2-T1/clash-2026-12-18/README.md).
  All 16 lists passed inspection. The owner's original and regular Commander
  revisions share the same playable pool. ST3 retains the split audit.
  **F4-E2-T1-ST7 Complete (scoped).** [Control activity](../../../tools/commander-benchmark/README.md#compare-observed-activity)
  reports spell origins, commander-name attacks and abilities by actor.
  Shared names, stack copies, pre-start failures and partial traces are
  covered. ST3 retains evaluation of actual opportunities and results.
  **F4-E2-T1-ST8 Complete (scoped).** The activity report correlates
  LAND_PLAYED with observed battlefield entries by actor, card and turn.
  Missing evidence stays unknown. ST3 retains the permission source review.
  Declare the [benchmark purpose](Commander-Corpus-and-Rotation.md#benchmark-purpose).
  Both purposes require immutable splits and an external history audit.
  Balanced pods also require power review. Deliver canonical deck/family/seed/split
  identities and balanced arm/deck/seat exposure with separately observed
  starting player. Existing seat swaps do not alone prove balanced first-player
  exposure. Acceptance: schedule and overlap audit before candidate outcomes,
  all game decisions remain in one partition and multiplayer blocks have a
  defined analysis unit. The challenge lineup is selected. Prospective seed allocations remain open.
- **F4-E2-T2 — Measure transfer across opponent lineups** (Planned).
  After the fixed-pod check, freeze a comparable opponent pool, lineup weights
  and paired exposure schedule. Audit balance and family overlap. Report a
  separately reserved unseen-family test only with evidence of isolation.
- **F4-E3-T2 — Diagnose matchup and card effects** (Planned).
  Compare results by full pod and pilot with uncertainty. Require a controlled
  deck substitution before attributing a difference to a card. Depends on the
  population, split and analysis rules in E2 and E3-T1.
- **F4-E3-T1 — Specify benchmark dispositions, scoring and uncertainty**
  (In progress). **F4-E3-T1-ST1 Complete (scoped)** for the [outcome and uncertainty design](Commander-Outcome-Analysis.md). **F4-E3-T1-ST2 Complete (scoped)** for scoring the validated V1 parent disposition summary. Raw execution evidence remains with F4-E4-T1/T3. Reliability, confidence, useful improvement and resource targets await calibration. Separate natural draws,
  timeout, exception, rejected trace and incomplete schedule; retain reliability
  denominators and conditional-strength qualifications. Define whole-game/block
  units, multiplayer/draw scoring, precision/stopping and censoring treatment
  before results. Validate actual analysis with controlled known outcomes/status
  cases; never relabel timeout/error as a draw reward.
- **F4-E4-T1 — Qualify the execution path and participant-arm provenance**
  (In progress). **F4-E4-T1-ST1 Complete (scoped)** for the [runner and calibration design](Commander-Runner-Qualification.md). **F4-E4-T1-ST2 Complete (scoped)** for four-seat policy binding and observed native search in the dedicated development child. **F4-E4-T1-ST4 Complete (scoped)** for freezing the executable classpath after a reproduced concurrent-build failure. **F4-E4-T1-ST3 Planned** for reference-machine qualification after strict containment and corpus selection. Evaluate reuse/adaptation of standard
  SimulateMatch, per-player overrides and the existing A/B harness. Deliver a
  concrete runner/provenance design before code: resolved per-participant profiles/
  overrides/search settings, actual activity, source/seed/deck/seat/command hashes,
  distinct execution statuses and complete schedule accounting. Require actual
  module regressions before any selected harness repair, including timeout/error
  distinctions, native cancellation/worker limits and nonbinding-budget checks
  if fixed-effort behavior is claimed. A global pilotMode or aggregate rollout
  counter cannot prove that every assigned seat used its declared policy.

These findings precede a campaign, not the independently deliverable charter
proposal. F4-E1-T3–T6 native baseline audits retain their own scope/priority before
an affected comparator is frozen; F4-E1-T2/T7 completed repairs remain pinned.

F4-E1-T1-ST1 is Complete (scoped), documentation/source review only:
[source receipt](../assessments/F4-E1-T1/inventory.json). No games or runtime
reproduction were run. Source findings have named E2/E3/E4 owners; ST2 proposes
comparison/population/resource options next, without selecting a campaign.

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

## F4-E1-T1 proposal completion and dependency handoff

ST1/ST2/ST3 and T1 are Complete (scoped), design only:
[charter draft](Benchmark-Charter-Draft.md), [review receipt](../assessments/F4-E1-T1/charter-review.json).
Actual controller/CLI/harness sources and historical evidence were inventoried;
options and an explicit D1–D9 decision register are delivered. No games, runtime
tests, baseline corrections, corpus/seed assignments, numeric limits or learning
model/objective were selected or run. Link/ID/scope/dependency/whitespace review
passes; current findings have E2/E3/E4 or existing baseline-audit owners.

**Historical proposal handoff; campaign ready: NO.** D1 was pending at original
completion and is now resolved by the [scope decisions](Benchmark-Scope-Decisions.md).
At that original handoff it was the
immediate prerequisite for concrete F4-E2-T1 corpus/seat and corresponding E3
metric designs; remaining arm/runtime/precision choices stay explicit. Do not
substitute a default answer or silently implement the existing-harness repairs.
F4 remains In progress, not complete; F5 remains last and unselected.

F4-E1-T3 selected subtasks: **F4-E1-T3-ST1** actual RepeatDraw caller/unit/range/
hand-limit/RNG audit and demonstrated corrections (In progress), followed by
**F4-E1-T3-ST2** DrawAi target/X/draw policy audit and independently reviewed
corrections. These native baseline audits can proceed while D1 population waits;
they select no corpus, search resource, model or learning objective.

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

## F4-E1-T8: review additional merged upstream mulligan policy changes

**ST1 Complete (scoped), source inventory**;
[dependency review](Upstream-Mulligan-Policy-Inventory.md), under the
[bounded plan](Upstream-Mulligan-Policy-Review-Plan.md); native ST2 remains separate. Follow-up supersession
review identified merged #13098's canonical keep caller and additional classic
keep/free-artifact/aura-related policy work, plus the modern nonmutating classic
bottom helper. Classify exact commits/behavior and current applicability, then
reproduce relevant native units and select only the appropriate backport. No
wholesale OpeningHand/LandPlanner/TapAi rewrite or strategic retuning is selected
by this finding. F3-E4-T7 owns the changed callback semantics; F4-E1-T6 owns the
already-upstream-corrected land tally. No duplicate PR or runtime fix is claimed
by this new source-review item.

T4 supersession correction: merged #13098 fixes canonical upstream at its rule
caller. The current local #12713-derived correction remains a compatibility
backport for v1 raw-total trace semantics, not proof upstream is still unfixed.
Receipts now pin the actual controller and canonical rule change.

F4-E1-T6 completion: [native bottoming review](Standard-Mulligan-Bottom-Review.md)
records the actual double subtraction and targeted upstream correction. The native
unit tests cover frozen source hand/actual batch, mutation timing, identities and
valid batch controls; remaining canonical count/upstream policy work stays with
F3-E4-T7 and F4-E1-T8. F4-E1-T5 is the next independent audit.

## F4-E4-T2: design containment of abandoned native evaluation workers

**Complete (scoped), reviewable design proposal.** See the
[containment design](Evaluation-Worker-Containment-Design.md).
Contribution to F4-E4: define a runtime ownership/failure boundary that prevents
an abandoned evaluator from racing a continuing game or contaminating later
scheduled games. F4-E1-T5's [native audit](Evaluation-Worker-Lifecycle-Review.md)
proves late native mutation with recording disabled on JDK 21.

Deliver a bounded design comparing cooperative completion, copied speculative
state and per-game process supervision. Distinguish current-game containment
from later-game isolation, define abandoned-work versus valid partial completion,
status/resource/interrupt consequences, integration seams and actual-module
failure tests. Reject bounded joins, pool changes and recorder closure as proof
of worker death. No runtime lifecycle/status/budget change is selected merely
by creating this item. Implementation follows an explicit design choice; D1 and
campaign charter decisions remain separate. F4-E4-T1 consumes the selected
boundary; F4-E3-T1 owns eventual scoring/disposition rules.

## F4-E4-T3: strict worker containment contract and selected runtime increments

**In progress. F4-E4-T3-ST1 Complete (scoped)** for the [strict child contract](Strict-Benchmark-Child-Contract.md). **F4-E4-T3-ST2 Complete (scoped)** for the native termination boundary and forked worker regression and **F4-E4-T3-ST3 Complete (scoped)** for a single development slot under a live Linux supervisor. The Linux process boundary qualifies live-supervisor reap of detached descendants. **F4-E4-T3-ST4 Complete (scoped)** for a single service-bound slot on the
[reviewed WSL2 host](Strict-Benchmark-Child-Contract.md#live-service-qualification-review).
All six checks passed with matching source hashes. The Cloud host lacks a user manager.
The user's decision recorded in
[scope decisions](Benchmark-Scope-Decisions.md) accepts benchmark-scoped game
abandonment plus externally supervised per-game processes. The scope-permission
blocker is removed; source/catch/completion/interface design remains before
implementation. Deliver
fatal-propagation/catch and cleanup inventory, native completion ownership,
strict-mode/supervisor/status/version/resource contract and bounded implementation
increments before runtime changes. Acceptance: actual native callers cannot
continue after abandonment, completed/partial results remain native, real process
termination/reaping and immutable schedule disposition are proved, and unsupported
readers refuse new semantics. Existing observer cutoff is not the safety fence.
No engine-wide policy, numeric budget or campaign is selected by this task.

F4-E1-T8 subtasks: **F4-E1-T8-ST1** Complete (scoped) source/dependency inventory;
**F4-E1-T8-ST2** Planned native qualification and appropriate backport selection
after canonical count and intended policy-subset decisions.

F4-E1-T8-ST2 **Complete (scoped) increment**: [classic free-artifact source review](Classic-Mulligan-Mana-Source-Review.md),
21 native cases / 360-case gate. Other ST2 policy subsets remain Planned and
require their own bounded adoption/qualification plan. Original [plan](Classic-Mulligan-Mana-Source-Plan.md).
Audit/backport only the upstream classic predicate, preserving current smart
source modelling, callback/recording contracts and input mutation.

## F4-E1-T9: deck-aware comparator and opponent policy design

**Complete (scoped), comparator design.** See the [working matchup and source review](Commander-Pod-Comparison.md), following [accepted scope and clarifications](Benchmark-Scope-Decisions.md).
Contribution to the comparator charter: distinguish deck/archetype strategy from
Monte Carlo resource settings, and define a reproducible four-player opponent
population. Reuse/audit DeckPlan, CommanderPlan, ComboPlan and existing per-player
controls. Opponents can have distinct deck-specific configurations; hold each
assigned policy or declared distribution stable across focal comparisons.

Deliver a supported strategy/profile/search matrix, opponent/deck/power-band
proposal, one explicit primary comparator configuration and dependency handoff to
F4-E2-T1/E4-T1. Identify native versus learner permitted information and unknown
matchup behavior. No universal opponent profile, automated role classifier,
heuristic weight changes or new policy authority is selected. Acceptance: distinct
deck-aware opponents are allowed, treatment attribution and seat/start rotation
are explicit, runtime calibration remains separate, and remaining scope choices
are reviewable before implementation.

Current D1/D2 are accepted and containment scope permission is resolved. D3/D4/
D5/D7/D8 remain partial/open as recorded in the current charter; D9 is unselected.
The [execution plan](Execution-Plan.md) records the delivered design and development increments and the outstanding qualification gates. F4-E3-T1 will separate game wins, diagnostic advantage
estimates and eventual F5 training feedback; no combined reward weight is implied.

F4-E1-T9 clarification from the user's follow-up: distinguish one active pilot
instance per seat from a reusable policy/version and its deck profile. Categorize
policy method/version/configuration separately from deck archetype; shared versus
per-deck learned weights remains F5-E1-T1. F4-E3-T1 must consider both benefits of
eliminating an opponent and the loss of their potential interaction against a
stronger rival, with uncertain capability, timing and self-interested behavior.
The [recorded enchantment example](Benchmark-Scope-Decisions.md) is a required
future scenario family, not a rule to spare weak players or grant hidden knowledge.

**F4-E4-T1-ST5 Complete (scoped), first-turn evidence for interrupted attempts.** The development rotation exposed two lost starts. Persist the actual first turn independently of the terminal record. Recover it only from a verified matching assignment and completed first-turn record. Never promote a failed attempt to a normal outcome. Review V1 compatibility, pre-start expiry, mismatches, and a real supervised game timeout.

**F4-E4-T1-ST6 Complete (scoped), measurement provenance for a reference machine.** The original
16 rotation receipts lack the execution host/JVM facts needed to characterize
those measurements after an environment restart. Capture OS/kernel/architecture
and launch affinity at the parent, then the actual Java runtime, processor count
and maximum heap in the child assignment. Expose the same JVM facts in inspection
so operators can check limits before playing. Validate with two real JVM resource
configurations. Resource ceilings, host designation and success criteria still
belong to ST3/E3.

**F4-E4-T3-ST5 Complete (scoped)** repairs the reproduced supervisor wait/exit deadline race. The actual suspension/exit regression and [strict contract](Strict-Benchmark-Child-Contract.md) require a late-observed clean exit to retain its expired clock.

**F4-E4-T3-ST6 Complete (scoped)** for [receipt validation during recovery](Strict-Benchmark-Child-Contract.md#recovery-evidence-review).
The live ST4 service check passed on the reviewed WSL2 stack.

**F4-E4-T1-ST7 Complete (scoped), CLI execution status.** A traced development run ended at its
game deadline. The engine finished it as an administrative draw and the CLI
presented that cleanup as the game result, even though the run's final trace
status correctly read TIMEOUT. Require the CLI summary to identify TIMEOUT and
EXCEPTION explicitly. Retain natural result text, elapsed time, trace ordering
and the engine cleanup outcome. The HARD-001 measurement reader must also
refuse failed executions when tracing is disabled.
The Java timeout regression verified cancellation, trace ordering and the
status-aware summary. The untraced timing reader accepts normal wins and draws
and rejects an entire mixed batch when a game fails or reaches its deadline.

**F4-E4-T1-ST8 Complete (scoped), resource limits at launch.** Record the visible CPU and memory
limits for the supervisor's Linux cgroup and its ancestors. Preserve unavailable
values and unlimited settings separately. Keep the record independent of path
names that may contain usernames. A prior systemctl query also sets a process
high-water mark. Report child peak RSS only when the new measurement can be
attributed to the benchmark. Verify both directions with actual children.
This supports ST3 calibration. It cannot detect all host contention.

**F4-E4-T1-ST9 Complete (scoped), development cost reporting.** Deliver a separate
[resource summary](Commander-Runner-Qualification.md#development-cost-report)
from original parent receipts. Preserve the scheduled denominators, group
measured costs by arm and observed host settings, and distinguish incomplete
clocks from finished games. Check failure spending, missing evidence, mixed
quotas and the first pinned pair. Qualification and budgets remain with ST3.

**F4-E4-T1-ST10 Complete (scoped), timing boundaries.** A release-to-reap measurement includes
handshake and JVM exit overhead. Separate supervisor preparation and cleanup
from the native game call. Record match time on verified normal exits and
retain unknowns when killed. Check earlier receipts and inconsistent intervals
against the [timing boundaries](Commander-Runner-Qualification.md#timing-boundaries).

## F4-E1-T10 — Correct target-dependent Double estimates

**Complete (scoped).** The original Atarka game exposed a missing-variable
warning. The beneficial creature filter now assesses Double using each
target's current power or toughness, matching PumpEffect. Three of five
regression cases failed before the fix. All five now pass, including two
lethal attacks and a blocked trade. The targeted Java suite passed 21 cases.
Target restrictions, scripted fixed amounts and resolution are unchanged. Other effects and unobserved strategic
tradeoffs remain outside this fix. Separate receipts produced before and
after the repair. See [PR-012](../Upstream-PR-Candidates.md#pr-012--unleash-fury-in-commander-development-play).

## F4-E3-T1-ST3 and ST4 — Practical evaluation budget

**ST3 Complete (scoped), design only.** The [feasibility review](Commander-Outcome-Analysis.md#planning-an-evaluation-for-a-weekly-pod)
records the three evidence levels, weekly time constraint and full-run yield
goal. The worked comparison shows why completion and precision need separate
criteria. **ST4 Complete (scoped)** for a [paired interval comparison](Commander-Outcome-Analysis.md#paired-block-interval-review)
under known effects, correlated rotations and missing outcomes. Representative
calibration remains open. The existing report
and held-out evaluation rules remain in force.

## F4-E4-T4 — File-based campaign management

**ST1 Complete (scoped), design only.** The [campaign lifecycle](Commander-Campaign-Lifecycle.md)
sets the pause, restart and quarantine rules using immutable slot evidence.
**ST2 Complete (scoped)** for [serial development pause and restart](Commander-Campaign-Lifecycle.md#serial-development-review)
with verified prior receipts, fail-closed admission and a two-invocation
Forge replay. **ST3 Complete (scoped)** for [managed campaign admission and restart](Commander-Campaign-Lifecycle.md#managed-campaign-review).
The combined WSL2 probe passed all ten checks at `9106df41001`.
The initial scope excludes resuming a live game and automatic recovery of
active slots across a reboot. Service qualification remains under T3.

**F4-E4-T4-ST4 Complete (scoped)** for a [separate receipt inventory](Commander-Campaign-Lifecycle.md#receipt-inventory-review)
that blocks repeat launches after loss of the latest game directory and
detects inconsistent resource records on restart.

**F4-E4-T4-ST5 Complete (scoped)** for [interrupted checksum publication](Commander-Campaign-Lifecycle.md#checksum-publication-review).
Killing the supervisor on either side of the final link preserves the game
and no longer leaves a temporary file in the checksum inventory.

## F4-E1-T11 — Check shared tap costs in convoke planning

**Complete (scoped).** Two Emmara casts failed in the [independent controls](Commander-Corpus-and-Rotation.md#independent-heuristic-rotations).
Both positions included Jaspera Sentinel and creatures tapped for convoke.
Test whether the heuristic reserves these creatures when predicting the
Sentinel's additional tap cost. Compare the largest predicted X for March
of the Multitudes with an actual payment and check that an independent
mana source remains available. Limit any fix to the native planning path.
Preserve card scripts, game rules, observation limits and prior results.
F4-E2-T1-ST3 owns the impact on the provisional matchup.

**Review.** The [native regression](../../../forge-gui-desktop/src/test/java/forge/ai/AiConvokeTest.java)
reproduced the extra mana. The planner now reserves convoking creatures
after resetting its mana-source memory. Forecasts leave the board untapped.
Real payments succeeded with four convokers and one land and with Emmara
and six lands. A separate effect could still use Jaspera Sentinel. All
82 cases passed across AiConvokeTest, ComputerUtilManaTest,
ComputerUtilManaFilterTest, ManaSacrificeTest, AiManaSourceInputTest and
AiManaPoolInputTest. These tests cover the existing heuristic selection.
Finding an optimal convoke assignment and broader payment mechanisms
remain outside this fix.

## F4-E1-T12 — Repeated play permissions in native AI candidates

Complete (scoped). Determine whether the native AI expands a granted spell twice
before tracing. Exercise Yasmin's actual exile effect with and without a
second cost option. Preserve other grants and costs and confirm the original
can still be cast. Limit corrections to the demonstrated duplication. Keep
historical controls and report any remaining policy or coverage limitations.

**Review.** [PR-015](../Upstream-PR-Candidates.md#pr-015--repeated-play-permissions-in-ai-candidates)
reproduced duplicate grants. An initial correction exposed a paid-first
ordering regression. The final native tests check both costs, two equal-cost
independent grants, and ordinary hand expansion. All 114 selected cases
passed across AiPlayPermissionTest, GrantedCastTest, CastFromOwnZoneTest,
BeamMeUpTest, AiConvokeTest, GameSimulationFlashbackTest, AiPriorityHeuristicTest,
AiPriorityCandidateSourceTest, AiPriorityCausalNativeTest and SimulationActionLinkageTest.
ST3 verified the [separate replay](Commander-Corpus-and-Rotation.md#permission-replay). No changes to card scripts, tracing
or engine legality were required.

**F4-E1-T12-ST1 Complete (scoped).** The commander effect uses MayPlay
without naming its source in the description. The new regression uses
two real partners and a third card with no grant. It failed on the prior
ComputerUtilAbility with four spells instead of two. All 115 cases in
the same suite passed with T12. The [trace audit](../assessments/F4-E2-T1/clash-command-groups.json)
grouped named command-zone spells by source ID, name and description within
each observed main-phase decision. The first block repeated 536 of 586
groups. None repeated in 125 replay groups or 854 groups on the second
seed. These counts measure recorded assessments. Identical text alone
cannot distinguish equivalent casts from independent costs or permissions.

## F4-E1-T13 — Attack trigger doubling in combat forecasts

Complete (scoped). Reproduce Thrakkus's Double warning in native combat prediction.
Compare each affected creature's forecast to the actual resolved stat change.
Check the parallel toughness path, unrelated creatures, existing modifiers
and attacks that have already been declared. Keep trigger eligibility, the
card scripts and actual resolution unchanged. Verify on a separate replay.
ST3 retains the pod judgment and F4-E4-T1-ST3 owns timeout calibration.

**Native review.** [PR-016](../Upstream-PR-Candidates.md#pr-016--doubling-from-attack-triggers)
documents three failures against real PumpEffect resolution and a passing
non-Dragon control. All 124 selected cases passed after correction, including
the 115 T12 cases, PumpAiDoubleTest and AttackTriggerForecastTest. Forecasts
leave both stats untouched and give no further bonus after declaration.
The estimate uses the current board without simulating trigger order.

**F4-E1-T13-ST1 Complete (scoped).** Review exposed a false positive
for Grunn with a second attacker. The forecast calls combatTriggerWillTrigger
without a planned list. Grunn got +5 power in the forecast despite a
second attacker, while native TriggerAttacks rejected the group. Check
the combat as well as explicit plans. Exalted uses this same check for
both stats, replacing its separate power guard. All 126 selected cases
passed, including Thrakkus supporting another Dragon. This uses known
attackers and cannot anticipate later additions to an unfinished plan.

**F4-E1-T13-ST2 Complete (scoped).** The [first replay](Commander-Corpus-and-Rotation.md#thrakkus-forecast-review)
still logged both warning pairs. Capture the calling path on an isolated
diagnostic run, reproduce its behavior with native card abilities and fix
the responsible consumer. Preserve numeric variables, actual resolution and
legitimate diagnostics. Check the same rotation on an uninstrumented build.

**ST2 native review.** Both diagnostic stacks identified PumpAi trigger
preparation. The [regression](../Upstream-PR-Candidates.md#pr-016--doubling-from-attack-triggers)
failed on the Double lookup and the updated 127-case Java selection passed.
The change leaves X preparation and targeted evaluation in place. It skips
unused amounts when no target is needed. No diagnostic instrumentation is
part of the build. The [verification replay](Commander-Corpus-and-Rotation.md#thrakkus-forecast-review)
preserved both Thrakkus resolutions and cleared both warning pairs. The
benchmark suite ran 76 cases with 74 passing and two live systemd checks
skipped because this host lacks the user manager.

## F4-E1-T14 — Count a pending non-hand draw spell

Complete (scoped). [Reversed average rotation 2](Commander-Corpus-and-Rotation.md#pilot-and-matchup-review-across-the-clash-blocks)
exposed a potential discrepancy between Surge of Brilliance as evaluated
and resolved. Compare a first cast under Yasmin's permission with a hand
cast, previous qualifying casts and the library safety threshold. If the
forecast misses the spell itself, correct only the exact cast-count
expression in native DrawAi before the spell is on the stack. Keep timing,
permissions, engine counts, unrelated formulas and trace schemas unchanged.
Use a real spell and stack resolution. ST3 retains pod selection. A corrected
forecast cannot by itself establish whether spending the mana is optimal.

**Native review.** [PR-017](../Upstream-PR-Candidates.md#pr-017--surge-of-brilliance-before-casting)
reproduced opposite errors for a first exiled Surge and one following an
exiled Sol Ring near the library limit. All 202 selected cases passed after
correction, including the 127 from T13 plus DrawAiCastCountTest,
DrawAiHandLimitTest, AiDrawPolicyInputTest and AiDrawCountRequestTest.
Six Surge cases check hand and exile, before and on the stack, and actual
cards drawn. The [replay](Commander-Corpus-and-Rotation.md#surge-forecast-review)
reached the same decision with matching observation. The corrected draw
assessment left an affordability rejection. No legal-cast or win claim follows.

## F4-E2-T1-ST3 — Combined build review

The [owner rotation](Commander-Corpus-and-Rotation.md#combined-build-owner-controls)
passed registration, seed, order, activity and disposition checks. Three
natural wins went to three distinct opponents. One game timed out before
any elimination. Retain this pod as a familiar development workload.
Power equivalence and immutable splits remain open. F4-E4-T1-ST3 owns any resource calibration. Do not infer a
safe deadline from censored observations.

**Local exposure review complete (scoped).** The [audit](Commander-Corpus-and-Rotation.md#local-exposure-audit-after-the-owner-controls)
matched the known deck pools and three Clash seeds across all five plans.
All 12 families are already exposed. The [owner history review](Commander-Corpus-and-Rotation.md#owner-history-review)
covers reported private runs. Refresh exclusions before qualifying a schedule. Check owner workload completion before extending the field.

## F4-E4-T1-ST3 — Owner deadline check

Original bounded development check, now complete. Run one fresh H/M block on
the [owner workload](Commander-Corpus-and-Rotation.md#combined-build-owner-controls)
using the same pinned build, decks, Default opponents and 90/120/8 second
game, process and cleanup limits. Use the dedicated child in both arms,
serially in schedule order. Independently sample the seed, opponent
permutation and first arm. Check all eight parent receipts, first turns,
actual search activity where observed, completion by arm and timing
boundaries. Record missing evidence and compare the scheduled pairs
without scoring strength. Keep these results separate from full CLI
traces. No changed operating limit, hardware retest, formal campaign,
held-out split or final qualification. Review gaps before further runs.

**F4-E4-T1-ST11 Complete (scoped), paired deadline diagnostics.** ST3 review
found that arm totals cannot identify matched completions, and the wall
clock can leave less than the configured game time after startup. Before
interpreting the owner block, add an offline report using the frozen plan,
configuration and parent attempts. Account for every planned pair even
when an arm never launched. Retain primary status and distinguish
pre-release wall, post-release wall and game deadlines. Report the
effective game window only when release is observed. Verify this against
mixed failures, incomplete plans, different launch orders, clock boundaries
and the real block. Preserve V1 cost/outcome formats, runtime inputs,
service qualification, and the existing policy and clock behavior.

**Review.** The [paired report](Commander-Runner-Qualification.md#paired-deadline-review)
passed 15 focused cases across deadline, resource and schedule tests.
The first owner pair moved from candidate only to both when the control
receipt arrived. Both received all 90 seconds. ST3 retains the final
eight-slot reconciliation and clock review.

**ST3 owner deadline review complete (scoped).** All four
[matched rotations](Commander-Runner-Qualification.md#paired-owner-deadline-block)
finished with full game windows. Keep limits. Reserve seed 206498640024586
for development including follow-up diagnostics.

**F4-E1-T15 Original scope, missing activator during land evaluation.** The
first search game logged 12 warnings each for Steam Vents and Breeding
Pool. Identify the calling path with an isolated diagnostic after the
scheduled launches. Check native behavior and activator lifetime before
attributing an effect to the warnings. Correct confirmed caller mistakes
without changing card scripts, global fallback behavior or the pinned runs.

**Gap review after eight launches.** Resolve the two demonstrated rollout
exceptions before T15. Keep diagnostic replays separate from the frozen
block. Check upstream and exercise the native paths before and after each
repair.

1. **F4-E1-T16** Determine why Emmara cannot be mapped during commander
   damage copy. Preserve live commander damage and strict mapping errors.
2. **F4-E1-T17** Trace the missing cast ability when a player leaves a
   simulation. Preserve stack ownership and controller cleanup.
3. **F4-E1-T15** Trace missing land activators and verify caller behavior.
4. **F4-E4-T1-ST12** Review visibility of fallback in completed searches.
   Printed exceptions are capped. Check how much existing child evidence
   can distinguish before proposing changes to benchmark formats.

**F4-E1-T16 Complete (scoped).** A development replay confirmed that
Emmara's owner, seat 4, was absent from the surviving three players.
[Upstream #13303](https://github.com/Card-Forge/forge/pull/13303)
already fixed this. Backported its player and historical reference
handling without the unrelated known-top-card context from newer master.
The upstream regression failed here on an unmapped departed commander
before repair. All 125 GameSimulationTest cases passed after repair,
including added assertions for active commander identity, retained damage,
lost membership and unchanged source history. Required lookups still use
strict mapping. No duplicate upstream proposal. Recheck the affected
rotations after T17 and T15.

**F4-E1-T17 Complete (scoped).** Both failures involved Propaganda in
a simulation while seat 1 left. Reproduced the null cast record with a
copied two-spell stack. [PR-018](../Upstream-PR-Candidates.md#pr-018--stack-cleanup-after-a-player-leaves)
tracks the host lookup repair. All 139 simulation, spell choice and
flashback cases passed. The controller changes through the existing
instance setter. No synthetic casting or resolution, no change to
required spell ability ID lookups. General cast history fidelity in a
simulation remains outside this cleanup.

**T15 review scope.** All 12 Steam Vents warnings in the rotation 2
diagnostic came from TapAi evaluating an additional mana source through
ComputerUtilCost. Exercise conditional mana under different players and
reflected colors. Check that querying a source does not change its
stored ability or the abilities of the lands it examines.

**F4-E1-T15 Native repair complete.** The first focused run reproduced
12 Steam Vents warnings and two assertion failures. Conditional colors
were wrong for River of Tears and looking at Exotic Orchard changed
stored activators. [PR-019](../Upstream-PR-Candidates.md#pr-019--activators-in-available-mana-queries)
records the repair and upstream differences. All 442 selected Java tests
passed, including the strengthened case reflecting an opponent's
conditional land. The focused run after repair emitted no such warnings.
The fallback in SpellAbilityCondition remains unchanged.

**F4-E4-T1-ST12 Original scope.** Review raw child evidence against the
eight receipts. Check the three affected rotations with the same seed
and a temporary observer of the picker's JVM failure counter. Preserve
the original block. Separate printed failures from returned reasons and
unavailable evidence. If the current parent data supports this review,
provide a repeatable offline diagnostic with tests against real runner
validation. Keep the child, runner, policy and scoring contracts intact.

**F4-E4-T1-ST13 Original scope, timeout diagnosis.** The first repaired
rotation 2 diagnostic ran into the 90-second game limit. An incomplete
child has no final picker count. Prioritize one bounded observation of
each timed-out diagnostic before pod selection. Keep the same limits,
seed, order and policies. Observe turn progression and the JVM picker
counters during play, separate evidence of ongoing play from a repeated
exception or stall, and preserve each timeout. No replacement attempts,
new seeds, performance tuning or score changes.

**ST12 Complete (scoped).** The [fallback review](Commander-Runner-Qualification.md#search-fallback-review)
matched every slot in the original receipt. The new tests drive the
scheduler and child protocol through reversed activity order, interrupted
play, missing logs, genuine zero searches and altered evidence. The
benchmark suite passed 82 cases with two live systemd checks skipped.
Keep exact child telemetry as a future protocol decision. Prioritize
ST13 before any more pod sampling.

**ST13 Complete (scoped).** The [bounded observation](Commander-Runner-Qualification.md#rotation-2-progress-review)
logged 33 turns and zero picker failures. A different outcome on that
seed reinforces the need to keep diagnostics separate. Leave limits
unchanged. F4-E4-T1-ST3 retains completion variability during calibration.

**F4-E2-T1-ST3 Fixed-pod review scope.** Compare development wins and
unknowns by lineup and build against the provisional review ranges.
Before attributing repeated owner losses to pod power, check the existing
owner traces where the Doctor never appeared as a cast. Separate observed
heuristic rejections, affordability and missing evaluations. Preserve
individual seeds, status and build boundaries. No new matchup or split.

**F4-E2-T1-ST3 Fixed-pod review complete (scoped).** The [review](Commander-Corpus-and-Rotation.md#fixed-pod-review-after-the-deadline-block)
keeps the familiar lineup provisional. A recurring first-main decline
precedes some second-main cost failures. Trace observations cannot prove
a legal alternative or justify changing the pilot on their own.

**F4-E2-T1-ST9 Original scope, precombat sequencing audit.** Recheck the 62 first-main
decisions with a Doctor assessment. Follow selected actions into actual
stack additions and inspect visible mana sources through the next second
main in the same turn. Separate passes, mana constraints and confirmed
spending. Verify effect and trigger timing before classifying a possible
misplay. Do not change native priorities, assume hidden legal alternatives
or infer wins. History and power qualification belong to ST3.

**ST9 Complete (scoped).** The [sequencing audit](Commander-Corpus-and-Rotation.md#precombat-decisions-before-an-uncast-doctor)
traced all seven selected actions and found one concrete payment conflict.
Keep strategic timing comparisons under ST3.

**F4-E1-T18 Original scope, precombat unblockable payment.** Resolve the observed
Rogue's Passage conflict before further pod work. Check shared MakeUnblockable
logic and upstream PRs. Reproduce an intended attacker paying for its
own evasion. Test unaffordable and payable lines through native AI planning
and actual payment. Keep unrelated mana use, engine legality, scripts and
noncombat choices unchanged. Review alternate sources and nested tap costs.

**T18 Direct and helper payment complete (scoped).** Both direct and
Jaspera Sentinel planning regressions failed before repair. Three cases
passed after repair, including a different attacker freeing Kami for
mana. Real payments use ComputerUtil.handlePlayingSpellAbility to execute
the selected target. The generic PlaySpellAbility entry chose a different
target during an initial test. The [replay](Commander-Corpus-and-Rotation.md#rogues-passage-payment-replay)
confirmed the repair in the original position. [PR-020](../Upstream-PR-Candidates.md#pr-020--unblockable-target-tapped-during-mana-payment)
tracks the native fix.

**F4-E1-T18-ST1 Original scope.** A fourth test exposed a missed payable line
with Azorius Signet. Of 446 selected tests, this was the only failure.
The planner counts unavailable mana before ordering filters. Protect
the target while considering the activation source's own tap cost and
check both predicted and actual payment. Preserve unrelated ordering.

**T18-ST1 Complete (scoped).** Remove the activation source and the
attacker's tap abilities from this payment's mana map before evaluating
filter order. The extra test now pays for Rogue's Passage with three
Forests and Azorius Signet while leaving Kami ready to attack. All 446
selected Java cases passed. The prior replay isolates T18 before ST1.

**F4-E2-T1-ST10 Original scope, repaired owner pod.** Check one fresh independent
H/M development block on T16, T17, T15 and T18 including filter ordering.
The prior block predates these changes and the replays cannot substitute.
Reinspect the fixed four registrations and resolved printings, verify
production class changes, sample one unused seed, permutation and opening
arm before play. Keep serial execution, 90/120/8 second limits, existing
Default opponents and V3 dedicated child. Reconcile all eight attempts,
search returns, deadlines and logs. Review repeated exceptions or
payment evidence before any extension. Stop this bounded check after
one block. No formal calibration, budget increase or split freeze.

**ST10 Complete (scoped).** The [repaired block](Commander-Corpus-and-Rotation.md#repaired-owner-block)
validated all eight receipts. Two search games hit their game deadlines.
One of them also printed a worker timeout. The existing picker report
cannot flag this distinction. Prioritize these two items before further
runs. Preserve existing policy, budgets and outcome scoring.

1. **F4-E4-T1-ST14** Add an opt-in offline review of native evaluation
   timeout markers alongside search results. Distinguish missing logs,
   absent markers, repeated samples and incomplete stacks. Test through
   real supervised attempts and reconcile the two owner blocks. Keep
   default output and service inputs unchanged.
2. **F4-E4-T1-ST15** Review the interaction of the rollout, worker,
   player and game deadlines for the observed end-step path. Check the
   source and native tests for any correctness gap. Assign fixes only
   for demonstrated defects. A sample alone cannot justify optimizing
   combat prediction or changing a resource limit.

**ST14 Complete (scoped).** [Worker samples](Commander-Runner-Qualification.md#native-evaluation-timeout-review)
stay separate from outcomes, picker messages and deadlines. Tests run
the real parent with normal and interrupted children and exercise the
optional local logs. All 84 runnable benchmark tests passed. Two live
systemd user-manager tests were skipped. Default output is unchanged.

**F4-E4-T1-ST15 Complete (scoped).** The [deadline review](Commander-Runner-Qualification.md#nested-deadline-review)
found two worker boundaries that can lose the caller's earlier limit.
Prioritize these before further fixed-pod work.

1. **F4-E1-T19** Reproduce the cross-session spell evaluation handoff.
   Keep the worker and its timed wait on the same earlier absolute
   deadline. Verify both orderings, caller restoration and timer isolation.
2. **F4-E1-T19-ST1** Check the corresponding attack task handoff on a
   real pool thread. If reproduced, align the task with the bounded
   wait. Preserve interrupt handling and ordinary unarmed calls.

**F4-E1-T19 Complete (scoped).** The [native deadline issue](../Upstream-PR-Candidates.md#pr-021--nested-ai-evaluation-can-extend-the-callers-deadline)
reproduced with 9.73 seconds left on the caller and 59.93 on Game AI
Eval. The opposite ordering already passed. The worker and Future.get
now share the earlier deadline. Both orderings and all 68 selected
tracker, worker, lifecycle and rollout tests passed. Checked the existing
cancellation and join paths and same-thread arming. T19-ST1 still owns
the separate combat task submission.

**F4-E1-T19-ST1 Complete (scoped).** Reproduced the extra time during
Combat.addAttacker on the forced attack pool. After the change,
Juggernaut still attacked with the exact caller deadline and the player
timer closed. All 576 selected Java cases passed, including unarmed
and human predictions, timeout fallback, late completion and prior play
repairs. Reviewed the remaining tracker arms. Same-thread nesting already
tightens them. Performance and timeout frequency remain unmeasured
after T19. F4-E4-T1-ST3 retains calibration.

**F4-E2-T1-ST11 Selected.** For ST3, determine whether the existing
fixed-pod evidence supports replacing Atarka with Isshin. Match Atarka
seat attacks against Emmara to declared blocks and player combat damage
in the 20 full controls. Check card scripts for printed flying and
separate this from actual eligibility to block. Compare exposure to
other opponents, record missing observations, and retain each seed,
list and timeout separately. The two dedicated blocks can inform
outcome review only. No new games, list changes or strategy changes.

**ST11 Complete (scoped).** The [flying review](Commander-Corpus-and-Rotation.md#flying-pressure-in-the-fixed-pod)
reconciled all combat damage and both missing blocker entries. Repeated
unblocked damage merits a separate lineup check before any adoption.
Legal blocks and counterfactual winners remain unknown.

**F4-E2-T1-ST12 Selected.** Compare the familiar Atarka and proposed
average Isshin lineups on one fresh paired development seed. Keep the
owner Doctor/Yasmin, Y'shtola and Emmara and all four Default heuristics.
Use the T19-ST1 build, verify the production changes, files and resolved
printings, randomize neighbor order and alternate which pod plays first.
Run four seats per pod with full tracing, serially under the same 1 GiB
heap and 90/120/8 second limits. Reconcile starts, shared opening hands,
attacks, blocks, damage, eliminations, interactions, execution errors and
unknowns. Stop after this block. No search, formal evaluation, policy
change, deck adoption or extrapolation to the wider field.

**F4-E2-T1-ST13 Selected after ST12.** The first matchup used the same
seed but Emmara kept different cards after a redraw. Before interpreting
matchup differences, audit the initial deals and finalized hands for all
three same-seed, one-list substitutions with full controls. Reconcile
deck identities, seats, mulligan counts, pregame shuffles and the prior
recorded final hand digests. Publish only agreement and counts. Keep
unknowns separate, retain every assignment and leave the engine's random
stream and pilot information unchanged.

**ST12 Complete (scoped).** The [Isshin comparison](Commander-Corpus-and-Rotation.md#isshin-matchup-check)
reconciled all eight trace, log and process results. Seven natural
results and one timeout. No new execution defect demonstrated.
Prioritize ST13 before interpreting the one-list change. F1-E2-T1
verified [optional sacrifices on a development replay](Optional-Resolution-Choices.md#live-trace-review).
Keep this outside V22 payment recording and current policy work.

**ST13 Complete (scoped).** The [opening review](Commander-Corpus-and-Rotation.md#initial-deals-and-kept-hands)
verified all 24 trace hashes and 96 final hands. All 36 unchanged initial
deals and 34 kept hands matched. Preserve both differences and report
agreement separately. Return to ST3 for the local inventory check and
fixed-pod recommendation. Do not promote these seeds to evaluation.

**ST3 fixed lineup review after ST13 Complete (scoped).** The
[recommendation](Commander-Corpus-and-Rotation.md#fixed-lineup-recommendation-after-isshin)
keeps the familiar pod and compares Isshin separately. The refreshed
local inventory has 70 game seeds. Neither lineup qualifies for formal
evaluation. F4-E4-T1-ST3 retains reference calibration, including search
completion after T19.

**ST3 purpose review complete for design.** The familiar Atarka pod can
support challenge development now. Keep Isshin separate. The owner reported
no additional local simulations beyond the WSL workflow. ST3 retains the
prospective split audit and freeze for both purposes. Independent
power evidence applies to balanced-pod claims only. The
[48-game proposal](Commander-Corpus-and-Rotation.md#proposed-independent-development-review)
uses six independent seeds. It provides no learned-pilot comparison.
No additional block is selected.

## F4-E4-T1-ST16 · Optional local workload checks

**Complete for instructions and packaging.** The
[WSL walkthrough](../../../tools/commander-benchmark/Windows-Local-Runs.md)
uses the [existing owner block](../assessments/F4-E2-T1/repaired-owner-block.json)
with local classes, the same deck and printing identities, seed and order.
A quiet pair starts the eight-game rotation. Everyday use repeats that pair
under a separate root. Compare like assignments and keep failures in the
cost and completion totals. A different machine or engine revision limits
comparisons. The earlier two-Dragon first run remains separate.

**Review.** Verified deck preparation with the extracted kit and packaged
the archived rotation both with and without newer reports. The upload
retained six normal results and two timeouts. Tests cover changed printings,
concurrent or unresolved sessions, timeout versus missing assignments,
preservation of partial child records and changed campaign receipts.
The benchmark suite passed 88 tests with two live user-service tests
skipped here. The prior WSL service result covers recovery on its reported
setup. No fresh game or host qualification is claimed. F4-E4-T1-ST3 owns
any later timing review. These optional uploads do not gate development.

**ST16 follow-up.** A completed campaign skips all eight slots. The
quiet repeat now has a separate directory and ZIP name. Tested the guide
block with a simulated service launch using the archived pair and the
actual kit and report tools at the reported checkout. The ZIP contents
matched the pair, a second invocation stopped at the existing directory
and the original files stayed unchanged. No live WSL execution was tested.

## F4-E4-T1-ST17 · Windows background activity before quiet runs

**Instructions and operator sample review complete.** The
[process check](../../../tools/commander-benchmark/Windows-Local-Runs.md#optional-windows-process-check)
collects six snapshots of process names, CPU, private working set and I/O.
Review sustained activity and distinguish optional apps from system services
before recommending manual changes. Record actual conditions with the
next run. A snapshot cannot classify earlier sessions or ongoing GPU load.

**Review.** Exercised the documented block in PowerShell 7 with simulated
Windows counters. Verified sampling intervals, a process exiting, large
memory values, omission of private fields and failure on an empty response.
The Windows upload contained six complete snapshots with 390–392 rows
each. The report does not identify the PowerShell version.

Grouped numbered instances by process name within each snapshot, divided
their summed CPU counters by 12 logical processors and averaged the six
observations. Three optional apps showed CPU activity in every sample,
jointly averaging 4.22% of host capacity. Recommended exiting those apps
before the quiet check and leaving system and security services running.
The collector itself can contribute to observed activity. Keep the raw
inventory private. ST3 owns any subsequent timing comparison. Preserve
prior results and use a fresh results folder for a repeat of the first pair.

## F4-E2-T1-ST3 · Challenge lineup selection

**Complete for the [lineup and partition contract](Commander-Corpus-and-Rotation.md#doctor-challenge-lineup-and-partition-contract).**
Checked source and registered files, native deck and printing identities,
resource trees and reported history. The lineup is fixed for the known pod.
An actual split still depends on block counts, execution inputs and review.

**F4-E2-T1-ST14 original scope.** Check both proposed H/M plans against the same
reviewed challenge lineup, execution config and history. Refuse missing
reservations, effective seed aliases across plans, reversed roles or input
drift before publishing any review. Exercise the real scheduler with
temporary plans and verify failures through the command. Do not launch
games or grant held-out execution. ST3 retains sampling and freeze.

**ST14 complete for [offline review](../../../tools/commander-benchmark/split_review.py).**
The CLI accepted the prepared challenge config, a prior plan, 27 local trace
headers and 70 reservations with temporary test blocks. The development
runner refused both prospective roles. Review found an unused reservation
in a supplied plan could be dropped. A failing [test](../../../tools/commander-benchmark/test_split_review.py)
reproduced that gap before the fix. Both assigned and reserved seeds now
carry forward. The benchmark suite passed 95 cases with two live systemd
user-manager checks skipped. The review checks declared input identities.
It cannot attest live files, verify sampling or approve a study. No fresh
blocks were reserved for calibration or evaluation.

## F4-E2-T1-ST15 · Independent matched development controls

**Selected under ST3.** Apply the [48-game design](Commander-Corpus-and-Rotation.md#proposed-independent-development-review)
to the fixed challenge pod and its Isshin substitution. Reserve six fresh
development seeds and the complete launch order before play. Verify the
five lists, common build, control-only schedule and all 24 matched seats.
Report missing and interrupted games, starts, hand divergence, development
of mana and commanders, interaction, recovery and wins by pod. Review
trace and engine gaps before drawing conclusions. This screen can expose
problems but cannot certify power parity or evaluate a learned pilot.

## F4-E2-T1-ST16 · Compare openings across matched control traces

**Original scope after ST15 schedule review.** The earlier hand comparison was
a one-off analysis. For ST15, bind both plans to full heuristic traces by
exact seed and ordered list identities. Check initial deals and final hands
for unchanged seats, retaining mulligan divergence, timeouts and missing
observations. Report agreement without exposing card identities. Require
the single substitution and reject unrelated traces. Verify with real
historical pairs and tests of swapped seats, order and incomplete evidence.
This diagnostic cannot validate the launcher or authorize model inputs.

**ST16 complete for [full-trace opening comparison](../../../tools/commander-benchmark/README.md#compare-starting-hands-across-two-control-lineups).**
Reproduced all 12 matched deals and 10 matching keeps from ST13's original
eight games, including the timeout. Five behavioral tests cover redraws,
hidden names, registration order, partial observations and invalid matches.
Review found that a card drawn from a different player's library would have
counted in the first seven. Reproduced and fixed it before acceptance.
The report requires complete execution footers. ST15 must retain external
wall kills separately. An incomplete file cannot supply a verified outcome.

## F4-E2-T1-ST17 · Retain opening evidence on a wall timeout

**Prioritized during ST15.** Both initial processes hit the 120-second
wall limit before writing footers. Compare openings through the first
observed turn in a separate mode. Verify registration and event order up
to that boundary, identify the exact prefix and never publish a game
outcome from it. Keep the strict full-trace checks unchanged for default
reports. Check truncation on both sides of the boundary and compare with
complete historical games. F4-E4-T1-ST3 retains the timing review.

**ST17 complete for [opening evidence](../../../tools/commander-benchmark/README.md#compare-starting-hands-across-two-control-lineups).**
The first interrupted pair matched on all three unchanged seats. The
previous eight complete traces reproduced ST13's opening results. The
prefix digest includes the first turn marker. The report has a distinct
version and never infers an outcome. Twenty opening, control and turn tests
passed, including an unfinished JSON record after a verified opening, a
missing first turn and an event index gap. The default path still refuses
truncated input. The game process and its limits remain unchanged.

**ST15 evidence review after block one.** Seven wall kills and one game
timeout left no verified winner. Preserve the assigned schedule. Before
interpreting any raw wins, report the clocks and missing results by lineup.
Separate contemporaneous process evidence from the file timestamps used to
estimate startup. For interrupted traces, describe only observed events
through the last intact record and distinguish truncated lines, actual
turns, commander-name entries and subsequent spells after destruction.
Compare the first three personal turns only where observed. Never synthesize
a footer or treat a partial game as a loss. F4-E4-T1-ST3 owns the effect
of startup on the available game window.

**ST15 complete for the [development screen](Commander-Corpus-and-Rotation.md#matched-screen-results).**
All 48 attempts, six seed blocks and 24 pairings accounted for. Only one
verified winner. The evidence cannot determine comparable power. ST3
retains the balance question pending reliable completion.

## F4-E4-T1-ST18 · Startup and execution cost after the matched screen

**Selected ahead of new sampling.** At the reference allocation, 45 of
48 processes reached the outer limit. Two more reported native timeouts.
Measure a bounded diagnostic replay of the first two assignments with
the existing JVM settings and with HotSpot compilation limited to tier 1.
Use separate JVMs, alternate setting order across pods and keep the same
classes, deck files, game and process deadlines, heap, full tracing and
Default heuristics. Record trace creation, completion, CPU, memory, opening
agreement and observed outcomes. Check input identities and the actual
limits. These replays cannot replace the screen or select a new default.

## F4-E2-T1-ST18 · Reconcile redraws and bottomed cards

**Selected during the startup review, ahead of interpreting the replays.**
ST16 checked the initial seven and counted shuffles but trusted the names
of all post-mulligan keeps. Reconstruct the standard Commander hands by
seat from actual library and hand movements, retaining duplicate names,
redraws, the free mulligan and bottoming. Reject contradictory evidence
in both modes. Preserve partial observations, setup order and the existing
report shape. Validate with corrupt and genuine redraw sequences and
recheck the 48 controls and ST13 games. This is an offline consistency
check for these openings. Other opening procedures remain outside scope.

**ST18 complete for the [standard opening](../../../tools/commander-benchmark/README.md#compare-starting-hands-across-two-control-lineups).**
Reproduced acceptance of an invented post-redraw keep and an incomplete
return before the fix. Nine reader tests now pass, including a second
mulligan followed by bottoming the wrong card. The stronger reader
reproduces the archived opening report exactly across 192 hands and 77
mulligans. The earlier eight Atarka and Isshin controls still match
12 initial deals and 10 keeps. This checks names and multiplicity only.
Distinct copies of the same card remain interchangeable.

**F4-E4-T1-ST18 complete for the [four replays](Commander-Runner-Qualification.md#matched-screen-startup-review).**
Both tier 1 games progressed farther and still reached the game timeout.
Keep the original budget and defaults. The cost of full tracing remains
unresolved and could affect comparisons with the dedicated child.

## F4-E4-T1-ST19 · Check completion without full tracing

**Selected before any new seeds.** Repeat only the two tier 1 launches
from ST18, Atarka then Isshin, omitting the full trace option in both.
Keep the same CLI, seed, registration order, limits and isolated homes.
Check the printed lineup, seed, process and explicit CLI execution status.
Report CPU, elapsed time, memory and missing evidence. Close this check
after two launches, regardless of results. Without traces, opening and
trajectory agreement remain unknown. No benchmark results, change of
defaults or new budgets can follow from this check alone.

**F4-E4-T1-ST19 complete.** The [untraced launches](Commander-Runner-Qualification.md#completion-without-full-tracing)
both hit the native deadline. Verified the explicit execution result
against the logs and process records. The unobserved game time and
progress prevent a trace overhead estimate. Prioritize the budget
decision before further development runs.

## F4-E4-T1-ST20 · Review a wider diagnostic time window

**Approved for two development replays.** Test whether the
first two exposed assignments can finish on the reference allocation
with 180 seconds for gameplay, 240 seconds for the process and 8 seconds
for cleanup. Doubling the game allowance is a diagnostic step. The
60-second margin is above the largest estimated startup of 46.15 seconds
in the screen. Neither number estimates the time needed for a win.
Together the two process and cleanup allowances total 496 seconds,
excluding preparation and verification.

Keep the original default JVM and full CLI traces so the original
control evidence is comparable. Change only the two clocks. Use ST18's
baseline registration and order, one launch per lineup. Verify exact
decks, openings, event progress, status, clock, CPU and peak memory.
Check worker markers and interrupted waits against game cancellation
before attributing a failure to a player. Keep the player timer unchanged.
Retain all six earlier diagnostics and all original screen outcomes.
If either game still times out, review where play stalls before spending
more time on it. If both finish, return to F4-E4-T1-ST3 to consider a
bounded calibration design for the dedicated child. No new seeds,
permanent settings, calibration campaign or evaluation are selected.

**ST20 complete for the [two approved games](Commander-Runner-Qualification.md#wider-game-and-process-deadlines).**
Both finished normally after the old deadlines. The 3,887 recorded
decisions completed. The new limits remain diagnostic. The CLI replays
supply no Monte Carlo cost estimate.

### F4-E4-T1-ST3 · Dedicated child comparison

Before scheduling more games, compare the two arms on just the Atarka
assignment above. Use a new development plan and run directory for the
dedicated child. Reuse the exposed seed, opponent order 4 and rotation 0
with the Doctor in seat 1. Run the heuristic control first, then enable
Monte Carlo for that seat alone. Use the same 180/240/8 second limits
and the unchanged player session for both. The two process and cleanup
allowances total 496 seconds before preparation and verification.

Require parent-verified assignments, release and terminal receipts.
Check available game time, completion, resource use, actual search and
fallback. Keep unplayed rotations missing. Preserve either failure and
review its clock before considering expansion. Two completions would
justify considering a full rotation, with reliability still unresolved.
Selected for this pair only. No calibration or held-out seeds are added.

**Pair review complete, calibration open.** Both [dedicated games](Commander-Runner-Qualification.md#dedicated-child-under-wider-deadlines)
received the full game window and reached its limit. One candidate
evaluation wait also expired. Neither child published a terminal record.
This comparison cannot isolate search cost.

## F4-E4-T1-ST21 · Separate player and game deadlines in the matched screen

**Selected before the ST20 budget decision.** Check the archived CLI
logs and complete decision records for player deadline evidence. Compare
the sole ambiguous main-phase status with the actual cancellation path.
Preserve engine event order, scoring, trace format and all time limits.
Record what a killed process leaves unknown.

**ST21 complete for the [deadline audit](Commander-Runner-Qualification.md#player-deadlines-in-the-matched-screen).**
The single legacy evaluation timeout followed the administrative draw.
No independent worker timeout was established. ST20 retains the wider
window proposal. A process kill can hide the last in-flight decision.

## F4-E4-T1-ST22 · Preserve diagnostic progress during a timed game

**Scope for the same two slots with 180/240/8 second limits.** The primary
child stream records the first turn and reports search counters only at
completion. Use a separate diagnostic stream for a replay of the same
development pair. Reuse the original game's turn observer and controller
counters. At each turn start retain elapsed time, turn number, seat and
cumulative priority selections, picker calls, returns, rollout counts
and returned reasons. Flush each record and compare final search totals
with the terminal child record on normal completion.
Record no card identities. Keep the parent receipt and scoring unchanged.

Verify original-game attribution, monotonic progress, incomplete writes,
a real interrupted child and agreement with final counts where available.
A last snapshot may miss ongoing work. Never use it to infer a result.
Assess overhead and the need for further profiling before changing
deadlines. Keep ST3 calibration and new sampling deferred.

**ST22 complete for the [development replay](Commander-Runner-Qualification.md#turn-progress-under-the-game-deadline).**
Both games progressed near the game limit. All 16 observed picker
returns were `too-slow`. A separate protocol fixture verified the end
record. ST24 owns the reason review before any further sampling.

## F4-E4-T1-ST23 · Verify compiled sources before the progress replay

**Selected during ST22.** The previous local classpath lacked the
nested deadline fix present in the cited checkout. Inspect the archived
bytecode, rebuild every Forge module used by the desktop runner from
current source in empty directories, and verify that the staged JARs
contain the corrected handoff. Keep old observations tied to the
executables actually used. Recheck the inspected matchup and record
the new build identity before interpreting costs.

**ST23 compiled baseline review complete.** The [binary review](Commander-Runner-Qualification.md#compiled-baseline-correction)
confirmed the missing method and call sites. The clean build passed the
same native deck inspection. The Windows guides now require a clean
build when preparing a new comparison. The prior runs remain attached
to their original classpath.

## F4-E4-T1-ST24 · Explain the observed search fallbacks

**Scope for analysis of ST22.** Inspect the exact picker and controller
paths, registered properties and heap settings. Check whether an early
stop reflects the estimated cost of another candidate, a memory guard
or a worker timeout. Bound what can be concluded from the counters.
Do not tune search, change deadlines or launch additional matchups.

**ST24 complete for the [fallback review](Commander-Runner-Qualification.md#why-the-picker-returned-too-slow).**
The projected time for a second candidate exceeded the picker limit
on every observed call. The heap probe ruled out the small-heap guard.
The timing breakdown remains unknown and moves to ST26.

## F4-E4-T1-ST25 · Separate completion and interruption test deadlines

**Prioritized during ST22 verification.** The supervisor conflict test
once timed out after recording the first seat and missed the intended
terminal discrepancy. Three isolated reruns passed. Reserve the short
test window for deliberately interrupted children. Recheck both paths
and the service fixture configuration. Keep production limits and
historical service evidence unchanged.

**ST25 complete.** In a local reproduction the peer wrote a conflicting
terminal seat and delayed exit by 350 ms. With the 200 ms deadline the
supervisor correctly retained a timeout and the first observed seat.
With the standard three-second fixture allowance it rejected the
conflict as invalid evidence and credited no seat. Only the V2 peers
designed to time out retain the short window. All 107 runnable benchmark
tests passed. Two live service checks were unavailable here.

The service-loss peer, its 60/50 second limits and production supervision
are unchanged. The shared test file has a new digest. The existing WSL
service evidence stays tied to its recorded revision. A current-source
qualification would need fresh live checks.

## F4-E4-T1-ST26 · Measure the cost of reaching a second candidate

**Selected for the exposed candidate assignment, ahead of calibration.** First check which
existing picker measurements can be reused without logging card names.
For each original-controller call retain the mode, budget after caps,
candidate build time, first attempt duration and validity, projected
time at the second-candidate check and stopping reason. Keep results
separate from scored evidence. Test timing and memory stops independently
and verify that diagnostics leave search choices and order intact.
Check agreement with per-turn counters on the exposed development
assignment before expanding the sample. Keep new seeds, strength
changes, timeout tuning and campaign runs deferred.

**ST26 complete for the [timed candidate](Commander-Runner-Qualification.md#cost-of-a-second-candidate).**
All 12 observed returns agreed with the per-seat turn counters. Four
first attempts scored and eight reached the rollout limit. The projected
cost exceeded the second-candidate allowance on every call. Tests
checked the exact time boundary, memory refusal, candidate order,
heuristic fallback and random stream with diagnostics enabled and
disabled. Both archived V1 reports remained byte-identical. The largest
remaining uncertainty is where the first attempt spends its time.

## F4-E4-T1-ST27 · Locate the expensive stages of the first attempt

**Scope for the exposed Doctor/Yasmin candidate.** Split the time for
the first candidate into revalidation and targeting, game copy and
hidden-information shuffle, applying the play, simulated follow-up
actions and scoring. Record where a deadline is first observed and how
much elapsed since the preceding check. Keep measurements on the
original call and omit card identities. Separate scored attempts from
interrupted attempts, check the sum against elapsed time and preserve
the order of checks, candidate choices and random draws. Use the same
exposed assignment. Review overhead before drawing timing
conclusions. No new sample, tuning or permanent budget change is selected.

**ST27 complete for the [stage profile](Commander-Runner-Qualification.md#first-rollout-stage-costs).**
All 14 per-call totals reconciled. Copying and follow-up play accounted
for 84.3% of measured first-attempt time together. A second candidate
never ran. Tests covered repeated stages, AI session interruption, a
two-candidate rollout, unchanged revalidation order and random draws,
and invalid checkpoint timing. Archived V1 and V2 reports were unchanged.
ST28 takes priority because some lines reach scoring without testing the
rollout deadline and the longest gap spanned over two seconds.

## F4-E4-T1-ST28 · Review simulated follow-up costs and deadline checks

A response scored past its allowance without a rollout
check, and the end-step path spent over two seconds between checks.
Separate time spent choosing follow-up plays, resolving them and
advancing phases. Identify safe cancellation points and whether a
late score should remain usable. Preserve random state restoration,
candidate order and the separate AI session deadline. Review the
trade-off between completing a useful comparison and ending a rollout
earlier before changing any checks.

**ST28 complete for [sampled follow-up and deadline review](Commander-Runner-Qualification.md#follow-up-play-and-deadline-checks-with-jfr).**
Both exposed replays reached the game limit. The profile separated
phase advancement, resolution, choosing, waiting and playing. The
late response recurred but the long end-step gap did not. Keep
completed scores and existing deadlines. ST29 uses the same
recordings. ST30 checks a larger cost across the whole game.

## F4-E4-T1-ST29 · Break down game copy costs

Time player and match creation, card and zone
copying, object remapping, stack copying and static effect refresh in
the existing simulator. Separate the opening copy from subsequent
calls. Identify work worth optimizing and the correctness tests it
would require. Preserve hidden-information boundaries and isolation of
the live game. No pooling or snapshot reuse is selected.

**ST29 complete for the [sampled copy breakdown](Commander-Runner-Qualification.md#game-copy-samples).**
All 428 execution samples reconciled with ST28. Printed card construction
dominated both the opening and later copies. Allocation samples support
the same priority. Exact internal timings remain unresolved. ST31 owns
the fidelity and measurement requirements for a possible change.

## F4-E4-T1-ST30 · Check replacement-effect lookups without Monte Carlo

In both ST28 runs about a third of gameplay
execution samples included `ReplacementHandler.getReplacementList`.
Replay the exposed ST22 heuristic control once with the same JFR
settings and limits. Verify the assignment, progress, receipt and
absence of rollout activity. Compare caller stacks and card traversal
before prioritizing any optimization. Preserve engine semantics and
the existing qualification evidence.

**ST30 complete for the [heuristic comparison](Commander-Runner-Qualification.md#replacement-effect-lookup-with-and-without-monte-carlo).**
The control reproduced the lookup cost without any rollout activity.
ST32 takes priority over ST31 because both pilot types use this path.
ST3 retains startup variation and process headroom for calibration.
The process cap shortened this control by about seven seconds. Keep
that outcome separate from the two game timeouts.

## F4-E4-T1-ST31 · Evaluate repeated printed card construction

**Selected review.** Identify which work in `CardFactory.getCard` can safely
be avoided. Review the copier's existing alternate path for correctness
before any experiment. Compare behavior with the current copy using
the isolation and fidelity checks in ST29. Require a measured improvement
on later copies and track whether more searches compare two candidates.
Revisit finer timing only if sampling cannot distinguish designs.

**ST31 complete for the [alternate copier review](Commander-Runner-Qualification.md#printed-card-copy-fidelity).**
The existing alternate path failed 13 of 26 tests. Reject it before
performance testing. ST35 owns the broader fidelity checks and
measurement for any new design.

## F4-E4-T1-ST32 · Review repeated replacement-effect lookup

**Selected review.** Separate predictive land entry and tap or untap
checks from actual event replacement. Use the ST30 recordings to rank
callers, then determine which queries repeat on unchanged game state.
Before proposing a shortcut, identify how zone changes, last known
information, entering permanents, granted or removed effects, competing
replacements and layer ordering affect the answers. Require equivalent
eligible effects and ordering against the current engine and a measured
benefit to the heuristic control. No caching or engine change is selected.

**ST32 complete for the [caller review and repetition probe](Commander-Runner-Qualification.md#which-replacement-queries-repeat).**
Land entry was the top individual caller in all three profiles. Six
planner calls confirmed repeated predictions within a decision and
different answers across board states. Equivalence of skipped calls
and benefit to the heuristic control remain ST34 acceptance conditions.

## F4-E4-T1-ST33 · Review rollout budget accounting

Keep preparation, including
copying, charged to the decision by default. Distinguish the projected
cost of a second candidate from elapsed time, the independent AI session
and the game and process deadlines. Use the existing first-attempt records
to bound the effect of a cheaper copy. Identify what evidence could
justify a policy experiment. No deadline or accounting change is selected.

**ST33 complete for the [budget accounting review](Commander-Runner-Qualification.md#should-copying-count-against-the-rollout-budget).**
Keep copying charged. Removing all copy time in the fixed-work calculation
would let only eight of 17 scored first attempts clear the time check.
No additional comparisons were played. ST3 owns any later policy
comparison after the measured cost work.

## F4-E4-T1-ST34 · Test reuse of a single land prediction

First check whether omitting the
second prediction for a single option changes observable state. Compare
eligible effect identities and order, stored traits, ability controllers,
actual land selection and fallback with conditional, granted, removed
and competing effects. Retain the current path on any disagreement.
Only then measure the same exposed heuristic control and call counts.
No cross-branch or cross-decision cache is proposed.

**ST34 complete for the [isolated planner trial](Commander-Runner-Qualification.md#reusing-one-land-prediction).**
The nine positions matched with 76 fewer planner calls. The replays
do not establish a reliable game speedup. ST36 owns the remaining
behavior and performance checks before a production decision.

## F4-E4-T1-ST35 · Investigate immutable printed card preparation

Identify repeated parsing of immutable inputs
that could be avoided without sharing any mutable game state. Verify
ST29's isolation checks including attached cards, pending targets,
commander state and hidden shuffles. Require parity on ST31 before
comparing later-copy timings and successful candidate comparisons on
the exposed assignment. Stop if no safe boundary or benefit is found.

**ST35 complete for the [printed card preparation review](Commander-Runner-Qualification.md#printed-card-preparation-in-rollout-copies).**
The warmed fixture hit the script cache on all four copies. Repeated
cost splitting had little profile support. Keep the factory and use
the expanded isolation checks for future candidates.

## F4-E4-T1-ST36 · Validate the land planner change before adoption

Preserve the original name read before the
predicate and the debug path. Turn the conditional, duplicate and
competing effect checks into regressions for a production candidate.
Compare repeated original and trial runs in alternating order on
exposed seeds, separating startup and gameplay. Compare actual choices
and fallback, time in planning and game completion. Reject on unexplained
behavior changes or insufficient repeatable benefit. No shared cache.

**ST36 complete for the [repeated comparisons](Commander-Runner-Qualification.md#repeated-land-planner-comparisons).**
Matched all 72 land choices and reduced planning time in both pairs.
Keep the trial isolated given mixed gameplay times. ST3 retains any
reassessment during calibration.

## F4-E4-T1-ST37 · Investigate card view updates during copying

Use existing candidate profiles and a temporary
counter to distinguish initial, redundant and necessary view updates
during printed card construction. Trace readers, especially visibility,
alternate faces and game-specific state. Keep fresh views per copy.
Stop if there is no safely deferrable work. Require ST35 isolation and
visibility parity before comparing later-copy timings and completed
candidate comparisons on an exposed assignment. No view bypass.

**ST37 complete for the [view review](Commander-Runner-Qualification.md#card-view-updates-during-rollout-copies).**
One full initialization per printed card, no redundant passes in the
fixture. The color calculation also creates game abilities. Retain it.
ST38 resolved the visibility defect. ST39 owns any later separation
of presentation and ability construction.

## F4-E4-T1-ST38 · Restore face-down exile visibility in copied games

Check that
face-down exile has the right visible face and explicit viewers after a
copy, including foretell, non-owner permission and cards with no viewer.
Preserve public exile and isolate later permission changes. Avoid
replaying a game action or changing the live game.

**ST38 complete.** The [four-seat regression](../../../forge-gui-desktop/src/test/java/forge/ai/simulation/GameCopierIsolationTest.java)
failed on the ST27 runtime. The copied view allowed the owner to see
a face-down card only an opponent could inspect. The copied card's
rules state was already face down. [GameCopier](../../../forge-ai/src/main/java/forge/ai/simulation/GameCopier.java)
now maps explicit viewers to their copied players and refreshes the
view after insertion, when the exile-dependent foretell flag is
available. This restores state without replaying a turn-face-down
action. The original 32 ST35 tests and the added regression passed,
as did five GameSimulationTest cases covering player departure, exile,
effect cards, IDs and transformable token copies. The defect concerns
the view in a simulation. No change in actual game outcomes was shown.

## F4-E4-T1-ST39 · Separate mana display cost from ability construction

**Deferred behind ST3 calibration.** Revisit only if fresh profiles
still place this work on the path limiting completed comparisons.
Measure display-only work after accounting for ability creation and
subsequent access. Preserve lazy initialization order, IDs, hosts,
mana production, alternate faces and visibility. Require ST35 and
ST38 parity before measuring later-copy time and completed candidate
comparisons. Stop if isolating the display cost yields little benefit.

## F4-E4-T1-ST40 · Repeat the dedicated pair after the exile fix

Under ST3, use the first exposed Atarka assignment in two
fresh processes with the original planner and ST38 copier. Recheck the
native deck inspection and parent receipts. Keep the 180/240/8 second
limits. Compare progress, actual search, fallback and resource use.
No new seeds, held-out games or changes to reference budgets.

**ST40 complete for the [corrected pair](Commander-Runner-Qualification.md#dedicated-pair-after-the-exile-fix).**
Both games completed. The Doctor used rollout results on 17 of 29
searches. The final eight searches all fell back. Keep the current
limits and review additional seats before drawing conclusions.

## F4-E4-T1-ST41 · Check late search decisions across seats

Under ST3, use the remaining three rotations of the ST40
development block on Codex, preserving the first pair and all existing
limits. Validate the same frozen build and inputs before starting.
Check completion, starting player, progress and search outcomes by
seat, decision mode and turn. Separate games ending before turn 25
from late turns without searches. Compare the second-candidate time
checks, follow-up cost and internal deadline stops with ST40. Keep
failures and missing observations explicit. This is a diagnostic
rotation on one exposed seed. No held-out games or policy change.

**ST41 complete for the [exposed rotation](Commander-Runner-Qualification.md#late-searches-across-seats).**
The six normal games had matching terminal counts. Both games with
the Doctor in seat 4 timed out during gameplay. Three completed pairs
showed fewer late decisions by rollouts. The late time rejections
remain even with hypothetical free copying. Keep ST39 deferred and
review the incomplete pair under ST43 before the isolated ST44 case.

## F4-E4-T1-ST42 · Compare search timing across turn windows

For ST41 reporting, group the existing verified picker
observations by focal seat, mode and an explicit global turn boundary.
Keep incomplete observations, absent timing and games ending before
the boundary distinguishable. Test that second-candidate rejection,
rollout decisions and first-attempt cost remain distinct. No change
to the writer, controller, process or outcome protocol.

**ST42 complete.** The [offline report](../../../tools/commander-benchmark/README.md#compare-searches-before-and-from-a-turn)
uses the progress reader's decision turn. Review caught an interrupted
game that could show zero searches when only the opening of the boundary
turn had been recorded. The report now leaves that window null until an
interval covers it. Tests exercise normal and interrupted supervisor runs,
older formats, inconsistent timing and overlapping stop conditions.

## F4-E4-T1-ST43 · Investigate maximum X during mass removal

Two player timeouts on the unfinished seat 4
assignment sampled the same maximum-X payment path. Match the saved
stacks to the current code and the four deck lists. Probe that path
in an isolated four-player fixture with increasing mana sources.
Check the choice, X and source state. Separate a plausible workload
from proof of what happened in that game. No change to the mana
algorithm, picker, card rules, player session or reference budgets.

**ST43 complete for the [maximum-X review](Commander-Runner-Qualification.md#maximum-x-during-mass-removal).**
The stress fixture reproduced expensive payment planning across two
orders, with correct X and intact sources in 36 calls. It could not
identify the live ability or reproduce the full timeout. ST45 owns
that attribution gap.

## F4-E4-T1-ST44 · Verify fallback after an unsuccessful copied play

Trace the seat 3 turn 19 return to the
picker. Exercise a real copied first play that fails to apply while a
second play can be scored. Verify the live choice, payment isolation,
timing and fallback reason. Identify what V3 leaves unknown. Preserve
the per-call format and live AI behavior.

**ST44 complete.** On turn 19 the first attempt in the [seat 3 game](../assessments/F4-E4-T1/clash-search-rotation.json)
spent 2.04 ms applying the main-phase play with no follow-up, score or
deadline check. In `rolloutMain` this path returns null when
`applySpellAbility` fails. The picker tried three rollouts but retained
the heuristic because it lacked a score for the original choice.
The [picker regression](../../../forge-gui-desktop/src/test/java/forge/ai/simulation/PickerTimingTest.java)
isolates a failed payment and reverses the candidate order to verify
that the alternative scores. All 23 focused simulation tests passed.
V3 cannot tell a missing ability from a failed payment in the observed
game. The fixture establishes fallback behavior only. No live
legality failure was demonstrated. ST3 retains monitoring of non-time
fallback frequency before adding finer diagnostics.

## F4-E4-T1-ST45 · Attribute repeated maximum-X work

Under ST3, on one isolated diagnostic replay
of the exposed seat 4 candidate assignment, measure the count, elapsed time and
maximum X of mass removal evaluations, separating original games from
rollouts. Preserve the original receipts and limits. Compare the total
with elapsed game time without double counting nested evaluations.
Keep identity and hidden game state out of the output. If the slow path
does not recur, record that limitation. Require evidence of repeated
material cost before considering changes to X selection or payment.

**ST45 complete for the [diagnostic replay](Commander-Runner-Qualification.md#repeated-maximum-x-payment-checks).**
54 completed calls in the original game took 39.07 seconds. All
measurements exclude incomplete calls. Keep the old receipts and
budgets. Prioritize payment profiling over further copy work.

## F4-E4-T1-ST46 · Profile repeated payment checks

Under ST3, profile the ST43 four-player maximum-X
fixture with JFR. Restrict samples to the timed maximum-X call.
Check source ordering, cost adjustment and replacement queries
separately, accounting for overlap. Verify X, decisions and mana
sources. Use the measured hot path to choose a narrow trial only if
it can preserve payment order, state, recording and game rules.
No change to gameplay or campaign settings.

**ST46 complete.** The [payment profile](Commander-Runner-Qualification.md#payment-profile-on-the-isolated-board)
identified 62 evasion samples out of 592 in the maximum-X calculation.
Do not share scores between payments or assume identical tokens.

## F4-E4-T1-ST47 · Check zero-damage evasion scoring

Under ST3, trial a guard on the evasion terms in
`CreatureEvaluator` when the actual combat damage used in scoring
is exactly zero. Compare scores, mana order, decision, X and payment
state on matched boards. Include negative damage, power boosts and
toughness-based assignment. Alternate original and trial without JFR.
Retain the original if improvement is inconsistent or parity fails.
No shared cache or change to the X algorithm, budgets or card rules.

**ST47 complete for the [isolated trial](Commander-Runner-Qualification.md#zero-damage-evasion-trial).**
Score and source order checks passed. Mixed timing at 32 Treasures
leaves the change out of production. Defer further evasion work until
ST3 finds material impact across representative games.

## F4-E4-T1-ST48 · Check the second exposed Atarka assignment

Under ST3, use the second ST36 development seed
238923460962258 with opponent order 5 and rotation 0 only. Run a
fresh control then candidate under the unmodified ST40 build, same
limits, no JFR or trial code. Validate the pinned roster, parent
results, process headroom, logs and search windows. Preserve any
failure and stop after this pair. Compare with the earlier seat 1
observations. No new seed, held-out game, campaign or policy change.

**ST48 complete for the [second pair](Commander-Runner-Qualification.md#second-exposed-atarka-assignment).**
Both games finished. The Doctor used rollouts for 5/6 late choices.
The ST40 turn pattern did not recur. The two seat 1 games differ in
several ways. No defect in receipt validation or window attribution
surfaced. Keep ST39 and further evaluator optimization deferred.

## F4-E4-T1-ST49 · Check completion across the second rotation

Under ST3, complete the remaining three pairs of the ST48 block
on the original evaluator. Validate the frozen inputs, prior pair,
paired completion and early and late search counts. Keep incomplete
observations separate and distinguish game, process and player limits.

**ST49 complete for the [second rotation](Commander-Runner-Qualification.md#second-atarka-rotation).**
Seven games finished. The seat 3 candidate reached its game limit
after 31 observed searches. No printed evaluation timeout or shortened
game window explained it. ST50 checks search activity during the
longest intervals before considering a budget change.

## F4-E4-T1-ST50 · Check slow turns for search activity

The second seed's seat 3 candidate spent
over 52 seconds between turn openings with no picker returns. Review
the slowest fully observed interval per game on both ST41 and ST49
blocks using the validated progress files. Check outstanding searches
at entry, starts and returns across all seats, elapsed time, priority
calls and previous write costs. Keep the unobserved tail of a timeout
separate. Do not attribute elapsed time to the active player or a card
from turn boundaries alone. No new games or writer changes.

**ST50 complete for the [two-block interval review](Commander-Runner-Qualification.md#search-activity-during-slow-turns).**
No search was active in the longest fully observed turn of either
timed-out candidate. Snapshot writes took under 2 ms on those turns.
The 94-second unobserved tail on the first seed remains unknown.
ST3 retains the reference budget decision.

## F4-E4-T1-ST51 · Separate ordinary evaluation from game actions

Compare two diagnostic replays of ST49 rotation 2 in the candidate arm.
Existing counters can
exclude active searches but cannot apportion a slow turn among priority
evaluation, stack resolution and other work. For the next diagnostic
run on the second seed, align sampled JVM stacks with observed turn
boundaries. Document clock alignment uncertainty, sample loss, overlap
and unmatched or unfinished intervals. Separate original games and
copies and report only aggregate samples. Check whether the long
interval recurs before attributing cost. Do not infer a cause for a
previous run, record hidden game state or increase session limits.
Keep new seed allocation, held-out execution and promotion separate.

**ST51 complete for the [two turn profiles](Commander-Runner-Qualification.md#turn-profiles-for-the-second-seat-3-assignment).**
Both matches ended before turn 42. The original slowdown remains
unattributed. ST3 retains completion variability during calibration.
Review found a possible missing replacement cache dependency and
a costly precondition in the alternative-cost query.

## F4-E4-T1-ST52 · Check Vengeance replacement cache coherence

**Complete.** Both new PerfPatchRulesTest cases failed on the ST51
engine. After a type change on a warmed CardState, Divination lacked
the Vengeance rule and Dark Tutor retained it. The rules cache now
tracks the same Vengeance subtype that the builder reads. The tests
check host identity, the spell restriction, stack origin, exile
override and the separate read without global rules.

**Review.** All 26 declared rules tests and 14 flashback, picker timing
and copy isolation tests passed. Adventure, Omen and the three counter
flags already covered the other conditional rules. There is no evidence
this defect occurred in ST49 or explains the timeout. Keep pre-fix
measurements tied to their original build. [PR-023](../Upstream-PR-Candidates.md#pr-023--vengeance-replacement-rules-after-subtype-changes)
tracks upstream review. ST53 remains next.

## F4-E4-T1-ST53 · Reject irrelevant static abilities before zone checks

**Complete for the trial.** The stack query in GameActionUtil calls
GameAction.hasStaticAbilityAffectingZone. Among the 275 and 23 ST51
samples directly inside that query, 234 and 4 were checking conditions,
including 229 and 0 filtering cards. Only 11 and 4 were parsing zones.
These are observed stacks. They do not identify which cards ran.

A temporary native four-player fixture compared the original, moving
layer and implicit battlefield exclusion before conditions, and replacing
only the default zone parse with an enum comparison after conditions.
Each board started with six Grizzly Bears per player. All three agreed
for every ZoneType and each of null, ABILITIES and MODIFYPT. Median ns
per Stack/ABILITIES query in two JVMs follow. Each rotated trial order
over six warmup and nine measured batches of 2,000 per variant, reversing
the rotation in the second JVM. These are isolated timings.

| Added cards | Original | Early exclusion | Default enum only |
| --- | ---: | ---: | ---: |
| None | 1,364 / 1,055 | 919 / 3,186 | 1,492 / 926 |
| Three Winged Slivers per player | 6,542 / 10,003 | 1,664 / 1,946 | 2,537 / 2,624 |
| Jetmir, Nexus of Revels | 47,347 / 46,823 | 1,038 / 934 | 45,246 / 45,458 |
| Flamekin Herald | 861 / 875 | 907 / 918 | 1,030 / 866 |

**Review.** Reject early exclusion. A synthetic battlefield grant with
a CheckSVar condition using Count$Random.1.2 produced false in all three
queries but consumed one, zero and one draws respectively in both JVMs.
This can change later draws without changing the immediate answer.
No production change in ST53. Preserve condition order in ST54 before
considering another approach to card filtering in ST55.

## F4-E4-T1-ST54 · Preserve condition evaluation in zone queries

**Complete.** GameAction uses the battlefield enum when AffectedZone
is absent. Explicit lists still use ZoneType.listValueOf. All three
StaticAbilityZoneTest cases passed on the original and changed code.
The tests exercise Jetmir’s threshold with an opponent’s creature,
null and mismatched layers, explicit lists and All, suppression and the
next seeded draw after two skipped grants, a match and an unvisited grant.
All 14 related flashback, picker timing and copy isolation tests passed.

**Review.** The only change to evaluation is avoiding parsing the
implicit zone. The order of conditions, layer checks and the first
match stays intact. No results survive a query. The ST53 timings
support a saving when many grants use the default zone. Card
filtering remains expensive and ST55 tests one predicate separately.

## F4-E4-T1-ST55 · Check the commander property cost in presence tests

**Complete.** ST51 had 224 samples in CardProperty.cardHasProperty
during one profile’s alternative-cost zone queries. The other profile
had none there. The stacks identify the method but do not name the
predicate. Two cards in the pinned pod, Thunderfoot Baloth and
Tyrant’s Familiar, use Card.IsCommander+YouOwn+YouCtrl. The exact
IsCommander check moved from near the end of the property chain to
immediately after the phasing check. It still calls Card.isCommander,
which accounts for melded and merged cards.

The native four-player fixture gave each player six Grizzly Bears,
then added Atarka, World Render as the first player’s commander and
the indicated permanents under that player’s control. Four fresh JVMs
ran original, trial, trial, original. Each rotated the six boards over
six warmup rounds and twelve measured rounds of 900 Stack/ABILITIES
queries per board. Every query returned false. Median ns per query
follow in run order.

| Added cards | Original 1 | Trial 1 | Trial 2 | Original 2 |
| --- | ---: | ---: | ---: | ---: |
| None | 1,537 | 1,567 | 1,262 | 1,411 |
| Beastmaster Ascension | 30,878 | 32,765 | 34,024 | 45,853 |
| Jetmir, Nexus of Revels | 59,014 | 57,397 | 68,561 | 75,321 |
| Thunderfoot Baloth | 234,957 | 17,358 | 19,184 | 347,078 |
| Tyrant’s Familiar | 118,052 | 11,101 | 9,658 | 136,360 |
| Both Lieutenant cards | 365,292 | 25,354 | 25,575 | 480,919 |

**Review.** All three Lieutenant boards improved in both comparisons.
Controls varied in both directions. The regression for Thunderfoot
Baloth passed before and after the move. It covers a stolen commander,
a commander under opposing control, returned control, phasing out and
back in, and explicit access to a phased-out commander. All 44 focused
rules and simulation tests passed on the changed build. Card traversal
and compound restrictions are unchanged. This gives no estimate of
whole-game savings or cause for the earlier timeout.

## F4-E4-T1-ST56 · Check the revised engine on the earlier timeout assignment

**Complete for the [engine replay](Commander-Runner-Qualification.md#revised-engine-replay-of-the-seat-3-candidate).**
A clean rebuild changed only the expected six classes. Parent outcome,
search counters and progress reconciled. The game ended normally on
turn 42. ST3 retains completion variability and reference calibration.
No new seed or change to budgets.

**Review.** A default PermanentCreatureAi confirmation warning appeared
in all eight ST48/ST49 games and the replay. It identifies the host and
handler but omits the mode and whether it occurred in a simulation copy.

## F4-E4-T1-ST57 · Classify the default confirmation warning

**Complete for warning classification.** GameAction.stateBasedAction_Commander
asks the owner to confirm ChangeZoneToAltDestination under rule 903.9a
using the first spell ability with fallback. AiController dispatches by
API. PermanentCreatureAi inherits SpellAbilityAi.confirmAction, which
prints the warning and returns true. That path has no timer or exception.

A temporary four-player native fixture enabled the Commander variant
and placed Yasmin Khan or Emmara, Soul of the Accord on the battlefield.
For each card, test both with and without Player.addCommander. Move it
through GameAction.moveTo to the graveyard or exile, verify arrival,
then run checkStateEffects twice. All eight cases passed on the ST56
engine. Each commander produced one warning on the first check and
entered the command zone. Ordinary copies stayed in the destination
without a warning. No second check produced a warning. The warning
strings matched all five lines from ST56.

**Review.** The warning alone cannot establish which question was
asked or whether it happened during a rollout. It is insufficient
evidence of a timeout, illegal play or poor strategy. Preserve the
policy and log classification. [F1-E2-T2](Feature-1-Subordinate-Choices.md#f1-e2-t2--identify-commander-return-choices)
owns the deferred observation design. ST3 retains priority for
reference calibration with a separately selected seed and run budget.

## F4-E4-T1-ST58 · Verify the development reference host

**Complete.** The [host record](../assessments/F4-E4-T1/clash-development-host.json)
matches ST56 for the engine, full classpath and decoded deck inspection.
A fresh inspection resolved all four pinned lists. The reference CPU
quota, affinity and memory limit match. Use one isolated JVM at a time
and keep progress, search and rollout-stage timing enabled without JFR.
Keep the 180-second game, 240-second process and 8-second cleanup
allowances and the existing player session. The new home and inspection
path change the execution digest.

**Review.** Run artifacts reside on tmpfs given limited checkout space.
That storage and the shared CPU quota limit transfer to a home PC.
Check limits during the batch. ST59 owns seed isolation and allocation.

## F4-E4-T1-ST59 · Reserve four development blocks

**Complete.** The [frozen plan](../assessments/F4-E4-T1/clash-development-plan.json)
uses the ST58 config. Cross-checked the 76 historical effective game
seeds against assessment JSON, 51 local plan files including copies,
93 trace headers and four export manifests. Also excluded 732629 from
the synthetic interval study. Unreported external history is outside
this check. Python 3.12.14 secrets drew 48-bit values without replacement
against exclusions, an independent uniform opponent order from 0–5 and
a bit for candidate first in rotation zero, alternating thereafter.
The [inventory](../assessments/F4-E2-T1/development-seeds.json) reserves
all four before play, bringing the total to 80.

**Review.** All 16 pairs share their seed and seats. Each arm leads
eight pairs. Order 5 occurred twice by chance. Retain both draws.
The 32 assignments give four independent blocks. No replays, held-out
execution or adjustment to obtain a desired number of completions.

## F4-E4-T1-ST65 · Identify callers of logged evaluation waits

**Selected during ST60.** The second block has worker timeout samples
from both a rollout and ordinary priority while both games finished.
Before comparing arm reliability, distinguish these paths when the
adjacent waiting stack permits it. Preserve unknowns, V1 and V2 outputs,
and parent authority. Test nested waits, missing evidence, and
interrupted or interleaved logs. Keep diagnostics separate from policy,
training data, and scoring. No change to the running workload.

**Complete.** The opt-in V3 reader identified one rollout wait in
1/1/candidate and three main-loop waits in 1/2/candidate, matching
manual inspection of the two logs. The rollout’s stack also includes
the outer main loop. Use the innermost priority caller. The eight
search report tests include parent-verified normal and timed-out games,
interrupted and unrelated stacks, nested callers and absent logs.

**Review.** The waiting trace and the sampled worker trace describe
different threads. Adjacency can be lost in mixed output. Leave unknown
paths unattributed. ST61 owns counts for the entire batch and ST62 owns
actual picker counters. No outcome or historical report version changed.

## F4-E4-T1-ST60 · Run the frozen four-block schedule

**Complete.** The [32 parent receipts](../assessments/F4-E4-T1/clash-development-receipts.json)
follow ST59 schedule order. Run each slot once via run_slot.py with
the same staged jars and home, one new process per game. slotSeconds
uses monotonic time around that command, including its Python work,
input verification, startup and receipt handling. It excludes the
one-time study setup and offline checks. All 32 outcomes were normal.

**Review.** Replayed check_attempt against the original assignments,
child hashes, outcomes and native durations. Host limits matched
before and after every slot. Both arms agreed on all starting seats.
Three blocks started in seat 2 and one in seat 4, giving each deck
four starts per arm by rotation. Retain the uneven seat distribution.
Logs include five evaluation waits, handled separately under ST61
and ST65. No replacement games or independent confirmation claims.

## F4-E4-T1-ST61 · Compare completion and cost by arm

**Complete.** [Deadline checks and costs](../assessments/F4-E4-T1/clash-development-costs.json)
reconcile with all 16 pairs. Every game had all 180 seconds available.
No game or process timed out and no evaluation was abandoned. Each cell
below gives median / maximum, in seconds unless indicated. At 16 games
per arm the report’s nearest-rank p95 is the maximum. These observations
do not establish rare failure rates or the uncapped duration tail.

| Measurement | Heuristic | Doctor with Monte Carlo |
| --- | ---: | ---: |
| Full slot command | 68.42 / 139.54 | 86.89 / 179.06 |
| Slot preparation | 2.74 / 4.03 | 2.88 / 5.27 |
| JVM launch to game release | 13.80 / 19.96 | 13.42 / 22.64 |
| Native match | 47.20 / 119.58 | 66.79 / 148.91 |
| Launch through reap | 62.56 / 133.27 | 80.63 / 171.64 |
| Child CPU | 116.48 / 223.41 | 146.14 / 308.45 |
| Peak child RSS in MiB | 794.5 / 893.5 | 776.0 / 917.4 |

Supervisor cleanup stayed under 1 ms. Full slot time includes other
Python and verification work. Launch through reap already includes
startup and gameplay. The candidate took longer in 11 pairs. Its
median paired difference was +16.71 seconds, ranging from −61.25
to +55.90 seconds. The mean difference was +14.65 seconds. Different
play and game lengths contribute alongside search work.

**Review.** All 32 logs were available. No picker failure lines were
observed. V3 found two rollout wait markers in separate candidate games
and three main-loop markers in a third. Neither player identity nor
the cause of a wait follows from a marker. Both rollout worker samples
included CountersPutAi. Check repeated stack paths under ST66 before
considering a budget change. ST62 still owns verified search activity.

## F4-E4-T1-ST66 · Check common work across the five logged waits

**Selected after ST62.** Inspect only the existing capped worker frames
and the waiting paths. Separate direct evidence of common calls from
hypotheses about the reason for a timeout. Check whether similar
patterns merit investigation ahead of budget selection. No new games,
policy changes or extra profiling.

## F4-E4-T1-ST62 · Reconcile Monte Carlo activity

**Complete.** [Search windows and stage totals](../assessments/F4-E4-T1/clash-development-search.json)
agree with all final child counters and progress hashes. Only the
Doctor in candidate games recorded searches. Across 16 games all
308 starts returned, with 556 reported rollouts. Turn 25 is a global
turn boundary. All 16 games reached it.

| Window | Returned | Informed by rollouts | Time stops | Already past limit at check | Rollouts |
| --- | ---: | ---: | ---: | ---: | ---: |
| Before 25 | 152 | 88 | 62 | 17 | 281 |
| From 25 | 156 | 85 | 67 | 38 | 275 |
| Total | 308 | 173 | 129 | 55 | 556 |

Of the 173 informed decisions, 75 kept the heuristic, 66 held,
25 overrode, two changed a target and five returned the picker’s
wins reason. None of those labels establishes a match win. The other
135 include the 129 time stops, four unsimulatable heuristic choices,
one single candidate and one deadline. The 173 allowed second-candidate
checks happen to equal the informed count. Four first wins bypassed
the check and four allowed checks returned unsimulatable.

**Review.** The picker projects the cost of a second candidate from
the first attempt. In 74 time stops the check had not passed the limit
but the projection exceeded it. All 33 first attempts reporting a rollout
limit stopped at PLAY_OUT. Of 155.37 seconds in first attempts, follow-up
play took 85.67, copying 36.91, applying the choice 16.06 and scoring
13.58. These times are already inside gameplay. Keep copying in the
budget. The late window incurred more past-limit stops, with follow-up
time increasing from 32.36 to 53.31 seconds and copying decreasing from
23.54 to 13.37. The observations support checking existing wait
evidence under ST66 before any proposed change to limits.

### ST66 review

**Complete.** Split each of the five ST61 worker samples at its marker
and retain at most 30 consecutive printed frames. Compare the methods
within each ST65 caller group. The two rollout samples (28 and 30
frames) both included CountersPutAi.checkApiLogic, shouldPumpCard,
attacker selection and predicted blocks through makeGoodBlocks.
One was reading triggers, the other keywords. Three main-loop samples
in one game all included ComputerUtilCost.canPayCost and
ComputerUtilMana.payManaCostImpl. Two extended back to makeGoodBlocks.
The other reached the 30-frame cap in canDestroyAttacker.

**Review.** Four samples share a blocker evaluation path. The fifth
also contains combat prediction, but no single Forge method is visible
in all five. Every sample is conditional on a wait expiring and the
three main-loop samples share a game. Neither prevalence across
regular decisions nor time spent in any method follows from that.
No evidence here of a process failure or a need for a longer player
session. Proceed with ST63.

## F4-E4-T1-ST67 · Conditional combat prediction investigation

**Selected after ST69.** [Repeated worker samples](Commander-Runner-Qualification.md#interrupted-games-and-search-decisions)
show combat prediction in interrupted games on three fresh seeds.
First identify how to time predicted combat within individual decisions,
including ordinary calls that return before a worker deadline. Compare
blocks 9, 10 and 25 with completed games and the interrupted 28/2 pair
without observed waits. Treat diagnostic replays as development data
and preserve ST68 outcomes. Record calls, elapsed time, early exits
and whether the surrounding decision finished. Avoid double counting
nested calls. Check measurement overhead before interpreting timings.
Compare timed ordinary decisions with the slow cases before proposing
a change. Keep copied and main-game work separate and verify legal
attackers, blockers and payment decisions if a trial is warranted.

### ST67 measurement plan

**Selected.** For each supervised spell-list worker, time the worker
body and the union of outermost predictNextCombat calls with a monotonic
clock. Count no-attacker returns and exceptional exits separately.
Classify the game as original or simulation copy at worker creation.
Split coordinator wait failures and worker expirations from ordinary
returns. Compare those returns below and at or above 100 ms as a
descriptive threshold only. Read the diagnostic lines independently
of verified game status. A killed process can leave a partial log.
Use 0/0 candidate with timing off then on to screen for perturbation.
Record the limitations of that comparison before interpreting remaining
development replays. No threshold is used to change play.

### ST67 review

**Complete for diagnostics.** [Seven direct replays](Commander-Runner-Qualification.md#combat-prediction-in-spell-evaluations)
include an off/on cost check. Rechecked each direct attempt and verified
the final snapshots of six finishes. All 10,597 observed worker rows
from the six enabled games reconcile by game and wait status. Two
TestNG cases exercised nested measurement and the native dedicated
worker boundary. Two reader tests distinguish outcomes and reject
inconsistent counters. The parent game dispositions remain unchanged.

**Gap.** A high aggregate time does not identify which predictions
could be avoided. Keep ST70 and F4-E3-T1-ST5 ahead of a new experiment
because they use existing data or synthetic trials.

## F4-E4-T1-ST71 · Attribute repeated combat predictions

**Proposed.** Start with a caller and state lifetime inventory. Identify
how opponent, excluded blockers, board state, payment checks and random
choices can differ between calls. Distinguish repeated work from distinct
predictions before proposing reuse. Any measured trial must preserve
legal assignments, random consumption and isolation across copies. Keep
new play, caching and changes to the AI policy outside this design.

### F4-E4-T1-ST71 review

**Complete for design.** The [caller inventory](Commander-Runner-Qualification.md#combat-prediction-callers-and-state-lifetime)
found variable exclusion sets, early exits, affordability checks and
possible random draws. Seven native fidelity tests passed against the
ST67 build. No safe reuse boundary follows from the available counters.

## F4-E4-T1-ST63 · Propose development operating limits

**Complete.** Retain the [current single-worker settings](Commander-Runner-Qualification.md#four-fresh-development-blocks-on-the-revised-engine)
for further development measurements. Mean observed cost is 86.80
seconds per assignment across both arms.

**Review.** One block took 938 seconds while the other three took
609–618 seconds. Show both mean and slow-block capacity. The original
13,000 verified game target leaves little time for shared desktop use,
failure or interruption. Reassess study precision before increasing
scale. No operating defaults or formal qualification limits changed.

## F4-E4-T1-ST64 · Review feasible study size

**Complete.** The [paired review and 24 synthetic scenarios](Commander-Outcome-Analysis.md#four-block-feasibility-review)
show why a shared-PC development run can be informative while a
formal improvement claim remains uncertain. Four successful blocks
and two candidate wins are too few to choose a new statistical
method or establish reliability.

**Review and priority.** Keep the challenge lineup and current
settings. The two observed gaps require separate designs.

1. **F4-E4-T1-ST68 proposed first.** Select a reliability criterion
   and time allowance before the [fixed block check](Commander-Outcome-Analysis.md#proposed-next-reliability-check).
   Recheck the host and all seed reservations before drawing. No
   additional games or partition allocation selected.
2. **F4-E3-T1-ST5 proposed before confirmation.** Compare low control
   win probabilities with partial rotation correlation and arm-specific
   missingness in the paired interval study. Predeclare a range of
   baselines, overlap and failure patterns. Report false positives,
   coverage, power and cost for each fixed schedule. Retain V1 until
   method selection. Avoid fitting scenarios to two observed wins.

ST67 stays conditional. F4-E2-T1-ST3 retains balanced-pod review
separately. The ST58–ST66 work adds no pilot policy or new data
permissions. The full benchmark suite ran 118 tests with 116 passing
and two live service tests skipped because the host lacks a systemd
user manager.

## F4-E4-T1-ST68 · Fixed development reliability check

**Complete.** The [29-block plan](../assessments/F4-E4-T1/clash-reliability-plan.json)
keeps the verified ST58 configuration and the ST59 sampling procedure.
Reserved 29 fresh seeds after checking 80 prior game seeds, the synthetic
interval seed, 53 local plan files including copies, 93 headers and four
export manifests. Starts alternate within each block. Each arm leads
58 pairs. No resampling on the basis of a starter, failure or outcome.

Use the local campaign controller, one worker, alpha 0.05. Count complete
eight-game blocks following the [fixed criterion](Commander-Outcome-Analysis.md#proposed-next-reliability-check).
Preserve receipts across sessions. A verified prefix can resume under
the same plan. An active marker after a controller loss needs inspection
before any further admission. Keep the four exploratory blocks separate.

### ST68 review

The controller reached SCHEDULE_EXHAUSTED. The [reliability criterion](Commander-Outcome-Analysis.md#fixed-reliability-results)
failed with 22 complete blocks out of 29. All 232 parent records agree
with the schedule and terminal report. Six candidate games and two
controls reached the [game deadline](Commander-Runner-Qualification.md#fixed-reliability-campaign).
The cause remains open. The new schedule brings known development
game seeds to 109. Do not reuse these seeds for held-out evaluation.

## F4-E4-T1-ST69 · Review the eight interrupted games

**Complete for existing evidence.** Align ST68 progress snapshots,
picker timing and printed worker samples with each receipt. Compare
completed and interrupted games by arm, identify recurrent combat
prediction paths by block and reassess ST67. Reconcile verified search
totals with individual calls and report partial observations separately.
Preserve the limitations of truncated evidence. No new games, changes
to limits or attribution of a timeout to a sampled method.

### ST69 review

[Progress and log review](Commander-Runner-Qualification.md#interrupted-games-and-search-decisions)
reconciled 224 final snapshots and separated eight partial streams.
All candidate finishes account for 2,003 picker returns. The logs
justify prioritizing ST67, but four interrupted games had no printed
wait. No change to game or AI limits follows from these samples.
The common search fallback warrants its own analysis under ST70.

## F4-E4-T1-ST70 · Explain search time stops

**Selected after ST67.** Compare the cost of first attempts on time
stops and informed returns by decision type, game and turn window.
Separate projected overruns from elapsed overruns and inspect copying,
application, follow-up and scoring costs. Use existing ST62 and ST69
timings where available, reporting sample sizes and the contribution
of unusually expensive games. Keep partial games separate. Reconcile
to the original counts and distinguish policy limits from host variation.
First-attempt timing cannot show what an unplayed alternative would
have cost or whether it would have changed the winner. No budget
adjustment or replacement picker is part of this analysis.

### ST70 review

**Complete.** [Cost groups](Commander-Runner-Qualification.md#cost-of-search-time-stops)
reconcile by game, mode and turn window with the 308 ST62 returns,
2,003 verified ST69 returns and 119 partial returns. A boundary test
checks the exact deadline, the first turn of the late window, missing
telemetry, zero returns and separation of interrupted games. Frequent
stops persist at the same limit and across games. ST71 should distinguish
prediction during simulated follow-up from main-game costs before
proposing changes. No evidence here supports changing the budget.

## F4-E3-T1-ST5 · Low-win fixed-schedule interval study

**Selected synthetic design.** Before generating outcomes, freeze the
following sensitivity grid. Keep the ST68 development schedules at
636 and 1,272 blocks (14 days at 12 or 24 hours/day). Price each
block at 27,557.898262286 / 29 seconds. Use 1,000 trials per row,
the existing synthetic RNG seed 732629 in a fresh stream, and alpha
0.05 for both V1 and the exploratory paired mixture.

Cross control win rates of 5% and 10% with gains of zero and five
percentage points. Use these ordered scenarios for each combination.

1. Independent arms and rotations with complete outcomes.
2. Set both-win probability to half the control rate. Keep rotations
   independent and complete.
3. Same overlap. With probability 0.5 per block repeat one pair of
   true results through all rotations, otherwise draw four pairs.
4. As in 3, independently mask 2% of controls and 5% of candidates.
5. As in 4, additionally hide 10% of remaining candidate wins.

The overlap and loss rates span plausible examples. They are not
estimates of an individual pilot. Mask each game separately, even
for shared outcomes. Keep every assignment. Measure interval coverage,
mean width, and the fraction whose lower endpoint exceeds zero or
five points. At zero gain, exclusion above zero is a false positive.
At five points, it is power for a positive difference. Requiring the
lower endpoint to exceed five points tests a different claim. Keep
V1 and all existing gameplay limits. No new Forge seeds or play.

### F4-E3-T1-ST5 review

**Complete.** The [fixed study](Commander-Outcome-Analysis.md#low-win-sensitivity)
covers 40,000 synthetic trials. Tests confirmed the specified variance,
independent masking of shared outcomes and endpoint means with hidden
wins. All 40 rows reconciled by schedule, true gain, control probability
and scenario. The benchmark suite ran 124 tests, 122 passed and two
live service cases skipped. The missingness sensitivity motivates a
separate design decision before any confirmatory schedule.

## F4-E3-T1-ST6 · Prospective study requirements

**Proposed before confirmation.** Compare feasible missingness rates
by arm, reliability targets and sensitivity to the desired true gain.
Select the required probability of detecting a gain and the primary
interval with the owner before allocating fresh blocks. Retain shared
seed accounting and distinguish positive gain from exceeding a
minimum useful effect. No scoring change is selected.

### F4-E3-T1-ST6 · Sensitivity grid before owner selection

**Analysis complete.** Use the ST5 partial-sharing model
with 10% control wins, half-control overlap and 636 or 1,272 blocks.
Cross true gains of 0, 5 and 8 points with control/candidate masking
of 0/0, 0.5/0.5, 1/1, 1/2 and 2/5 percent. Mask independently without
additional hidden wins. Use the ST5 seed, trial count and interval
methods in a separate synthetic stream. Compare the probability of
detecting a positive gain with the expected share of complete blocks.
This grid tests assumptions. The primary method, detection target and
acceptable missingness still need owner selection.

### F4-E3-T1-ST6 review

The [30,000 trials](Commander-Outcome-Analysis.md#completion-and-detection-probability)
separate completion from detection probability. Verified in all 30
scenarios that the mass of equal endpoints matches the probability
of a complete block and that expected endpoint width equals the sum
of arm masking probabilities. The reporting baseline stays unchanged.
ST72 is the next proposed engineering item because the observed losses
and throughput limit useful sensitivity on a shared PC.

## F4-E4-T1-ST72 · Distinguish repeated inputs from different blocker trials

[ST72a complete for forecast inputs and scope](Commander-Runner-Qualification.md#st72a--combat-forecast-inputs-and-measurement-coverage).
[ST72b complete for fixed counters](Commander-Runner-Qualification.md#st72b--fixed-combat-prediction-counters).
[ST72c complete for fixed overhead](Commander-Runner-Qualification.md#st72c--fixed-forecast-measurement-cost).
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
ST72d completes fixed comparisons. Live use remains deferred pending
tighter timing precision and a bounded replay plan.

**Proposed before any optimization.** Follow the ST71 measurement
design. Reconcile total worker counts and durations, quantify distinct
opponent and exclusion trials separately and assess the cost of the
new counters. Require a bounded diagnostic replay plan before further
play. No cache or heuristic change selected.

## F4-E4-T1-ST73 · Attribute long turns outside search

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
[ST5e.5d.3 verified the disjoint sample design](Adaptive-Search-Budgeting.md#st5e5d3--disjoint-sample-design). [ST5e.4b.3 verified 2, 3, 4 and 5 seconds](Adaptive-Search-Budgeting.md#st5e4b3--four-turn-allowances). [ST5e.4b.4 verified eight games](Adaptive-Search-Budgeting.md#st5e4b4--eight-commander-launches). [ST5e.4b.5 complete on fixed positions](Adaptive-Search-Budgeting.md#st5e4b5--controlled-repeatability-under-turn-pressure). [ST5e.4c.1 reviewed the eleven fallbacks](Adaptive-Search-Budgeting.md#st5e4c1--four-second-fallback-review). [ST5e.4c.2 verified 750 and 1,500 ms requests at 4 s](Adaptive-Search-Budgeting.md#st5e4c2--base-request-at-four-seconds). [ST5e.4c.3 verified four games](Adaptive-Search-Budgeting.md#st5e4c3--live-base-request-comparison). [ST5e.4c.4 verified 128 measured searches](Adaptive-Search-Budgeting.md#st5e4c4--matched-requests-after-warm-up). [ST5e.4c.5 reviewed both pauses](Adaptive-Search-Budgeting.md#st5e4c5--slow-streaks-with-limited-turn-balances). [ST5f.1–2a verified two research games and opt-in preparation](Adaptive-Search-Budgeting.md#st5f--research-timing-across-games). [ST4e.1–3 verified two more research games, ST4e.4–7 verified including V15 live timing](Adaptive-Search-Budgeting.md#st4e--copied-action-reliability). [ST5f.3e fixed positions verified through ST5f.3e.6a, ST5f.3c.2 verified for equal 90 s focal ceilings, ST5f.3d verified for one pair. ST5f.3e.6b design complete, ST5f.3e.6c verified through .3 on 7/3, .6d deferred. ST5f.3f and .1 verified, ST5e.5d.4a–b verified, .4c proposed for native parity](Adaptive-Search-Budgeting.md#st5f3--matched-strategy-comparisons). [Native selector feasibility and numeric verification](Adaptive-Search-Budgeting.md#st5e5d4a--native-selector-feasibility). Defer ST5e.4c.6 until bounded testing resumes. Retain ST5e.5d.4 and ST5e.5e with ST74.4. Preserve production defaults.
Four turns with no picker calls in the
ST5d.2a workload probe consumed 66.89 seconds. Reconcile phase
intervals with native turn durations and separate priority sessions,
combat and residual time. Check existing diagnostics first and
measure any instrumentation overhead. Require a separate bounded
replay plan before further games. No new timer or optimization selected.

**ST5d.2c.4 follow-up.** The 20/2 reference run logged a live
`FutureTask.get` timeout under `PhaseHandler.mainLoopStep`. The
worker stack sampled mana ability sorting, `Card.canUntap` and
replacement lookup. Check elapsed time in those callers during
ST73. One stack sample cannot establish which work consumed the
wait or identify the seat. Keep it separate from copied choices.

## F4-E4-T5 · Adaptive search budgeting and decision evidence

**Selected ahead of ST72 and timeout changes.** Establish interpretable
comparison costs and an evaluation protocol for future adaptive search.
Keep the baseline, timers and candidate selection unchanged during
measurement. [Budget design](Adaptive-Search-Budgeting.md).

1. **ST1 complete for design.** Source review found that attempted
   candidates and decidedByRollouts cannot establish a scored pair.
   A failed challenger can leave the first line alone in the race.
2. **ST2 complete.** Added opt-in per-call evidence to the dedicated
   benchmark and a strict reader. Reconcile with existing counters,
   test real paired and unscored alternatives and keep older progress
   versions readable. No changes to normal games or training exports.
3. **ST3 complete for one [development replay](Adaptive-Search-Budgeting.md#f4-e4-t5-st3--development-replay-review).**
   All 18 returns and 40 attempts reconciled. Closed the ST2 gap
   distinguishing two comparisons followed by pruning from failures.
4. **ST4a–c complete for [native availability and execution diagnostics](Adaptive-Search-Budgeting.md#st4c--replay-and-gap-review).**
   Reconciled 426 priority entries at the focal seat. Ten heuristic
   fallbacks played successfully. The single rollout decision had no
   scored challenger. ST4d proposes an isolated engine review of the
   loyalty exception before changing the baseline.
5. **[ST5a complete](Adaptive-Search-Budgeting.md#st5a--first-simulated-follow-ups).**
   Reused ST68 stage clocks. [ST5b complete for the four development
   replays](Adaptive-Search-Budgeting.md#st5b--matched-replay-results).
   Confirmed a scored pair through a successful play. The sample
   cannot establish a new budget. [ST5c complete for design](Adaptive-Search-Budgeting.md#st5c--proposed-bounded-comparison-trial).
   The [equal-time audit](Adaptive-Search-Budgeting.md#st5c--equal-time-trial-decision)
   found that the extended deadline can exceed the remaining turn
   balance.
6. **[ST5d.1 complete for the opt-in clock](Adaptive-Search-Budgeting.md#st5d1--common-clock-diagnostic).**
   Both development games finished. Clipping prevented oversized
   grants, but in-flight operations could still finish late.
7. **[ST5d.2a complete for guarded rollouts](Adaptive-Search-Budgeting.md#st5d2a--guarded-rollout-diagnostic).**
   All six expired attempts recorded their stopping point. Both
   arms had scored pairs in two of six eligible MAIN searches.
   The [workload follow-up](Adaptive-Search-Budgeting.md#st5d2a-follow-up--search-cost-without-local-time-limits)
   completed both games. The longer session returned 18 scored
   comparisons in 83.94 seconds of picker time. Track copied-game
   worker timeout attribution in ST5d.2c and outside time in ST73.
   The [four-game extension](Adaptive-Search-Budgeting.md#four-game-results)
   verified 80 searches under the same workload90 settings. Keep
   the first-pair experiment scoped to two-option MAIN choices.
   [ST4e](Adaptive-Search-Budgeting.md#gap-review-and-priority)
   retains copied-play failures. [ST5d.2d.1 Commander pilot](Adaptive-Search-Budgeting.md#commander-convergence-results)
   measured rankings, preferred actions and simulated pruning on
   20 positions with 20 unpruned rounds apiece. The separate
   [board experiment](Adaptive-Search-Budgeting.md#controlled-battlefield-cost)
   varied permanent count and creature mix under fixed sampling.
   [ST5d.2d.1 complete for the constructed stress case](Adaptive-Search-Budgeting.md#hidden-draw-sensitivity-and-pruning).
   [ST5d.2d.2 complete for matched pruning trials](Adaptive-Search-Budgeting.md#results-on-fresh-streams).
   The four-round rule reduced reversals but missed the initial
   [repeatability target](Adaptive-Search-Budgeting.md#decision-repeatability-targets).
   [ST5d.2d.3 complete for independent 20/50-round trials](Adaptive-Search-Budgeting.md#st5d2d3--sensitivity-at-20-and-50-rounds).
   [ST5d.2d.4 complete for early margins](Adaptive-Search-Budgeting.md#st5d2d4--early-margin-and-later-switches).
   [ST5d.2d.5 complete for the draw distribution](Adaptive-Search-Budgeting.md#st5d2d5--draw-distribution-and-expected-repeatability).
   [ST5d.2d.6 complete for bonus sensitivity](Adaptive-Search-Budgeting.md#st5d2d6--sensitivity-to-the-heuristic-bonus).
   [ST5d.2b.1 complete for recorded durations](Adaptive-Search-Budgeting.md#st5d2b1--retrospective-timing-test).
   Fourteen of 21 eligible calls had spent their nominal turn allowance
   before entry. [ST5d.2b.2 complete for the live time split](Adaptive-Search-Budgeting.md#st5d2b2--live-first-pair-allocation).
   [ST5d.2b.3 complete for a shared one-choice cap](Adaptive-Search-Budgeting.md#st5d2b3--one-follow-up-per-option).
   ST5e needs positions with actual follow-up submissions.
   [ST5d.2c.1 complete for first-round breadth](Adaptive-Search-Budgeting.md#st5d2c1--breadth-before-depth).
   [ST5d.2c.2 complete for short balances](Adaptive-Search-Budgeting.md#st5d2c2--low-turn-balances).
   [ST5d.2c.3 complete for guarded operations](Adaptive-Search-Budgeting.md#st5d2c3--operation-timing-and-copied-worker-waits).
   [ST5d.2c.4 complete for the matched low-balance trial](Adaptive-Search-Budgeting.md#st5d2c4--minimum-remaining-turn-time).
   [ST5d.2c.5 complete for advance and choice callers](Adaptive-Search-Budgeting.md#st5d2c5--locate-residual-costs-by-rollout-caller).
   [ST5d.2c.6 complete for profiling inventory](Adaptive-Search-Budgeting.md#st5d2c6--existing-profiles-and-nested-phase-work).
   [ST5d.2c.7a complete for offline joins](Adaptive-Search-Budgeting.md#st5d2c7a--offline-advance-marker-qualification).
   [ST5d.2c.7a.1 complete for the reversed repeat](Adaptive-Search-Budgeting.md#st5d2c7a1--reverse-the-recording-order).
   [ST5d.2c.7b.1 complete for fixed caller samples](Adaptive-Search-Budgeting.md#st5d2c7b1--attribute-fixed-caller-samples).
   [ST5d.2c.7b.2a complete for progress linkage](Adaptive-Search-Budgeting.md#st5d2c7b2a--progress-and-turn-linkage).
   [ST5d.2c.7b.2b complete for live diagnostics](Adaptive-Search-Budgeting.md#st5d2c7b2b--live-advance-profiles).
   [ST5d.2c.8 complete for nested work](Adaptive-Search-Budgeting.md#st5d2c8--inside-attacker-selection-and-state-checks).
   [ST5d.2c.9 complete for defender selection](Adaptive-Search-Budgeting.md#st5d2c9--defender-selection-inside-advances).
   [ST5d.2c.10 complete for static work](Adaptive-Search-Budgeting.md#st5d2c10--static-recalculation-during-state-checks).
   ST5d.2c.11 remains deferred pending controlled state and trigger fidelity checks.
   ST5d.2d covers depth and
   position-based allocation. ST5e owns matched trials and cross-deck validation.
