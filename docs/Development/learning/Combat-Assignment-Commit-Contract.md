# F3-E2-T1-ST2: staged assignments, attempt lifetime and commitment

**Complete (scoped), design only.** Source baseline `46f2ec89f40`;
[receipt](../assessments/F3-E2-T1/assignment-sources.json).
Depends on [origin/actor/source-free design](Combat-Origin-Actor-Contract.md) and
the corrected [parallel-worker inventory](Combat-Boundary-Inventory.md#st5-inventory-repair-parallel-deadlinefence-path).
No source hook, observer method, event schema, tracker or budget change is
implemented here. Final wire/budget/story consolidation is assigned to ST4.

## Keep two lifetimes distinct

A declaration choice is one actual controller invocation. Its STARTED/native
terminal describe that call and the received/resulting assignment. A logical
engine attempt can continue through cost questions, repairs and the final engine
declaration after the native callback returns. Engine retry creates another
request/choice; it does not reopen the completed callback or overwrite its result.

| Actual stage | What can be recorded | What it does not prove |
| --- | --- | --- |
| Before controller operation | Received origin/chooser/subject, independently frozen entry/view and current assignment, under admitted bounded capture. | Offered exhaustive assignments or a future committed attack/block. |
| Heuristic/banding | Assignment after the actual native heuristic and any actual banding reinforcement; skipped/unobserved stages stay explicit. | Independent per-creature decisions or legal-action enumeration. |
| Search replacement | Actual search result/reason and whether the mapping was replaced, followed by observed assignment when admitted. | Search occurred merely because a mode/header was enabled, or an optimal action. |
| Native expiry/repair | Actual caught expiry, required-block completion, feasibility removal, illegal-map repair and fallback/retry stages. Capture native computed outcomes without rerunning checks. | Timely completion of parallel workers or actual payment from canPayCost. |
| Native terminal | COMPLETED means the callback returned, with an independently covered post-controller assignment and observed stage facts. ERROR means a native exception escaped unchanged. | No timeout inside the callback, final engine validity/payment or committed declaration. |
| Engine continuation | Actual attack/block cost-procedure outcomes, removals and retries at their existing engine points; related exert/enlist batches if separately supported. | Every cost subchoice, individual mana payment, or a still-open controller parent. |
| Existing declared event | Freeze the actual GameEventAttackersDeclared / GameEventBlockersDeclared at emission, with an explicit matching attempt witness. | Equality with the earlier proposal or inference that identical card IDs identify its cause. |
| Attempt close | Observed commit, retry, cancellation or exception closes the logical observation window and releases references. Cutoff can leave outcome unknown. | A second terminal for the controller choice or a late repaired input snapshot. |

Source callbacks remain once per native engine invocation. Outer/controller and
engine retries are actual separate calls/stages; observation cannot rerun a
selector or legality query. Empty captured assignment is a real result; unavailable
capture is not an empty mapping. Stage facts and post-choice engine facts remain
diagnostics outside model input. Prospective combat training gates stay separate.

## Native timeout and parallel-worker evidence

Preserve all begin/arm/disarm/end, interrupt and native fallback locations. Attack
workers can catch expiry and return zero; timed invokeAll currently discards its
future results. An outer normal return or no caught outer expiry cannot prove
worker completion. Record outer expiry, worker expiry/cancellation, interrupted
wait and unknown completion as distinct facts, only from their real source points.

If the supported capture claims worker completion, native code must expose bounded
primitive outcome evidence: existing timed-join results/cancellation and explicit
caught-worker expiry. No new waits, Future.get retries, policy reevaluation,
RNG calls or changed deadlines. At a cancelled/interrupted cutoff, unknown late
results remain unknown, never zero failures. Native integer return zero is not
an outcome tag. Details and count scopes must be specified by ST4 before code.

Freeze worker evidence after the existing Combat closed fence/join on the engine
thread. Never emit/capture from inside worker Combat mutation locks, propagate
root/Game/observer frames into tasks, or assume shutdownNow stops every worker.
Any optional worker counters contain primitive bounded state only, close before
snapshot and reject late observer updates. No change to native combatClosed or
its synchronized late-mutation protection is permitted.

## Select explicit emission context, keep UI events free of live requests

The request instance created by PhaseHandler is the same synchronous witness
through its actual callback and later attempt. Match by object identity, not
record structural equality, card mapping equality or the latest choice. Engine
loops retain their own current request locally and replace/close it on retry.
No new engine/AI global ID allocator or persistent registry is needed.

Select a narrowly typed **transient emission-context extension** to the existing
EventEmissionObserver boundary, rather than storing the live request on existing
GameEvent records. Those declaration records deliberately carry PlayerView /
CardView data; adding a Combat/Player request to an asynchronously delivered
EventBus payload would retain live engine state and increase coupling.

The proposed extension has two distinct paths:

1. An overload of Game.fireEvent receives the existing event plus a typed
   engine-owned observation context. Observer capture can receive that context
   synchronously; default behavior delegates to the existing capture(event) once.
   EventBus receives the original event once, without the context retained in it.
2. Actual engine continuation/close points can notify a typed context-only
   observation hook. Its default observer method does nothing; it never calls an
   old observer with a null/fake Event and never posts a new rules/UI event.

The later [shared context contract](Engine-Observation-Context-Contract.md)
consolidates both paths under EngineObservationContext / captureObservation /
Game.observeEngine; F1-E4-T5 is the primary shared seam owner. Combat-specific
variants retain this family's meanings.

Both paths reuse existing observer-failure isolation/close semantics. Context
records contain the request and native stage/outcome values, not an arbitrary
parameter map, AI class, serialized ID authority or policy command. Native code
never reads an observation result to choose a play, pay costs or repair combat.
No forge-game dependency on AI, ambient ThreadLocal context or EventBus protocol
change is introduced. Existing engine events remain in exactly their original
positions/order; new observation records do not replace/reorder them.

## Bounded original-owner frame and immutable links

Each original native controller owns at most one pending declaration frame in the
initial nonreentrant scope. It binds the exact received request to the actual
published choice ID and detached observations. Prepare/rollback/publication and
collector receipt are distinct; a failed publication cannot leave a supposedly
resolved association. Unsupported nested declaration requests preserve native
behavior but cannot overwrite an active frame and become the guessed parent.

A frame can outlive the native callback only until that engine attempt commits,
retries, closes or is authoritatively retired. Observer/collector close and
controller replacement retire it without new engine getters or late publication.
No frame survives into another game. Plain Camouflage/forced/no-callback paths
cannot match an unrelated pending native choice; unresolved source stays unknown.

Collector identity resolution must occur before its own monitor, following the
existing action-tracker lock direction. No collector→tracker reverse edge,
worker→collector lock edge or event capture under Combat mutation locks. Published
payloads contain detached values; the live request/Combat never enters retained
JSON, AiChoiceEvent data or asynchronous EventBus data.

Use typed diagnostic declaration-choice associations for later stages/engine
facts. Preserve parentChoiceId's existing live-parent meaning: a cost child after
controller completion cannot pretend that completed choice is still its parent.
A true nested live child may retain its real parent. Legacy V1 children acquire
no unversioned association key; only explicitly migrated/supported child families
can add the new relation. ST4 finalizes exact V2 record/row/manifest fields.

## Bounded capture and honest completeness

One admitted question owns its optional input/stage-work permit; stage snapshots
are not new choices/admission attempts. Use the original player's existing fixed
allowance with explicit work charges and bounded graph/stage prefixes; do not
increase the budget. Sampled/unsupported/closed questions do no new graph traversal.
Native outcomes/received scalars can remain diagnostic without fabricating graphs.
More coverage can reduce later input availability under the shared allowance;
measure/report that scope without claiming deadline-neutrality or launching an
unrelated optimization campaign.

Stage/graph completeness and native callback outcome are independent. Required
partial/unavailable facts have declared reasons; no default empty/zero mapping,
all-legal claim or inference of paid costs from board/mana deltas. Do not recompute
rule constraints or continue traversal after its permit closes. Earlier permitted
input stays frozen; post-cost snapshots cannot repair it.

Native callback accounting remains native callback accounting. Engine-stage and
attempt-close references are overlapping facts, not additional policy decisions.
Missing attempt/commit evidence stays unavailable/unknown with its own coverage;
source-wide opportunities are not inferred. Structural duplicate/cross-game or
contradictory links are stream errors; absent unsupported evidence is not repaired
into a complete example. Initial generic trainingReady remains false.

## Acceptance, review and remaining work

Future actual-module tests must cover heuristic/search replacement, native expiry
and required repair, parallel cancellation/interruption/zero-result ambiguity,
late workers, costs/failed payers, retries, same-valued distinct request objects,
source/collector failure, control replacement, close at each stage and retirement.
Verify original callbacks/results/exceptions, event subsequence, source scopes,
legacy/full-filtered data and bounded references. No worker waits/locks or policy
calls may be added for observation. No documentation-only runtime test is added.

Reviewed actual request/engine event classes and found their view-only payloads
must be preserved. This resolves a coupling risk in a direct live-request-on-event
proposal before implementation. The parallel inventory omission was repaired in
ST5 first. No remaining ST2 staging/lifetime design defect was established.
**ST3** still owns ordering/insertion/damage results. New **ST4** owns the combined
exact V2 wire, capture/worker evidence bounds, migration and reviewable
implementation stories; no code starts from unspecified fields or counters.
