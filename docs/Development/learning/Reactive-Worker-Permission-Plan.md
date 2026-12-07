# F3-E3-T4-ST6: primitive permission cutoff prerequisite

**Selected / In progress; engine and capture/sink increments delivered.**
This is ST6's first increment under the
[candidate/worker plan](Reactive-Candidate-Worker-Implementation-Plan.md), after
[completed procedure-only ST5](Reactive-Worker-Artifact-Review.md). Do not enable
worker identity/check probes before this prerequisite is delivered and reviewed.
No new model input, wire field, native rule, cancellation or deadline is selected.

## Source recheck and problem

At `27bb023cee0`, Game.setRecordAiDecisions and markAsSimulationCopy only change
flags. Game.closeEventObservations invokes existing close callbacks, and the trace
collector retires original AI captures on observed controller changes. Player's
addController/removeController/clearController can suppress the event, and
dangerouslySetController changes the base controller without that event. A sink
cannot consult those engine objects without violating detached worker ownership.
Checking only at coordinator drain is too late to authorize an optional getter.

The current procedure-only sink reads no engine identity graph, so ST5's evidence
remains valid. Scalar activation requires a primitive invalidation channel. An
old frame must not revive when recording is disabled then enabled, or control
changes then returns. Use object identity for epochs, not another counter or ID.

## Engine-owned read-only token

Introduce a small final engine type, provisionally ObservationPermission. Its
worker-visible instance contains only a volatile boolean and isOpen(); no Game,
Player, callback, parent, supplier, mutable reopen method or outward owner link.
A separate nested/static owner can create the token and invalidate it once; the
owner is never passed to a worker. Closed is permanent for that token. A closed
singleton can represent a currently unavailable permission without allocation.

Game owns a lazily issued recording-epoch owner. Its getter returns the read-only
token; issuance checks private scalar flags under the existing observation
lifecycle lock, with no engine getter/callback under that lock. Record/copy flags
must be visible across threads. Invalidate the current token before disabling
recording, marking a copy, or closing observations. Re-enabling recording may
issue a fresh token for future captures, without reviving an old token or resetting
admission, work, decision IDs or game state. Repeated enable while already enabled
keeps its token. Observation close/copy cannot reopen capture merely by enabling.
Keep existing observer callbacks outside the lifecycle lock and preserve their
order; do not turn a recording toggle into game/observer shutdown.

Player owns a separate lazily issued control-epoch owner under a private lock.
Invalidate before actual base-controller replacement or controller-map mutation,
including event=false paths; refresh issuance after the mutation. No native view
update/event/callback runs under that lock. Keep base-controller assignment,
map operations, view updates and event emissions in their existing order. Empty
clear, absent removal and same-reference base assignment should keep the token.
A real map mutation may conservatively invalidate even if a shadowed controller
entry does not change the effective controller; this denies observation rather
than changing native control. Document/test this conservative boundary. The
existing collector retirement policy is unchanged.

Tokens allocate only when capture asks for them; ordinary off/unconfigured play
creates no owner/state merely through these setters. Copies construct independent
Game/Player objects/owners; invalidating a copy must never close the original's
token. Recheck actual GameCopier construction before implementation.

## Capture and detached sink integration

Acquire the two read-only tokens as fixed authority context when a supported
AiPriorityCapture is created, before optional entry/candidate work. This is core
bounded lifetime metadata, not an observation feature or a second admission.
Sampled questions still need lifetime authority for their fixed parent tags.
Keep the existing single State/ticket and 512/share allowance; no budget reset.
An authority race during existing capture creation may consume that original
one ticket, but cannot publish or perform optional work after its token closes.

AiPriorityCapture.open checks the tokens as well as its existing exact owner/
brain/game/recording guards. Old tokens remain in the frame, so disable/re-enable
or change/restore cannot resurrect it. Closing one frame never closes a shared
Game/Player token: those belong to their engine owners.

A worker bank receives only those read-only primitive tokens plus its existing
precharged fixed storage. It retains no Game/Player/capture/owner/provider. Check
local close and both tokens before each optional identity getter and before
commit; a read already in flight may finish privately, then must be discarded.
Native computation still runs once when observation refuses itself. No worker
reacquires a fresh token or accesses coordinator State/work.

Also make optional interruption monotonic within the scalar bank: once an optional
read observes worker interruption, it stops scalar capture even if native code
later clears the flag. Fixed native terminal flags remain distinct from optional
read admission. Close scalar reads at an observed failed get boundary before its
existing native cancellation/join/stop sequence, while allowing precharged native
terminal flags to describe the original cleanup until helper completion. This
adds only an observation flag, no native wait/check/interrupt/cancel/stop. The
whole bank still closes/drains once at the existing helper completion boundary.

Keep closure/interruption/cap/failure prefix missingness explicit; no new legal
mask, native cause guess or complete-zero claim follows from denial. Already
committed rows are immutable; no late health/event/alias reaches a closed frame.
Procedure-only activation continues to reserve zero scalar slots through this
prerequisite. ST6's later assessment activation is a separate reviewed increment.

## Separate implementation/review commits and meaningful acceptance

1. Engine token issuance/invalidation and actual Game/Player lifecycle units:
   lazy closed/open/no-op behavior, disable/re-enable, copy versus original,
   observer close, base replacement and event-suppressed map changes/restoration.
   Prove the read-only token's retained graph contains no engine/owner link and
   no stale token reopens; native events/views/controller results stay unchanged.
2. Reactive capture/sink integration and actual module/native lifetime cases:
   old-frame publication refusal across toggle/restore, game/copy/control/close
   during a blocked ID getter, no next getter/commit/late health after revocation,
   same-ticket/work accounting, no native callback replay, immutable prior rows,
   worker interruption and failed-get scalar cutoff versus native terminal facts.
   Walk the actual retained sink graph with its tokens. Keep scalar source probes
   disabled; bank(true) is only a controlled module test until the later increment.
3. Source and artifact gap review before closing the prerequisite and enabling
   any real worker scalar probes. Repair current/prior-scope defects first and
   keep F3-E3-T5's full branch/resource manifest separate.

F1's shared observation lifecycle is a reuse link; this bounded prerequisite is
owned by ST6's reactive scalar authority. Broader family readiness, legacy input
contracts, planning-child lineage and native worker death/mutation retain their
existing F2/F1/T6/F4 owners. No live database, learner or campaign is introduced.

The first engine-token increment is delivered with
[302 Java cases](../assessments/F3-E3-T4/worker-permission-engine-validation.json),
including eight actual lifecycle cases. Lazy recording/control owners issue
read-only primitive tokens; real transitions revoke before mutation, noops keep
the token, copies remain independent and close callbacks stay outside the lock.
The [capture/sink increment](../assessments/F3-E3-T4/worker-permission-integration-validation.json)
adds fixed original tokens to captures and detached sinks, monotonic scalar
interruption, failed-get scalar cutoff and late-failure refusal. Its 314 Java
cases include twelve actual lifecycle/integration cases; 530 Python cases pass.
Review found and repaired a late optional failure after scalar cutoff: the new
case fails on the prior catch and passes when failure admission checks scalar
readability. Old epochs cannot publish after restoration, fresh questions retain
the next original admission ordinal, and native callback/results/terminal facts
remain unchanged. Production still reserves zero scalar slots.

Select the clean-source actual artifact/order/compatibility gate next. The
prerequisite remains In progress until that review; worker scalar source
activation stays disabled and remains a later separate increment.
