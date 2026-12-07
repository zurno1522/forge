# F3-E4-T1-ST3: mulligan diagnostics, wire and implementation contract

**Complete (scoped), design only.** Source baseline `fefb0c975e4`;
[receipt](../assessments/F3-E4-T1/wire-sources.json). Depends on
[procedure/count](Mulligan-Procedure-Contract.md), [lifetime](Mulligan-Lifetime-Contract.md),
[shared contexts](Engine-Observation-Context-Contract.md) and
[shared evidence receipts](Combat-Wire-Implementation-Contract.md#st5-review-repair-shared-source-free-evidence-receipts).
No producer/reader capability, profile, policy fix or test/game is implemented here.
Recheck proposed version availability at implementation selection.

## Named first scope and knowledge boundary

Select **MULLIGAN_DIAGNOSTICS_V1**, the original exact-native own-controller
built-in rule scope of ST1. Two real callbacks are included: keep boolean and
bottom batch. Forced/no-ask and scalar final-hand facts remain procedure evidence,
not choices. Unknown/custom/delegated/team/copy/no-start/earlier-startup paths
are unsupported; fresh question admission stops after the native pre-play scope.
Cancellation retains actual positions and source/capture cutoff qualifications.

Freeze only bounded diagnostic own-hand **references**, native role/count/rule
arguments and results at entry. No card names, rules text, scoring explanations,
private opponents' hands, library traversal/order/composition, deck manifests,
deck-plan features, hypothetical-removal score or later reveals are captured as
model inputs. Original hand iteration/tie order is diagnostic, not a strategy
feature. Omit inputContext/policy; V31's draw-family permissions are inapplicable.
F2-E1-T6 owns the future mulligan learning-input/action/eligibility contract,
including any defensible own-known-deck derivation. Native smart policy's access
to actual remaining library composition is not a grant of training permission.

## Capability and strict record types

A producer declaring this family uses choiceEventSchemaVersion=2,
mulliganChoiceSchemaVersion=1, mulliganProcedureSchemaVersion=1 and
observationAccountingSchemaVersion=2. RUN_STARTED's existing schemaVersion=1
and actionEventSchemaVersion stay their actual values. Existing V1 standalone
choices are unchanged; new source-free records require their explicit family
capability. Combat/reactive capabilities are not advertised until implemented.
Old readers refuse the known choice container 2 at the header, including a
Houston run with only a forced fact/bottom question. Unknown versions/type/key
combinations fail before artifact publication; booleans are not integers.

Use the existing AI_SUBORDINATE_CHOICE outer envelope and detached AiChoiceEvent
transport. Each mulligan record has choiceSchemaVersion=2, choiceId (existing
long-backed choice namespace), and status. Additional key sets are exact:

| status | Additional keys |
| --- | --- |
| STARTED | choiceType, boundary, origin, chooserPlayerId, chooserKind, subjectPlayerId, parentChoiceId, procedure, entry, admission, request |
| COMPLETED / ERROR | result, policyPath, elapsedNanos |
| EVIDENCE | ordinal, tag, body |

choiceType KEEP_HAND pairs only with MULLIGAN_KEEP_HAND / SERVICE_KEEP;
BOTTOM_BATCH pairs with MULLIGAN_BOTTOM_BATCH / LONDON_REDRAW_BOTTOM or
HOUSTON_KEEP_BOTTOM. Actor kind is AI; chooser==subject is a known participant.
Initial parentChoiceId is null. abilityId, sourceId, decisionId, actionId,
candidateAbilityId, assessmentId, resolvingAbilityId, stage, options,
entryLocation and inputContext are absent. No fake spell/parent for forced keep.

procedure is exactly {rule,firstMulliganFree,timesMulliganed,firstPlayerId},
with the effective built-in rule enum, actual boolean/free and signed native
int32 counter and known procedure first player. This counter can include an
in-progress redraw, never labeled completed count. It is not a public procedure
ID. Original role/counter equality cannot group separate actual callbacks.
The native smart-bottom on-play expression remains its own policy computation;
do not infer it from this metadata or call it again to fill a field.

entry is scalar-only P<{gameStage: Mulligan}>. No phase/turn fields are fabricated
or newly scanned; outer clocks retain their existing emission-time optionality.
P<T> is exactly {coverage,value,reason}: COMPLETE/non-null value/null reason;
PREFIX/non-null bounded prefix/explicit reason; UNAVAILABLE/null/explicit reason.
Scalar projections cannot be PREFIX. Reasons are ADMISSION_SAMPLED,
BUDGET_EXHAUSTED, QUESTION_LIMIT, PREFIX_LIMIT, UNBOUND_REFERENCE, CAPTURE_FAILED,
INTERRUPTED, CLOSED, COUNTER_OVERFLOW or UNSUPPORTED. Preserve native empty versus uncaptured.
Unexpected active capture failure is also visible through existing health.

request is exactly {cardsToReturn,countMeaning,hand}. cardsToReturn is the
unchanged native int32; countMeaning is RULE_TUCK_TOTAL for London KEEP,
UNUSED_RULE_COUNT for other KEEP rules, or REQUESTED_BOTTOM_BATCH for BOTTOM.
hand is P of ordered {type:CARD,id:native integer} references: current own hand
for KEEP; exact supplied view for BOTTOM, before mutation. Identity binding checks
same game/actual engine request, without names/characteristic traversal or legal
option enumeration. A stale/foreign binding is unavailable, not another card.
No later mutated view can repair this entry. Prefix completeness requires a
bounded iterator exhaustion witness; hitting the item cap is conservatively
PREFIX without an extra proof scan, including exact-cap collections.

COMPLETED result is exactly {kind:KEEP_RESULT,keep:boolean} for KEEP, or
{kind:NULL_BATCH} / {kind:BATCH,items:P<CARD-reference sequence>} for BOTTOM.
NULL_BATCH preserves invalid native null return; it is not DECLINED, empty list
or unavailable capture. BATCH preserves raw native sequence order, including
empty. Do not flatten a batch into per-card questions, normalize counts, replace
nulls or rerun selection. Unrepresentable items make the diagnostic prefix or
projection unavailable, while native objects/behavior remain exact. ERROR has
result=null and preserves the escaping native exception.

policyPath is SMART, STANDARD, SMART_FALLBACK or UNKNOWN from actual branch
entry, not another useSmartMulligan query or a run header. It describes the
attempted native path, not success; SMART_FALLBACK requires the actual native
catch/standard path. Observation exceptions never trigger that catch. A native
error/partial result retains its path if known. elapsedNanos is a nonnegative
long from the real callback timing boundary, with no new deadline.

## Engine evidence and separate procedure facts

EVIDENCE ordinal is consecutive 1..17 for this choice. At most 16 optional facts
plus one actual ENGINE_CLOSE are emitted; later facts after close, another
terminal/close, or cross-game/unpublished request association are invalid.
Optional preterminal policy facts precede terminal; move/engine close follows.
Missing evidence at cutoff remains unknown/censored. No close is invented to
make a normal-looking row; native invocation count is not engine fact count.

| tag | Exact body |
| --- | --- |
| POLICY_STAGE | {path: SMART, STANDARD or SMART_FALLBACK}, actual entered branch, not proof of callback completion. |
| MOVE_ROUTINE_RETURNED | {requested:P<CardValue>,returned:P<CardValue>}, BOTTOM only, after the native call returned. |
| ENGINE_CLOSE | {outcome,omittedEvidence}, long nonnegative omitted count; outcome KEEP_APPLIED / MULLIGAN_SELECTED / BATCH_ITERATED / CANCELLED / ERROR. |

CardValue is {kind:NULL_CARD} or {kind:CARD,card:{type:CARD,id}}. A native null
routine return differs from P(UNAVAILABLE,null,reason). No destination/library
position/getter is queried. KEEP_APPLIED and MULLIGAN_SELECTED apply only to KEEP;
BATCH_ITERATED only to BOTTOM. KEEP_APPLIED requires native true and actual keep
routine return; MULLIGAN_SELECTED requires false and actual service branch,
closes before entering redraw and never claims that redraw succeeded.
BATCH_ITERATED is native foreach exhaustion, not all cards moved or future order.
Native callback ERROR may have actual ERROR close; a later continuation error
does not rewrite COMPLETED. Capped intermediate facts are not reconstructed.

Forced/no-ask and final-hand evidence use a distinct outer type
AI_MULLIGAN_PROCEDURE with the existing game/eventIndex envelope and procedure
payload, no choiceId/result/parent or admission ticket. Exact alternatives:

- {schemaVersion:1,kind:FORCED_KEEP_SELECTED,playerId,rule,firstMulliganFree,
  timesMulliganed,firstPlayerId}: actual original-native service canMulligan=false
  branch before keep, not a successful keep routine or an AI policy sample.
- {schemaVersion:1,kind:FINAL_HAND_FACT,playerId,handSize}: public scalar data
  mirrored from actual GameEventStartingHandFinalized for a known participant,
  including non-AI players; this fact does not claim an AI chose that hand.

Forced facts come through shared typed context without another rule/count query.
Final-hand mirror needs no new engine context or live hand lookup: use original
event's player view/handSize only. Preserve the existing privileged full-trace
STARTING_HAND_FINALIZED payload and ordering. Decision-only capture must not run
that full handler's current live-hand traversal merely to emit the scalar mirror.
Do not add raw cards/names/mulligan totals from that full handler to the mirror.
No choice association is inferred for either procedure fact.

Serialize existing engine event first if enabled, then detached diagnostic fact;
legacy observers/EventBus still receive their original event once. Every declared
procedure fact validates known participant/start mapping. Keep actual postOutcome
position: ST7's finalization/scry after cancellation proves neither Play nor a
learning reward. Capture close/retirement prevents later optional reads/publication.
Forced/final fact counts are **observed records only**; no source-wide forced/
finalization opportunity denominator or callback receipt is inferred from them.

## Bounds, planning and accounting

Use one admitted original-owner State ticket per supported open callback, shared
with existing inputs/other families: fixed 256,000 per game divided once among
registered players, no new budget/reset/RNG/hash policy. Local optional work is
at most 512 units per callback and continuation, 64 items per hand/result
projection and 16 optional evidence facts plus one actual close. Charge before
optional container/getter/scalar read, iterator probe/advance, reference binding
and item emission, as in the shared contracts. Fixed native boolean/null tags,
raw arguments/lifecycle transport and omission increments need no graph walk.
Stop before the next optional read at local/game/close cap. No second ticket on
native return, fallback or later move facts; no refund or repaired late snapshot.

Sampled/unavailable questions can retain fixed scalars/native result tags with
unavailable hand/batch projections; forced/final facts take no hand snapshot or
ticket. Off/copied/foreign/unsupported/closed paths add no traversal. Data after
a stage/owner cutoff cannot be used to fill earlier fields. More recording can
reduce later shared availability; there is no deadline-neutral claim or silent
budget increase. Stream facts when frozen, not an unbounded frame history.

Own native scoring/standard bottom loops are planning inside one batch. Reuse
the primitive scoped planning-suppression mechanism specified by F3-E3-T4 around
new supported native keep/bottom selection, with finally restore. No Game/root/
request in a new ThreadLocal. Nested hypothetical selector captures are explicitly
unsupported/omitted under that marker; their native callbacks still run once.
Legacy ordinary execution/resolution/main-phase behavior remains separate. A
future need for real planning-child lineage belongs to F3-E4-T6 with explicit
worker/parent/input authority, not removing suppression by guesswork.

Accounting V2 adds exactly MULLIGAN_KEEP_HAND and MULLIGAN_BOTTOM_BATCH to its
finite enabled-family callback catalog. STARTED/native COMPLETED or ERROR count
as callback receipts; EVIDENCE uses the shared fixed choiceEvidence ledger with
attempts/returned/collectorReceived/overflowed/scopeComplete. Forced/final facts
enter neither callback nor evidence receipts. Publication return differs from
actual write receipt. Reconcile actual starts/terminals/evidence under current
close/saturation qualifications; unknown uninstrumented opportunities remain
unknown. All native signed counts and long IDs retain their declared widths.

## Strict reader and transactional artifacts

Dispatch by capability/schema/type before any V1 ability/stage/options access.
Validate exact shape, actor/start identity, type/origin/rule/countMeaning pairing,
projection bounds/missingness, native result/status/path and real engine evidence
transitions. Structural contradictions and malformed wire fail validation;
negative raw counts, invalid native batch null/membership/duplicates/count remain
parseable diagnostics, not corrected or certified as legal teacher labels.

V2 mulligan rows use the same choiceDatasetSchemaVersion=2 container keys as
combat: choiceDatasetSchemaVersion,runId,game,choiceId,start,terminal,status,
gameExecutionStatus,postOutcome,censored,trainingReady,capability,evidence,
diagnosticValidation. capability=MULLIGAN_DIAGNOSTICS_V1; start/terminal/evidence
preserve full validated envelopes; terminal nullable; status actual native
terminal or INCOMPLETE. trainingReady=false. diagnosticValidation is exactly
{batchCheck,issues}; batchCheck is NOT_APPLICABLE, VALID_RECEIVED_BATCH,
INVALID_NATIVE_RETURN or UNPROVEN. VALID means complete observed membership/
count only, never engine legality or movement success. It requires a complete
unambiguous original hand/result and nonnegative request within hand size.

issues is a unique ordered subset of NEGATIVE_REQUEST_COUNT,
REQUEST_EXCEEDS_HAND, NULL_NATIVE_BATCH, DUPLICATE_NATIVE_CARD,
OUTSIDE_RECEIVED_HAND, WRONG_NATIVE_COUNT, INCOMPLETE_ENTRY, INCOMPLETE_RESULT,
NATIVE_ERROR, MISSING_TERMINAL, MISSING_CLOSE, STAGE_EVIDENCE_PREFIX,
ENGINE_OUTCOME_UNOBSERVED. The first applicable flags retain native diagnostics;
unknown/partial capture never asserts invalid membership/count. postOutcome
covers any part of the question. censored includes aborted/non-normal game,
post-outcome, native error, missing terminal/actual close or missing valid start;
it never converts administrative draw/final-hand facts into outcomes.

Add mulligan-procedure-facts.jsonl only for declared mulliganProcedureSchemaVersion=1
sources. Exact row keys: mulliganProcedureDatasetSchemaVersion=1,runId,game,
sourceEventIndex,postOutcome,censored,procedure. Censor non-normal/aborted or
post-outcome facts; no outcome/training label. These are facts without an invented
choice lifecycle. Reuse existing spool/transaction; no parallel ID registry/DB.

For sources declaring mulligan capabilities, manifest.json keeps actual decision
dataset version and declares choiceDatasetSchemaVersion=2, sorted actual
choiceDatasetSchemaVersions and mulliganCapabilities=[MULLIGAN_DIAGNOSTICS_V1],
mulliganProcedureDatasetSchemaVersion=1. Combat/reactive manifest fields appear
only for their actual enabled capabilities. Exclusively V1 source artifacts keep
exact keys/bytes. Mixed row versions are explicit, not legacy upgrades. All new
files join protected-input/output preflight, validate-only/no-file behavior,
transactional publication and last-file-race rollback. Full/filtered shared
choice/evidence/procedure payloads match within the run.

Coverage reports separate native keep/bottom callbacks, policy paths/returns,
hand/batch missingness, engine evidence, forced/final scalar facts and source
receipts. Unknown complete-hand/commit/cause history is not zero. Generic examples
and draw-family derived examples do not silently admit this family. No new
training projection/artifact, winner label or global readiness change follows.

## Implementation tasks and exit review

F3-E4-T1 is Complete (scoped), design only. Runtime tasks are **Planned, not
selected** until entered as bounded work in the execution plan:

| Task | Deliverable / dependencies | Behavioral acceptance |
| --- | --- | --- |
| F3-E4-T2 | Actual built-in rule metadata/request/additive controller ingress and shared context variants, no recording activation; depends F1-E4-T5 seam. | Real service/rule/base/custom/native dispatch once, skipped canMulligan/count getter, London raw count/zero and Houston force, original mutation/exception/event order. |
| F3-E4-T3 | Paired bounded source-free recorder/frame and strict collector/reader/accounting/artifact support; depends T2. | Actual pre-mutation snapshot, null/empty/prefix/batch/keep, no fake source/forced parent, exact identity and one-frame close, source/sink/close/control failures, evidence receipts, old-reader refusal/legacy bytes and all-file rollback. |
| F3-E4-T4 | Native smart/standard/fallback/engine continuation and scalar procedure facts; depends T3 and reusable planning marker from F3-E3-T4. | Real native fallback versus observation failure, planning pseudo-child suppression, actual keep branch/batch iteration/move return versus destination, post-cancel final fact without live-hand traversal, no new rule/score/RNG calls. |
| F3-E4-T5 | Validate initial manifest and scoped epic gaps; depends T4. | Clean-source actual full/filtered examples plus all-rule/rare cancellation/mutation fixtures, source ledger/unknowns/bounds/retirement, sparse/no-start timeout, event subsequence including shuffles before GAME_STARTED. |
| F3-E4-T6 | Later broader transaction/planning-child lineage design. | Explicit cross-question redraw cause, true private/planning input authority and movement success before extending links; no parent/source/phase/card-equality inference. |

F2-E1-T6 owns prospective learning permissions/tuple/eligibility; F4-E1-T4/T6
own existing keep-count and newly noticed standard-bottom policy audits before
affected baselines. No observer patch may silently include either policy fix.

Review reconciled actual native counter increment timing, current forced branch,
standard view mutation, smart library access/fallback, collector's privileged raw
final-hand handler, cancellation after outcome, shared evidence receipt catalog
and strict V1 reader assumptions. No remaining current-scope contract gap was
left unowned; broader history, children and training inputs have explicit owners.
Source hashes/links/IDs/whitespace checked; no runtime tests/games or implemented
schema claimed. All three F3 family designs are scoped proposals, not completed
runtime epics. Next work must select a concrete implementation or the separate
F4 charter/audit task, preserving feature order and native behavior.


## Runtime implementation progress and consumer clarifications

The design above is pinned to its original baseline. F3-E4-T2 ingress is now
Complete (scoped). F3-E4-T3-ST1 [consumer review](Mulligan-Consumer-Review.md)
and its linked receipt implement strict reading/export without producer activation.
T3-ST2/ST3 still own bounded source and paired runtime activation; T4/T5 own actual
native procedure facts/paths and final games. No design-only test/game claim above
is retrospectively upgraded to runtime completion.

Consumer clarifications preserve the original semantics: REQUEST_EXCEEDS_HAND
applies to BOTTOM_BATCH, not London KEEP's historical rule tuck total after prior
bottoming. Non-admitted questions may retain fixed native scalar entry/result/path
facts, while hand/batch projections must remain unavailable; a null native result
is still a known tag. Optional emission clocks remain actual positive native turn/
phase scalars when present, independently of source-free Mulligan entry. A final
hand size is a nonnegative native int32 cardinality. No model/knowledge authority
or native rule/count policy is changed by these representation checks.
