# F4-E1-T1-ST3: benchmark charter draft V1

**F4-E1-T1 Complete (scoped), reviewable design proposal. Campaign ready: NO.**
Document identity: BENCHMARK_CHARTER_DRAFT_V1. Source inventory baseline
`3f52c7b10dd`; options delivered in `47bc6d34633`.
[Inventory](Benchmark-Evidence-Inventory.md), [comparison options](Benchmark-Comparison-Options.md),
[review receipt](../assessments/F4-E1-T1/charter-review.json).
The original V1 proposal and its receipt remain historical design evidence.
[Current user decisions](Benchmark-Scope-Decisions.md) select four-player regular
Commander, known decks/matchups initially, and benchmark-scoped abandon/process
containment. Deck/seed lists, exact comparator/resources/metrics and a learning
objective remain unresolved. A completed proposal is not an approved campaign.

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

The primary target is now **four-player regular Commander**. Duels can serve as
cheaper development checks, without establishing multiplayer performance.
Planechase remains excluded. Select a [challenge or balanced pod](Commander-Corpus-and-Rotation.md#benchmark-purpose) before comparing pilots. Exact lists and the rules/life/banlist snapshot are due at corpus qualification. General Magic heuristics remain useful
foundations, with specific strategy and evaluation geared toward Commander.

## Decision register

| Decision | Current state / proposal | Decision owner / dependency |
| --- | --- | --- |
| D1: population/player count | **ACCEPTED: four-player regular Commander.** Duels are development checks; Planechase excluded. Comparable power is required for balanced-pod claims only. Exact lists and rules remain. | User scope choice recorded in [current decisions](Benchmark-Scope-Decisions.md); F4-E2-T1 can design four-seat corpus/rotation. |
| D2: claim/generalization | **ACCEPTED initial scope: known decks and matchups.** Use new declared evaluation seeds/partitions; similarity/transfer is an investigation, not a result. | F4-E2-T1 and proposed F2-E1-T7 representation design. |
| D3: arms/opponents | **PARTIAL:** deck/archetype-sensitive play preferred; opponents can differ. Propose holding each assigned opponent policy stable across comparisons. The [working comparison](Commander-Pod-Comparison.md) fixes three H opponents and varies only the focal MC master switch. | F4-E1-T9 comparator/strategy design, then F4-E4-T1 binding. |
| D4: resource meaning/limits | Codex single-game resource reference selected in [D4](Benchmark-Scope-Decisions.md). Matchup and batch budgets await calibration. | F4-E4-T1 calibration/resource proposal; distinguish initialization, evaluation and cleanup costs. |
| D5: precision/meaningful gain/runtime cap | **OPEN:** win-oriented intent accepted; useful effect, confidence and runtime/stopping limits still unset. | F4-E3-T1 design after concrete opponent/resource proposals. |
| D6: corpus/partitions/rotation | UNMATERIALIZED. Four-player known-deck scope accepted; deck/pod/seed roles and balanced seat/start blocks need design. | F4-E2-T1; final schedule also depends on D3/resources. |
| D7: outcome scoring/uncertainty | **PARTIAL:** winning is best; separation of actual outcomes and action assessments is explicitly accepted. Investigate good-play/advantage evaluation. Numeric metrics, weights and training rewards remain unselected. | F4-E3-T1: game outcome versus position estimate; F5-E1-T1: eventual objective. |
| D8: capture/runtime manifest | **PARTIAL:** benchmark-scoped abandonment plus per-game process supervision accepted. Capture policy, resources and supervisor/status contract remain. | F4-E4-T3 scope permission resolved; F4-E4-T1 overall qualification. |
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
| Population and comparison choices | D1/D2 accepted; D3–D5 partial/open | Actual selections and intended claim/runtime, not merely this proposal. |
| Applicable native baseline behavior | T2/T3/T4/T6/T7 scoped corrections delivered; T5 audit confirms open containment defect | Recheck upstream, reproduce/classify and resolve applicable draw/mulligan/worker concerns before freezing affected baselines. Keep source/repair identities separate. |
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
a campaign. Current next work is reconciling accepted scope, deck-aware comparison and
multiplayer metrics/resource designs before the containment implementation
contract. D1 is resolved; exact opponents, limits and scoring remain visible.
F5 stays last.
