# Forge learning: five-feature design and work hierarchy

This is the durable project entry point. The five features retain their agreed
order and purpose. Epics explain the capability each feature needs; stories or
engineering/design tasks are created when there is concrete work, with subtasks
only where useful. These are repository design records, not external tickets.

The bounded V30 native draw-request batch and V31 chooser hand-limit input
are complete (scoped); [V30](Simulation-Native-Draw-Request-Input.md) and
[V31](Simulation-Chooser-Hand-Limit-Input.md) record their evidence.
The [initial native draw-family contract](learning/Draw-Count-Family-Completion-Review.md)
is now Complete (scoped), including opt-in eligibility/export and actual examples. The linked design hierarchy
does not authorize implementing every planned epic. Use the
[current execution plan](learning/Execution-Plan.md) to identify selected work,
then follow the [planning and gap-review rules](learning/Plan-Governance.md).

Read the [project summary and complete task register](learning/Project-Summary.md)
for a snapshot of all five features, the matched Commander results and open work.

## Feature status and design files

| Feature / priority | Outcome | Status and current boundary |
| --- | --- | --- |
| [F1 — Record subordinate choices](learning/Feature-1-Subordinate-Choices.md) | Observe who chose, actual offered diagnostic alternatives/returns and supported commitment/execution links. | **Complete (scoped)** for audited target/entity/mode/numeric/X/payment families and recording integrity. The [optional sacrifice adapter](learning/Optional-Resolution-Choices.md#live-trace-review) passed full and filtered trace review. Its output remains diagnostic. |
| [F2 — Define the training input/action contract](learning/Feature-2-Training-Contract.md) | Specify permitted model inputs, action meaning/domains/bindings and scoped example validity. | **Complete (scoped), initial DRAW_COUNT_REQUEST_V1 only.** Native domain/binding, permitted V31 inputs and scoped eligibility/export pass the feature gate. Broader families remain separate scope; general exports stay trainingReady=false. |
| [F3 — Expand decision coverage](learning/Feature-3-Decision-Coverage.md) | Observe combat, reactive-priority and mulligan decisions rather than only their final engine facts. | **Complete (scoped), initial diagnostics.** Inventory, combat/reactive/mulligan native recording, paired consumers, actual artifacts and final manifests are delivered. Broader lineage and safe learning contracts remain separately owned; diagnostics stay trainingReady=false. |
| [F4 — Establish learning benchmarks](learning/Feature-4-Learning-Benchmarks.md) | Define reproducible, fair baseline/held-out comparisons with seat/budget/status/uncertainty rules. | **In progress: charter proposal delivered.** F4-E1-T1 inventory/options/draft are Complete (scoped), design only. Four-player regular Commander and initial known decks/matchups are selected; containment approach accepted. The four-seat H/MC comparator, paired analysis and development runner are implemented at their declared scopes. Single-slot and managed campaign recovery passed on the reviewed WSL2 stack. The [two benchmark purposes](learning/Commander-Corpus-and-Rotation.md#benchmark-purpose) allow familiar challenge development while balanced-pod qualification continues. Reference budgets, split review and held-out execution remain. |
| [F5 — Build a narrow learned pilot](learning/Feature-5-Narrow-Learned-Pilot.md) | Train/version/run one supported policy component with engine legality and heuristic fallback, then evaluate it. | **Planned; prerequisite work blocked.** No learner or trained policy has been built. This remains the last feature. |

## Epics and what each contributes

The feature files define scope, deliverables, dependencies, acceptance and the
actual work-item trees. This summary is navigation, not a second status registry.

| Feature | Epic | Contribution to its feature |
| --- | --- | --- |
| F1 | F1-E1: chooser and lifecycle | Establish the real chooser, operation/stage, start and terminal ownership. |
| F1 | F1-E2: target/entity and mode selections | Preserve actual observed alternatives and selection/commit distinctions. |
| F1 | F1-E3: numeric/X, payment and repeated operations | Distinguish proposals, quantities, picks, retained results and payment facts. |
| F1 | F1-E4: execution links and trustworthy trace/export | Keep correlation, immutable delivery, failures, ordering and scalable export reliable. |
| F2 | F2-E1: permitted observations, perspective and timing | Establish what the chooser could know at the identified boundary. |
| F2 | F2-E2: received constraints and effect semantics | Establish what question/amount/roles/progress the decision actually concerns. |
| F2 | F2-E3: model-facing domains and safe bindings | Define authorized selectable options and their state/engine meaning. |
| F2 | F2-E4: example eligibility and data versioning | Accept/reject examples under a declared capability without upgrading partial data. |
| F2 | F2-E5: coverage/accounting/availability | Describe omissions, sampled inputs, losses and unknowns with honest denominators. |
| F2 | F2-E6: bounded capture cost and ownership evidence | Make the declared capture practical and measure its actual supported resource/lifetime scope. |
| F3 | F3-E1: family/boundary inventory | Identify genuine decisions, operations, repairs and bypasses before recording them. |
| F3 | F3-E2: combat choices/declaration provenance | Explain attack/block/order/damage decisions and later engine repair/commit. |
| F3 | F3-E3: reactive priority and passes | Explain response/pass decisions outside the existing parent phase/stack scope. |
| F3 | F3-E4: pregame keep/mulligan/bottoming | Explain opening-hand choices with deliberate pregame identity/export lifetimes. |
| F4 | F4-E1: charter/baseline comparators | Specify the question, comparison arms, resource policy and claims. |
| F4 | F4-E2: held-out corpus and seats | Prevent split leakage and favorable seat/opponent selection. |
| F4 | F4-E3: evaluation eligibility/metrics | Make status handling, reliability, scoring and uncertainty explicit. |
| F4 | F4-E4: campaign execution/reporting | Bind settings/source/artifacts and account for every scheduled result. |
| F5 | F5-E1: bounded scope/objective | Select a supported learning problem and justified supervision/update objective. |
| F5 | F5-E2: engine adapter/fallback | Apply a policy to a current request with legality, deadlines and observable fallback. |
| F5 | F5-E3: training/checkpoint lifecycle | Turn eligible data into explicit, reproducible policy updates and loadable versions. |
| F5 | F5-E4: qualification/bounded rollout | Verify real control, failure paths and the predeclared held-out result. |

## How completed and future work fit

A concrete path already delivered is
**F1 → F1-E4 → F1-E4-T2 → F1-E4-T2-ST2**: recording → trustworthy correlation →
HARD integrity work → supported copy/retirement/emission-time repairs. Another is
**F2 → F2-E6 → F2-E6-T4 → F2-E6-T4-ST5**: training-contract feasibility → resource
scope → lifetime checkpoints → controlled parent/provenance measurement.

The completed design-audit path is
**F2 → F2-E3 → F2-E3-T1 → F2-E3-T1-ST1–ST4**: establish a model-facing action
contract by auditing actual evidence, preparing a readiness matrix, recommending
one bounded scope and specifying a contract with owned gaps. The
[audit/proposal](learning/Training-Contract-Audit.md) is **Complete (scoped), design
only**. Conditional self up-to draw count is the working scope for the selected
F2-E1-T2 / F2-E2-T2 / F2-E4-T2 dependency designs. The
[input specification](learning/Draw-Count-Input-Contract.md) and
[eligibility design](learning/Draw-Count-Eligibility.md) are complete (scoped).
The [request-only scope decision](learning/Draw-Count-Request-Scope-Decision.md)
completes F2-E2-T2's revised design: prove the current draw request, keep partial
observation and outcome uncertainty explicit, and retire the unproved
absence-of-replacements restriction. No runtime population is certified.
F2-E3-T2-ST1's [interface/version contract](learning/Draw-Count-Interface-Version-Contract.md)
is complete (scoped): typed request V30, chooser hand-limit V31 and opt-in
derived exports have explicit seams/ownership. The V30 ST2/ST3 implementation
batch is now complete (scoped), with typed native requests and strict reader
support. V31 hand-limit capture/reader and F2-E4-T3 scoped eligibility/export are complete;
the initial-family feature gate is reviewed. General trainingReady stays false.

The earlier F3-E4-T3-ST2 inactive mulligan recorder/capture increment is
[Complete (scoped)](learning/Mulligan-Recorder-Review.md), with 629 Java cases.
Primitive planning suppression and paired ST3 controller/collector/header recording
are Complete (scoped), including clean-source actual game/export/order validation.
Actual native policy, engine continuations and scalar procedure facts are now
also delivered. The [initial mulligan manifest](learning/Mulligan-Diagnostic-Completion-Manifest.md)
closes T5 and initial F3 diagnostic coverage; no learning policy is activated.

The [legacy work map](learning/Legacy-Work-Map.md) assigns existing COV/HARD/OPT
capabilities to primary work items. Technical contracts and measured evidence
retain their original revisions/limits. Completing a design, recording a fact,
passing an integration fixture or measuring a profiler graph cannot silently
close a broader feature or make learning examples ready.

F4-E1-T1's [benchmark charter proposal](learning/Benchmark-Charter-Draft.md) is
delivered (scoped), with execution decisions still open. F3's branch and
family designs follow their applicable F2 contracts; F5 remains last and blocked
on its required earlier milestones. Any change to that sequence/scope is a plan
decision before implementation, not an implicit consequence of finishing a
supporting optimization sublist.

## Plan maintenance

Use [Plan-Governance](learning/Plan-Governance.md) for status, decomposition,
selection, completion review and gap assignment. Use the
[work-item template](learning/Work-Item-Template.md) when a new concrete story/task
is needed. Keep implementation and design outcomes separate, give shared work
one primary home, and keep current scope in the execution plan so future work
does not depend on recovering this chat history.
