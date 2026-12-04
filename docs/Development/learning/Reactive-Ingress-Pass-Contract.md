# F3-E3-T1-ST1: reactive ingress, actors, windows and passes

**Complete (scoped), design only.** Source baseline `91ae464cc74`;
[receipt](../assessments/F3-E3-T1/ingress-sources.json). Depends on the
[reactive source inventory](Reactive-Boundary-Inventory.md) and common
[original-owner/source-free findings](Combat-Origin-Actor-Contract.md).
ST2 owns candidate/planning scope; ST3 owns exact reactive wire, identity,
execution/children, budgets and consumer migration. No runtime hook is added.

## One actual engine question

The observed operation is the call at PhaseHandler.mainLoopStep, after its
existing state-based checks, GameEventPlayerPriority and stashGameState, before
its returned list is attempted. The chooser is the actual current priority
player/controller, independent of active turn player. A returned list is one
selection operation, even if it contains multiple abilities. Do not enumerate
individual questions from list members or count an unasked engine-loop exit as
a policy pass. The existing event/stash/callback/execution order stays exact.

Select an engine-owned final PriorityDecisionRequest with origin ENGINE_PRIORITY,
Game, PhaseHandler, chooser Player, active turn Player and received PhaseType.
Caller passes already-held references/scalars; construction does no getters,
copying, enumeration, validation or policy work. Every actual callback gets a
fresh object; equal roles/phase/board do not make two requests identical. The
request is synchronous provenance, not authority for a later asynchronous action.

Add chooseSpellAbilityToPlayWithContext(PriorityDecisionRequest) to
PlayerController. Default calls the existing no-argument virtual method once and
returns its exact list. At this engine call site use the contextual entry at the
original point. Exact native PlayerControllerAi passes the carrier to one shared
AiController implementation; old plain entry and unknown subclass overrides keep
original behavior through the plain virtual fallback. Never wrap both entries
and emit two whole-operation parents. No global interception of getSpellAbility-
ToPlay, counter helpers or simulation pickers.

Original/controller/same-game/current-PhaseHandler/priority-role/turn/phase checks
are identity checks before optional capture. Context mismatch, absent context,
unknown subclass, copied game, planning invocation, foreign receiver, delegated
or shared-team control preserves the native call and return/exception unchanged.
It does not inherit a nearby priority event as proof. Context and frame references
stay synchronous/controller-local and out of asynchronous UI events/payloads.
No ambient request ThreadLocal, global request registry or phase-only ID lookup.

## First manifest and legacy coexistence

Select ordinary Constructed/Commander nonteam, original uncontrolled exact native
AI at post-start engine priority ingress. Support native heuristic and Flat MC
branches, including configured-but-disabled/slowdown/no-budget/search-failure
fallback, own-stack/direct combo branches and mustRespond hints as diagnostic
policy facts. Full/hybrid simulation authority is classified unsupported for the
first reactive parent; it still executes and its eligible typed ingress is
accounted as unsupported rather than counted as no gameplay opportunity.

Keep the existing V1 own MAIN1/MAIN2 + empty-stack main-phase capture **exactly**
in its declared family. The new reactive family covers other priority questions,
including own main phases with a nonempty stack, own wait passes, combat windows,
opponent end steps and other phase/stack windows. Do not select supported windows
by whether reactiveMonteCarloMode happens to return nonnull. All-spell response
requirements and seat/attacked-player restrictions gate search, not whether the
native priority question exists. Unsupported perspective/copy remains outside
capture; the source ledger cannot count uninstrumented calls as zero.

The first reactive contract is diagnostic: neither a new model view nor a
complete legal action domain. Freeze its entry/request before cache resets,
predicted-combat invalidation, held-mana reset, target planning and selector work.
Preserve original abandonPending before beginning the next operation. ST3 places
observation without moving begin/arm/disarm/end or adding another deadline; it
must account for the existing early timeout path before ordinary armed selection.
Missing snapshots cannot be reconstructed from returned targets or later stack.

## Entry window is factual; search mode is policy evidence

Entry separates received chooser/turn/phase from an independently covered
stack-presence scalar (EMPTY, NONEMPTY or UNKNOWN). It does not need to scan the
stack to classify whether the engine gave priority. Derive a diagnostic window
only from these captured facts, in this precedence:

1. NONEMPTY stack → STACK_PRIORITY on either player's turn, including own stack.
2. EMPTY own pre-MAIN1 phase → OWN_PREMAIN_EMPTY.
3. EMPTY own combat phase → OWN_COMBAT_EMPTY.
4. EMPTY other-player combat phase → OTHER_COMBAT_EMPTY.
5. EMPTY other-player END_OF_TURN → OTHER_END_EMPTY.
6. Other EMPTY supported phase → OTHER_EMPTY.
7. Missing required captured fact → UNKNOWN.

Own main empty-stack entries stay the legacy family rather than OTHER_EMPTY.
A missing phase/clock remains unavailable, not guessed from emission-time fields.
Full stack/source/targets, subject controllers and offered candidates require
ST2/ST3 capture permissions/bounds. Raw phase/window labels do not grant another
player's private state. Actual MC mode RESPOND/BLOCKED/END_STEP is separate
post-entry evidence from the native branch, not inferred from window or run
pilot settings. Seat restrictions can leave an OTHER_END_EMPTY choice heuristic.

## Native result and cause are separate dimensions

| Observed native behavior | Engine meaning | Diagnostic qualification |
| --- | --- | --- |
| Native returns null list | Engine takes its pass branch. | Native-return fact only; cause may be explicit wait/hold, policy filtering, failure fallback or unknown. |
| Native returns a complete captured empty list | Non-null list branch, zero element attempts, then another inner iteration. | Not the engine's null-pass branch and not a deliberate hold. |
| Native returns nonempty list | Engine attempts each actual item later. | Selection cardinality/order is the original list, not one inferred action or successful execution. |
| Nonnull list capture unavailable/prefix | Engine received a nonnull list. | Missing capture cannot assert empty, singleton, complete count or which unseen item executed. |
| Existing outer expiry returns null | Engine receives a pass; native status AI_TIMEOUT. | Not voluntary SEARCH_HOLD or a negative example proving no useful action. |
| Native RuntimeException escapes | Original exception propagates; status ERROR where observed. | Not an empty list/pass; no second selector call or policy fallback caused by recording. |
| Native Error escapes | Original Error propagates unchanged. | Observation cannot swallow/wrap it or pretend a normal pass; closure may remain incomplete at cutoff. |
| State-based end/lost player/no-priority/999-loop exit | Engine did not ask another callback there. | No synthetic decision/pass; loop threshold is not a recorded policy choice. |

The selection result retains NULL_LIST versus NONNULL_LIST as a native tag.
List emptiness/count/members have independent bounded completeness. A diagnostic
capture failure does not change the actual callback's native outcome or use null
as a replacement list. Returned object identity and mutation behavior are exact.

Pass causes are observed native branch facts, never recovered by rerunning code:
WAIT_FOR_MAIN, OWN_STACK_NO_RESPONSE, NO_APPROVED_CANDIDATES, SEARCH_HOLD,
FALLBACK_NO_PLAY, AI_TIMEOUT or UNKNOWN. ST2 refines this set with
OWN_STACK_VETO and EVALUATION_TIMEOUT / EVALUATION_INTERRUPTED /
EVALUATION_ERROR and [final-cause precedence](Reactive-Candidate-Contract.md#final-cause-and-intermediate-outcomes),
while retaining intermediate facts separately. NO_APPROVED_CANDIDATES describes an
exhausted audited heuristic/discovered pool, not all legal actions. SEARCH_HOLD
requires a current actual search result with hold=true leading to this returned
null; a stale lastFlatMcResult, configured search or no config cannot prove it.
An actual early pass with no instrumented cause stays UNKNOWN. A captured cause
and native-return tag must agree; observation metadata cannot rewrite behavior.

A mustRespond policy hint is independent of legality and passing. A response can
be chosen, retargeted/rejected and replaced or end in fallback null; retain its
actual final cause and history when supported. Search exception fallback null is
FALLBACK_NO_PLAY, not AI_TIMEOUT unless the existing outer expiry actually fired.
Detailed search/candidate evidence and cause precedence are ST2's responsibility.

## Repeated priority and later application

One typed request owns one native lifetime. Null pass ends that player's inner
selection loop; a nonnull list can produce several playChosenSpellAbility calls,
triggers/rollback, a priority reset and a new request. Empty-list repetition and
failed execution may produce another request with the same board/phase/actor;
never coalesce them into one choice or infer a unique turn-level action count.

Any successful selected action needs its own actual execution/resolution
association; this is ST3, not a source-free spell ID invented for a pass. Each
list member may fail or be superseded independently. Original parent lifecycle,
action IDs and child attribution must survive alongside legacy V1. A player
passing does not establish all players passed, stack resolution, actual card
movement, winner/reward or that the unchosen alternative was worse.

## Acceptance and gap review

Future module tests must run real PhaseHandler/controller/AiController paths for
native null, complete empty/nonempty lists, actual wait, own-stack no-response,
searched hold versus no-config/failure fallback, early/armed timeout and native
exception. Assert callback once, exact original list/exception identity, cache/
target mutation order, current actor different from turn player, repeated priority,
legacy own-main exclusion, configured-but-unused search and no synthetic loop-
exit decision. Include base/custom subclass, copied/planning/foreign/delegated/
shared-team and absent/mismatched request paths, disabled/closed observation and
original event/stash ordering. No tests are created just to validate prose.

Reviewed actual ingress, early/armed outer paths, wait and search-mode gates,
original caller/list loop, source hashes/anchors and hierarchy/links/whitespace.
No runtime change or test/game result is claimed. No remaining ST1 ingress/result
semantic gap was established. ST2 still owns candidate legality/heuristic/search/
mutation/cause evidence; ST3 owns exact versioned parent/lifecycle/consumer/work
contract and implementation tasks. Those remain required before instrumentation.


F3-E3-T2 now implements this additive engine/controller ingress without reactive
activation. [Validation](../assessments/F3-E3-T2/ingress-validation.json) records
actual native/default/PhaseHandler behavior and explicit next ownership. Paired
parent/action/consumer support remains T3, actual source/worker evidence T4 and
final manifest T5; this historical design does not itself activate those tasks.
