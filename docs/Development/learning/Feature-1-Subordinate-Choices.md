# F1: Record subordinate choices

**Status: Complete (scoped).** The audited recording families and their supporting
integrity work are delivered. This status covers the boundaries named below;
it does not claim every Forge chooser or a complete legal-action space.

**Outcome:** an analyst can identify the observed chooser, operation/stage,
offered diagnostic alternatives, actual return and supported commitment/execution
links without reconstructing a choice from the final game state.

The [top-level roadmap](../Simulation-Learning-Roadmap.md) owns feature order.
Existing recording contracts and evidence remain authoritative for their
versions; the IDs here provide a durable feature/epic/work-item hierarchy.

## Feature contract

Include original main-phase parent records, audited standalone/nested choices,
target/entity/zone/spell selections, modes, numeric/X and payment observations.
Preserve whether a record describes a selector, preparation/outer operation,
cached result or final application. Record missing/truncated/unsupported data
explicitly. A recommendation is not a committed target, an execution is not a
successful effect, and matching IDs do not create an unobserved causal origin.

This feature does not certify model-facing action domains or feature permission
(F2), add combat/reactive-priority/mulligan decision families (F3), establish a
learning benchmark (F4), or implement policy inference/training (F5). Those
features consume its evidence. Raw diagnostic alternatives may be heuristic
subsets and are not an engine legal-action mask.

**Feature acceptance for the delivered scope:** each named family preserves
callback-once/results/exceptions; identifies chooser/stage and actual selection
where observed; retains bounded immutable payloads and explicit unknowns;
supports validated full/filtered export; and preserves engine event order,
including initial shuffles before `GAME_STARTED`. Additional families require
new scoped work rather than reopening completion as an unbounded promise.

## F1-E1: Observe the chooser and choice lifecycle

**Contribution:** establish who performed the observed operation and when its
callback started/returned, including standalone callbacks with no parent.
**Status: Complete (scoped).** The deliverable is the implemented parent/choice
lifecycle contract and original-controller instrumentation, not a count of all
possible engine invocations.

**Acceptance:** start/terminal records join within the correct run/game scope;
parent/action/evaluation ownership is explicit or unknown; disabled/copied/closed
paths do not acquire unrelated frames; failures remain visible; the original
callback executes once with its original result/exception.

| Work item | Status and delivered scope | Evidence / dependency |
| --- | --- | --- |
| F1-E1-T1: Observe original chooser/stage and standalone lifecycle | Complete (scoped). Existing adapters emit original choice starts/returns and preserve chooser/stage, null/declined/error results and explicit parent links. They do not fabricate a main-phase parent for an unrelated callback. | [Decision-record contract](../Simulation-Decision-Records.md#standalone-subordinate-choice-lifecycles). Source-denominator accounting is owned by F2-E5-T2. |
| F1-E1-T2: Seal callback and publication scopes correctly | Complete (scoped). Assessment attribution, bounded parent preparation and publication/registration distinguish admitted work from late completion; ownership cannot migrate to a later decision. | [Assessment-context hardening](../Simulation-Assessment-Context-Hardening.md), [parent metadata](../Simulation-Parent-Metadata-Hardening.md), [publication hardening](../Simulation-Parent-Publication-Hardening.md). Input timing/permission is F2-E1. |

## F1-E2: Record target/entity and mode selections

**Contribution:** retain the alternatives and actual selections used by audited
targeting and mode paths, so later committed facts can be related to observed
decisions without guessing their origin.
**Status: Complete (scoped).** The deliverable covers the named observed pools,
controller operations and mode plans; it does not enumerate every legal target
set, every mode combination or every card-specific handler.

**Acceptance:** distinguish offered/definition indices, duplicates, null/empty
returns, changed/abandoned plans and bounded prefixes. Explicit target additions
and final search applications retain provenance; copied or rebuilt plans without
a proved origin remain unknown. Entity identity association alone grants no
model permission to use pool membership/count/order; that is F2-E3.

| Work item | Status and delivered scope | Evidence |
| --- | --- | --- |
| F1-E2-S1: Inspect observed target and entity selections | Complete (scoped). As a trace analyst, follow audited damage/removal/draw/attachment pools, controller effect/zone/spell selections and final search target applications with actual chooser and result. Original options are observed once, not regenerated after the callback. | [Targets and explicit provenance](../Simulation-Decision-Records.md#observed-subordinate-target-planning-choices), [Monte Carlo target application](../Simulation-Decision-Records.md#monte-carlo-target-operation-provenance), [entity operation](../Simulation-Multi-Entity-Operation.md), [zone operation](../Simulation-Zone-Operation-Contract.md), [named/typed variants](../Simulation-Named-Typed-Zone-Selections.md), [moving-zone variants](../Simulation-Moving-Zone-Selections.md), [spell selectors](../Simulation-Spell-Ability-Choice-Contract.md). |
| F1-E2-S2: Inspect offered and selected mode plans | Complete (scoped). As a trace analyst, distinguish observed mode offers, definition indices and stored/returned plans, including repeats, empty/null/unmapped results and target-preservation limits. | [Mode records and limitations](../Simulation-Decision-Records.md#mode-choices), [mode boundary integration](../Simulation-Mode-Input-Context.md). Mode entry/view capture is primarily F2-E1-T1; received mode bounds are F2-E2-T1. |

**F1-E2-T1 — Optional choices during resolution.** Sacrifice is the first case. In the
F4-E2-T1-ST12 Isshin game with the Doctor in seat 3, Fandaniel resolved
at event 6242. The owner lost eight life, from 13 to five. Events
6237–6240 describe the trigger controller's payment. They cannot say
whether the opponent saw any eligible creatures or what the opponent
selected. The V22 payment picker observes a different method.

The observation covers SacrificeEffect's
optional confirmation and PlayerControllerAi.choosePermanentsToSacrifice.
Distinguish no eligible cards, declined confirmation, empty proposal,
a proposed card and the resulting zone change. Verify the actual chooser
and controller separately, including several opponents making different
choices for one resolution. Exercise both ordinary and immediately
lethal life loss with the native effect. Preserve existing policy and
payment observations. The [visibility review](Optional-Resolution-Choices.md#visibility-and-binding-review)
restricts the first adapter to diagnostic use. The shared lifecycle and the sacrifice-specific adapter ship with the strict reader.

| Item | Deliverable and acceptance |
| --- | --- |
| F1-E2-T1-ST1 | Complete (scoped), [reusable operation design](Optional-Resolution-Choices.md). Checked confirmation, selection, application, repeated choices and bypasses against source. |
| F1-E2-T1-ST2 | Complete (scoped), [writer and reader design](Optional-Resolution-Choices.md#writer-and-reader-contract). Includes refusal, cutoff, error and compatibility rules. |
| F1-E2-T1-ST3 | Complete (scoped). [Native optional sacrifice and strict reader](Optional-Resolution-Choices.md#native-operation-review). Includes original dispatch, masking, loss of binding and cutoff tests. |
| F1-E2-T1-ST5 | Complete (scoped), prioritized before ST4. [Interruption review](Optional-Resolution-Choices.md#interruption-review) preserves the native interrupt and completion status while withholding partial answers. |
| F1-E2-T1-ST4 | Complete (scoped). [Live trace review](Optional-Resolution-Choices.md#live-trace-review) matched 13 operations across both streams, verified legacy exports and checked the disabled path. |

### F1-E2-T2 · Identify commander return choices

**Deferred design after reference calibration.** [F4-E4-T1-ST57](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st57--classify-the-default-confirmation-warning)
reproduced a generic confirmation warning during the rule 903.9a
state-based action. The warning omits the mode and game context.
If selected, design how to distinguish owner, source zone, offer,
answer and actual destination in the original game while excluding
rollout decisions. Separate this path from replacement effects and
optional sacrifice during resolution. Require evidence for declined,
accepted and bypassed offers and review visibility before capture.
Do not infer an answer from a warning or change the AI default.

## F1-E3: Record numeric/X, payment and repeated-operation choices

**Contribution:** distinguish proposed quantities, actual selector returns,
successive picks and payment/execution facts rather than inferring a decision
from spent mana, retained cards or an equal final X value.
**Status: Complete (scoped).** The deliverable is typed diagnostic observation at
the audited numeric, payment and operation boundaries.

**Acceptance:** preserve supplied ranges/options and unknown domains; represent
zero, duplicates and unavailable metadata honestly; keep outer operations,
inner picks, retained results and actual payments distinct; never label an
automatic routine as an independently observed source choice. Missing semantic
units or complete domains prevent F2 readiness, not retention of honest telemetry.

| Work item | Status and delivered scope | Evidence |
| --- | --- | --- |
| F1-E3-S1: Inspect numeric/X choices and actual assignments | Complete (scoped). As a trace analyst, see observed number/range requests, selected values and common X/draw/damage refinements without inventing unobserved alternatives or a causal link from equal values. | [Numeric/X recording](../Simulation-Decision-Records.md#numeric-and-x-choices), [maximum-X entry](../Simulation-Max-X-Calculation-Contract.md), [Draw entry](../Simulation-Draw-Policy-Calculation-Contract.md), [Damage entries](../Simulation-Damage-Policy-Calculation-Contract.md). Their permitted request/input contracts are primarily F2-E2-T1. |
| F1-E3-S2: Inspect payment and repeated-choice proposals | Complete (scoped). As a trace analyst, distinguish card-pool picks, count choices, sacrifice/discard/exile stages, automatic mana routines and final payment facts. Repeated operation/pick histories retain their declared overlap and caps. | [Payment observations](../Simulation-Decision-Records.md#payment-choices), [payment boundary inventory](../Simulation-Payment-Boundary-Inventory.md), [sacrifice picks](../Simulation-Sacrifice-Pick-Contract.md), [discard batches/picks](../Simulation-Discard-Batch-Contract.md), [exile ranking](../Simulation-Exile-Ranking-Contract.md). |

## F1-E4: Preserve execution links and trustworthy trace/export delivery

**Contribution:** make recorded choices durable enough for downstream analysis:
explicit links survive supported copies, failures and retirement, and malformed
or incomplete data cannot silently become a healthy report.
**Status: Complete (scoped).** Supporting hardening is assigned here rather than
presented as another top-level feature. Asynchronous output and simultaneous
rules mutation remain separate capabilities.

**Acceptance:** distinguish selection, execution attempt, stack entry, resolution
and administrative finish; retain original engine ordering and nullable/legacy
coverage; reject contradictory IDs; preserve failures/censoring; release declared
links on authoritative lifetime transitions; preserve detached payloads and
bounded/scalable CLI processing.

| Work item | Status and delivered scope | Evidence |
| --- | --- | --- |
| F1-E4-T1: Link selections to execution and finalized engine facts | Complete (scoped). Action IDs, actual ability/stack identities, explicit target origins and finalized target/mode/X/payment facts retain their separate meanings. Derived effects do not inherit an unselected action's identity. | [Execution](../Simulation-Decision-Records.md#selected-action-execution), [engine references](../Simulation-Decision-Records.md#references-on-engine-events), [finalized facts](../Simulation-Decision-Records.md#finalized-targets). |
| F1-E4-T2: Harden correlation, lifetime and export integrity | Complete (scoped). The bounded HARD assessment/follow-ups, synchronous emission-time capture, classified removals, failure visibility and spooled CLI preserve the existing wire/order contract. Subtasks below retain primary ownership of those historical repairs. | [Coupling assessment and current implementation](../Simulation-Trace-Coupling-Assessment.md), [remaining-hardening design and delivered scope](../Simulation-Trace-Hardening-Design.md), [exporter guide](../../../tools/decision-records/README.md). |
| F1-E4-T3: Keep identifiers representable across long runs | Complete (scoped). Engine/event numeric identifiers use the documented signed 64-bit representation; compound IDs remain strings and uniqueness remains run/game scoped. This is compatibility hardening, not a claim of infinite resources. | [Identifier widths](../Simulation-Identifier-Widths.md). |
| F1-E4-T4: Detach published text/numeric values correctly | Complete (scoped). Valid surrogate pairs survive text-prefix truncation; custom/mutable numeric leaves become validated immutable spellings. The Java concrete-type/identity compatibility change is explicit. | [Unicode fix](../Simulation-Input-Text-Unicode-Hardening.md), [numeric compatibility review](../Simulation-Numeric-Compatibility-Assessment.md). Cost/reuse measurements are F2-E6. |

**F1-E4-T5 — Shared typed transient engine contexts** — **Complete (scoped), bounded extension**
beyond completed historical F1 integrity. Contribution: support explicit combat/
mulligan continuation witnesses through one engine-only synchronous context API,
without growing family-specific Game methods or retaining live requests in async
events. [Contract](Engine-Observation-Context-Contract.md). No gameplay/schema
activation is part of the seam. Dependencies: current synchronous emission and
failure/retirement behavior. Acceptance: actual Game dispatch/failure/close/async
payload tests preserve original EventBus events/order and plain observers.

- **F1-E4-T5-ST1 — Complete (scoped), design:** shared context boundary, additive
  default observer hooks, ownership/failure/no-op/null behavior and migration.
- **F1-E4-T5-ST3 — Complete (scoped), design repair:** independently compilable
  marker root and family-owned closed variants, unknown metadata unsupported;
  fixes the original sealed-root prerequisite cycle before ST2.
- **F1-E4-T5-ST2 — Complete (scoped):** [implemented shared engine seam](../assessments/F1-E4-T5/validation.json),
  128 selected Java cases pass (11 new actual Game boundary cases plus existing
  trace/retirement/startup checks and contextual shuffle/start variant); no AI
  dependency, recorder activation, arbitrary maps, new registry or UI protocol.

F3-E2-T2 depends on this seam for combat-specific ingress; F3-E4 owns mulligan
request/variant/lifecycle contracts. This delivered extension does not reclassify
the completed initial F1 families or duplicate their delivered hardening.

Historical engineering subtasks of F1-E4-T2:

| Subtask | Status / contribution |
| --- | --- |
| F1-E4-T2-ST1 | Complete (scoped): HARD-001 dependency/lifetime/format assessment and evidence-backed architecture recommendation. |
| F1-E4-T2-ST2 | Complete (scoped): HARD-002/003/006/007 copy-lineage, authoritative/classified retirement, synchronous emission-time capture and bidirectional join repairs. Initial open findings and later implementation are distinguished in the linked assessment. |
| F1-E4-T2-ST3 | Complete (scoped): HARD-004/005 exceptional-run export, incremental validation/materialization and disposable SQLite spool. The CLI spool is not an execution-time gameplay database. Dataset eligibility semantics are F2-E4; benchmark scoring is F4. |
| F1-E4-T2-ST4 | Complete (scoped): collector translation/subscriber/write failure visibility, writer-close error preservation and [startup/timeout termination hardening](../Simulation-Startup-Termination-Hardening.md). Current engine startup paths are covered; unrestricted concurrent rules mutation is not claimed. |

## Closure and remaining ownership

Existing evidence is linked rather than retested or relabeled by this planning
change. Further existing-family recording defects belong to the relevant F1
epic; a newly found model input/permission/domain problem belongs to F2, and a
new combat/reactive/mulligan family belongs to F3. F4 owns experimental scoring
and campaign validity; F5 owns the learned policy and training objective.

No new F1 implementation task is selected merely because additional coverage is
possible. A proposed extension needs a concrete missing behavior, named owner,
scope and acceptance evidence before it enters the active execution plan.

**F1-E1-T2-ST1 — Complete (scoped), prioritized follow-up:** preserve the existing
unstarted-only rollback when parent emission throws Error, while rethrowing the
exact Error and retaining synchronously started ownership. Discovered during
F3-E3-T3-ST2 review; the execution plan selects actual publisher/tracker red/fixed
regressions before resuming the new adapter. No native decision/schema change.

[Publication-Error validation](../assessments/F1-E1-T2/emitter-error-validation.json)
reproduces both stale-unstarted cases and verifies 27 publication cases plus 93
relevant regression cases after repair. Original Error propagation and started
ownership remain intact. No current follow-up defect remains unassigned; resume
F3-E3-T3-ST2's separate bounded adapter increment.
