# F3-E3-T4-ST3: remaining candidate and worker implementation design

**Complete (scoped), design only.** Rechecked producer `0444717738c`, whose native
source also underlies the completed coordinator artifact gate. This decomposes
the remaining [T4 candidate contract](Reactive-Candidate-Contract.md) against the
[existing V2 wire/lifetime/work contract](Reactive-Lifecycle-Wire-Contract.md).
No additional schema, legal mask, model view or worker-policy change is selected.

## Native source points and precise meanings

| Point / current source | Selected evidence and excluded inference |
| --- | --- |
| PRE_FILTER in getSpellAbilityToPlay | A reached native exclusion (land, compound policy filter or skipped list), after its predicate; no predicate replay or rejected-as-illegal label. Presence means an exclusion was observed at that scope; absent rows say nothing about unobserved abilities. No unavailable reason is encoded as an opinion. |
| HEURISTIC in chooseCounterSpell and chooseSpellAbilitiesToPlayFromList | Each actual original/alternative-cost direct counter or worker assessment; fixed native AiPlayDecision only when actually computed. Skips before an opinion keep opinion null. Repeated instances retain separate rows; no cost/description-based identity merge. |
| COUNTER_EXTRA in chooseReactively | Current counter-extra check attempt, preserving existing canPlay && canTargetSpellAbility short circuit, then target setup before affordability. Record each actual PASS/FAIL and NOT_REACHED tail at this attempt; exceptions leave the interrupted check UNKNOWN, without changing existing cleanup/catch. |
| SEARCH_OFFERED in refineWithFlatMonteCarlo | Only the actual approved-then-extras arguments that reach the picker after guard/config/singleton exits. A bounded traversal, not a whole-list copy, reports offered order and stops without scanning the rest. It does not claim all candidates were rolled out. |
| FINAL_RECHECK in revalidateSearchTarget | Actual main-thread stable heuristic result, at its existing return point. The stable operation can ask up to four times; do not collapse its repeated internal checks into invented canPlay/canPay facts. Initial aggregate check fields remain UNKNOWN. Record its actual final native opinion if carried explicitly from that computation; never translate the existing boolean into a guessed enum. |

Identity is two detached integers from the actual ability and its host, or both
null on missing binding. Capture it at the assessment entry before optional
recording spans face/host changes. Do not retain the ability/host or revisit it
later to repair the row. IDs/opinions/order/checks remain diagnostic planning
facts; they do not bind a committed target or grant model permission.

canPlayAndPayFor has distinct spell and nonspell paths. Spell.canPlayFromHost is
not the same as a direct sa.canPlay result; keep canPlay UNKNOWN there. Only the
existing nonspell sa.canPlay boolean may fill that check. canPlaySa is a compound
native opinion, not a rules legality boolean. The existing late canPayCost
boolean in canPlayAndPayForFace may fill canPay if the explicit assessment token
is threaded to it; absent token/check remains UNKNOWN or NOT_REACHED where the
entire explicit point was bypassed. canTarget stays UNKNOWN in this generic
helper; the counter-extra point has its own direct target check. A forced deck
ruling PLAY does not manufacture successful underlying checks.

## Bounded storage, source order and partial wiring

Keep one parent-wide 64-row candidate prefix and consecutive represented
ordinals, including drained worker rows. Native coordinator ordering is preserved:
rows before a helper, that helper's bounded worker prefix at its return boundary,
then subsequent coordinator rows. There is no timestamp sort, dedupe, global
candidate history or latest-parent lookup. Nested/unowned calls keep null-context
wrappers; root Invocation parameters stay on the coordinator.

Charge coordinator container/scalar/identity reads and bounded iterator probes
before optional work, using the existing 512/shared permit. A represented row is
not proof of exhaustive candidate work. Stop before an optional read at the row,
question or game cap; a failed larger reservation does not consume smaller
remaining capacity or refund previously charged work. Sealed capture cannot
resume after failure/drain/retirement. Partial implementation reports PREFIX with
UNSUPPORTED (or UNAVAILABLE when nothing is captured), never COMPLETE across
unwired HEURISTIC/worker points. Only the reviewed full source scope can claim
complete observed coverage, still not legal-domain completeness.

## Detached worker bank and procedure receipt

Before scheduling at an existing helper, reserve slots from the same parent:
at most sixteen twelve-unit scalar slots across all helpers, at most 192 units.
Also reserve bounded bank/container/drain/receipt work; it is not free work hidden
inside a slot or a second allowance. Admit a smaller prefix when a larger bank
cannot fit; no worker-side State/budget access, refunds, ticket or reset. At most
eight procedure receipts are represented. Banks without a reservation perform
no optional worker identity/check reads. Sampling permits no optional traversal.

Only a detached sink crosses into the native task: fixed primitive storage,
reserved slot count, fixed enum/scalar flags and a close gate. It retains no
Game, Player, ability, root recorder/Invocation, State, observer, collector,
Throwable, callback or supplier. The existing task retains its native objects;
this design does not eliminate those existing roots. An explicit assessment
handle is detached and short lived; it cannot retain its native ability. Capture
optional identity only within a precharged open slot. Check close before optional
reads and before row commit; never hold its lock over an engine getter or native
computation. A getter already in flight at cutoff may finish privately, and its
row must be discarded. The game/root cutoff closes every registered bank without
waiting for a getter, worker or tracker lock.

A worker recording RuntimeException, including an optional Expired, sets a fixed
failure flag and stops optional recording; it does not become a native empty
approval, worker expiry, or future failure. Retaining that Throwable would violate
the detached bank contract. The coordinator reports a fixed observation-health
exception when draining the failure flag while its source is still open; no
exception/card text is serialized. Closed/retired banks cannot update a later
parent. Keep native exceptions and legacy main-phase capture behavior intact.

Observe the actual native worker terminal path (RETURNED, caught EXPIRED or
THREW) with fixed flags; otherwise UNKNOWN. Copy actual Future.get outcome,
cancel request, join-interrupted flag, the existing isAlive result and reached
stop/unsupported branch without extra calls. Do not add get/join/wait/interrupt/
stop, change timeouts, unwrap native exceptions or infer death from cancellation.
Close/drain a helper bank once at its existing helper completion boundary, after
any existing catch/cancel/join/stop path. Drain only its reserved detached rows;
no native traversal occurs on drain. Freeze incomplete/late evidence honestly.
The original returned List object and native throwable behavior remain unchanged.

## Final-null causality

Use an explicit per-helper coordinator token to associate the existing get result
with its exact caller. Its detached worker sink is separate; no worker has a root
reference. Do not introduce ambient last-worker-error or attach an earlier failed
helper to a later unrelated null result.

A current helper's failed get yielding its native empty result can explain an
immediately derived null single-choice or an actually empty reactive shown/extras
pool when no other play supplies that return. Normal/partial approvals followed
by a later explicit search hold or target/recheck fallback retain those later
causes; the worker receipt remains intermediate evidence. A worker-caught expiry
that returns partial approvals does not automatically explain a later pass.
Unknown/unobserved relationships stay UNKNOWN, including missing token/bank
capture. No empty pool alone becomes NO_APPROVED_CANDIDATES until normal completed
exhaustion and the exact null-producing path are both observed. Preserve outer
AI_TIMEOUT, nonnull/error cause rules and final own-stack-veto precedence.

## Independently reviewed implementation increments

| Subtask | Deliverable / acceptance / evidence |
| --- | --- |
| F3-E3-T4-ST4 — coordinator candidate storage and points | Typed 64-row storage, charged identity/missingness, source order and audited coordinator points above. Keep worker scope explicitly unsupported. Actual module tests exercise exclusion/short-circuit counter checks, offered-prefix bounds, stable recheck semantics, native identity and no repeated checks/RNG; commit/review before worker work. |
| F3-E3-T4-ST5 — detached worker storage/lifetime and receipts | Precharged 16/192 slot bank, eight receipt cap, nonblocking close/drain, primitive failure flag and actual procedure points. Test real FutureTask/latches for normal/expiry/error/get timeout/interruption, late reads/commits, slot exhaustion, no retained roots/provider and health versus native failures. Preserve existing native joins/stops and main-phase behavior. Separate storage and wiring commits where useful. |
| F3-E3-T4-ST6 — remaining heuristic/worker assessments, causal integration and actual gate | Wire explicit detached assessment tokens through native alternate-cost/opinion/check paths; combine bounded rows in native order, actual get/worker outcomes and exact null relationships. Test actual repeated/alternative-cost identities, bypassed/short-circuit checks, partial approvals versus timed-get discard, nested scope and return/exception identity. Validate fresh clean-source full/filtered artifacts and old-reader refusal, review/repair and close T4 only to evidenced scope. |

After each increment, repair current/prior-scope defects before continuing. T5
retains final natural/controlled branch-witness and resource/retirement manifest;
T6 retains planning-child lineage. F2-E1-T5 model inputs and F4-E1-T5 continued
native mutation/termination remain separate. The next implementation selection
is ST4; this document alone does not certify any of these runtime increments.

ST4's first inactive storage increment is delivered with
[131 unique Java cases](../assessments/F3-E3-T4/candidate-storage-validation.json).
It preserves full 64-bit native IDs, paired missing identity, detached repeated
assessments, charged bounded offered traversal and separate selection-close
fencing. Native points/parent integration are its next independent increment;
no native candidate projection is activated by this storage delivery.

ST4's coordinator wiring increment is delivered with
[260 Java and 530 Python cases](../assessments/F3-E3-T4/candidate-wiring-validation.json).
Review repaired counter/recheck identity timing using detached, scoped, single-use
coordinator slots before native mutation. The slot adds no native object/root
reference or worker propagation. Its whole optional work is reserved first;
precharged scalar commit after later work refusal adds no allowance. Unfinished
slots cannot freeze as complete empty evidence. Generic exclusions retain
UNKNOWN checks because internal helper checks are not observed; only actual
explicit short-circuit tails justify NOT_REACHED. All candidate projections
remain partial across unwired workers. Clean-source actual smoke/export review
is the final ST4 increment before detached worker implementation.


## ST3 prior-design repair: direct counter source and staged worker activation

**Complete (scoped), follow-up design repair.** The
[source receipt](../assessments/F3-E3-T4/candidate-worker-design-repair.json) pins
`d703e18e426`. chooseCounterSpell itself expands original/alternative-cost
abilities, skips held Stifle work and obtains canPlayAndPayFor opinions on the
coordinator. It creates no evaluation worker. The earlier table's worker-only
HEURISTIC description omitted this source. ST6 must pass an explicit optional
Invocation to this actual caller, preserving a null-context wrapper, and bind
its coordinator identity slot before each native assessment. Record reached
fixed opinions (or null for native skips), scoped direct check facts and no
re-evaluation of Stifle/cost/restriction/sorting decisions. Counter selection
restriction ranking is native policy, not legality or a new model feature.

ST6's canPlayAndPayFor/Face check instrumentation must support both the direct
coordinator assessment and the detached worker assessment through explicit
root-free typed scalar state; never look up the current root on a worker.
Spell.canPlayFromHost and compound opinions still cannot manufacture a direct
canPlay result. Native prediction/unowned helper calls retain null observation
context; they cannot borrow the enclosing priority just because it is active.
Overall candidate scope stays partial across these missing HEURISTIC sources.

For ST5, propagate the coordinator context only through the actual before-land,
ETB, ordinary heuristic, reactive config-fallback and reactive approved-list
helper calls. Existing main-phase/unowned wrapper calls keep their legacy
recorder/native behavior. Extract only the detached bank before constructing the
FutureTask: the lambda must capture no new Invocation, pool, coordinator slot,
root/State/provider or Throwable. Direct counter work creates no procedure receipt.

Stage ST5 as (1) inactive reserved bank/pool plus actual module tests; (2) native
procedure-only activation and real FutureTask/latch tests; (3) clean-source paired
actual gate/review. Procedure-only activation reserves **zero scalar assessment
slots**, because those source probes are still unwired. It reserves its fixed
control/storage/receipt work and records only actual procedure/terminal flags.
The native body may begin a fully audited procedure scope, so a reached early
wait can truthfully have a complete empty procedure list. A native early return
before that scope begins stays unavailable, as for stages.

Fix bank reservation policy before code: at most eight banks/receipts; request
the remaining parent-wide scalar capacity only when ST6 enables assessment
capture, bounded by sixteen total and 192 slot units. Choose the largest prefix
that fits its fixed control charge plus twelve per slot. Reserve **32 control
units per bank**, covering bounded bank storage/guards, receipt scalar copies,
ordinal mapping and drain; all comes from the existing 512/shared allowance.
Failed larger atomic reservations do not consume/refund work; a lower prefix may
fit. Reserved unused slots are not recycled into another helper. In ST5 the
requested scalar count is zero; the sixteen-slot allowance remains untouched.
Partial source/cap/budget/closure makes the affected projection prefix/unavailable
without changing the native callback or its list. No new allowance or deadline
is introduced by this conservative initial allocation policy.

A procedure receipt exists only when the actual get outcome was observed; worker
start/scheduling failure before get cannot be invented as get ERROR. Observe
RETURNED/EXPIRED/THREW for the **whole native worker lambda**, including its
existing timeout and planning-marker cleanup. An assigned return expression
before finally is insufficient: a native cleanup failure still makes the future
fail. Preserve the original Throwable and cleanup order while recording fixed
terminal flags. A recording RuntimeException/optional expiry remains a separate
primitive failure flag, reported by the coordinator while open; it cannot turn
into native worker THREW or get ERROR. No Throwable is retained in the bank.

Review acceptance for ST5 includes actual partial/unseen worker outcome, get
return/error/interruption/timeout and existing cancel/join/alive/stop branches,
nonblocking game cutoff during a blocked optional getter, no late publication/
health, unused reservation without refund, repeated drain and legacy behavior.
Controlled native timeout/stop tests must not claim cancel killed the worker.
ST6 still owns exact helper-to-final-null relationships and raw assessments,
then T5 the final manifest. The repair adds no wire field, policy or model view.

ST5's inactive storage increment is delivered with
[278 Java cases, including eighteen worker-storage cases](../assessments/F3-E3-T4/worker-storage-validation.json).
The actual retained sink graph is root/provider/Throwable-free, close never waits
for a native getter, and real FutureTask/latch tests preserve their controlled
result despite optional RuntimeException/expiry and late cutoff. Precharged
32/12/16/192/8 bounds, no refund/new ticket, typed independent flags, immutable
pre-mutation long identity, wrong-owner/double-drain and failure-prefix behavior
are exercised. Native evaluator/parent activation is still absent. Next wire
procedure-only source scope and actual helper/get/cleanup paths with zero scalar
slots, then actual paired artifacts; ST6 assessment/check/causal wiring follows.

A required [prior-scope factory repair](../assessments/F3-E3-T4/factory-lifetime-repair.json)
was completed during ST5 wiring review: stage/candidate factory work must run
outside the recorder lifetime lock, bind only after a fresh lifecycle check,
and never reopen a refused scope or lose its original refusal reason. Two
native paused-factory cutoff tests fail before repair; 282 Java cases pass on
the base sources with the repair and no worker activation. Apply the same
pattern to ST5's new pool factory before its independently reviewed activation.

ST5's native procedure-only wiring is delivered with
[294 unique Java cases and 530 Python cases](../assessments/F3-E3-T4/worker-wiring-validation.json).
Actual native get/worker expiry/error/cleanup, timeout/cancel/join/alive/stop and
one/two interruption paths preserve native operations and original errors.
Normal wait has an audited empty procedure history; early pre-scope expiry is
unavailable. Only the detached Sink enters the task, with zero scalar slots.
The actual paused worker factory also follows the repaired nonblocking cutoff
and one-shot refusal pattern. Clean-source actual artifacts remain the final
ST5 increment.

ST6 has an additional **required first prerequisite** before enabling scalar
identity/check probes: deliver a root-free primitive permission invalidation
channel for recording-off/copy/authority transitions. Current Game flag setters
only change booleans; existing collector/game/controller retirement closes pools,
but a detached worker cannot independently consult Game/owner between getters.
Procedure-only sinks copy fixed native flags and read no identity graph, so this
does not block ST5's current scope. Recheck actual setter/collector/control paths
and define the engine-facing primitive signal before code; prove cutoff during
a blocked getter and disable/re-enable/copy/control cases without passing a root
or adding native cancellation. Assign the shared lifecycle repair to ST6's
first independently reviewed increment, linking prior F1/F3 owners if affected.
Do not activate scalar probes first and defer that prerequisite afterward.
