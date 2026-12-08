# F3 — Expand decision coverage

Status: **Complete (scoped), initial diagnostic coverage.** Source inventory,
initial combat/reactive diagnostics and initial mulligan diagnostics are delivered,
including native evidence, paired consumers and final manifests. The
[mulligan completion manifest](Mulligan-Diagnostic-Completion-Manifest.md) closes
F3-E4-T1–T5. Broader transaction/planning lineage and safe learning contracts
retain their named owners; diagnostic exports remain trainingReady=false.

## Feature outcome

An analyst can inspect the AI's combat, reactive-priority and mulligan choices
with their actual entry context, chooser, represented alternatives and returned
decision. The records distinguish planning, policy selection, engine validation,
repair/fallback and committed facts. They do not infer a choice from a later
declaration or treat a heuristic shortlist as every legal action.

This extends the [existing decision-record scope](../Simulation-Decision-Records.md)
beyond own-main-phase play selection with an empty stack. It uses the shared
observation/action semantics owned by [F2](Feature-2-Training-Contract.md), and
reuses [F1](Feature-1-Subordinate-Choices.md) lifecycle/export infrastructure.

### Scope and limits

- Design and record real choices in the three requested families, including
  explicit pass/empty/keep results where those are genuine decisions.
- Give every implemented family an inventory of original-AI entry points,
  received arguments, working-state boundaries, result forms and known bypasses.
- Preserve native callbacks, results, exceptions, deadlines, randomness and
  engine event order. A recorder must not rerun a selector or enumerate a new
  legal domain as an incidental observation step.
- Declare the supported formats, perspectives and branch manifest. Unsupported
  delegated/team behavior or an unobserved branch remains explicit.
- Preserve old schemas and classifications unless a separately versioned
  capability deliberately extends them. Existing inputs are never upgraded by
  inference.

This feature does not choose a neural architecture, train a policy, alter combat
strategy or mulligan rules, certify every legal alternative, or grant historical
and hidden-information permissions. F5 owns the learned pilot. F2 owns model
inputs, action-domain semantics and example eligibility; F4 owns performance-of-
play comparisons. New records alone do not change `trainingReady=false`.

### Feature completion criteria

The agreed initial manifests for combat, reactive priority and mulligans each
have implemented recording boundaries, meaningful producer/consumer regressions,
actual examples and a gap review. Reports separate observed choices, incomplete
captures, unsupported branches and committed results. Each new family has an F2
contract decision and an explicit export/lifecycle integration design. Scope
limits remain attached to completion; a family absent from the manifest is not
silently counted as covered. Broader game/control/card support may remain open
only with an explicit owner and a stated effect on the feature's completion scope.

## Current evidence and entry candidates

Source baseline: `0ffbad8c91c`; these method names are inventory starting
points, not approved instrumentation seams. The branch-level audit in F3-E1-T2 must establish the actual timing.

| Family | Existing source candidates | Existing fact, and the missing distinction |
| --- | --- | --- |
| Attack declaration | `PlayerControllerAi.declareAttackers`; `AiController.declareAttackers`, `declareOverriddenAttackers`, `refineAttackWithFlatMonteCarlo`, `removeUnpayableAttackers` | The controller may use a supplied simulation override, heuristic planning, banding reinforcement, search refinement, cost filtering and legality repair. `ATTACKERS_DECLARED` records the committed declaration, not those choices or their offered alternatives. |
| Blocks, ordering and damage | `PlayerControllerAi.declareBlockers`, `orderBlockers`, `orderAttackers`, `assignCombatDamage`; `AiController.declareBlockersFor` | Native timeout handling can keep partial blocks and complete required blocks. The outer controller can undo an invalid team block. `BLOCKERS_DECLARED` does not identify the original plan, later repair or damage/order choices. |
| Reactive priority | `AiController.chooseSpellAbilityToPlay`, `beginDecisionCapture`, `reactiveMonteCarloMode`, `chooseReactively` | Existing parent capture is restricted to own MAIN1/MAIN2 with an empty stack. The AI also responds to the stack, acts in combat windows and at an opponent's end step. A reactive search summary or a child target callback does not establish the whole response/pass decision. |
| Mulligan | `PlayerControllerAi.mulliganKeepHand`, `tuckCardsViaMulligan` | Smart opening-hand policy can fall back to the standard heuristic. Bottoming can return a batch or mutate the received hand during a loop. Existing `MULLIGAN` and hand-retention facts are not keep/bottom alternatives or fresh preselection inputs. |

Sources: [PlayerControllerAi](../../../forge-ai/src/main/java/forge/ai/PlayerControllerAi.java),
[AiController](../../../forge-ai/src/main/java/forge/ai/AiController.java), and
[SimulationTraceCollector](../../../forge-gui-desktop/src/main/java/forge/view/SimulationTraceCollector.java).
The [exporter guide](../../../tools/decision-records/README.md) also supplies the
current startup/timeout invariants relevant to pregame decisions.

## F3-E1 — Family and boundary inventory

Status: **Complete (scoped), source inventory**. F3-E1-T1 baseline and
F3-E1-T2-ST1–ST7 branch/shared manifests are delivered. No runtime coverage claim.

**Contribution:** establish which operations are actual gameplay decisions before
adding records. This prevents a whole operation, repair or speculative probe
from being mislabeled as an atomic selector.

**Deliverable:** a source-pinned family manifest of entry/callback/return paths,
actors, received inputs, working-state mutations, candidate coverage, native
fallbacks and close/timeout behavior. Each row states capture classification and
the F2 information/action contract it requires.

**Dependencies:** F1's recording/export conventions and F2's timing, perspective,
domain and readiness definitions. Source inventory can inform F2 in parallel;
family implementation waits for the applicable F2 decisions.

**Acceptance:** every listed controller entry and its known bypasses is classified;
real games, simulation copies and hypothetical combat/search work are separated;
unknown alternatives remain unknown; implementation candidates have concrete
before/after mutation and closure tests. The source baseline above is not a
substitute for auditing delegated calls, retries and nested operations.

| Task | Status | Result / remaining acceptance |
| --- | --- | --- |
| **F3-E1-T1 — Document the existing result/entry baseline** | Complete (scoped) | The source table above identifies the controller methods and committed-event distinction from current repository code. [Decision-record scope](../Simulation-Decision-Records.md) confirms the missing families. This is documentation evidence only: no new instrumentation, runtime validation or full branch audit is claimed. |
| **F3-E1-T2 — Audit complete branches and propose the initial manifests** | Complete (scoped); combat/reactive/mulligan branches and shared source/lifetime/consumer requirements delivered | Produce the source-pinned manifest and resolve which operations are selectors, composite choices, applications, repairs or result facts. List unsupported formats/control perspectives and the exact scope proposed for each initial epic. No new recording implementation is included in this task. |

Necessary subtasks of **F3-E1-T2**:

- **F3-E1-T2-ST1 — Complete (scoped):** [combat branch inventory](Combat-Boundary-Inventory.md),
  including predicted combat, overrides, search, deadlines/costs/repair,
  incremental ordering, exert/enlist and effect/noncombat reuse. Source-only validation.
- **F3-E1-T2-ST2 — Complete (scoped):** [reactive branch inventory](Reactive-Boundary-Inventory.md),
  including engine ingress, early/guarded/timeout passes, policy directives,
  priority windows and heuristic/search/target/execution fallback.
- **F3-E1-T2-ST3 — Complete (scoped):** [mulligan branch inventory](Mulligan-Boundary-Inventory.md),
  including all five rules, force/no-ask, actual after-GAME_STARTED pre-play
  timing, raw/remaining counts, batch mutation, smart/fallback and existing PR #12713.
- **F3-E1-T2-ST5 — Complete (scoped), review repair:** parallel forced-attack
  worker expiry/zero result, ignored invokeAll futures, interrupt and Combat
  close fence, with observer isolation assigned to F3-E2-T1-ST2.
- **F3-E1-T2-ST6 — Complete (scoped), review repair:** [reactive evaluation worker](Reactive-Boundary-Inventory.md#st6-inventory-repair-threaded-heuristic-evaluation-and-inner-failures),
  inner partial expiry versus outer status, timed get failure/empty return,
  cancellation/join/unsupported stop and late observation ownership.
- **F3-E1-T2-ST7 — Complete (scoped), review repair:** [post-cancellation mulligan finalization](Mulligan-Boundary-Inventory.md#st7-inventory-repair-post-mulligan-finalization-after-cancellation),
  actual final-hand/scry routines can follow game outcome; no successful-start
  or keep label follows from their presence.
- **F3-E1-T2-ST4 — Complete (scoped):** [shared coverage requirements](Coverage-Shared-Boundary-Requirements.md),
  covering actor/source-free identity, copy/prediction, clocks/deadlines/closure,
  repeated calls, budgets/accounting, consumer migration and owned unresolved contracts.

## F3-E2 — Combat choices and declaration provenance

Status: **Complete (scoped), initial COMBAT_DIAGNOSTICS_V1**. Engine ingress,
all six diagnostic families, stages/workers, engine continuation/application and
final actual-manifest validation pass the scoped exit. See the
[delivery manifest](Combat-Diagnostic-Completion-Manifest.md) for evidence and
explicit unsupported/unexercised branches; no combat model projection is granted.

**Contribution:** explain the choices that produce attacks, blocks, ordering and
damage allocations, including when later validation changes the proposed plan.

**Deliverable:** an approved initial combat contract and then its scoped
recording/validation implementation. The design must distinguish a whole
assignment from per-entity picks; it cannot invent a sequence of choices from a
final mapping. Exponential attack/block combinations need honest domain coverage,
not a promised exhaustive enumeration.

**Dependencies:** F3-E1 inventory and applicable F2 state/action contracts.
Payment/target/mode children reuse F1 when supported; F3 owns the explicit link
to the new combat operation rather than creating that link from card-ID equality.

**Epic acceptance:**

- Capture the actual attacker's/defender's subject and chooser independently of
  the turn player. Preserve ownership of teammates' declarations; unsupported
  control perspectives remain unavailable rather than borrowing another view.
- Separate heuristic recommendation, search replacement, cost-driven removal,
  mandatory completion, legality repair and final engine declaration. Empty
  declarations and timeout-truncated work have distinct truthful meanings.
- Include or explicitly classify the ordering/damage entry points; declaring
  attacks and blocks alone must not silently close all combat choice coverage.
- Freeze permitted preselection inputs before mutation. Predicted combat and
  rollout overrides retain their planning/simulation classification.
- Validate original callback-once behavior, required attacks/blocks, partial
  timeout completion, invalid/team repair and later committed events. Preserve
  source event order and full/filtered shared fields. Report unobserved branches.

**F3-E2-T1 — Design the first combat recording contract** — **Complete (scoped), design only**.
Resolve whole-assignment versus incremental-choice representation, the initial
formats/roles, available-domain semantics and operation/commit joins using the
F3-E1 manifest. Specify producer, exporter, compatibility and behavior-based test
acceptance. Record decisions and exclusions. Create implementation stories only
after this design is concrete; none is authorized by this planning document.

F3-E2-T1's concrete design subtasks, discovered/assigned by the ST1 inventory:

- **F3-E2-T1-ST1 — Complete (scoped), design:** [origin/actor/source-free contract](Combat-Origin-Actor-Contract.md),
  additive engine context and virtual fallback; own declaration/control gates,
  strict V2 source-free proposal with unchanged V1 and no fake spell IDs.
- **F3-E2-T1-ST2 — Complete (scoped), design:** [assignment/commit contract](Combat-Assignment-Commit-Contract.md),
  native versus engine attempt, actual stage/worker outcomes, transient emission
  context instead of live requests on UI events, and bounded original-owner frame.
- **F3-E2-T1-ST3 — Complete (scoped), design:** [ordering/damage contract](Combat-Ordering-Damage-Contract.md),
  received-order freeze, permutation versus insertion, DEFER/MAP/UNAVAILABLE,
  null-key defender, actual actor/step and application-versus-damage meaning.
- **F3-E2-T1-ST4 — Complete (scoped), design:** [wire/limits/implementation contract](Combat-Wire-Implementation-Contract.md),
  exact V2 sum types, existing choice-row/manifest migration, callback versus
  evidence receipts, shared allowances, bounded primitive workers and planned
  implementation tasks. No combat model projection is implied by V31.

- **F3-E2-T1-ST5 — Complete (scoped), design repair:** [shared evidence receipts](Combat-Wire-Implementation-Contract.md#st5-review-repair-shared-source-free-evidence-receipts),
  choiceEvidence counts all declared V2 evidence while callback/forced facts
  remain separate; unchanged V1 and finite capability-specific boundary catalogs.

These subtasks settle the initial COMBAT_DIAGNOSTICS_V1 proposal. The first
implementation freezes diagnostic request/result/stages; safe combat model inputs,
action semantics and eligibility stay under F2-E1-T4. F3-E2-T2/T3 now supply ingress and paired native declaration recording/consumption.
Diagnostic V2 is active; design completion alone did not activate it, and broader
family/feature completion still requires T4–T6.

Concrete implementation tasks from ST4; the execution plan selects each bounded item:

| Task | Contribution and dependency | Acceptance / evidence |
| --- | --- | --- |
| **F3-E2-T2 — Add contextual engine seams without activation** (Complete, scoped) | Combat request/context variants and additive controller dispatch; depends on F1-E4-T5 shared observer seam, no AI dependency in engine. | Actual virtual dispatch, unchanged native result/mutation/exception, legacy observer once, context-only noop/failure isolation, async payloads and original event ordering. |
| **F3-E2-T3 — Implement paired source-free V2 recording and consumption** (Complete, scoped) | Recorder/owner frame, strict reader, collector/accounting V2 and transactional diagnostic export; depends T2. | Actual lifecycle, exact shapes, evidence not terminals, request identity/retirement, shared admission/work, legacy bytes, mixed versions, old-reader refusal and rollback; both sides pass before activation. |
| **F3-E2-T4 — Record declaration stages and explicit engine commitment** (Complete, scoped) | Native assignment/expiry/search, bounded primitive worker evidence, later cost/repair/retry/commit; depends T3. | Real native/helper/PhaseHandler units, zero-versus-expiry, cancelled/interrupted/late workers, unchanged deadlines/RNG/order, source/sink failure, bounded retirement and same-valued distinct requests. |
| **F3-E2-T5 — Record order/insertion/allocation and application** (Complete, scoped) | Actual Combat typed questions; own subject scope, not delegated banding/noncombat; depends T3. | Pre-sort input, constrained insertion, null sequence/map/empty/defender, first/normal/retry, invalid/partial diagnostics, callback/return identity and no helper pseudo-choice. |
| **F3-E2-T6 — Validate the initial combat manifest and review epic gaps** (Complete, scoped) | Clean-source actual examples, full/filtered/legacy compatibility and scoped completion; depends T4/T5. | Honest branch/accounting/unknowns, focused rare-path fixtures, censored runs, fixed allowances/retirement and original engine events including shuffles before GAME_STARTED. |

The [implementation contract](Combat-Wire-Implementation-Contract.md#reviewable-implementation-tasks-and-acceptance)
defines deliverables, exclusions, limits and behavioral acceptance for each.
Decompose selected tasks further when needed; neither their listing nor completed
design selects this runtime batch.

F3-E2-T2 selected subtasks: **F3-E2-T2-ST1** pure requests/context/default
entries; **F3-E2-T2-ST2** phase declaration caller integration and actual native/
compatibility units; **F3-E2-T2-ST3** final regression/source/evidence/gap review.
ST1–ST3 are Complete (scoped): [155-case validation](../assessments/F3-E2-T2/validation.json).
No recorder or version activation. Actual ordering/damage callers remain T5.

F3-E2-T3 subtasks: **F3-E2-T3-ST1** strict consumer/receipt/export first;
**F3-E2-T3-ST2** shared permit/original-owner frame; **F3-E2-T3-ST3** native
producer/collector/ledger/header activation; **F3-E2-T3-ST4** actual examples/
compatibility/gap review; **F3-E2-T3-ST5** prior clarification adds explicit
COUNTER_OVERFLOW projection missingness before the consumer;
**F3-E2-T3-ST6** supplies charged native assignment traversal (Complete, scoped,
with ST2). Each is reviewed
and committed independently; no new producer is shipped to the old reader.

## F3-E3 — Reactive-priority decisions and deliberate passes

Status: **Complete (scoped), initial REACTIVE_PRIORITY_DIAGNOSTICS_V1**.
Contextual ingress, paired V2 recording/consumption, native source/worker/cause
evidence and final acceptance pass the scoped exit. The [delivery manifest](Reactive-Diagnostic-Completion-Manifest.md)
records natural versus controlled evidence, bounds, omissions and remaining owners.
T6 broader planning lineage remains later scope.

**Contribution:** expose what the AI decided when given priority outside the
existing empty-stack main-phase parent scope, including a deliberate pass.

**Deliverable:** a versioned reactive family contract and scoped recording that
joins response selection to its actual execution and supported child choices.
It distinguishes the chooser, active turn player, pending/resolving objects and
the precise priority window. It does not repurpose the existing main-phase
declaration for incompatible stack or turn conditions.

**Dependencies:** F3-E1 plus F2's stack, domain, timing and perspective decisions.
The existing [bounded stack/resolving profile](../Simulation-Stack-Input-Context.md)
and [entry-location contract](../Simulation-Target-Entry-Context.md) are reusable
dependencies whose implementation remains owned by F2. Their presence alone is
not proof that reactive alternatives are known.

**Epic acceptance:**

- Cover the agreed stack-response, opponent-end-step and combat-priority windows
  with explicit branch coverage. Unsupported ability stacks/search fallbacks
  cannot be interpreted as absence of a choice.
- Distinguish a native completed pass from no affordable shortlisted play,
  unavailable capture, timeout and callback error; null return values alone
  cannot supply that distinction.
- Keep engine legality, affordability and heuristic rejection separate. Record
  only observed alternatives until F2 authorizes a stronger action-domain claim.
- Attribute target/mode/payment children to an actual live owner. Passing does
  not create a fictitious executed action or resolution reward.
- Verify repeated priority windows, controller/turn-role differences, cancellation
  and original return/exception/RNG behavior. Do not require deterministic
  Monte Carlo replay from a matching game seed.

**F3-E3-T1 — Design reactive selection/pass ownership** — **Complete (scoped), design only**.
Define the scope matrix, parent/child ownership, pass/error vocabulary, required
view components and schema/export compatibility. List real source fixtures that
will distinguish pass, attempted response, changed stack, timeout and unsupported
perspective. Leave training eligibility with F2 and policy replacement with F5.

Concrete F3-E3-T1 design gaps from the ST2 inventory; all are design-only prerequisites before instrumentation:

- **F3-E3-T1-ST1 — Complete (scoped), design:** [priority ingress/pass contract](Reactive-Ingress-Pass-Contract.md),
  additive engine request, actual actor/window, native null versus empty/list,
  wait/hold/timeout cause and explicit unsupported control/copy/simulation paths.
- **F3-E3-T1-ST2 — Complete (scoped), design:** [candidate/planning contract](Reactive-Candidate-Contract.md),
  native check versus opinion/heuristic/search coverage, target/alternate-cost
  mutation, detached bounded worker prefix, unsupported worker children and final
  null-cause precedence versus outer/inner failure.
- **F3-E3-T1-ST3 — Complete (scoped), design:** [parent/lifecycle/wire contract](Reactive-Lifecycle-Wire-Contract.md),
  strict reactive V2/native return/candidate/worker shapes, bounded all-or-none
  action aliases, explicit unsupported planning children, root ledger and mixed
  legacy dataset migration; no relabeled MAIN_PHASE_PLAY_SELECTION.


The first proposed delivery is REACTIVE_PRIORITY_DIAGNOSTICS_V1: no combat/draw
input profile borrowing, no reactive training projection, and no planning-child
lineage claim. F2-E1-T5 owns future safe learning inputs/actions/eligibility.
Current runtime tasks: **T2–T5 are Complete (scoped)**, including final manifest
and initial-family acceptance review. T6 broader planning lineage is a separate later design:

| Task | Contribution / dependency | Acceptance / evidence |
| --- | --- | --- |
| **F3-E3-T2 — Add contextual priority ingress without activation** (Complete, scoped) | Pure engine-owned request and additive virtual dispatch. | Actual PhaseHandler/base/custom/native dispatch once, return/exception identity and original event/stash/copy/control behavior. |
| **F3-E3-T3 — Implement paired reactive V2 parent and consumption** (Complete, scoped) | Bounded recorder, strict reader/collector/root ledger/export, narrow existing action-tracker prepared input; depends T2. | Native null/empty/list/prefix, early/armed timeout/error, all-or-none complete aliases, unknown target origins, source/sink failure and generation/claim/rollback/retirement; old bytes, old-reader refusal, mixed sources and transactions. |
| **F3-E3-T4 — Record actual reactive source/worker evidence** (Complete, scoped) | Candidate/check/stage/worker probes and scoped primitive planning-child suppression; depends T3. | Real shortcut/alternate-cost/target/recheck/veto paths, inner versus outer failure, bounded detached worker/late close, finally marker cleanup and unchanged native/legacy behavior. |
| **F3-E3-T5 — Validate the initial reactive manifest and review gaps** (Complete, scoped) | Actual full/filtered examples, branch/source ledger/compatibility/resource/retirement evidence; depends T4. | Clean-source games plus rare native fixtures, honest unsupported children/unknowns, timeout handling and original engine order including pre-start shuffles. |
| **F3-E3-T6 — Design broader reactive planning-child lineage** | Later scope after T5; actual parent/assessment/worker authority and safe inputs. | Separate concrete design before lifting suppression; no borrowed root or widened legacy ThreadLocal. |

The [lifecycle contract](Reactive-Lifecycle-Wire-Contract.md#implementation-items-and-exit-review)
specifies exact delivery limits and module acceptance. Design completion does not
by itself close implementation acceptance; the final manifest above records the
subsequent initial-scope runtime delivery.

## F3-E4 — Pregame keep/mulligan and bottoming choices

Status: **Complete (scoped), initial MULLIGAN_DIAGNOSTICS_V1**. T1–T5 deliver
source contracts, typed native ingress, paired recording/consumption, native
policy/engine/procedure facts and the final manifest. T6 broader lineage and
F2 learning contracts remain separate.

**Contribution:** record the AI's opening-hand decisions and actual bottoming
procedure without leaking library knowledge or reconstructing choices from a
committed mulligan count.

**Deliverable:** a pregame family contract, lifecycle/export design and scoped
keep/bottom recording for declared rules/formats. Keep the native hand procedure
and fallback behavior. Treat a batch-returning policy as a batch unless the
source audit establishes genuine individual selectors.

**Dependencies:** F3-E1; F2's private own-hand permissions, procedure meaning,
action representation and example eligibility; F1's generic export/closure
infrastructure. F3 owns the family-specific pregame capability change.

**Epic acceptance:**

- Record the received first-player/return-count roles and applicable mulligan
  rules explicitly. Do not infer the procedure from a later game start, assume
  every format has the same free mulligans, or reconstruct the original hand
  after the policy has mutated it.
- Distinguish keep/mulligan policy from card-bottom selection, smart-policy
  fallback and committed engine facts. Library movement/order is a later effect,
  not evidence that the preceding offered domain or per-card choices were known.
- Use only the chooser's permitted hand and declared knowledge. Deck manifests,
  future draws and other players' private opening hands remain excluded unless
  separately authorized by F2.
- Design pre-play identity/export explicitly. Source audit shows ordinary
  mulligans occur after GAME_STARTED, before GameStage.Play; participant mapping
  normally exists but phase/source-ability may not. Setup timeout without that
  event still lacks a start mapping. Do not invent earlier identities or sources
  or move existing initial shuffles/start events. Version any new source-free
  decision shape, cancellation and truly earlier-startup support deliberately.
- Validate repeated mulligans, batch/iterative bottoming, zero/forced returns,
  fallback, timeout/error closure and unchanged game results. Censored pregame
  termination must not become a draw reward or a successful keep label.

**F3-E4-T1 — Design pregame decision envelopes and keep/bottom semantics** —
**Complete (scoped), design only**. Produce the procedure/domain inventory, timing and mutation contract,
version/identity proposal and compatibility/closure test matrix. Resolve the
startup-lifecycle dependency with F2/F1 before creating implementation stories.

Concrete F3-E4-T1 design gaps from ST3, all **Planned** before instrumentation:

- **F3-E4-T1-ST1 — Complete (scoped), design:** [procedure/count/force contract](Mulligan-Procedure-Contract.md),
  actual rule/free/redraw roles, raw London count after bottom stage, short-circuit
  forced/no-ask, Houston batch and additive pure provenance.
- **F3-E4-T1-ST2 — Complete (scoped), design:** [source-free lifetime contract](Mulligan-Lifetime-Contract.md),
  post-start pre-play identity, independent callback/engine close, no fake
  forced parent, one pending frame and real post-outcome/authoritative cutoff.
- **F3-E4-T1-ST3 — Complete (scoped), design:** [wire/implementation contract](Mulligan-Wire-Implementation-Contract.md),
  bounded diagnostic hand refs before mutation, native batch/path/engine facts,
  strict V2/shared receipts, transactional procedure artifacts and F2-E1-T6
  future learning permission; no fake spell/card or borrowed later view.

Concrete runtime work from ST3: **T2–T5 Complete (scoped)**, including paired
activation, actual native policy/engine/procedure evidence and the final manifest.
T6 broader lineage retains its separate design gate.
T2's bounded scope and acceptance are in the [execution plan](Execution-Plan.md#f3-e3-t5-st2-completion--f3-e4-t2-selection).

| Task | Contribution / dependencies | Acceptance / evidence |
| --- | --- | --- |
| **F3-E4-T2 — Add contextual built-in mulligan ingress** (Complete, scoped) | Native rule/request metadata, additive controller entries/shared context variants; depends F1-E4-T5 seam. | Real all-rule/default/custom dispatch once, short-circuit/no extra getters, London/Houston roles/counts and native view/exception/order. |
| **F3-E4-T3 — Implement paired source-free mulligan recording/consumption** (Complete, scoped) | Bounded recorder/frame, strict V2 collector/reader/shared receipt/artifact migration; depends T2. | Pre-mutation hand, real keep/null/empty/prefix/batch, no forced parent, exact identity/retirement, source/sink failure, legacy bytes, old-reader refusal and all-file rollback. |
| **F3-E4-T4 — Record actual native paths and procedure evidence** (Complete, scoped) | Smart/fallback/planning marker, actual engine close/move routine and scalar forced/final facts; depends T3 and reusable F3-E3-T4 marker. | Actual native fallback isolated from observer error, no planning pseudo-choices or rechecks, post-outcome/cutoff and final fact without live hand traversal. |
| **F3-E4-T5 — Validate initial mulligan manifest and epic gaps** (Complete, scoped) | Real source-pinned examples plus all-rule/rare lifecycle fixtures; depends T4. | Full/filtered/legacy and source counts/unknowns, bounds/retirement, no-start/cancelled setup and preserved pre-start shuffle order. |
| **F3-E4-T6 — Design broader mulligan transaction/planning-child lineage** | Later explicitly scoped redraw cause, true planning authority and movement success links. | Separate concrete design before extending initial diagnostics; no guessed source/parent or card/phase equality. |

The [wire contract](Mulligan-Wire-Implementation-Contract.md#implementation-tasks-and-exit-review)
defines limits, dependencies and module acceptance. F2-E1-T6 owns later safe
learning inputs/action/eligibility; initial scope is MULLIGAN_DIAGNOSTICS_V1.

Existing London keep-count policy proposal PR #12713 is tracked under F4-E1-T4
for review/reproduction/backport before the affected policy baseline; it is not
silently included in this observation inventory.

## Execution boundary and next review

F3-E1-T2-ST1–ST7 are Complete (scoped), source/design inventory only.
[Shared requirements and exit review](Coverage-Shared-Boundary-Requirements.md)
assign the remaining contracts. F3-E2-T1-ST1–ST5 combat design is Complete (scoped). The
[wire/implementation exit review](Combat-Wire-Implementation-Contract.md#exit-review-and-priorities)
assigns runtime T2–T6 as Planned and safe combat learning inputs to F2-E1-T4.
F3-E3-T1-ST1–ST3 reactive and F3-E4-T1-ST1–ST3 mulligan designs are also
Complete (scoped). Shared seam F1-E4-T5 is Complete (scoped), with 128 selected Java cases
passing; combat T2 engine ingress is complete (155 cases); remaining family runtime
work follows the execution plan. Initial combat/reactive instrumentation and
scoped acceptance are now complete; mulligan ingress is selected separately.
New runtime work is selected in the execution plan, not inferred from design completion.
F2's initial draw-family contract remains Complete (scoped). F4 baseline/charter
work retains its own owners; F5 and benchmark campaigns are not activated here.

Review each design/implementation increment against its acceptance, assign and
reprioritize discovered gaps, and fix current/prior defects before progressing.
Create new implementation stories only after applicable family contracts are
concrete; no unseen schema, domain permission or model authority is assumed.

F3-E2-T3-ST1 and ST5 are **Complete (scoped)**: the strict diagnostic consumer
and counter-overflow clarification pass 515 Python cases and 33-stream/230-file
legacy byte comparison. See the [consumer receipt](../assessments/F3-E2-T3/consumer-validation.json).
Production activation remains ST3 after bounded ST2 source/frame acceptance.

F3-E2-T3-ST2/ST6 are **Complete (scoped)**: shared bounded declaration capture
and charged native assignment traversal pass 113 selected Java cases, including
actual concurrent retirement. [Receipt](../assessments/F3-E2-T3/capture-validation.json).
Pending-frame/controller/source integration and activation are ST3.

F3-E2-T3-ST3 is **Complete (scoped)**: native declaration recording, original-
controller lifetime and paired choice/accounting capability activation pass
[201 Java cases](../assessments/F3-E2-T3/producer-validation.json). ST4 actual
exports remain next. Engine stage/continuation and order/damage recording remain
T4/T5; the subsequent ST4 actual-artifact gate below completes T3's scoped acceptance.

F3-E2-T3-ST4 and overall T3 are **Complete (scoped)**: the clean-source
[actual artifact receipt](../assessments/F3-E2-T3/actual-artifact-validation.json)
validates one normal seeded green/red game, 13 attacks and 5 blocks, 226 starts/
native terminals, zero source failures, full/filtered dataset/choice byte parity
and old-reader refusal. [Actual examples](../assessments/F3-E2-T3/actual-declaration-examples.json)
retain both families. All 18 roots honestly remain censored without engine close.
The exact consumer sources still match the 33-stream/230-file legacy receipt.
Remaining stages/worker/engine continuation are T4, order/damage T5, final combat
manifest/epic review T6. No learning projection/readiness or benchmark claim.

F3-E2-T4 selected subtasks: **F3-E2-T4-ST1** engine continuation/collector
identity and bounded close receipts; **F3-E2-T4-ST2** native stages/expiry/search;
**F3-E2-T4-ST3** primitive worker prefix/fence evidence; **F3-E2-T4-ST4** actual
artifacts and final task gap review. Each receives its own reviewable commit.

F3-E2-T4-ST1 is **Complete (scoped)**: exact native cost/repair/retry/commit/close
evidence, bounded collector integration and canonical event identity pass
[252 unique Java cases](../assessments/F3-E2-T4/engine-evidence-validation.json).
ST2 native stage checkpoints are selected next; ST3 workers and ST4 final actual
artifacts remain Planned. No current-scope defect is unassigned.

F3-E2-T4-ST2 is **Complete (scoped)**: native stage/expiry/search capture and
primitive callback/thread ownership pass [262 Java cases](../assessments/F3-E2-T4/native-stage-validation.json).
An interruption/lifecycle defect is repaired. The independently reproduced
native winning-attack payload is owned by F4-E1-T7 and prioritized next in its
own correction commit; then resume worker ST3 and actual artifact ST4.

F3-E2-T4-ST3 is **Complete (scoped)**: bounded primitive worker receipts,
existing fence/interrupt semantics and no task/observer/frame reachability pass
[295 unique Java cases](../assessments/F3-E2-T4/worker-validation.json).
ST4 actual clean-source artifacts are selected next; ordering/damage remains T5.


F3-E2-T4-ST4 and overall T4 are **Complete (scoped)**: the clean-source
[actual artifact receipt](../assessments/F3-E2-T4/actual-artifact-validation.json)
and [examples](../assessments/F3-E2-T4/actual-examples.json) show 18 observed
committed declaration closes, 126 reconciled evidence records and 34 returned
workers. Two question-budget partials remain explicit; no close is inferred.
Full/filtered data agree, old-reader refusal holds, and the same-case comparison
preserves all fields/order of 661 native events after eventIndex projection.
One game does not establish general determinism, CPU cost or policy strength.
**F3-E2-T5** ordering/damage recording is selected next, followed by T6's final
manifest/epic review. No combat training projection/readiness is delivered.

F3-E2-T5 selected subtasks: **F3-E2-T5-ST1** bounded return-aware capture and
contextual controller wrappers; **F3-E2-T5-ST2** actual Combat questions and
application/close; **F3-E2-T5-ST3** actual artifacts and scoped exit review.
The execution plan defines each deliverable and acceptance. ST1 is Complete
(scoped), with [367 Java cases](../assessments/F3-E2-T5/capture-validation.json);
ST2 is Complete (scoped), with [386 Java cases](../assessments/F3-E2-T5/application-validation.json),
and ST3 actual artifacts are Complete (scoped), preserving completed T4 behavior and the existing six-family
V2 schema. Final combat manifest remains T6; model-facing contract stays F2.


F3-E2-T5 is **Complete (scoped)**, including its
[actual artifact gate](../assessments/F3-E2-T5/actual-artifact-validation.json):
32 normal-game roots/154 evidence plus nine censored controlled-fixture roots/18
evidence cover all six types. Full/filtered data agree, original same-case native
engine events remain unchanged, and 515 Python cases pass. Final combat manifest/
Commander/unsupported/cutoff review is selected **F3-E2-T6**, not a readiness flip.

F3-E2-T6 selected subtasks: **F3-E2-T6-ST1** source/test/artifact and gap manifest
(Complete, scoped); **F3-E2-T6-ST2** bounded actual regular Commander diagnostics
(Complete, scoped); **F3-E2-T6-ST3** final scoped combat exit/hierarchy review (Complete, scoped).
The execution plan pins acceptance and retains model inputs/actions under F2.

The [combat diagnostic manifest](Combat-Diagnostic-Completion-Manifest.md) and
[review receipt](../assessments/F3-E2-T6/manifest-review.json) complete T6-ST1's
source/test/artifact audit; Commander validation and final exit remain ST2/ST3.

T6-ST2's [regular Commander receipt](../assessments/F3-E2-T6/commander-validation.json)
records one normal game, ten actual attack roots, 80 reconciled evidence records,
fixed-budget partials and explicit unexercised Commander block/damage branches.
ST3 final scoped exit is selected next; this is no benchmark or training approval.


T6-ST3 and the initial F3-E2 combat diagnostic epic are **Complete (scoped)**;
the [final manifest](Combat-Diagnostic-Completion-Manifest.md) owns the exit and
limitations. Selected next **F3-E3-T2** adds contextual priority ingress without
recording activation, following the existing reactive contracts. F3 as a whole
remains In progress: reactive and mulligan runtime are still outstanding.


F3-E3-T2 is **Complete (scoped)**: [129 unique Java cases](../assessments/F3-E3-T2/ingress-validation.json)
verify actual priority ingress/native/default dispatch, ordering and unchanged
legacy behavior. Selected next **F3-E3-T3** is paired bounded reactive parent/
reader/action/collector support; no reactive header or recording is active yet.

F3-E3-T3 selected subtasks: **F3-E3-T3-ST1** strict V2 reader/root ledger/mixed
artifact migration (Complete, scoped); **F3-E3-T3-ST2** narrow existing tracker input
(Complete, scoped); **F3-E3-T3-ST3** bounded native parent/collector/paired activation
(Complete, scoped); **F3-E3-T3-ST4** actual validation and scoped gap review (Complete, scoped).
The execution plan pins acceptance/current-version reconciliation. Native
candidate/stage/worker and planning-child evidence remains T4, manifest T5.


F3-E3-T3-ST1 is **Complete (scoped), reader only**:
[530 Python cases and 258 historical byte matches](../assessments/F3-E3-T3/consumer-validation.json).
Actual started execution links are distinct from unsupported planning children;
reactive rows remain diagnostic/outcome-ineligible and examples remain legacy-only.
ST2 existing-tracker preparation is selected next; producer activation stays ST3.

F3-E3-T3-ST2 is **Complete (scoped)**: the
[prepared-action input receipt](../assessments/F3-E3-T3/prepared-actions-validation.json)
records 133 passing Java cases, native execution/unknown origins and unchanged
tracker lifetime/alias rules. Prior publication Error cleanup was repaired under
F1-E1-T2-ST1 first. ST3 source/collector/paired activation is selected next.


F3-E3-T3-ST3 remains **In progress**. Its disabled root ledger, bounded capture,
prepared-alias publication and explicitly configured native lifetime increments
are delivered. [Native review](../assessments/F3-E3-T3/native-validation.json)
records 169 unique Java cases and repaired ownership/timing gaps. Trace adapter
setup/collector/run receipt/headers are selected next before paired activation;
ST4 actual artifacts and T4 source/worker/planning-child evidence remain separate.


**F3-E3-T4-ST1 — Complete (scoped), activation prerequisite:** primitive planning-child
suppression on the supported reactive coordinator and actual evaluation worker,
with finally restoration and entered/omittedUnsupported child accounting. Selected
before ST3 paired activation because the initial family must not label planning
callbacks as rules-state standalone choices. Depends on delivered inactive native
lifetime; remaining T4 source/stage/worker receipts still follow T3. This supplies
the reusable primitive marker needed by F3-E4-T4 and grants no child lineage/model
input permission. Actual callback/native-worker/exception/nesting/unmarked behavior
are acceptance; see the current execution plan for the bounded gate.

The [ST1 suppression receipt](../assessments/F3-E3-T4/planning-suppression-validation.json)
records 167 passing Java cases and a nine-failure/one-unmarked-control red check.
Actual coordinator/evaluation-thread callbacks, exception identity and cleanup
are covered. Resume paired ST3 activation; remaining T4 probes/worker receipts and
T6 lineage retain their ownership.


F3-E3-T3-ST3 is now **Complete (scoped), paired activation** after the separate
suppression and saturation repairs. The
[paired receipt](../assessments/F3-E3-T3/paired-activation-validation.json) records
133 passing Java cases and 530 Python cases. Actual native V2 and unchanged V1
transport, independent receipts/failure cutoffs and pre-start shuffle order pass.
**ST4 is selected next/In progress** for clean-source actual artifacts/strict
exports/compatibility. Remaining T4 source/stage/worker evidence and T5 final
manifest are still required; no general model permission or learning is enabled.


F3-E3-T3-ST4 and T3 are **Complete (scoped)**; the
[actual artifact review](Reactive-Paired-Artifact-Review.md) records 570 reactive
parents and six linked/resolved successful actions in two normal games, seven
accepted full/filtered pairs, an explicitly refused incomplete observer-failure
pair and sixteen old-reader header refusals. Unknowns and remaining ownership are
explicit. **F3-E3-T4-ST2 — selected/In progress:** recheck coordinator source points
and implement bounded stage/pass-cause evidence; candidate/check/worker receipts
remain separate subsequent T4 increments. No model or learning authority expands.

The selected [T4-ST2 coordinator plan](Reactive-Coordinator-Stage-Plan.md) fixes
source points, explicit ownership, bounded typed storage and null-cause discipline
before code. Implementation proceeds in separate storage, native-wiring and
actual-validation increments; no worker/root propagation or model permission.


**F3-E3-T4-ST2 is Complete (scoped).** The
[coordinator artifact review](Reactive-Coordinator-Artifact-Review.md) closes typed
512-unit/32-row source stages and known native pass causes, with 842 actual
parents and preserved heuristic return/event ordering. Candidate/check/worker
evidence and final T5 manifest remain required. **F3-E3-T4-ST3** is selected next
for the bounded remaining candidate/worker implementation design; it must settle
reservation, detached worker ownership, drain order and failure/null relationships
before their runtime increments. No input or learning permission expands.


**F3-E3-T4-ST3 is Complete (scoped), design only.** The
[candidate/worker implementation plan](Reactive-Candidate-Worker-Implementation-Plan.md)
defines remaining ST4 coordinator candidates, ST5 detached worker storage and
procedures, and ST6 worker assessments/causal integration/actual gate. ST4 is
selected next; full candidate coverage stays unavailable/partial until the
complete source scope and worker integration are reviewed. T5 final manifest
and T6 lineage retain separate ownership.

| Remaining T4 subtask | Contribution / current status |
| --- | --- |
| **F3-E3-T4-ST4** | Coordinator candidate storage/source points; Complete (scoped), including actual gate. |
| **F3-E3-T4-ST5** | Reserved detached worker bank, close/drain lifetime and actual native procedure receipts; Complete (scoped), procedure-only gate. |
| **F3-E3-T4-ST6** | Complete (scoped): permission, direct/worker assessments/checks, exact causal integration and final actual gate delivered. |

Acceptance, boundaries and required meaningful tests for each are defined in the
[implementation plan](Reactive-Candidate-Worker-Implementation-Plan.md). These
subtasks belong to T4; they do not rename T5's manifest or T6's lineage task.


**F3-E3-T4-ST4 is Complete (scoped)** after its
[actual coordinator candidate gate](Reactive-Candidate-Artifact-Review.md).
392 natural rows in three normal games remain explicitly partial across missing
heuristic/worker scope; native return/event ordering and strict paired exports
pass. A prior ST3 design omission is selected for repair before ST5: include
direct coordinator counterspell HEURISTIC assessments, assign their final
pre-bound/check wiring to ST6 and keep partial-coverage disclosures accurate.
ST5 and ST6 runtime remain Planned until this design repair completes.


ST3's [direct-counter/worker-phase design repair](Reactive-Candidate-Worker-Implementation-Plan.md#st3-prior-design-repair-direct-counter-source-and-staged-worker-activation)
is **Complete (scoped)**. ST6 owns direct coordinator plus worker HEURISTIC
assessments/checks/causality. **F3-E3-T4-ST5 is now selected/In progress**, first
inactive detached bank/pool storage, then procedure-only native activation with
zero unwired scalar slots, then its clean-source paired gate. Fixed control/slot
work, whole-lambda outcome and failure/late-close acceptance are specified before
code; no model/native policy or worker-termination scope is widened.


**F3-E3-T4-ST5 is Complete (scoped), procedure-only**, after its
[actual worker gate](Reactive-Worker-Artifact-Review.md): 735 native procedure
receipts in three normal games, preserved heuristic returned metadata/engine
order and strict paired exports. No worker scalar probe is enabled.
**F3-E3-T4-ST6 is selected/In progress**, first primitive permission cutoff design
and implementation across actual recording/copy/control/close transitions.
Direct counter/worker assessments/checks/exact null causality follow that separate
prerequisite; T5/T6/F2/F4 retain their existing ownership.


**F3-E3-T4-ST6 remains In progress.** Its permission prerequisite, direct counter
and native detached scalar/check/merge increments are delivered. The
[intermediate actual source gate](Reactive-Worker-Scalar-Artifact-Review.md) records
842 parents/4,120 candidate rows and 735 procedure receipts in three normal games,
eight linked successes and strict paired/old-reader validation. Candidate scopes
remain partial; exact current-helper final-null design/integration and the final
ST6 gate are selected next. T5 also inventories absent per-row helper identity;
a future model-facing join is F2-E3 design rather than an implicit schema change.


**F3-E3-T4-ST6 and T4 are Complete (scoped)** after the
[final source review](Reactive-Source-Completion-Review.md): 404 Java/530 Python
cases, 842 normal-game parents with scoped causes, 4,120 candidate rows, eight
linked successes, ten accepted paired exports, expected incomplete refusal and
22 old-reader refusals. Candidate projections remain partial and broader model/
planning/termination scope remains with its existing owners.

F3-E3-T5 selected subtasks (initial-family manifest, not new runtime authority):

| Subtask | Contribution / status |
| --- | --- |
| **F3-E3-T5-ST1** | Complete (scoped): source/branch/witness/compatibility/resource/retirement manifest, natural/controlled/unwitnessed matrix and owned limits; audit-found positive shortcut validation repaired under T4. |
| **F3-E3-T5-ST2** | Selected/In progress: final scoped initial reactive diagnostic exit, gap disposition, hierarchy and next concrete mulligan selection. No implicit child lineage/model input/domain readiness. |

The execution plan defines acceptance/evidence and the remaining scope boundaries.


**F3-E3-T5-ST1 is Complete (scoped).** The
[final manifest](Reactive-Diagnostic-Completion-Manifest.md) and
[receipt](../assessments/F3-E3-T5/manifest-review.json) own source/witness/version/
resource/retirement/eligibility evidence and remaining conditions. Its positive
preliminary-return validation gap was repaired first under T4, with 406 Java
cases passing. ST2 final scoped family/hierarchy review is selected next; F3 as
a whole still requires mulligan runtime and broader model authority stays F2.


## F3-E4-T2 completion / T3 consumer-first selection

[Ingress validation](../assessments/F3-E4-T2/ingress-validation.json) records 405
passing Java cases (11 game / 394 desktop), including 36 new actual service/rule/
controller cases. Pure requests/effective procedure snapshots and additive virtual
dispatch are implemented without recording/capability or continuation emission.
Actual raw London count timing, zero/free bottom, Houston forced branch, all-rule
rotation/free roles, shrinking procedures/scry, cancellation, mutation/alias and
native RuntimeException/Error behavior pass. Default switch handling is source-
reviewed; no unreachable-enum runtime claim. Review found no current-scope defect.

Selected T3 decomposition (separate reviewed commits): **F3-E4-T3-ST1** strict
consumer/procedure-artifact/accounting compatibility; **F3-E4-T3-ST2** inactive
bounded source-free recorder/pending frame and actual native callback adapter;
**F3-E4-T3-ST3** paired activation/shared receipts/full-filtered/old-reader gate.
ST1 is current; ST2/ST3 follow only after prior acceptance. T4 owns native policy
stages/planning suppression/engine continuation and scalar procedure facts; T5
owns the final natural/controlled manifest. F2 learning and F4 policy audits remain
separate. See the execution plan for included/excluded behavior and acceptance.


## F3-E4-T3-ST1 completion / earlier-scope cutoff check

The [consumer review](Mulligan-Consumer-Review.md) completes ST1 with 553 passing
Python cases, including 23 new module cases. Forty-three historical sources retain
300 exact artifact byte comparisons; six future-family full/filtered headers
refuse the old reader before artifacts. Strict family/path/count/batch/procedure/
accounting/transaction/spool behavior is delivered; source activation is still
ST2/ST3, actual engine evidence T4 and final native manifest T5. London raw keep
count interpretation and optional clock typing were hardened during this review.

Before T3-ST2, prioritize a possible earlier combat lifetime defect under existing
F3-E2-T3-ST2: temporary recording-off/controller replacement followed by restoration
may revive an old capture. Reproduce with the actual capture and shared State;
if confirmed, reuse the existing one-way engine permission tokens, assert no
post-cutoff work/health/publication and fresh future questions still function.
Keep its fix and meaningful tests separate from this consumer commit; then resume
the already specified mulligan source/frame item. No new model/policy is selected.


## Prior combat authority restoration repair / mulligan source resumed

Existing F3-E2-T3-ST2's [follow-up receipt](../assessments/F3-E2-T3/permission-followup-validation.json)
confirms and repairs authority restoration: nine red failures become 48/48 focused
green, with 539 selected Java regressions passing. Existing one-way permission
tokens prevent old combat reads/late health/terminal publication from reviving;
native callback/return behavior, noops and fresh shared-budget questions remain
intact. This closes an uncovered prior lifetime boundary, without rewriting
historical source/artifact claims or changing policy/schema/native worker control.
No further current-scope defect was demonstrated in the repair review.

Resume F3-E4-T3-ST2 inactive bounded source/frame. Its first reviewed increment
will implement actual original pre-play request/perspective gates, one shared
admission and bounded 512-work/64-item diagnostic capture, with monotonic authority
and separate callback/engine lifetimes. Recorder/pending-frame integration follows
under the same task before paired activation ST3; T4/T5/F2/F4 remain separate.


## F3-E4-T3-ST2 capture-core increment completion

The [core review](Mulligan-Capture-Core-Review.md) records 579 Java cases, including
40 new core cases. Gate/provenance, one shared ticket/work budget, bounded immutable
entry/result diagnostics, exact received-instance binding, cutoff/thread/failure
and callback-versus-engine identity are delivered without activation. Three
precommit review gaps (same-ID alias, late entry, retained whole request) are fixed;
root-free intrinsic identity and at most 64 callback-only bindings retain no
native hand after callback close. No demonstrated current-core defect remains.

ST2 remains In progress: recorder/pending-frame/native callback adapter is next,
with source/publication/ledger/reentrancy/factory closure gates. ST3 paired
activation, T4 native facts/paths and T5 actual manifest are still outstanding.
No new model/policy/campaign authority, runtime capability or trace messages.


ST2's separate [shared-accounting prerequisite](../assessments/F3-E4-T3/accounting-validation.json)
is Complete (scoped): general V2 factory/compatibility alias and exactly two finite
mulligan boundaries, with 225 Java cases and three same-JVM old-API byte comparisons.
No activation; recorder/pending-frame/native adapter is still the next ST2 work.

## F3-E4-T3-ST2 recorder completion / activation dependency

ST2 is **Complete (scoped), inactive**, following its
[recorder review](Mulligan-Recorder-Review.md): 629 Java cases, including 46 real
recorder cases. Exact native returns/failures, smart catch isolation, source and
writer-receipt distinction, root-free lease, one pending frame, paused retirement,
authority restoration and supported/refused perspective/format boundaries pass.
No demonstrated current-scope defect remains; no production capability is active.

Select **F3-E4-T4-ST1 — primitive mulligan planning suppression prerequisite**
(In progress) before ST3 activation. Reuse the existing primitive classification
around supported native keep/bottom callbacks with finally restore; nested
hypothetical selectors remain native-only/explicitly unsupported, with no State
or pseudo-choices. No Game/request/owner is added to a ThreadLocal. Validate real
nested selectors, original return/throw, failed start/retirement and cleanup;
preserve unmarked legacy capture and existing worker marker propagation. This is
the bounded T4 prerequisite; remaining native stages/procedure facts follow ST3.

F3-E4-T4-ST1 is now **Complete (scoped), inactive**:
[planning receipt](../assessments/F3-E4-T4/planning-suppression-validation.json),
58 focused cases (11 red before repair) and 679 Java regressions pass. Real
hypothetical selectors run once without metadata/State/pseudo-choice capture,
including missing start, native failure and retirement; cleanup restores ordinary
recording. Nested children retain the existing UNCLASSIFIED/unsupported accounting.
No current demonstrated defect remains. **F3-E4-T3-ST3 is selected next**, paired
activation and its actual writer/export/order/compatibility acceptance; remaining
T4 policy/procedure evidence is not closed by this prerequisite.

F3-E4-T3-ST3's [paired source/module increment](Mulligan-Activation-Review.md) is
**Complete (scoped)** with 802 Java / 553 Python cases, ten final module cases and
four strict exported native streams. Controller/collector/header/receipt and
authoritative retirement wiring is active together. A prior shared aborted-run
receipt defect is separately repaired under F2-E5-T2. **ST3/T3 remain In progress**
until the selected clean-source actual game/export/order/compatibility gate.
UNKNOWN policy path and absent engine close remain honest censored diagnostics;
native stages/procedure facts and the final manifest are still T4/T5.

F3-E4-T3-ST3 and T3 are now **Complete (scoped)** after the
[clean-source actual gate](../assessments/F3-E4-T3/actual-activation-validation.json):
two NORMAL seeded games, four natural KEEP callbacks, controlled native BOTTOM,
eight accepted/old-header-refused streams, three paired artifact comparisons and
1,267 exact original engine events against pre-activation controls. Initial
module/regression gates are 802 Java / 553 Python; ten module cases pass again
with the clean producer. No demonstrated current-scope defect remains. Native
paths/engine/procedure evidence and final all-rule manifest still belong to T4/T5.

Select **F3-E4-T4-ST2 — actual native policy stages** (In progress), first a
bounded source/binding inventory and implementation plan. Actual SMART/STANDARD/
SMART_FALLBACK branch facts must come from the existing native methods, with one
useSmartMulligan query, exact native virtual dispatch/fallback and no metadata
Runtime inside its catch. A one-use native invocation binding must prevent plain,
nested, foreign-thread or publisher-callback calls from borrowing a pending frame.
Use the original admission/work/evidence allowance, existing paths/wire/receipts,
finally cleanup and current retirement rules. Test real native success/fallback/
failure plus metadata Expired and missing-start/cutoff/ownership boundaries. T4's
engine close/move/forced/final facts follow as separately bounded work; do not
infer them from policy-stage or native callback completion.

The selected ST2 [native policy plan](Mulligan-Native-Policy-Plan.md) fixes actual
source points, one-use callback ownership, fixed bounds, failure isolation and
behavior-based native/collector validation before implementation.

ST2's [native policy source/module review](Mulligan-Native-Policy-Review.md) passes
838 Java cases (35 native policy / 11 collector). Original native behavior,
Runtime/Expired/Error distinctions, one-use ownership, bounds/retirement and
source-versus-writer receipt semantics pass. No current demonstrated defect;
ST2 remains In progress for clean-source actual/paired-export/order validation.

F3-E4-T4-ST2 is **Complete (scoped)** after its
[actual gate](../assessments/F3-E4-T4/native-policy-actual-validation.json): clean
native policy paths, 16 accepted/old-header-refused streams, seven paired artifact
comparisons and 1,267 original engine events equal to the control. Two NORMAL
games witness SMART keep naturally; controlled real native paths supply standard,
Expired fallback and Error. All rows still lack engine-close evidence and remain
censored. No demonstrated current defect remains.

Remaining bounded T4 items: **F3-E4-T4-ST3 — actual engine close and move-routine
continuations** (selected/In progress), and **F3-E4-T4-ST4 — forced/final scalar
procedure facts** (Planned). ST3 supplies actual rule-branch/keep/iteration/error/
cancel completion and movement return facts, with one original permit and exact
request identity after callback closure. ST4 supplies non-choice facts without
an invented callback/parent or new live hand traversal. Both retain existing wire,
limits, native behavior and separate acceptance/gap reviews. T5 still owns the
final all-rule/rare/resource/lifetime completion manifest.

ST3 follows the [engine continuation plan](Mulligan-Continuation-Plan.md): actual
typed service/rule ingress first, then bounded original-frame/collector evidence
and its actual export gate, each with independent review and commit boundaries.

ST3's [engine ingress increment](Mulligan-Continuation-Ingress-Review.md) is
Complete (scoped): 870 Java / 68 focused cases, with a review-found false second
error-close bug repaired before commit. Actual native contexts now identify
keep/selection/cancel/error/move-return/iteration boundaries. The collector bridge
is still the selected remaining ST3 increment; no new trace close/move fact or
ST4 procedure scalar is claimed by ingress alone.

## ST3 original-frame bridge source/module gate

The [continuation bridge review](Mulligan-Continuation-Bridge-Review.md) records
the completed source/module increment: **901 Java cases**, including 23 new
continuation units and eight actual service/collector cases. Twelve dirty-source
fixture streams export successfully; all four derived artifacts match for six
full/filtered pairs. Exact intrinsic identity, original remaining allowance,
reserved close, callback snapshot closure, root release even without publication,
reentrancy/cutoff and actual failed-write receipts pass. No current demonstrated
defect remains. **ST3 remains In progress** until the selected clean-source
actual/module/export/native-order gate; ST4 scalar facts are not yet activated.

## ST3 complete / ST4 selected

**F3-E4-T4-ST3 is Complete (scoped)** after its
[clean-source actual receipt](../assessments/F3-E4-T4/continuation-actual-validation.json):
producer `a28bb983c56`, eight actual module cases, two NORMAL games, sixteen
accepted/old-header-refused streams, eight equal full/filtered artifact sets,
and all 1,267 original native events equal to the policy-stage control (including
pre-start shuffles). Each question has its actual engine close; normal natural
rows lose operation censoring, while trainingReady stays false. Fixtures retain
their controlled-policy/administrative-timeout qualifications. No demonstrated
current defect remains.

Select **F3-E4-T4-ST4 — forced/final scalar procedure facts**, under the
[bounded plan](Mulligan-Procedure-Facts-Plan.md). Capture actual no-ask forced
selection and mirror final-hand event scalars without live hand traversal for
decisions-only output. These records have no choice ID, admission, callback/
evidence receipt or inferred selection/outcome. Review source/modules and then
clean-source paired/export/order evidence before completion. T5 final manifest
follows only after T4 completion; broader lineage and learning remain separate.

## ST4 scalar source/module completion / actual gate

The [scalar review](Mulligan-Procedure-Facts-Review.md) records **924 Java and
553 consumer tests** passing. A new paused-startup writer regression reproduced
permission acquisition after a disable/restore cutoff; pinning the original
permission before writing fixes it. The review repair is Complete; no current
demonstrated defect remains. Twelve new ingress and eleven collector cases test
actual units, including no live-card walk for decisions-only output, non-AI
participants, both fact-write failures and post-outcome finalization. Thirteen
dirty-source streams export with six matching five-artifact pairs. **ST4 remains
In progress** until its selected clean-source actual/module/game/export/order
gate. No choice IDs/admission/receipts, policy or learning authority were added
to procedure facts. T5 final manifest follows separately.

## ST4/T4 complete / final mulligan manifest selected

**F3-E4-T4-ST4 and T4 are Complete (scoped)** after the
[clean-source actual receipt](../assessments/F3-E4-T4/procedure-actual-validation.json):
producer `8b3eb81cc61`, nineteen real module cases, two NORMAL games, seventeen
accepted/old-header-refused streams, eight matching five-artifact full/filtered
sets and all 1,267 original native events equal to ST3 controls. Forced Houston
selection precedes its independent bottom question; final mirrors retain actual
event scalars and post-outcome censoring. No current demonstrated defect remains.

Select **F3-E4-T5-ST1 — final initial mulligan manifest/epic review** (In progress),
under the [manifest plan](Mulligan-Manifest-Plan.md). Preserve producer pins and
natural/controlled/unwitnessed distinctions; audit exact scope, branch/receipt/
compatibility/bounds/retirement evidence. Close the validation gap of an actual
pre-start administrative TIMEOUT artifact (consumer-only absence tests already
exist), and reconcile the stale active-item pointers in the plan/feature index.
Any demonstrated source defect returns to its current/prior owner before exit.
T6 broader lineage and F2/F4/F5 learning/benchmark choices remain separate.

## T5 pre-start actual-module acceptance

F3-E4-T5-ST1 closes its identified pre-start validation gap at the module level:
three actual Game/run/collector cases (both/full-only/filtered-only) preserve
TIMEOUT, emit no invented start/question/procedure facts, allocate no input State,
retire native frames and keep zero observed receipts with unknown opportunities.
Four precommit streams export with absent start mapping and empty choices,
examples and procedure artifacts. The active-item pointers were reconciled in
the preceding plan update. No production change or current defect is required.
Commit this validation increment independently, then rerun clean-source artifacts
and finish the pinned source/witness/bounds/retirement/epic manifest. T5 remains
In progress; no broader lineage, learning or benchmark scope is activated.

## Initial mulligan/F3 diagnostic completion

**F3-E4-T5-ST1, T5 and initial F3-E4 are Complete (scoped)** after the
[final manifest](Mulligan-Diagnostic-Completion-Manifest.md) and
[receipt](../assessments/F3-E4-T5/manifest-review.json). The final source/witness/
transport/unknowns/bounds/retirement review found no unassigned current defect.
Three new actual pre-start cases/four clean accepted and old-header-refused
streams close the absence-validation gap; startup mapping and opportunities stay
unknown, with no example/choice/procedure invented. Production still matches
`8b3eb81cc61`: the 924-case Java gate and 553 consumer cases remain current;
three new focused cases are additional, not a fictional single-suite rerun.

F3's initial inventory/combat/reactive/mulligan diagnostic milestone is now
Complete (scoped). T6 broader lineage, F2 learning contracts, F4 baseline audits/
benchmark design and F5 objective/pilot retain their explicit owners. No current
recording defect blocks the next design work. **F4-E1-T1 benchmark-charter design**
is next in feature order; actual population/arms/resources/precision remain
choices, with no campaign or model authority inferred from diagnostic completion.

## F3-E4-T7: migrate the canonical upstream keep-count convention

**Planned, contract migration required.** Merged upstream #13098 changes the
keep callback from total London tuck count to cards still pending if kept. Our
v1 diagnostic contract explicitly labels received London counts RULE_TUCK_TOTAL.
Deliver a bounded native/carrier/header/reader/legacy migration design before
implementation; do not silently relabel pending zero as total two or repin old
artifacts. Validate old v1 alongside new declared semantics, old-reader refusal,
actual two-redraw raw inputs, no-start headers, unchanged scalar procedure facts,
bounds/identity/lifetime and human/controller dispatch. Keep the current local
controller compatibility correction until that migration is selected. No new
model permission or join is authorized; this is separate from T6 lineage.
