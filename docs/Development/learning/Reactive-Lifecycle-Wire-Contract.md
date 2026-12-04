# F3-E3-T1-ST3: reactive parent, execution and consumer contract

**Complete (scoped), design only.** Source baseline `9b7f0a53531`;
[receipt](../assessments/F3-E3-T1/lifecycle-sources.json). Consolidates
[ingress/pass](Reactive-Ingress-Pass-Contract.md) and
[candidate/worker](Reactive-Candidate-Contract.md) decisions. No runtime API,
schema, recorder, action tracker or export is changed by this document.
Recheck proposed versions before implementation; the combat V2 proposal is a
dependency for compatible container semantics, not an already deployed version.

## Use a reactive decision parent, preserve main-phase V1

Select **REACTIVE_PRIORITY_DIAGNOSTICS_V1**, decisionType
REACTIVE_PRIORITY_SELECTION with decisionSchemaVersion=2 on AiDecisionEvent / the
existing AI_DECISION envelope. Do not use a source-free combat choice as a
priority parent or change MAIN_PHASE_PLAY_SELECTION semantics. Preserve existing
V1 constructor, capture, worker, target provenance, status and artifact paths.

Select a separate bounded AiPriorityDecisionRecorder for this family; share
narrow detached publication/alias primitives where justified. Do not make legacy
AiDecisionRecorder's whole mutable parent the new worker sink. Original
AiController owns at most one active native reactive frame; no new cross-game
registry, DB, priority-event ID or guessed latest-parent lookup. Use the existing
game decision sequence and player:sequence decision ID format. Returned action
IDs use decisionId:list-index for a fully captured sequence; an assessment
ordinal is parent-local evidence, not a separate globally allocated decision.

A new producer declares decisionEventSchemaVersion=2 (supports V1 plus this V2)
and reactivePrioritySchemaVersion=1. It must also declare the known
choiceEventSchemaVersion=2, so current old readers refuse at the header even
before an unfamiliar parent appears. That container can carry unchanged V1
standalone choices; combat V2 records additionally require combatChoiceSchemaVersion=1.
Do not declare combat capability before its implementation exists. Existing
RUN_STARTED schemaVersion=1 and actionEventSchemaVersion=1 remain; legacy-only
sources and their bytes are not upgraded. New readers reject undeclared/unknown
parent/family versions, fields, enum combinations and booleans as integers.

This first family is diagnostic. Omit inputContext and observation rather than
borrowing V31 draw permissions or taking a later view. F2-E1-T5 owns a future
reactive training input/action/eligibility contract; general trainingReady stays
false. Source/card IDs, assessment checks, pool order, post-selection planning,
stack events, manifests and eventual outcomes remain excluded from model inputs.

## Exact V2 parent shape

Every record has exactly these keys:

- decisionSchemaVersion=2, decisionType=REACTIVE_PRIORITY_SELECTION,
  decisionId, playerId, origin=ENGINE_PRIORITY.
- actionExecutionSchemaVersion=1, targetChoiceProvenanceSchemaVersion=1.
- status (COMPLETED, AI_TIMEOUT or ERROR), elapsedNanos (nonnegative long).
- admission, entry, nativeReturn, passCause, returnedActions, selectedActions,
  actionLinkCoverage, candidateCoverage=OBSERVED_REACTIVE_POLICY_WORK_V1,
  candidates, stages, workerProcedures.

There is no selection string that maps an uncaptured or empty nonnull list to
PASS_PRIORITY, and no fake sourceId/abilityId on the parent. The native return
tag is NULL_LIST, NONNULL_LIST or NOT_RETURNED. ERROR requires NOT_RETURNED;
AI_TIMEOUT requires NULL_LIST from the actual outer expiry branch. COMPLETED
allows NULL_LIST or NONNULL_LIST, including inner evaluation failure. passCause
is null for NONNULL_LIST/NOT_RETURNED; NULL_LIST uses the exact ST2 cause enum
and precedence, including UNKNOWN when evidence is missing. elapsedNanos uses
the existing native-operation timing boundary without another deadline.

Reuse the existing admission receipt shape/policy names. Define diagnostic
P<T> with exactly {coverage,value,reason}, as in the
[combat projection contract](Combat-Wire-Implementation-Contract.md#projection-request-and-result-shapes).
Reasons/COMPLETE/PREFIX/UNAVAILABLE retain those meanings; add no new model
profile. entry is scalar-only P<{turn,phase,turnPlayerId,stackPresence,window}>;
all fields must be captured/bound before native selector mutation, or entry is
UNAVAILABLE. Native received actor/origin remain known even with unavailable
optional entry. Window values and legacy own-main-empty exclusion are ST1's.
No assumption of a public top ability or homogeneous spell stack follows.

returnedActions is P of the actual native ordered list, with each member exactly
{abilityId,sourceId,kind}; kind LAND, SPELL or ABILITY. NULL_LIST instead uses
returnedActions=null; NOT_RETURNED also null. A nonnull empty list is
P(COMPLETE,[],null); an unavailable/prefix list remains NONNULL_LIST and cannot
be declared empty or assigned a complete count. Null/unbound members cause
explicit unavailable/prefix capture, never removal/replacement of native members.
Do not call List.copyOf on an unbounded native return or repair invalid results.

selectedActions is a list of exactly {actionId,abilityId,sourceId,kind} records,
only when the entire returned nonnull sequence is captured, bound and accepted
for action tracking. Preserve original order/instance mapping. actionLinkCoverage
is COMPLETE for successful full registration (including a complete empty list or
NULL_LIST with no actions), otherwise UNAVAILABLE and selectedActions=[]. Partial
capture cannot claim no returned action or register only a convenient prefix.
This is an explicit all-or-none bound on alias tracking, not a constraint on what
the engine may attempt. ERROR has no registered selectedActions.

candidates is P of diagnostic rows exactly {ordinal,abilityId,sourceId,point,
opinion,checks}. Ordinal is consecutive represented-parent observation order,
not unique ability count; IDs are both bound native integers or both null.
point is PRE_FILTER, HEURISTIC, COUNTER_EXTRA, SEARCH_OFFERED or FINAL_RECHECK;
opinion is the actual source-pinned AiPlayDecision enum value or null when not
computed/represented. checks is exactly {canPlay,canTarget,canPay}, each PASS,
FAIL, NOT_REACHED or UNKNOWN for the actual audited check point. Unknown check
meaning stays UNKNOWN; a compound opinion is never decomposed into invented
check success/failure. Missing identity stays diagnostic, not an action join.

stages is P of typed records, each with exactly {point,body}:

| point | Exact body |
| --- | --- |
| POLICY_BRANCH | {branch}, one of WAIT, BEFORE_LAND, LAND_RETURN, OWN_COMBO, COUNTER_RETURN, ETB_COUNTER_RETURN, DIRECT_COMBO, HEURISTIC, REACTIVE_SEARCH. |
| MUST_RESPOND | {value: boolean}, actual computed policy hint. |
| SEARCH_MODE | {mode: RESPOND, BLOCKED or END_STEP}, only if native mode selected. |
| SEARCH_RESULT | {hold: boolean, decidedByRollouts: boolean, reason: bounded native reason string}, current actual result only. |
| TARGET_APPLICATION | {outcome: ACCEPTED or REFUSED}, actual attempted application. |
| FINAL_RECHECK | {outcome: ACCEPTED or REFUSED}, actual native recheck. |
| FALLBACK | {reason: NO_CONFIG, NO_BUDGET, SEARCH_ERROR, RECHECK_REFUSED, GUARD_REFUSED or HEURISTIC_ONLY}. |
| OWN_STACK_VETO | {applied: true}. |

Store only known source-point facts; absence is not a false/zero value.
SEARCH_RESULT reason is bounded at 256 UTF-16 code units without splitting a
surrogate pair; a longer reason stops the stage prefix with PREFIX_LIMIT rather
than serializing arbitrary engine objects. No exception or card text is used to obtain reasons. A configured search, stale lastFlatMcResult or
search summary from a different operation cannot enter this parent.

workerProcedures is P of at most eight receipts, exactly {ordinal,getOutcome,
workerOutcome,cancelRequested,joinInterrupted,aliveAtCheck,stopAttempted,
stopUnsupported}. getOutcome is RETURNED, TIMED_OUT, INTERRUPTED or ERROR from
the existing native Future.get path. workerOutcome is RETURNED, EXPIRED, THREW
or UNKNOWN, observed through the detached sink; cancellation alone is UNKNOWN.
Other fields are booleans, except joinInterrupted/aliveAtCheck/stopAttempted/
stopUnsupported are null when their native branch did not execute or was not
observed. Never call t.isAlive again to fill a null. cancelRequested is a request,
not a claim cancellation succeeded or the worker died. Inner receipts qualify
root data; they do not replace outer status/nativeReturn.

## Callback, close, publication and execution

The native timeline remains abandon pending previous selection → existing phase/
capture entry → existing begin/arm → native selection → original publish point →
finally disarm/end. Create the reactive frame after the original abandonment,
before any new-family optional capture/selector work. Preserve the existing early
Expired catch around beginDecisionCapture as an observed AI_TIMEOUT path; do not
move it into an armed region, rerun beginDecisionCapture or extend deadlines.

Capture diagnostic failures through the existing Game observation-health channel,
not a native policy exception/fallback. An observation failure cannot be caught
as a native search failure, become an empty list or cause another callback.
Close/drain worker sinks at their existing helper return boundaries. At the
original final publication point, freeze the bounded native return/alias metadata
under the still-open capture permit, then close selection capture before preparing
the detached publication. Keep the publication claim gate distinct from capture
closure, as in the legacy protocol. No late worker row may update a prepared/
published parent. Retirement, control
replacement, game/observer closure or stale selection generation discards pending
publication/aliases without more engine getters. In-flight captures can finish
privately but cannot commit after close. Normal engine execution still sees the
original returned list object and original exception identity.

Use AiActionTracker's existing selection-generation / prepare / claim / commit /
rollback protocol, adding a narrow package-private prepared-action input rather
than a second tracker. It contains already frozen selected metadata, the bounded
actual alias instances and an explicit empty AiTargetProvenance for each new
reactive action. Empty provenance yields unknown target origins; it must not
claim a made-up choice or borrow main-phase target additions. Preserve all
existing tracker lock order and immediate-original alias constraints. Do not pass
new root-recorder callbacks/providers into a retained attempt.

Register the full bound selected sequence before emitting the final parent, as
in current synchronous-observer-safe publication; if publication throws, roll
back only still-unstarted registrations. Registration failure must result in an
UNAVAILABLE actionLinkCoverage parent with no advertised aliases, or no parent
publication with visible health if safely preparing that refusal fails. Never
publish COMPLETE links that failed registration. Collector receipt is independent
of Game.fireEvent returning. New parent/event/consumer activation ships only after
all sides handle it. No native callback/engine action is gated on an observation
result. The optional observation protocol can refuse itself, not the play.

Actual playChosenSpellAbility uses existing action-execution V1 and engine-event
links, with decisionId pointing to this actual V2 reactive parent and actionId
to its complete selected member. Old readers are already refused by the known
header. New validators check parent version/family, player and exact selected
identity; no own-main/empty-stack assumption is applied to reactive links.
Execution, stack entry, resolution, counter/removal and eventual result retain
their current separate meanings. Null pass/empty result has no synthetic action.
Every new request is a new decision, even same phase/actor/board after failure.

## Child boundaries and worker isolation

Initial reactive planning children are explicitly unsupported: install a scoped
primitive planning-suppression marker around the supported native reactive
selection implementation and its actual evaluation workers, with finally
restore/removal. It contains no Game/request/parent/collector reference. It is
not a new ambient ingress lookup or proof of legal planning. Callback behavior
still executes once; AiChoiceRecorder accounts entered/omittedUnsupported and
performs no new model projection or invented rules-state input under that marker.

Legacy main-phase worker recording is unchanged. Actual execution/resolution
children occur after the selector marker is cleared, use their real action/
decision links where supported, and retain V1 standalone schemas. A child that
cannot bind an actual action remains unlinked, not guessed from source/card/last
priority. parentChoiceId still means a live choice parent; completed reactive
decision IDs are never inserted into it. Broader planning-child lineage has its
own F3-E3-T6 follow-up and cannot be reported complete in this initial family.

Native evaluation workers retain their existing scheduling/deadline/get/cancel/
join/stop behavior. New observation uses only detached sinks per ST2, closes on
native helper return/catch before root publication and rejects late commits.
An observation fence does not stop native mutation; F4-E1-T5 owns that separate
baseline lifecycle audit. No new worker wait or policy correction is authorized.

## Fixed bounds and source accounting

Use the same original-player/game State and existing fixed 256,000 divided game
work allowance as combat/legacy inputs, one admission ticket per supported open
reactive question. No new game budget, reset, RNG, sample hash or root history.
The local optional allowance is at most **512 units per question**, **64 candidate
rows**, **64 returned/registered actions**, **32 stage facts**, **8 worker receipts**
and **16 worker scalar rows total** across helper invocations. At most 192 of the
512 units are reserved for those worker scalar rows (12 each), before scheduling;
no refund or new ticket on drain. Worker slots/receipts beyond cap stay unknown.
All limits also stop at the existing game-share and closure gates.

A twelve-unit worker slot covers bounded identity reads (ability ID, host, source
ID), fixed native opinion/stage/check-scalar copies, container/guard work and row
commit. All optional operations must fit that reservation; no hidden extra
allowance is charged on worker exit. No name/
view/target/cost traversal or root capture runs in a slot; unsupported additional
check detail remains UNKNOWN. Additional native checks are never introduced for
coverage. Other work charges before each optional container, scalar getter,
iterator probe/advance, reference binding and row/item emission, as in combat.
Stop before the next read at the cap. Never scan an unbounded list to prove a
complete count, copy it whole for alias preparation or infer exact cardinality
from a returned prefix. A final exhaustion witness establishes completeness.

Sampled-out questions may publish fixed known native scalar tags and unavailable
projections, but no optional candidate/list/entry/worker traversal or registration.
Thus NONNULL_LIST with unavailable links remains useful diagnostics, not PASS.
Off/copied/closed/unsupported perspective or authority does no new traversal;
eligible typed-but-unsupported calls remain counted as omissions. New coverage
can consume later admission/work capacity; no deadline-neutral or game-strength
claim is made. Budget/parent saturation is visible, never wraparound false zero.

Select priorityObservationAccountingSchemaVersion=1 and a separate fixed-size
root ledger in RUN_FINISHED.priorityObservationAccounting, not a new standalone
callback boundary masquerading as subordinate choices. Exact envelope keys:
{schemaVersion:1,scope:ORIGINAL_AI_ENGINE_REACTIVE_PRIORITY,cutoff:GAME_CAPTURE_CLOSED,
gamesAccounted,counts}. Exact counts keys: entered,prepared,omittedUnsupported,
omittedClosed,omittedFailure,callbackStarted,callbackReturned,callbackThrew,
finished,publicationAttempts,publicationReturned,collectorReceived,
observationFailures,overflowed,scopeComplete. Counters are saturating nonnegative
longs; the last two fields are booleans. Eligible source ingress excludes legacy
own-main-empty questions, and is counted before unsupported authority/admission.
Sampled/unavailable payloads are prepared records, not omitted callbacks.

Check finished<=entered; callbackReturned+callbackThrew<=callbackStarted<=entered;
publicationReturned<=publicationAttempts<=prepared; and, at complete closed scope
without saturation, prepared+omittedUnsupported+omittedClosed+omittedFailure
reconciles entered, and collectorReceived equals actually written V2 parents.
Complete scope additionally requires finished=entered and all expected original
controller/game ledgers accounted; an in-flight callback, replacement or missing
ledger makes scopeComplete=false. Partial/retired scope retains unknown gaps. publicationReturned is not collector
receipt. Existing standalone accounting keeps native callback semantics, including
explicit planning-child omissions; its V1 shape may coexist with choice container
2 when the V2-aware reader validates unchanged V1 boundary/row semantics. Combat
accounting V2 is needed only for its own enabled boundaries/evidence. Do not merge
root parents, planning child omissions and engine evidence into unique decisions.

## Reader and artifact migration

The strict reader dispatches decisionSchemaVersion before legacy field access.
V2 validation checks exact fields/capabilities, request actor/start mapping,
entry/window/legacy exclusion when known, nativeReturn/status/cause compatibility,
bounded projections, selectedActions/actionLinkCoverage and actual action links.
Unknown entry/candidates/checks stay diagnostics rather than invented legal data.
Do not run legacy observation, own-turn, empty-stack, assessment/target-pool or
PASS_PRIORITY checks on the new parent. No main-phase child/application list is
fabricated to placate those validators.

Use **datasetSchemaVersion=2** on reactive rows in dataset.jsonl only; retain the
exact V1 row shape for legacy decisions. V2 rows retain the existing outer run/
game/participant/source-position/settings metadata, decision and actionExecutions,
add capability=REACTIVE_PRIORITY_DIAGNOSTICS_V1 and force trainingReady=false,
outcomeEligible=false, outcomeLabel=null for this initial diagnostic family.
postOutcome/executionStatus remain native facts. Future F2/F4 eligibility is an
explicit later version, not an outcome label silently enabled by this recording.

For a source declaring reactive V2, manifest.json uses datasetSchemaVersion=2
as its mixed-row container maximum, adds datasetSchemaVersions listing actual
row versions and reactiveCapabilities=[REACTIVE_PRIORITY_DIAGNOSTICS_V1]. Keep
actual choice-row capability declarations from their own family. Exclusively
legacy exports retain exact keys/versions/bytes. Existing examples.jsonl remains
legacy-only until a separately designed reactive example artifact exists;
coverage/report explicitly state that exclusion and report reactive parent,
native-return/pass cause, inner-failure, input/alias availability and root ledger
counts separately. Generic summaries cannot assume every decision is main-phase,
every selectedActions=[] is pass or every non-COMPLETED inner status is outer
AI_TIMEOUT. The draw export continues to validate its exact tuple only.

Reuse SQLite-spooled validation and all-or-none protected output publication.
Malformed V2 fails before any final artifacts, including validate-only/mixed
source and last-file-race cases; no new unmanaged diagnostic artifact/registry.
Full/filtered parent/action data and receipts must match. Projecting away new
observation records preserves the engine event subsequence and every original
field, including shuffles before GAME_STARTED. Timing-sensitive search/game
changes and different shared input availability are explicitly not denied.

## Implementation items and exit review

F3-E3-T1 is Complete (scoped), design only. Runtime items below are **Planned,
not selected**; create concrete subtasks at selection and keep separate commits:

| Task | Deliverable / dependency | Behavioral acceptance |
| --- | --- | --- |
| F3-E3-T2 | Engine priority request/additive dispatch without recording activation. | Real PhaseHandler/base/custom/native paths once, exact list/exception/mutation identity, event/stash order and original main-phase/plain/copy/control behavior. |
| F3-E3-T3 | Paired bounded parent/reader/collector/root ledger/export and narrow existing action-tracker prepared input; depends T2. | Actual native null versus empty/prefix/list, early/armed timeout/error, generation/claim/rollback/retirement, all-or-none aliases, unknown provenance, post-selector execution children, old bytes/reader refusal/mixed sources and transactional failure. Producer activation waits for consumer/action support. |
| F3-E3-T4 | Source-point candidate/stage/worker probes and scoped unsupported planning-child integration; depends T3. | Actual shortcut/check short-circuit/alternative cost/target mutation/current search/recheck/veto, inner partial/error/interruption versus outer return, bounded detached worker sinks and late-close rejection, marker finally cleanup and unchanged legacy worker/native scheduling/RNG/returns. |
| F3-E3-T5 | Validate initial manifest and scoped epic gaps; depends T4. | Clean-source real full/filtered positive/refused reactive games plus rare-path native fixtures, callback/root/child ledger reconciliation, bounds/retirement, timeout censoring, known unsupported planning children and preserved engine event ordering. No search strength/seed determinism claim. |
| F3-E3-T6 | Broader reactive planning-child lineage, later scope; after T5 and its own design. | Define real worker/main-thread parent/assessment authority, detached input permission/lifetime and consumer semantics before recording; cannot simply remove suppression or widen legacy ThreadLocal. |

F2-E1-T5 owns prospective safe reactive training inputs/actions/eligibility.
F4-E1-T5 owns native worker-lifecycle baseline audit. These follow-ups remain open;
no new test/game, schema activation, learner or campaign is claimed by this design.

Review resolved new-family hazards in actual legacy code: empty list collapsed
to pass, inner failure replacing outer status, full List.copyOf return retention,
concrete-recorder coupling in action preparation, planning children without a
truthful root, legacy field assumptions in exporter and collector receipt versus
publication. The initial scope explicitly refuses incomplete alias sets and
planning-child lineage instead of inventing joins. Source receipts, local links/
anchors/hierarchy and whitespace are checked. Parent design is complete for its
bounded diagnostic proposal; F3 runtime epics are still Planned. Next design is
F3-E4-T1 mulligan contracts; runtime batches and F2 learning permissions stay
separately selected work.

## T3 reader implementation clarification

F3-E3-T3-ST1 reconciles this proposal with the now-deployed combat V2 producer.
Reactive-only choice-container 2 sources may carry standalone accounting V1;
combat capability still requires its own accounting V2. Both families can coexist
without merging root, callback or engine-evidence receipts. Producer activation
remains after paired action/capture/collector support.

Bounded list projections use the same conservative exhaustion convention as
combat: reaching the list cap without an exhaustion witness is PREFIX, including
an exact cap-sized sequence. The stated maxima remain upper bounds, not promised
complete cardinalities. Native aliases register only a complete returned list.
Initial V2 parents cannot lend a bare parent ID to a planning child: V1 execution
children must name an actually started selected action and carry no fabricated
candidate/assessment lineage. Unknown committed target origins remain unknown.
This clarification adds no model permission, capture budget or native behavior.
