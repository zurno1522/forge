# F2-E4-T2: Versioned draw-count eligibility and compatibility

**Status: Complete (scoped), design only.** Parent:
[F2-E4](Feature-2-Training-Contract.md#f2-e4-scoped-example-eligibility-and-versioned-data-contracts).
Source baseline: `c78c80d3042`; runtime/consumer code remains unchanged from
`b805d0a001e`. The subsequent [request-only scope decision](Draw-Count-Request-Scope-Decision.md)
resolves F2-E2-T2's design blocker and revises the semantic gate below.
This specification cannot itself certify a positive runtime population,
implement a reader or change `trainingReady=false`.
The subsequent [interface/version contract](Draw-Count-Interface-Version-Contract.md)
specifies the planned V30/V31 producer extensions, exact initial capability
tuple and opt-in schema-1 derived artifacts. Its placement/output decisions
complement the gates below; none is implemented by these design documents.

## Three different questions

1. **Diagnostic validity:** does the stream satisfy its declared historical
   wire/identity/lifecycle contract? Current consumers already check this.
2. **Input/action eligibility:** does one example satisfy a named, implemented,
   validated family capability, including permitted input and semantic scope?
3. **Learning/evaluation use:** is a valid input/action example appropriate for
   a selected objective or benchmark, and is a particular outcome label usable?

Passing the first is not the second. Neither implies the third. This document
defines the second and optional outcome association requirements; F4 owns the
benchmark population/scoring and F5 owns supervision/reward. A correct native
integer is an observed teacher choice, not proof it is strategically best.

## Capability and version contract

The logical capability tuple consists of observation profile/version, typed
request/domain version, input-projection version, native request-semantics profile,
eligibility version and producer implementation provenance. These are separate
claims. An approved compatibility table must name the exact combinations the
reader understands; numerical version comparisons cannot grant permission.

Use DRAW_COUNT_REQUEST_V1 as the revised working design name. The earlier
restricted SELF_UPTO_DRAW_COUNT_V1 proposal is superseded, not certified.
No new producer profile number, wire field, export schema number or certified
capability entry is allocated by this document. F2-E3-T2 owns typed-request/domain
implementation; F2-E1-T3 owns hand-limit capture; F2-E4-T3 owns the future scoped
reader/derived export after their specification is settled.

Certification requires source/implementation evidence and producer/consumer
positive/negative tests for the exact tuple. A payload's self-asserted family
string or status cannot prove the semantic profile. Pin the implementation
revision; dirty builds require an exact source manifest if admitted by the
future capability specification. A log hash proves artifact identity, not which
uncommitted implementation produced it. Unknown provenance cannot silently
certify a new capability.

**Current result:** V1–V30 lack the exact required tuple and remain refused by
the scoped exporter. V31 supplies the typed witness and hand-limit capability;
[F2-E4-T3 now implements the scoped validator/export](../Simulation-Draw-Count-Family-Export.md).
Eight authentic rows pass in the validated example game; four partial inputs
remain refused. This does not upgrade general diagnostics or their readiness.
The [completion review](Draw-Count-Family-Completion-Review.md) bounds certification.

## Ordered eligibility gates

The following are logical rules and proposed reason identifiers, not an emitted
JSON schema. Validate the original stream first, preserving its existing errors.
For valid diagnostic rows, evaluate the named capability and collect all
applicable family-refusal reasons in this fixed gate order. A future reader may
also expose the first reason for aggregation without losing the full list.

| Gate | Required behavior / refusal reason |
| --- | --- |
| Declared capability | Require an implemented/certified tuple and source provenance. Otherwise `UNSUPPORTED_CAPABILITY` or `UNPROVED_PROVENANCE`. Legacy absence is absence, not a guessed version. |
| Native request semantics | Require the accepted profile's same-entry native DrawEffect caller witness, exact executing ability/current drawer and original bounds. Missing caller proof gives `SEMANTICS_UNPROVED`; a different caller/family gives `UNSUPPORTED_SEMANTIC_SCOPE`. No absence-of-replacements/linked-effects or complete ability-graph predicate. Native wrapped/subability requests need not equal the root. Never inspect hidden replacements to decide this gate. |
| Own entry/perspective | Require original uncontrolled AI chooser, supported nonteam/nondelegated perspective, RULES_STATE, BEFORE_SELECTOR, post-start RESOLUTION and exact current operation association. Otherwise `UNSUPPORTED_ENTRY` or `UNRESOLVED_OPERATION`. A matching parent/source/ID does not repair it. |
| Permitted inputs | Require the [input contract](Draw-Count-Input-Contract.md), new effective hand limit, required player/stack/request associations and initial CAPTURED/no-omission gate. Missing/partial/failed/sampled/exhausted/interrupted views give `INPUT_UNAVAILABLE`; unproved associations give `INPUT_BINDING_UNPROVED`. CAPTURED alone is insufficient. |
| Request/domain consistency | Typed unit/affected-self/after-confirmation/after-limit facts must match the same-entry receipt, minimum 0 and positive signed-int32 maximum. Diagnostic bounds and permitted range must agree exactly. Otherwise `REQUEST_MISMATCH` or `UNSUPPORTED_REQUEST`. No expansion or library/hand/heuristic cap. |
| Return association | Require exactly one prior own STARTED and matching COMPLETED terminal, with native signed-int32 integer value in the exact range. No bool, float, overflow, guessed ordinal or null. Otherwise `INVALID_RETURN` or `INCOMPLETE_CHOICE`. Preserve the original return as diagnostic data; do not clamp or rewrite it. |
| Run/game closure | Require a complete, nonaborted run; game execution NORMAL; valid post-start lifecycle with no ERROR, missing terminal or post-outcome boundary. Existing standalone `censored` must be false. Otherwise `CENSORED_LIFETIME`. Initial contract rejects otherwise usable early choices in timed-out/error games rather than changing existing censoring. |
| Required integrity | Any demonstrated capture/publication/identity failure affecting this row's required facts gives `REQUIRED_EVIDENCE_FAILED`. Unknown invocation/source-wide coverage remains unknown; a successful row is not a complete collection population. |

Malformed identities, duplicate starts/terminals, cross-game parent links,
invalid existing wire shapes or contradictory start/terminal facts remain stream
validation errors, not rows repaired into eligible examples. Family refusal is
for valid retained diagnostic data that lacks this narrower capability.

The source stream already provides unknown/unsupported/missingness distinctions.
The reader must not discard them when reporting ineligibility. In particular,
ADMITTED is not capture/delivery, an absent source receipt is not zero failures,
and an out-of-domain native return can be valid diagnostic evidence while
remaining an invalid family label.

## Identity, outcomes and failure handling

Use `(runId, game, choiceId)` as the external example key. Reject conflicting
imports with the same run identity; bind imported artifacts to source hashes.
Use game-local player-to-participant mappings from validated GAME_STARTED and
run metadata. Numeric IDs are diagnostic join values only, never model keys.
Do not add a new global allocator, registry or database. The current export
spool remains a disposable implementation detail.

Standalone choices have their own lifecycle. `decisionId`, `actionId` and
`parentChoiceId` can be null. If a link is present, validate it under the current
contract; do not require a fabricated main-phase parent for resolution choices.
An unrelated failed action earlier in a normally completed game is not a
failure of this later choice. Respect actual associated lifecycle/integrity
facts rather than globally rejecting every game containing an ordinary failed
attempt.

Current [choice_events.rows](../../../tools/decision-records/choice_events.py)
exposes `censored`, `status`, `gameExecutionStatus` and `trainingReady=false`;
it does not export a standalone choice outcome label. Parent
[export.dataset_rows](../../../tools/decision-records/export.py) does export
outcomeEligible/outcomeLabel, but those belong to that decision's actor and
eligibility. They cannot be copied to a parentless or differently chosen row.

**Initial input/action export does not require or emit a new outcome label.**
If a selected F5 objective later needs outcomes, specify the join against that
same game and actual chooser's participant; require normal execution, genuine
game outcome and eligible timing. Keep outcomes outside the feature projection.
WIN/LOSS/DRAW describes eventual game outcome, not action success/quality.
Setup timeout without GAME_STARTED supplies no eligible draw-count choice;
administrative forced draws, exceptions, aborted runs and post-outcome
completions supply no competitive outcome label. Normal genuine draws remain
distinct. F4 can separately score reliability/timeouts without converting them
into recorded in-game loss rewards.

Collector/source accounting can explain known omissions but cannot recover
unknown missing invocations. Report retained diagnostic rows, refused rows and
accepted rows under the named capability separately, with explicit denominators.
Do not call them all opportunities, use hash-four admission as inverse propensity
weighting, or double count a full and filtered trace of the same run. F4 owns
game-level dataset partitioning and held-out design.

## Compatibility and publication

| Input / consumer situation | Required result |
| --- | --- |
| Existing supported diagnostic stream (absent context or V1–V29) | Keep existing validation, exported bytes/fields and trainingReady=false. A separate future scoped reader reports unsupported capability; it does not upgrade the stream. |
| V29 generic range matching a draw-looking title/card | Retain diagnostics; refuse family capability/semantics. No inference from card name, prompt text or later events. |
| Unknown future wire schema/profile or added undeclared fields | Preserve current strict reader refusal. Do not silently drop an unknown component or reinterpret it as V29. |
| Future declared tuple but missing hand-limit or native request/binding proof | Refuse the family example with explicit reasons. Never borrow another row/view/manifest. |
| Future complete certified tuple | Only the separately implemented scoped reader can produce a derived family artifact after all gates pass. Legacy raw/general exports keep their original meaning; no global readiness flag is repurposed. |
| Structurally inconsistent identity/request/terminal | Fail original stream validation/publication using existing transactional export behavior. Do not publish a partly repaired dataset. |

Any future derived artifact must declare its schema/capability tuple, source
hashes/revision, retained/refused counts and reason denominators. Preserve
existing diagnostic exports and event order. Typed request/projection additions
require an explicit producer/consumer migration plan; no unversioned V29 patch
or silent readiness promotion is authorized by this design.

## Acceptance specifications

Positive cases are **conditional future specifications**, not currently eligible
records or proof of an implemented/certified runtime population.

| Case | Expected result |
| --- | --- |
| All certified tuple/input/semantic/lifetime gates pass; return 0 in 0..3 | Valid observed value-level example. Zero is not confirmation rejection. No optimality/actual-draw label inferred. |
| Same case with null decisionId/actionId | May pass own lifecycle; no fabricated parent. |
| Same allowed inputs but new hidden library order/identities | Same projection and semantic support decision. Diagnostics/outcomes may differ; those are not input features. |
| Native wrapped/linked/repeated draw callback with a valid current request witness | May pass this one-request contract; no whole-effect/history or actual-draw guarantee. Replacements alone do not reject it. |
| Current V29 otherwise resembling the positive case | Refused: missing family capability/hand-limit/witness and unproved semantics. Current exports remain byte-compatible. |
| Valid diagnostic native return 4 in range 0..3 | Diagnostic record retained; INVALID_RETURN for this family. No clamping into 3. |
| Range 0..3 from counters/vote or a copied/planning operation | Wrong semantics/entry, even with COMPLETED terminal and a normal winning game. |
| LIMITED(-2) versus UNLIMITED with stale stored maximum -2 | Distinct permitted states; missing limit is neither. Do not infer legality/action bound from the hand limit. |
| Completed choice before later game timeout | CENSORED_LIFETIME under initial contract; no forced-draw reward. Diagnostics survive. |
| ERROR, missing terminal, post-outcome completion or setup choice | Refused lifecycle; no invented successful selection or pregame reordering. |
| Duplicate run/choice, mismatched game/chooser, contradictory request | Existing stream/identity validation fails; no cross-game repair. |
| A prior unrelated definitive failed execution in a normal game | Do not reject solely for that event; validate this choice's actual scope/links. |
| No implemented/certified native request capability / all rows refused | Report zero accepted and reason counts honestly. This is not successful family certification or a learning benchmark. |

F2-E4-T3's future unit tests must exercise real validator/export units for these
cases, compatibility bytes and transactional failure. Producer-seam tests belong
with F2-E1-T3/F2-E3-T2. Do not implement a fake semantic certificate solely to
make a positive fixture pass. Semantic proof tests remain with F2-E2-T2's
resolved design and implementation owners.

## Completion review and remaining owners

Design acceptance is met for version/capability gates, refusal reasons,
compatibility, standalone lifecycle and the separation of teacher/action/outcome
eligibility. Source checks use the current standalone/export validators and
their existing parentless, pregame, timeout/error and out-of-range regressions.
Documentation checks cover links/IDs/whitespace. No runtime tests need rerunning
for this prose change, and no new game or benchmark is claimed.

Review fixed three possible misinterpretations: current diagnostic validity is
not family readiness; a parentless chooser cannot inherit a parent's winner;
and a rejected example does not require deleting its diagnostic record.
The revised F2-E2-T2 request-only design is complete; the earlier restricted
predicate was explicitly retired, not proved. Subsequent F2-E3-T2 V30 request
support and F2-E1-T3 V31 hand-limit capture/reader are complete (scoped).
**F2-E4-T3** is now Complete (scoped), including actual capability/provenance
validation and the derived ledger. The design alone did not certify it. Outcome export is conditional future work after an objective needs
it, not a new implementation requirement of this design batch. F2 stays In
progress and all current exports stay trainingReady=false.
