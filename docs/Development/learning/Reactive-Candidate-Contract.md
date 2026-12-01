# F3-E3-T1-ST2: reactive candidates, planning and fallback evidence

**Complete (scoped), design only.** Source baseline `204b6bb7138`;
[receipt](../assessments/F3-E3-T1/candidate-sources.json). Depends on
[ingress/pass semantics](Reactive-Ingress-Pass-Contract.md) and the repaired
[evaluation-worker inventory](Reactive-Boundary-Inventory.md#st6-inventory-repair-threaded-heuristic-evaluation-and-inner-failures).
ST3 owns exact parent/consumer/lifetime/work placement. No new recorder or
candidate capture is implemented here.

## Capture what the native policy actually observes

Reactive choices have no supplied exhaustive legal action list. Select diagnostic
coverage OBSERVED_REACTIVE_POLICY_WORK_V1: bounded facts at existing source
points, not another scan of cards, legal-action enumeration or a training mask.
A missing candidate row is not rejection; repeated evaluation of one ability is
not a new distinct legal action. The whole returned list remains the operation's
native output, independent of shortlist/assessment completeness.

| Native source point | Honest evidence | Excluded inference |
| --- | --- | --- |
| Wait before candidates | WAIT_FOR_MAIN return cause and no candidate-work witness yet. | Zero legal actions or successful search. |
| Available-card dedupe and prefilters | Actual reached/filter branch; represented scalar identity if admitted. | All original cards, hidden/deck-plan knowledge as features, exact unobserved dedupe multiplicity or rules illegality. |
| Own-stack combo/direct response | Actual shortcut selected and native final result. | Candidate exhausted or chosen by rollouts. |
| mustRespond/copy-veto | Actual policy hint/veto branch, separate from legal passing. | A rules-mandated response or complete copy domain. |
| Counter/ETB early return | Observed native selected response and branch. | Candidate chosen by later generic search. |
| Original/alternative-cost evaluation | Actual worker assessment in native order, received opinion and known check outcomes. | One source card equals one action, every alternate cost was tried, or a compound opinion is rules legality. |
| Discovery extras | Native discovered/guarded inclusion and observed checks, before later filtering/diversification. | An omitted extra was illegal, or discovery is exhaustive. |
| Combat/window filters | Actual heuristic exclusion and source window. | Unsupported timing/strategic rejection means a rules prohibition. |
| Shown search list | Actual bounded offered-to-search prefix, preserving observed scope/order. | All legal options, every candidate evaluated, or unchanged targets at final return. |
| Search result | Current result, hold flag, actual replacement/target apply/recheck/fallback branch. | Configured MC ran; stale lastFlatMcResult belongs here; selected plan executed. |
| Native return | NULL_LIST or exact bounded returned member sequence. | Singleton simplification of a multi-action list, actual execution/payment/resolution or optimal action. |

## Identity, checks and masking

Use the actual native ability instance while associating current observations;
freeze only detached ability/source integer IDs and fixed enums initially. No
card name, description, pay-cost string, target text, hidden property or toString
is needed for this diagnostic scope. Alternative-cost abilities remain separate
observed instances even with the same host. Never reconstruct their identity by
cost/description string equality; the native policy can keep its existing dedupe
comparison unchanged without making that comparison a recording join.

An assessment ordinal is local to the current parent and source point, not the
number of unique options. Repeated identities retain separate assessment rows.
Optional source binding failure omits identity with explicit missingness rather
than fabricating another card/ability. The initial worker snapshot is scalar-only;
it cannot reuse main-phase action descriptions to gain a new worker-visible view.
No IDs, order, opinion, source labels or later snapshots are model features.

Separate three dimensions per represented assessment: native opinion (its fixed
AiPlayDecision name when actually computed), observed check facts, and policy
stage/reason. Check states are PASS, FAIL, NOT_REACHED or UNKNOWN, each scoped to
one actual check point. Preserve short-circuiting: canPlay success does not prove
canTargetSpellAbility or canPayCost ran; a failed guarded-policy test is not
legality. Existing compound opinions such as CantPlayAi, MissingPhaseRestrictions
or NeedsToPlayCriteriaNotMet remain their native labels, not normalized legal
verdicts. canPayCost is affordability at its working target state, not paid cost.
No extra canPlay/canTarget/cost/guard call is allowed to fill a diagnostic field.

## Working state and mutation

The source audit shows activating-player changes, alternate faces/host changes,
last-state setup/clear, target reset/addition, X/payment planning and counter-extra
cleanup. Capture pre-operation entry before these changes; mark all assessment/
search snapshots PLANNING_WORKING_STATE. Returned targets are a later plan,
not preselection input or committed stack targets. Preserve existing cleanup,
including paths where native failure does not clean everything; observation is
not permission to repair native state or repeat a selector.

Counter extras aim at the actual top ability before affordability because cost
can depend on the target. Respect guarded/never exceptions and discovery gates.
A discovered choice must survive actual target application and guard recheck;
an approved choice may be rechecked and replaced with another approved play.
Record actual attempted/refused/applied source points, not a final card-ID match
that pretends the originally favored plan survived. Internal MC rollouts stay
planning/copy work and never acquire engine-priority ingress witnesses.

## Evaluation worker: detached prefix, not a root recorder

The existing main-phase worker carries AiDecisionRecorder through
legacy evaluationDecision. Do not expand that root propagation to the first
reactive family. Select a primitive/detached, bounded worker sink created by the
engine thread, containing only reserved work units, fixed slots, primitive flags
and detached scalar rows. No Game/Player/SpellAbility, root recorder, observer,
collector, callback or supplier is retained by that sink. The native task itself
retains its existing objects; this is not a claim to eliminate native roots.

Reserve the worker prefix allowance from the one parent admission/work permit
before scheduling. Worker emits no Game events, JSON or graph snapshots. It
writes only precharged scalar observations, tests the close flag before optional
reads, and commits a row only if still open. Do not hold a sink lock across
engine getters or native computation. Closing rejects new reads/commits; an
already in-flight read can finish privately and must be discarded after close.
This does not claim to stop or undo native worker mutations.

At the existing Future.get return or native catch/cancel/join/stop path, the
engine thread closes/drains a bounded detached prefix once. No added get/join/
wait/interrupt/stop, native exception unwrapping, alternate-cost expansion or
approval recomputation. Record native worker-caught Expired, get outcome,
cancel requested, join interruption, alive-at-existing-check and native stop
attempt/unsupported only where those facts were actually computed. Normal get
with partial approvals is distinct from normal complete evaluation; captured
prefix exhaustion cannot certify all native candidates were processed.

A related ownership gap is explicit: worker child callbacks cannot borrow a
main-thread reactive root or be labeled RULES_STATE just because no legacy
evaluationDecision exists. For this first diagnostic scope, select a scoped
**primitive planning-suppression marker** on the reactive evaluation worker,
cleared/restored in its finally. It is classification only, not a ThreadLocal
request lookup, Game root or parent ID authority. Child callback invocation and
native behavior remain once; capture is accounted unsupported with no input
projection/new child parent. Do not suppress legacy main-phase worker recording
or ordinary actual execution/resolution children. ST3 specifies this integration
and its source accounting. Broader reactive worker child lineage is a separately
owned follow-up, not falsely complete coverage in this delivery.

## Final cause and intermediate outcomes

The outer native status and inner evaluation/search outcomes are independent.
An inner worker timeout can return partial approvals that become a play, or an
empty helper result that becomes outer NULL_LIST/COMPLETED. Never rewrite that
as outer AI_TIMEOUT unless its actual Expired catch ran. A timed get failure
ignores partial approvals under current native code; recorder cannot substitute
them back into the returned choice.

Refine ST1's cause enum with **OWN_STACK_VETO, EVALUATION_TIMEOUT,
EVALUATION_INTERRUPTED and EVALUATION_ERROR**. This is an owned current-design
refinement, not a new runtime behavior. Causes describe the actual final null-
return branch in this precedence:

1. Existing outer Expired return → AI_TIMEOUT.
2. Final own-stack copy veto → OWN_STACK_VETO, retaining prior search/evaluation
   evidence separately even if that earlier search held.
3. Actual immediate wait / own-stack-no-response → WAIT_FOR_MAIN /
   OWN_STACK_NO_RESPONSE.
4. A null result specifically reached through native inner get interruption,
   execution error or timeout/worker expiry → its EVALUATION_* cause when that
   relationship was actually observed.
5. Current actual search hold leading to null → SEARCH_HOLD.
6. Actual search/config failure fallback with no play → FALLBACK_NO_PLAY.
7. Audited exhausted approved/discovered pool with no other cause →
   NO_APPROVED_CANDIDATES.
8. Otherwise UNKNOWN. Missing capture cannot fill one of the above by guessing.

These rules do not flatten a successful play into a pass because an earlier
attempt failed. Every root retains the original native list tag; nonnull results
have no final pass cause, while intermediate inner errors/holds can still be
reported. Null return is an engine pass fact, not all-opponents-pass or reward.

## Acceptance and review

Future tests must drive actual native source points: early shortcuts versus
ordinary shortlist; mustRespond and copy veto; alternate-cost counter with
target-dependent affordability; short-circuit checks; discovery/diversification
and combat filters; current hold versus stale last search; target reapply/recheck
fallback and final-veto precedence. Verify actual native return identity, exact
RNG/check counts from the tested path and no observation-driven replay/repair.

Worker tests must exercise real FutureTask scheduling/result paths with
controllable latches: normal, partial expiry, get timeout/interruption/error,
late worker past close and observation failure. Assert bounded prefix/work,
no worker publication/root retention, finally marker cleanup, old main-phase
behavior and unsupported reactive planning-child capture. Tests must not assert
thread death from cancel=true or manufacture policy outcomes by mocking the
recorder. Freeze/source/consumer behavior is the unit under test.

Review repaired ST6 before this item and resolved final-veto/inner-timeout cause
ambiguity here; ST1 is reconciled with the refined enum. Scalar-only worker
observations and explicit unsupported planning children avoid silently granting
new information/root lifetimes. Source/hash/link/ID/whitespace checked; no runtime
tests/games or engine defect/correction claimed. ST3 remains required for exact
wire/action/lifecycle/work/consumer acceptance and implementation decomposition.
