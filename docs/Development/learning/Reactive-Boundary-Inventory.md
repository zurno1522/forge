# F3-E1-T2-ST2: priority selection and response/pass inventory

Source baseline: `4dbaa47138e`. **Complete (scoped), source/design inventory.**
[Source receipt](../assessments/F3-E1-T2/reactive-sources.json) pins controller,
policy, engine, recorder, search and consumer paths. No new reactive parent,
pass event, candidate permission or runtime readiness is implemented here.

## What the engine actually asks

PhaseHandler.mainLoopStep asks the current priority player's controller after
state-based effects and a GameEventPlayerPriority, with a stashed game state.
The chooser is not necessarily the turn player. A null list ends this player's
inner action loop as a pass. A returned list is attempted element by element;
action success, target changes and rollback belong to later execution. Acting
resets priority through the engine's own/team rules and can lead to another
selection. A non-null empty list is not the null-pass branch. An AI loop-limit
exit, loss or game closure is not a deliberate policy pass to reconstruct.

The AI outer callback abandons prior pending selection, tries existing capture,
arms its timeout, calls the native implementation and publishes when a recorder
exists. Expiry returns null with AI_TIMEOUT only for the currently recorded
scope; ordinary exceptions publish ERROR there and rethrow. finally restores
the recorder/timeout state. Existing beginDecisionCapture only admits own MAIN1/
MAIN2 with an empty stack. Reactive windows currently have no whole-operation
parent record, even when standalone children or search facts exist.

## Branch manifest

| Native branch | Current result, mutations and bypasses | Required classification |
| --- | --- | --- |
| Wait for first main | waitsForMainPhase can return null before candidates on own upkeep/draw with Flat MC and an empty stack; forecast exception continues with a reduced candidate scope. Stack responses bypass this wait. | Intentional wait/guarded pass, not an exhaustive proof no legal action exists. |
| Full simulation pilot | Uses SpellAbilityPicker and returns its one ability/null without the usual heuristic/Flat-MC branch. | Separate policy authority and planning search; a generic pilot header does not prove a reactive rollout happened. |
| Before-land/land branches | Play-before-land ability can return early; available lands are filtered, chosen/possibly refined, and their returned ability list is preserved. | Existing main-phase pathways share the outer callback. Do not relabel them reactive merely by wrapping the method globally; preserve list cardinality. |
| Available cards/abilities | Clears caches/predicted combats/reservation memory; deduplicates cards; later filters land abilities, deck exclusions, held combo lines, combat waits, flash/timing choices and forecast-only behavior. | Native heuristic/evaluation scope with planning mutations, not a supplied exhaustive legal set or a permitted feature pool. |
| Own stack / combo shortcuts | Own top ability can produce Stifle, storm/Consultation/dredge responses before ordinary selection. With no directive/copy opportunity it returns null. | Distinct early response/pass paths; not captured by only instrumenting chooseReactively. No hidden combo/script knowledge becomes a model feature. |
| mustRespond hint | AIRespondsToOwnAbility / evoke-trigger policy sets a local hint and disables ordinary MC choice modes; copy handling and own-stack vetoes remain. | Policy directive, not proof the engine legally forbids passing or that the complete response set was enumerated. |
| Counter / ETB counter | With a stack, heuristic counter can return immediately when reactive MC is unavailable; an ETB counter can return separately. | Heuristic response before reactive search; preserves targeting/cost decisions and later execution. |
| Other combo/direct lines | Donation, loop/assembly and known winning-line helpers may return before the generic MC choice, depending on actual stack/Flat-MC guards. | Other native policy paths, not rollout-selected actions unless actual evidence says so. |
| Reactive mode gating | Disabled by pilot/preferences/slowdown/config/directive conditions. All-spell opposing stack can use RESPOND; own post-block window uses BLOCKED; opponent end step uses END_STEP only for duel/next-seat relation; attacked-player combat windows can use RESPOND. Mixed ability stacks/other windows may retain heuristics. | Exact current priority window and eligibility conditions. An opponent turn is not synonymous with END_STEP, and a stack is not always searched. |
| Config/fallback | Missing reactive config falls back to heuristic counter or first approved play. END_STEP adjusts its search budget. | Unavailable/disabled search versus an actual comparison with pass; preserve resource/fallback reason without claiming equal-budget strength. |
| Reactive candidates | Heuristic approvals plus bounded discovered extras; alternative-cost counters are expanded, targeted and affordability-checked; guarded Never logic has specific exceptions. | Diagnostic candidate provenance, legal checks versus heuristic rejections, alternate costs and working target mutation. No silent legality mask. |
| Combat extras filtering | Stack-empty RESPOND keeps interaction/tricks/eligible entries; BLOCKED filters to useful combat tricks and can remove approved plays. | Window-specific heuristic coverage, not all legal instants or actions. |
| Threaded heuristic evaluation | chooseSpellAbilitiesToPlayFromList creates a daemon FutureTask with the existing nested deadline, evaluationDecision worker ThreadLocal for the legacy recorder, original/alternative-cost expansion, target/cost mutation and partial approvals. Worker expiry returns that partial list; timed get interruption/error/timeout cancels, joins up to two seconds and may try unsupported Thread.stop before returning empty. | Inner evaluation outcome is separate from outer selector status; cancellation/join is not proof of worker termination or complete candidates. Late observations need an explicit bounded close fence before reactive parent publication. See ST6 below. |
| No shown candidates | After filtering, empty shown/extras returns null without rollout work. | No-approved/discovered-candidate pass, not a recorded search win for holding or proof no legal plays. |
| Refinement/hold | Combo guards can remove plans. No config/budget may keep the first approved play or null. Actual rollout result can hold and return null; chosen extras require target application/guard checks; approved choices can be retargeted/rechecked and fall back. | Hold selected by search, heuristic fallback, target repair/revalidation and eventual choice are distinct stages. |
| Reactive runtime error | Deadline propagates to the outer null/timeout behavior. Other reactive search errors keep first shown heuristic/null; counter extras may have target cleanup on normal completion. | Failure fallback is not a voluntary optimal pass. Preserve original exception/cleanup semantics; observation cannot rerun the selector to recover a reason. |
| Later execution | PhaseHandler attempts each returned ability through playChosenSpellAbility; failures, rollback, trigger processing and repeated priority are later facts. | Selected response versus execution/commit/resolution linkage, including superseded pending selections. No inference that a chosen response resolved. |
| Search/copy invocations | Simulation pickers/rollouts can run the same controller callback in copied games; direct prediction/helper paths also evaluate cards outside a real priority request. | Original participant and actual engine priority ingress required. Existing main-phase capture guards alone are not a complete new-family specification. |

## Current format and scope constraints

AiDecisionRecorder emits MAIN_PHASE_PLAY_SELECTION; the exporter explicitly
accepts only that decision type. Simply widening beginDecisionCapture's phase/
stack guard would mislabel data and bypass consumer/schema/coverage contracts.
Standalone child target/numeric/payment records have their own actors/lifetimes;
they cannot supply a missing whole-response or deliberate-pass decision.

The proposed first reactive scope is original uncontrolled native AI at actual
post-start priority ingress, in ordinary nonteam games. Stack responses, combat
priority, opponent end step and own wait passes need explicit window tags and
original stage/result distinctions. Full/hybrid simulation, mustRespond hints,
combo shortcuts and disabled/failing MC paths must be recorded with their actual
policy authority or explicitly remain unsupported; they cannot disappear from
coverage denominators. Copied/planning, delegated/shared-team and unknown-origin
calls remain unavailable until their contracts are approved.

No candidate enumeration, new inference authority, event insertion, ID allocator
or recording budget is chosen here. Native null means the engine receives a pass;
its cause can be deliberate hold, guard/filter result, timeout or fallback. Only
explicitly observed reasons may distinguish those; unknown stays unknown.

## Owned design gaps and acceptance

- **F3-E3-T1-ST1:** priority-ingress/actor/window/origin and pass-result semantics,
  including null versus empty list, deliberate wait/hold, deadline and engine-loop
  exits. Specify actual callbacks and unsupported control/copy paths.
- **F3-E3-T1-ST2:** source/coverage of heuristic, combo, mandatory-hint and search
  candidates; legality versus preference; targeting/alternative-cost mutation and
  fallback. Freeze inputs before planning work; no pool permission by default.
- **F3-E3-T1-ST3:** versioned reactive parent, child/action/execution links,
  selection-attempt/priority-repeat identity, cancellation/source accounting and
  exporter/legacy/full-filtered migration. Do not reuse the current main-phase type.

These precede reactive recording implementation. ST4 supplies shared lifetime/
version/availability requirements; it does not turn this inventory into a new
approved wire contract. No runtime bug was established by this source-only slice.
Validated source hashes/method anchors, engine caller behavior, local links,
hierarchy parents and whitespace; no new runtime test or game is claimed.
Future tests must run actual outer policy/engine modules through early pass,
searched hold, response, no-candidate/config/error/timeout fallback, copied work,
list execution and repeated priority, verifying callback-once and preserved order.


## ST6 inventory repair: threaded heuristic evaluation and inner failures

Source baseline `a47a0109f7b`; [receipt](../assessments/F3-E1-T2/reactive-worker-sources.json).
ST2 design review found the earlier branch manifest did not explicitly inventory
the evaluation worker. Added F3-E1-T2-ST6 and repaired this prior item before
continuing F3-E3-T1-ST2. No native code was changed or new defect established.

chooseSpellAbilitiesToPlayFromList sorts the supplied list, reads fixed combo
plan facts, begins the existing nested deadline and starts a daemon FutureTask.
Legacy decisionRecorder is copied to a local and installed in the worker's
**existing** evaluationDecision ThreadLocal. Original/alternate-cost expansion,
heuristic filtering and canPlayAndPayFor mutate activating player, last-state,
targets/X and approved/extras collections. clearLastState, worker ThreadLocal
removal and disarm run in their actual finally paths.

The worker catches Expired, marks legacy EVALUATION_TIMEOUT when there is a
recorder and returns approvals accumulated so far. Outer timed Future.get can
receive that list normally, or catch InterruptedException, ExecutionException or
TimeoutException, mark legacy evaluation error/timeout, print native diagnostics,
cancel(true), join up to 2000 ms, try stop if still alive, and return an empty
list. stop is unsupported on newer JDKs/Android; no observation may assume that
code terminates the worker. A get failure returns empty regardless of any
partial worker list; recording cannot substitute those approvals into policy.
The outer priority operation may then return null with no outer Expired catch.

New reactive diagnostics must distinguish worker-caught expiry, timed get timeout,
interruption and execution error, partial returned approvals, cancel requested,
join interruption, alive-at-existing-check and stop attempted/unsupported. These
are native observations, not another wait or inferred thread death. Preserve
native logs, catch/finally, deadlines, returns, side effects and interruption
behavior; a recording patch is not a rewrite of this engine lifecycle.

F3-E3-T1-ST2 owns bounded detached worker evidence/candidate staging and explicit
late-close rejection. ST3 owns parent/child/publication fences and accounting.
Do not capture a new root/Game frame or publish records from the worker merely
by widening legacy evaluationDecision. Reuse of main-phase infrastructure must
retain its tested semantics and acknowledge real worker ownership. F4-E1-T5 owns
a separate baseline/lifecycle audit before affected experiments; this inventory
is not proof of an upstream fix or authorization for a policy/lifecycle patch.

Validation: inspected worker/scheduler/catch/finally and legacy recorder status
source, pinned hashes, links/IDs and whitespace. No new test or game is required
for this source-only correction. Future behavioral tests must drive the actual
worker outcome paths and hold a worker past close without mutating policy to
manufacture an observation result; a successful Future cancellation is not a
sufficient termination assertion.
