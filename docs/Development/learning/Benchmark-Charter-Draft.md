# F4-E1-T1-ST3: benchmark charter draft V1

**F4-E1-T1 Complete (scoped), reviewable design proposal. Campaign ready: NO.**
Document identity: BENCHMARK_CHARTER_DRAFT_V1. Source inventory baseline
`3f52c7b10dd`; options delivered in `47bc6d34633`.
[Inventory](Benchmark-Evidence-Inventory.md), [comparison options](Benchmark-Comparison-Options.md),
[review receipt](../assessments/F4-E1-T1/charter-review.json).
This document selects no population, deck/seed list, comparator, numeric budget,
model/objective or experiment. A completed proposal is not an approved campaign.

## Question and proposed stages

For a declared population, does the assigned policy improve piloting under the
declared allowed resources and opponent mix, and how reliable is it? Report the
scope actually measured; separate piloting, reliability and resource conclusions.
No claim about four-player Commander follows from duels, unseen decks from
familiar-deck seeds, or a learned action's value from a whole-game win.

Propose: same-policy execution qualification, then one explicit existing-policy
baseline comparison, then a future qualified narrow learned arm. Keep the engine,
common heuristic settings, decks/rules, nonfocal policies and observation policy
frozen across the comparison. Changing a baseline bug/preset/resource bundle
creates an explicit version change, not a gain credited to learning.

The candidate first populations are two-player Commander, four-player Commander
and two-player Constructed. Two-player Commander is the proposed smaller starting
point for the user's decks; that recommendation is not the population decision.
Use regular Commander first if Commander is selected; Planechase is excluded.
Declare rules/life/banlist and player count rather than silently adopting a
different format convention.

## Decision register

| Decision | Current state / proposal | Decision owner / dependency |
| --- | --- | --- |
| D1: population/player count | **OPEN; user question pending.** Three explicit options above. | User scope choice; blocks concrete F4-E2-T1 corpus/seat design. |
| D2: claim/generalization | OPEN. Propose familiar-deck/new-seed evaluation first; separately held-out deck-family evaluation is a broader claim. | User intent + F4-E2-T1; no exposed seeds relabeled test. |
| D3: arms/opponents | OPEN. Propose H versus one frozen MC configuration after same-policy qualification; eventual learned focal arm is separate F5 work. | F4-E1 / F4-E4-T1; choose MC on/default versus max explicitly. |
| D4: resource meaning/limits | OPEN. Recommend common allowed operational limits and report actual compute; fixed effort needs additional qualification. No numeric limits chosen. | User acceptable runtime + F4-E1/E4; historical 90/45-second arms are not an equal-limit benchmark. |
| D5: precision/meaningful gain/runtime cap | OPEN. Fix interval-width or other justified precision objective and stopping plan before sample size. No arbitrary game count or threshold. | User claim/runtime + F4-E3-T1. |
| D6: corpus/partitions/rotation | UNMATERIALIZED. Canonical decks/families, new game identities, train/selection/final-test roles and balanced observed seat/start blocks. | F4-E2-T1 after D1–D3. |
| D7: outcome scoring/uncertainty | UNSET. Normal wins/losses/draws, multiplayer scoring and independent block unit need population-specific specification. | F4-E3-T1 after D1/D3/D5. |
| D8: capture/runtime manifest | OPEN. Same explicit capture policy/version/settings across arms; declare process isolation and actual resource boundaries. | F4-E4-T1 after settled charter/E2/E3; no implementation selected here. |
| D9: learned family/objective/checkpoint | NOT SELECTED / not a current arm. | F5-E1-T1 with applicable F2 capability and accepted F4 protocol. |

These are scope/measurement choices, not an implicit permission to fill values
in code. Record an actual answer and revise the charter before dependent work;
elapsed time or a preselected UI option is not a decision.

## Required comparison contract

Each arm must identify exact engine/card/script/build revision, profile/default
content hashes, controller/game overrides, simulation modes, native search and
fallback settings, plus a model/checkpoint identity only when one exists.
H disables MC refinement under the actual gates; smart mulligan/land planning
can remain enabled. Hold shared policies constant unless deliberately studying
a bundled change. Hashing a profile name or reading a global MC flag is not a
resolved participant-policy receipt.

The standard simulator, existing per-player APIs and opt-in A/B harness are
available starting points. Do not rebuild an already available override API.
F4-E4-T1 must qualify which execution path can bind actual participant/deck/seat/
start/arm identities and every scheduled disposition. Preserve original engine
event ordering, including pre-start shuffles, and existing native callback/return
semantics. A structured trace is supporting evidence, not the schedule itself.

Record assigned policy separately from reached work: actual search/rollouts,
declared fallback, zero exposure, unsupported scope and unknown opportunities.
Retain all assigned games, including those with no reached policy decision.
Process-wide MC counts cannot attribute work to every seat. Do not reconstruct
missing opportunities or train on diagnostic IDs/private trace fields.

For a narrow future pilot, change one authorized decision family at the focal
seat and retain native legality plus explicit heuristic fallback. Other players
and unsupported choices stay on the frozen baseline. All-candidate versus
all-baseline pods answer a different system-level question from a focal-policy
effect; choose and label the design explicitly.

## Corpus, analysis and status requirements

F4-E2-T1 must materialize the accepted population, canonical deck hashes/families,
opponents, game identities/seeds, partitions and arm/deck/seat/start rotations
before candidate outcomes are examined. A seat is not automatically the starting
player; verify actual start mapping. Keep all decisions from a game in the same
partition. Known regression cohorts remain development evidence. Same seeds
block configurations; different policies/search deadlines can change RNG use and
trajectories, so they do not guarantee identical games.

F4-E3-T1 must define independent games/rotation/pod blocks, draw/multiplayer scores,
uncertainty, minimum useful effect/precision, schedule cap and stopping rule.
Never count decisions as independent wins. Proposed fixed complete blocks are
chosen using development/calibration data and a declared precision objective;
an unachieved objective within the cap yields an inconclusive report. An adaptive
stopping rule needs its own valid predeclared inference method.

Mandatory dispositions remain distinct: scheduled/unstarted, NORMAL natural
result, TIMEOUT, EXCEPTION, invalid/rejected artifact and incomplete schedule.
Administrative forced draws are not natural draw scores or learning rewards.
Keep every assigned case in reliability accounting; show conditional completed-
game strength and the effect of unknown/censored outcomes separately. A longer
successful replay is a new diagnostic case, never a replacement result. No
single reported success rate may hide a partially executed or rejected matrix.

## Resource and reproduction requirements

Declare game and whole-process limits separately; startup/shutdown cost does not
equal game-search cost. Freeze host/JDK/heap/thread/concurrency settings and
capture policy/seed. Propose isolated single-game processes and sequential initial
execution because RNG/statistics are process-wide and native worker cancellation
needs separate qualification. This is a proposed runner contract, not a new
implementation or proof that a cancelled worker stopped.

A common allowed limit is not equal actual compute. Fixed-effort claims require
actual work/short-circuit/expiry receipts; the existing fixed benchmark option
only increases millisecond ceilings. Resource-bundle comparisons remain labeled
as such. Do not infer tracing/deadline neutrality or aggregate-to-exclusive CPU/
memory attribution from historical measurements.

Before execution, bind charter/version/decision answers, arm settings, corpus/
schedule, source/class hashes, commands, environment, raw artifacts, validator
versions and all assigned/completed/rejected results in a manifest. Reports must
reproduce from those artifacts, preserve negative/inconclusive findings and keep
full/filtered views of one run from becoming duplicate samples.

## Dependency gates and next work

| Gate | Owner / state | Acceptance before a campaign |
| --- | --- | --- |
| Population and comparison choices | D1–D5 OPEN | Actual selections and intended claim/runtime, not merely this proposal. |
| Applicable native baseline behavior | F4-E1-T3–T6 Planned; T2/T7 repaired | Recheck upstream, reproduce/classify and resolve applicable draw/mulligan/worker concerns before freezing affected baselines. Keep source/repair identities separate. |
| Corpus/schedule | F4-E2-T1 Planned | Accepted partitions, overlap checks and verified arm/deck/seat/start balance. |
| Scoring/dispositions/uncertainty | F4-E3-T1 Planned | Population-specific metrics, honest status/censor handling and justified stopping/precision. |
| Execution/provenance | F4-E4-T1 Planned | Real module qualification before selected runner changes; distinct native draw/timeout/error, per-participant settings/activity and complete schedule receipts. |
| Data/action eligibility | F2 initial draw scope delivered; broader contracts separate | Explicit capability for any family-level learning/metric; no diagnostic-to-model promotion. |
| Learned arm | F5 not selected | Objective/data/adapter/checkpoint qualification and accepted benchmark protocol. |

The existing A/B harness conflates draw/timeout/ExecutionException results and
its fixed option still has deadlines; these source findings are owned by E3/E4
qualification, not silently fixed in a design commit. Existing per-player controls
are reusable. No new current charter gap remains unowned.

Design completion means this proposal, evidence inventory, options, explicit
choices and dependency owners are reviewable. It does not close F4 or authorize
a campaign. The immediate next dependency is D1, the pending population choice;
then select the corresponding E2/E3 design work with the remaining decisions
still visible. F5 stays last.
