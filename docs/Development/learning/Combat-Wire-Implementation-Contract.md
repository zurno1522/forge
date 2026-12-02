# F3-E2-T1-ST4: combat wire, limits and implementation contract

**Complete (scoped), design only.** Parent F3-E2-T1. Source baseline
`92e171a75b7`; [source receipt](../assessments/F3-E2-T1/wire-sources.json).
This consolidates the [origin/actor](Combat-Origin-Actor-Contract.md),
[assignment/commit](Combat-Assignment-Commit-Contract.md) and
[ordering/damage](Combat-Ordering-Damage-Contract.md) decisions. Names and limits
below define the selected diagnostic implementation contract. F3-E2-T3 now
implements the strict V2 consumer and native declaration starts/returns. T4-ST1–ST3 implement engine continuation, native stages and primitive workers.
T4 actual-artifact validation is complete; T5 ordering/damage callers and application
and their T5-ST3 actual-artifact gate are complete. T6
[final manifest](Combat-Diagnostic-Completion-Manifest.md) completes the initial
combat diagnostic epic; capability scope follows that manifest and the execution plan.

## First delivery and permission boundary

Select **COMBAT_DIAGNOSTICS_V1**, phase-driven original exact-native AI in
ordinary Constructed/Commander, nonteam, own-control games. Multiple opponents
are allowed. Ordering/allocation additionally require the actual chooser to own
the subject; banding/Defensive Formation delegation stays unsupported. Each
original engine callback is a choice, not each creature, worker, retry or helper.
Direct engine assignments and legacy-order bypasses create no controller choice.

The first delivery freezes diagnostic entry/request/result and intermediate
assignment facts. It supplies no combat policy projection, strategy features,
exhaustive action mask, legality certificate or learning rows. In particular,
**omit inputContext** on these V2 records; do not invoke the ability-dependent
V31 builder with a fake source or repurpose its draw-only permissions. The raw
references/order and post-choice facts remain diagnostics. F2-E1-T4 owns a later
combat input/action/eligibility contract; F3's diagnostic implementation can
proceed without claiming that prerequisite for training is complete.

This deliberately bounds the first implementation. Epic completion must state
its diagnostic scope and unsupported branches. Exert/enlist and post-callback
payment children retain their current schemas and limitations. Captured native
stage evidence does not certify complete subordinate cost coverage.

## Capability and strict sum types

Select these RUN_STARTED declarations together:

| Field | Selected value / meaning |
| --- | --- |
| choiceEventSchemaVersion | 2: container accepts unchanged V1 standalone choices and the exact V2 combat records below. |
| combatChoiceSchemaVersion | 1: COMBAT_DIAGNOSTICS_V1 family, bounds and evidence semantics; other V2 families require their own explicit capability. Required for any V2 combat record. |
| observationAccountingSchemaVersion | 2: original callback ledger with the six new boundaries, plus separately counted source-free choice evidence receipts. |

RUN_STARTED's existing schemaVersion and actionEventSchemaVersion remain 1.
Do not upgrade nested V1 candidate target records. Old readers refuse the known
choice capability 2 before processing records; accepting an unfamiliar extra
header alone is insufficient. Unsupported versions/families/keys/types fail
validation, including booleans masquerading as integers. Version-1 streams and
their exports retain their existing exact shapes/bytes.

Continue the outer AI_SUBORDINATE_CHOICE envelope and AiChoiceEvent's detached
transport. Every V2 record has choiceSchemaVersion=2, choiceId (the existing
process-long choice sequence namespace), and status. IDs join within run/game;
no independently allocated attempt/action/worker ID or retained global registry
is added. Cross-game reuse is invalid. The discriminant fixes the **entire** key
set, rather than relaxing V1 into an optional-field bag:

| status | Additional required keys, exactly |
| --- | --- |
| STARTED | choiceType, boundary, chooserPlayerId, chooserKind, subject, origin, parentChoiceId, entry, admission, request |
| COMPLETED / ERROR | result, elapsedNanos |
| EVIDENCE | ordinal, tag, body |

STARTED chooserKind is exactly AI; chooser is a known game participant. Initial
parentChoiceId is null: the supported ordinary engine questions are independent
source-free roots. Inapplicable abilityId, sourceId, decisionId, actionId,
candidateAbilityId, assessmentId, resolvingAbilityId, stage, options,
entryLocation and inputContext are **absent**, not fabricated/null spell joins.
COMPLETED means native return, including void declarations, native null allocation
(DEFER), empty maps and caught internal expiry. ERROR means the original native
exception escaped unchanged; result is null. No DECLINED sentinel is inferred
from a null map/list. elapsedNanos is nonnegative signed-long range.

| choiceType | boundary | origin | subject |
| --- | --- | --- | --- |
| ATTACK_DECLARATION | COMBAT_ATTACK_DECLARATION | PHASE_ATTACK_DECLARATION | PLAYER |
| BLOCK_DECLARATION | COMBAT_BLOCK_DECLARATION | PHASE_BLOCK_DECLARATION | PLAYER |
| BLOCKER_ORDER | COMBAT_BLOCKER_ORDER | PHASE_BLOCKER_ORDER | CARD (attacker) |
| ATTACKER_ORDER | COMBAT_ATTACKER_ORDER | PHASE_ATTACKER_ORDER | CARD (blocker) |
| BLOCKER_INSERTION | COMBAT_BLOCKER_INSERTION | PHASE_BLOCKER_INSERTION | CARD (attacker) |
| DAMAGE_ALLOCATION | COMBAT_DAMAGE_ALLOCATION | PHASE_ATTACKER_DAMAGE / PHASE_BLOCKER_DAMAGE | CARD |

Entity references use exactly {type,id}, type CARD or PLAYER, with the native
integer identity in the same game; no names, rules text, hidden characteristics
or stringified engine objects. Damage defender role may be a player or card.
An unbound/foreign/stale reference makes its projection unavailable; it never
becomes DEFENDER or a guessed player. Reference equality is diagnostic identity,
not a model feature or an asynchronous application permission.

entry is a projection of exactly {turn,phase,turnPlayerId}, frozen before native
mutation, with native values and a known participant for turnPlayerId. Capture
failure makes entry unavailable. It cannot be repaired from the terminal's clock.
Outer envelope clocks retain their existing emission-time meanings.

## Projection, request and result shapes

Use a diagnostic projection **P<T>**, exact keys {coverage,value,reason}:
COMPLETE has a nonnull T and null reason; PREFIX has a nonnull bounded prefix T
and a reason; UNAVAILABLE has null value and a reason. Scalar-only projections
cannot be PREFIX. Reasons are the fixed enum ADMISSION_SAMPLED, BUDGET_EXHAUSTED,
QUESTION_LIMIT, PREFIX_LIMIT, UNBOUND_REFERENCE, CAPTURE_FAILED, INTERRUPTED,
CLOSED, COUNTER_OVERFLOW or UNSUPPORTED. Do not serialize exception text. Unexpected active capture
failures also enter Game's existing observation-health channel.

Lists preserve received/native iteration order as diagnostics. Each captured
item is complete; a prefix never implies the unseen remainder is empty. No
unbounded size/count scan, sorting, repeat iteration or rule query is permitted
to prove completeness. A bounded iterator exhaustion witness establishes
COMPLETE; reaching the cap without such a witness is PREFIX, even at an exact
cap-sized collection. Test that conservative boundary deliberately.

request is P of one of these exact per-family values. Scalar-reference failure
refuses the whole request. A nested list's coverage remains explicit; the outer
projection is PREFIX if any nested projection is incomplete.

| Family | Exact request value |
| --- | --- |
| Attack/block declaration | {assignment: P<edge list>} scoped to the received subject's current assignment, before native work. |
| Full blocker/attacker order | {offered: P<CARD-reference sequence>} before native in-place sorting. |
| Insertion | {newBlocker: CARD reference, priorOrder: P<CARD-reference sequence>} before mutation. |
| Damage | {opposition: P<CARD-reference sequence>, remaining: null or P<CARD-reference sequence>, damage: int32, defender: null or entity reference, overrideOrder: boolean, step: FIRST_STRIKE or NORMAL, side: ATTACKER or BLOCKER}. |

Null remaining is the actual absent argument; P(COMPLETE, [], null) is an explicit
empty received list. Null defender is an actual absent argument. Side/step come
from the typed engine request, not the phase, nullable defender or subject owner.
Declaration edges are exactly {attacker: CARD reference, defender: entity
reference}, or {blocker: CARD reference, attacker: CARD reference}, respectively.
A multi-blocker/multi-attacker relationship uses one edge per actual relation;
this is not a per-edge policy question or a complete graph of every player.

For a COMPLETED terminal, result is P of the corresponding exact tagged value:

| Family | Exact result value |
| --- | --- |
| Declaration | {kind: ASSIGNMENT, assignment: P<edge list>} after the native callback, scoped to subject. |
| Ordering/insertion | {kind: SEQUENCE, items: P<CARD-reference sequence>} or {kind: NULL}; NULL preserves an invalid native null list diagnostically. |
| Damage null map | {kind: DEFER}. No recipient/amount/map fields. |
| Damage nonnull map | {kind: MAP, entries: P<allocation-entry list>}, including an empty entries list. |

Allocation entries are {recipient: {kind: CARD, card: CARD reference}, amount:
int32}, or {recipient: {kind: DEFENDER}, amount: int32}. A native null key uses
DEFENDER; its received binding may be null, in which case semantic validation
reports UNBOUND_DEFENDER. This is not a missing map. Preserve zero/negative
amounts as native diagnostics. Do not recompute damage, clamp a return, infer
completeness from a prefix sum or treat map iteration as an ordering choice.
P(UNAVAILABLE,null,reason) describes missing capture, **never native DEFER**.

Derived diagnostic validation uses the complete request/result only. Ordering
reports VALID_PERMUTATION, VALID_INSERTION, INVALID_NATIVE_RETURN or UNPROVEN;
it never performs new engine legality evaluation. Invalid native membership,
duplicate ambiguity, null ordering return and unbound defender remain parseable
diagnostics; malformed types/keys/identity links are stream errors. Allocation
is OBSERVED_MAP / DEFERRED / UNPROVEN, with separate semantic issues such as
UNBOUND_DEFENDER or NEGATIVE_AMOUNT; no legality or actual-damage label follows.

## Native stages and later engine evidence

EVIDENCE is neither a callback start nor a terminal. Its ordinal is 1..17 in
strict consecutive publication order for that choice. Native checkpoints precede
the native terminal; engine continuation/application/close follows it. A native
ERROR may still have an ENGINE_CLOSE(ERROR). The initial scope excludes engine
continuation before native return; unsupported reentrancy cannot overwrite the
pending frame. More than one terminal or close, evidence after close, or a DAMAGE_MAP_APPLIED claim for DEFER is invalid. DAMAGE_DEFERRED is its
compatible consumption fact. A missing terminal/close at a recorded cutoff
remains censored, not a successful empty result.

These are exact tag/body alternatives (no arbitrary facts map):

| tag | Exact body and source meaning |
| --- | --- |
| NATIVE_STAGE | {point, assignment: P<edge list>}; declaration only, native point enum below. |
| WORKERS | primitive worker receipt below; attack declaration only, after existing fence. |
| ENGINE_COST | {entity: CARD reference, outcome: ACCEPTED or DECLINED}; actual existing cost-procedure return, not canPay feasibility or all payment subchoices. |
| ENGINE_REPAIR | {assignment: P<edge list>}; actual declaration repair point, not recomputed validity. |
| ENGINE_COMMIT | {eventType: ATTACKERS_DECLARED or BLOCKERS_DECLARED, assignment: P<edge list>}; declaration emission context exactly matches that family/request. |
| ENGINE_APPLICATION | {outcome: ORDER_APPLIED, DAMAGE_MAP_APPLIED or DAMAGE_DEFERRED}; actual Combat consumption point, compatible with terminal kind. |
| ENGINE_CLOSE | {outcome: COMMITTED, APPLIED, DEFERRED, RETRY, CANCELLED or ERROR, omittedEvidence: long}; final observation of this request, compatible with prior evidence. Missing capped intermediate evidence does not
require inventing a matching prior commit/application record. |

NATIVE_STAGE point enum is HEURISTIC_RETURNED, BANDING_RETURNED,
SEARCH_REPLACED, SEARCH_NOT_REPLACED, OUTER_EXPIRED, FEASIBILITY_FILTERED,
REQUIRED_BLOCKS_COMPLETED, NATIVE_LEGALITY_REPAIRED or TEAM_BLOCKS_ROLLED_BACK.
Emit only where the audited native point actually runs; search not entered is
not SEARCH_NOT_REPLACED. Capture whether the existing search replaced assignment
at its existing computed changed branch, without repeating comparison/selector.
Native block fallback and attack retry can reach points repeatedly: each fact
uses the remaining evidence prefix, not a fabricated per-creature callback.

ENGINE_COMMIT is explicit same-emission evidence, not an eventIndex join: full
and filtered collectors currently skip different engine facts. Write the existing
rules event first if enabled, then its diagnostic evidence, before original
EventBus delivery. Preserve every existing rules-event field and relative order;
initial shuffles still precede GAME_STARTED. Decision-only output receives the
same evidence. No adjacency/card-equality inference is needed to invent a link.

The [shared context repair](Engine-Observation-Context-Contract.md) supersedes
combat-specific hook names: F1-E4-T5 owns the engine seam; this family owns its
sealed context variants and recorder. No per-family Game hook catalog.

Transient hooks: EventEmissionObserver retains capture(Event) as its sole
abstract method. Add default capture(Event, EngineObservationContext) delegating
to it once, plus default captureObservation(EngineObservationContext) doing nothing.
Game.fireEvent(Event, context) uses the contextual capture and posts the original
event once; Game.observeEngine(context) invokes only the context hook. Both use
the current failure isolation/removal/close channel. No recursive fireEvent from
observer capture, null/fake Event, ambient request, AI dependency or live request
in EventBus payloads. The collector resolves an original-owner frame and prepares
a detached AiChoiceEvent value **before its monitor**, then writes through its
choice path without posting that value back to Game/EventBus. A default legacy
observer still receives precisely its original rules events. A failing extra
projection is isolated into unavailable evidence and visible health before
writing; it must not suppress capture of the original rules event.

Request APIs preserve current native argument types. Select final engine-owned
CombatDeclarationRequest(origin, chooser: Player, subject: Player, combat: Combat),
CombatOrderingRequest(origin, chooser: Player, subject: Card, combat: Combat,
receivedOrder: CardCollection, newBlocker: nullable Card), and
CombatDamageRequest(origin, chooser: Player, subject: Card, combat: Combat,
opposition: CardCollectionView, remaining: nullable CardCollectionView,
damage: int, defender: nullable GameEntity, overrideOrder: boolean, step).
All implement the engine-owned CombatRequest marker, retain original references
without getters/copies/validation, and are matched by identity. For insertion,
receivedOrder is the actual oldBlockers argument; for full order newBlocker is
null. This nullable engine carrier grants no ambiguous wire shape.

Add orderBlockersWithContext, orderBlockerWithContext, orderAttackersWithContext
and assignCombatDamageWithContext with their original argument types/return
types plus the matching final request argument. Defaults invoke the corresponding
original virtual method once and return its exact object. Declaration contextual
entries remain the void methods selected in ST1. Native implementations share
private helpers; unsupported subclasses fall back to the original virtual entry.
No API adds an overload ambiguous with an existing null argument.

CombatObservationContext is an engine-owned sealed sum: Cost(request, card,
accepted), Repair(request, Combat), Commit(request, Combat), Application(request,
outcome), Close(request,outcome). Declaration/order/damage request instances share
an engine-owned marker type; requests retain the original refs/arguments and
origins, with no construction-time traversal. Contexts carry native scalars and
only synchronous live references; they are never serialized/retained by the bus.
The event+context path accepts Commit only at the matching declared event;
context-only hooks carry the other variants. Diagnostic lookup matches **request
identity**, current owner and game; unsupported/stale mismatch cannot become the
latest matching choice by value.

One pending frame per original controller suffices for the supported sequential
question. Frame retains exact request plus detached facts and work permit until
actual engine close/retirement, never a Future/task or worker Game reference.
Native lifetime and engine-attempt lifetime are separate. Do not reopen a parent
for later cost children. No V1 child association field is added in this batch;
explicit cost facts relate through the existing V2 choice ID instead.

## Fixed work and retention limits

Use the original player's existing AiInputContext.State allowance: 256,000 work
units per original game, divided once among registered players. Extract a narrow
package-private permit primitive only as needed; do not expose a general public
state/budget manager, allocate a new budget, change sampling/hash/RNG or reset
allowances between questions. New combat observations do consume shared capacity
and admission ordinals; report the scope change, not byte-identical later input
availability or deadline neutrality.

Exactly one admission ticket per supported open question. Unsupported/off/copy/
closed/foreign/nested paths perform no new graph traversal and use no ticket.
Sampled-out records may retain received fixed metadata and unavailable
projections, but no collection/worker capture. Known unsupported typed ingress
is accounted as omittedUnsupported, not zero unobserved gameplay opportunities.

Selected local limits are **512 optional work units per question**, **128 items
per captured sequence/assignment/map**, **16 nonclosing evidence records** across
native and engine stages, plus **one mandatory close** when actually observed.
At most 64 workers are observed; all limits are upper bounds, not reservations
of new global capacity. Keep bounded detached start/result/stage payloads only;
stream evidence as frozen, do not retain all prior stages in the live frame.

Charge before work: one unit for projection/container admission, one per scalar
getter/read, one per iterator probe/advance, one per reference binding, and one
per emitted edge/map entry. Nested projection/container and its contents are
charged independently; a leaf reference costs its own binding/read units. Bound
array/list building by both remaining units and item cap. Stop before the next
read when either allowance closes; no refund/retry/new ticket. Fixed lifecycle
publication/IDs/received scalar transport and omission-counter increments do not
charge optional graph work. Entry scalar projection does charge it. Recheck open,
interrupt and current ownership before every optional step and after freezing;
retirement prevents late projection/publication and releases refs without getters.

At the evidence limit, skip optional snapshot work, increment a saturating
omittedEvidence count, and preserve native execution. Close carries that count,
not guessed skipped-stage content. At budget exhaustion, admitted scalar stage
facts can still carry unavailable graphs within the record cap. Native terminal
and actual close remain possible without graph work. ExactLong saturation marks
accounting incomplete; no wraparound or false zero. Missing close on retirement
is censored; never emit late synthetic engine success to reconcile a counter.

## Worker evidence without another rules computation

Allocate an optional primitive-only sink for the first **min(64, task count,
affordable slots)** in the native forced-attack submission order. Reserve five
units per enrolled slot from both allowances before task creation: enrollment,
start, terminal, frozen read and optional Future.isCancelled read. Unused reserved
units are not refunded. No affordable slot means no sink; unobserved workers get
no root/frame/Game/observer reference. Observation changes no task count, executor,
submission/deadline, native Callable<Integer> return, join or Combat close fence.

Each slot starts NOT_STARTED, can become RUNNING and then RETURNED, EXPIRED or
THREW from the actual withDeadline wrapper. Capture EXPIRED at its existing catch,
which still returns native zero; zero itself proves nothing. Update only primitive
sink state outside Combat locks, with a closed guard. Never publish/capture graphs
on pool threads. The sink's bounded lock protects only primitive state; it never
calls engine/collector code and is never acquired while holding Combat's monitor.

After the existing join and synchronized combatClosed fence/shutdown path, engine
thread freezes and closes the sink. Future.isCancelled on at most the enrolled
prefix is allowed only from the returned native invokeAll list; no Future.get,
wait, result traversal or exception extraction. Interrupted invokeAll has no
returned list: cancellation count stays null and waitInterrupted=true. Late slot
updates are ignored. RETURNED is native task return, not a legal plan or proof
that all engine mutation finished before the deadline. Cancellation may overlap
a recorded task state; do not subtract it from that partition.

WORKERS body is exactly {coverage, totalTasks, enrolled, states, futureCancelled,
waitInterrupted, reason}. totalTasks is the already-built native tasks.size scalar;
enrolled is 0..64. states has exactly NOT_STARTED, RUNNING, RETURNED, EXPIRED,
THREW nonnegative counts summing to enrolled. futureCancelled is null or a count
0..enrolled; waitInterrupted is boolean. COMPLETE requires all tasks enrolled,
a returned cancellation list and every slot terminal; otherwise PREFIX with
PREFIX_LIMIT, BUDGET_EXHAUSTED, INTERRUPTED or WORKERS_IN_FLIGHT as applicable.
WORKERS_IN_FLIGHT is a worker-receipt-only reason for unresolved slots at freeze;
it is not an extra graph-projection reason. COMPLETE describes
evidence coverage, not timely/strategic completion. No admitted sink means omit
the optional WORKERS record and record unknown worker evidence in the summary;
a path that never ran worker code is not an observed zero-task success.

## Collector, accounting and export migration

[ST5's shared receipt repair](#st5-review-repair-shared-source-free-evidence-receipts)
replaces the earlier proposed combatEvidence name before implementation.

Separate native callback accounting from evidence. Accounting V2 keeps the V1
callback counts envelope/counter meanings and adds exactly choiceEvidence to
counts, with {attempts,returned,collectorReceived,overflowed,scopeComplete}.
These counters cover declared source-free V2 EVIDENCE publications only (both
native and engine paths), across the combat and mulligan families when enabled.
They are not choices, parent actions or uniquely legal decisions. Native STARTED
and COMPLETED/ERROR use the existing start/terminal receipt counters; EVIDENCE never
enters collectorTerminals. Add the six declared combat boundaries and the two
mulligan boundaries under their respective enabled capabilities to the V2
boundary catalog; retain V1 catalogs and exact old validation paths.

The source marks attempts before emission/preparation and returned after its
observational publication call returns. Observer return is not collector receipt.
Collector increments collectorReceived only after actual write; absent/removed/
failed sinks stay visibly distinct. V2 receipt reconciliation checks actual
stream starts, native terminals and evidence separately, applies current cutoff/
closed/saturation qualifications, and makes no source-wide invocation estimate.

Select exported **choiceDatasetSchemaVersion=2 for V2 combat rows only** in
choices.jsonl. Preserve the legacy choiceDatasetSchemaVersion=1 row verbatim.
V2 row keys are exactly choiceDatasetSchemaVersion, runId, game, choiceId, start,
terminal, status, gameExecutionStatus, postOutcome, censored, trainingReady,
capability, evidence, diagnosticValidation. capability is COMBAT_DIAGNOSTICS_V1;
start/terminal preserve validated full envelopes and emission positions,
terminal nullable; status is native terminal status or INCOMPLETE. evidence is
the validated bounded ordered full-envelope list. trainingReady is false.
postOutcome covers any recorded part of this question, including engine evidence;
censored retains current aborted/non-normal/post-outcome/error/incomplete/start-
mapping qualifications and additionally missing engine close. No winner, action-
success or reward label is added. Diagnostic semantic issues do not turn into
stream corruption or successful teacher labels.

diagnosticValidation is exactly {orderCheck,allocationCheck,issues}. orderCheck
uses VALID_PERMUTATION, VALID_INSERTION, INVALID_NATIVE_RETURN, UNPROVEN or
NOT_APPLICABLE. allocationCheck uses OBSERVED_MAP, DEFERRED, UNPROVEN or
NOT_APPLICABLE. issues is a unique ordered subset of UNBOUND_DEFENDER,
NEGATIVE_AMOUNT, INVALID_ORDER_RETURN, INCOMPLETE_REQUEST, INCOMPLETE_RESULT,
NATIVE_ERROR, MISSING_TERMINAL, MISSING_CLOSE, WORKER_EVIDENCE_UNOBSERVED,
STAGE_EVIDENCE_PREFIX and ENGINE_OUTCOME_UNOBSERVED, in that declared order.
Unobserved workers only apply to attack declarations; partial worker evidence
remains explicit in its receipt rather than asserted all-complete. No model
input/action projection or family training artifact is added.

There is no existing separate choice manifest. For any run declaring V2, extend
**manifest.json** with choiceDatasetSchemaVersion=2 (supported mixed-row
container), choiceDatasetSchemaVersions listing actual row versions in sorted
order, and combatCapabilities=[COMBAT_DIAGNOSTICS_V1]. Keep its existing
datasetSchemaVersion=1 and inputs/games fields. For exclusively legacy input,
unchanged manifest keys/version/rows/bytes. Mixed-source export uses explicit
per-row versions, not relabeling V1 as V2. Generic run/decision/action schemas
retain their actual versions. New capability/limitations reporting handles V2
explicitly; legacy summary access to stage/options must not run on combat rows.
The draw-family export still admits only its exact draw tuple; V2 diagnostics
cannot be silently promoted to that family.

All validation precedes publication through the current SQLite spool/transaction.
Do not bypass protected-input/output collisions, rollback, validate-only behavior
or streaming bounds. Full and decisions-only combat data/evidence must match;
filtered streams cannot borrow a missing engine event or become malformed simply
because the rules event is absent. Original engine fields/subsequence must match
when combat diagnostic records are projected away. Timing-sensitive Monte Carlo
and budget availability changes remain explicit limits on game equality.

## Reviewable implementation tasks and acceptance

Tasks are selected individually in the execution plan; T2 is now Complete
(scoped), with [ingress validation](../assessments/F3-E2-T2/validation.json). They belong to F3-E2, use this
contract and own separate commits/reviews; dependent work cannot ship a new
producer to an old reader. F2-E1-T4 remains a separate later learning contract.

| Task | Deliverable / dependencies | Meaningful unit/module acceptance |
| --- | --- | --- |
| F3-E2-T2 | Add combat request/context variants and additive controller entries; depend on F1-E4-T5 shared observer seam, no recording activation. | Actual base/custom/native virtual dispatch once, unchanged return identity/input mutation/exception; original observer once, context-only default noop, observer failure removal/close, no context on async UI event, copy/close and exact event subsequence. |
| F3-E2-T3 | Paired V2 source-free recorder, reader, collector/accounting and transactional export; enable only after both sides pass. Depends T2. | Real recorder/reader lifecycle, omission and admission behavior; exact per-family V2 shapes, mixed V1/V2, old-reader refusal, legacy bytes, evidence not a terminal, malformed/invalid-native distinction, source/sink failure, no fake sources, frame identity/retirement and rollback. |
| F3-E2-T4 | Native declaration stages, bounded worker evidence and engine cost/repair/commit witnesses. Depends T3. | Real assignment/heuristic/search/expiry paths, worker zero versus expiry, interrupted/cancelled/late workers, prefix cap/no new waits, existing deadline/RNG/callback behavior, actual cost declines/retry, same-valued different request identities, closure/failure at each stage. |
| F3-E2-T5 | Contextual full ordering/insertion/allocation and application witnesses. Depends T3; preserve T4. | Actual Combat legacy/bypass/helper paths, pre-sort snapshots, insertion constraint, returned null list, map null versus empty/null-key defender, first/normal steps and shared-blocker retry, invalid/partial output, native exception/return identity and no new helper choice. |
| F3-E2-T6 | End-to-end declared-manifest validation and epic gap review. Depends T4/T5. | Clean-source actual positive/refused full/filtered games plus focused engine fixtures for rare paths; no invented seed determinism, censored run handling, fixed allowances, detached bounded retention, legacy artifacts, initial shuffles before GAME_STARTED, explicit branch coverage/unknowns and callback/evidence reconciliation. |

Before selecting each task, decompose it into producer/consumer/validation
subtasks as needed and pin current source/versions. Add actual failure-driven
regressions, not tests that merely assert constants, count calls on a mocked
implementation, or pad coverage. Source-only design needs no runtime tests.
No fixed win-rate or CPU claim is acceptance for this diagnostic batch.

## Exit review and priorities

F3-E2-T1 is Complete (scoped), design only. Reviewed against real source-dependent
V1 spell assumptions, current collector's non-STARTED-as-terminal accounting,
full/filtered engine-event skipping, budgets, worker join/fences and transactional
reader. This review resolved those design hazards with strict new shapes,
separate evidence receipts, explicit same-emission context rather than eventIndex
inference, bounded primitive workers and no borrowed V31 combat permission.
A native null ordering list now has an explicit diagnostic tag rather than a
fabricated empty sequence. Local links/anchors/hierarchy, source receipts and
whitespace are checked; no runtime tests/games or performance claims are made.

Remaining diagnostic implementation is owned by T2–T6, initially Planned.
F2-E1-T4 owns safe combat training inputs/actions/eligibility; it cannot change
F2's completed draw-family scope or be inferred from raw assignment IDs.
F3-E3-T1 reactive and F3-E4-T1 mulligan designs follow at the design level.
F4-E1-T3/T4 baseline audits precede affected experiments; F4-E1-T1 charter remains
separate. No new implementation, learner, training run or benchmark campaign is
selected by this design completion.


## ST5 review repair: shared source-free evidence receipts

**F3-E2-T1-ST5 — Complete (scoped), design repair.** During mulligan ST3, the
proposed combatEvidence ledger field was found to imply one family while the
same choice protocol must count mulligan continuation evidence. Select the
single fixed choiceEvidence field now, before V2 implementation. It keeps the
same attempts/returned/collectorReceived/overflowed/scopeComplete shape and
counts only EVIDENCE publications for declared supported source-free families.
Forced/final-hand procedure facts are not EVIDENCE or policy callback receipts.
No arbitrary family keys, new ledger version per family, or runtime V1 change.

V2 validates its finite boundary catalog against enabled family capabilities;
combat's six and mulligan's two retain separate callback rows. Existing V1
catalog/shape/artifact bytes remain exact. Source receipt is
[wire-repair sources](../assessments/F3-E2-T1/evidence-repair-sources.json).
No new runtime test/game is claimed for this naming/scope repair. Actual paired
producer/collector/reader reconciliation belongs to F3-E2-T3 and F3-E4's runtime
consumer task before activation; missing source-wide family counts stay unknown.
