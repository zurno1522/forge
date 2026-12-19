# F2: Define the training input/action contract

**Status: Complete (scoped), initial DRAW_COUNT_REQUEST_V1 contract.** V30 native
request binding, V31 permitted hand-limit input and scoped eligibility/export are
implemented and reviewed. The [completion review](Draw-Count-Family-Completion-Review.md)
checks this feature's gate against evidence. Broader decision-family contracts
remain separate future scope; general exports retain `trainingReady=false`.

**Outcome:** a consumer can determine, for a specifically supported decision
family, which inputs it may use, what the offered actions mean, how a selected
action binds to the captured state/engine operation, and whether a recorded
example meets that family's declared contract.

The [top-level roadmap](../Simulation-Learning-Roadmap.md) owns feature order.
This feature converts trustworthy F1 telemetry into a scoped learning interface.
It does not implement a neural model, inference fallback, training objective or
trainer (F5), define a campaign's statistical evaluation protocol (F4), or expand
combat/reactive/mulligan recording (F3).

## Feature contract and completion gate

Completion is per declared supported family and version, with named exclusions.
It does not require perfect recall, a complete Markov state or all Magic cards,
but the supported scope must be sufficient for the claimed learning task.
Unknowns remain unknown. Full trace/deck manifests, later reveals and outcomes
must not repair an unavailable earlier feature or enter model inputs implicitly.

For the initial supported scope, deliver an approved input/action specification,
a producer/consumer gap matrix, implemented required gaps, positive/negative
fixtures, and a readiness decision that rejects unsupported examples. Preserve
legacy formats and recorded partial data. No global readiness flip follows from
a captured context, callback success, a legal execution or a completed benchmark.

## F2-E1: Permitted observations, perspective and timing

**Contribution:** identify what the chooser could know at the actual boundary,
with truthful rules/planning state, current-role identity and missingness.
**Status: Complete (scoped), initial native draw family.** Bounded views and the
versioned family input allowlist are implemented; broader family inputs remain
outside this scope.

**Deliverable:** the permitted-view specification and a family-specific feature
allowlist covering public/own information, supplied disclosures, relevant stack
state, omissions and identity lifetime.

**Acceptance:** record chooser/control perspective and independent entry timing;
freeze detached values before the identified selection; distinguish planning
working state and cached/application results; preserve hidden-world invariance;
keep unsupported control/history contexts unavailable; and document which fields
are features versus diagnostics. Raw engine IDs/timestamps are not model keys.

| Work item | Status and scope | Evidence / dependency |
| --- | --- | --- |
| F2-E1-T1: Implement the bounded permitted-view foundation | Complete (scoped). COV-002/004 foundations and audited timing/visibility hardening provide partial own/public views, stack/resolving inputs, delivered facts and current diagnostic associations. V29 retains their bounded semantics. | [Observation contract](../Simulation-Observation-Contract.md), [initial implementation](../Simulation-Input-Context.md), [stack inputs](../Simulation-Stack-Input-Context.md), [bindings](../Simulation-Context-Bindings.md), [independent target entry](../Simulation-Target-Entry-Context.md), [nested planning inputs](../Simulation-Nested-Target-Context.md), [search entry/view](../Simulation-Search-Input-Context.md), [mode entry/view](../Simulation-Mode-Input-Context.md). |
| F2-E1-T2: Specify the selected family's model input/perspective contract | Complete (scoped), design only. [Draw-count input contract](Draw-Count-Input-Contract.md) defines exact permitted components, local associations/collection meaning, timing, missingness and tagged LIMITED/UNLIMITED hand-limit semantics. | Source evidence and positive/negative cases distinguish inactive numeric maxima, hidden ordering and unavailable inputs. No new capture or readiness is delivered. E2/E4 own effect sufficiency and eligibility. |
| F2-E1-T3: Capture the chooser's effective hand-limit input | Complete (scoped); [V31 capture/reader](../Simulation-Chooser-Hand-Limit-Input.md) passes 460 selected Java tests and 480 Python tests with real output/legacy checks. ST1 specifies planned V31 policy.chooserHandLimit / coverage.chooserHandLimit and HAND_LIMIT omissions at admitted native draw requests only. | Acceptance: finite signed values, unlimited with no inactive numeric feature/getter, frozen entry, off/copy/closed bypass, two/three work units, failure isolation and V31 producer/consumer/legacy tests. Preserve callback/result/exception/RNG/order and budgets. [Input design](Draw-Count-Input-Contract.md#hand-limit-meaning-and-capture-design), [wire contract](Draw-Count-Interface-Version-Contract.md#v31-separate-effective-chooser-hand-limit). |


**F2-E1-T4 — Define the combat learning-input contract** — **Planned**, later
family scope. F3-E2's [diagnostic wire contract](Combat-Wire-Implementation-Contract.md)
deliberately omits inputContext and freezes raw requests/stages only. Specify
permitted own/public state, local entity bindings, pre-mutation timing, budget
and version placement; coordinate received-constraint/action-domain/eligibility
decisions with F2-E2/E3/E4 before implementation. Acceptance: concrete supported
combat tuple, hidden-world/order invariance, diagnostic-versus-feature allowlist,
complete/refused example specifications and meaningful producer/reader test plan.
No V31 draw permission or raw combat ID/order automatically becomes a feature.
This future contract does not reopen the completed initial draw-family scope or
block F3's explicitly diagnostic recording delivery.


**F2-E1-T5 — Define the reactive learning-input contract** — **Planned**, later
family scope. The [reactive lifecycle contract](Reactive-Lifecycle-Wire-Contract.md)
records diagnostic source/check/result facts while omitting observation and
inputContext. Specify permitted own/public stack/priority state, pre-planning
timing, local ability/action bindings, partial-history/alternative-cost semantics
and versioned inputs with F2-E2/E3/E4 constraint/domain/eligibility owners.
Acceptance: concrete supported tuple and allowlist, hidden-world/target-planning
invariance, positive/refused examples and meaningful producer/reader tests before
model eligibility. Raw IDs/opinions, final targets and outcome metadata are not
features by default. This does not reopen the completed draw-family scope or
block the explicitly diagnostic F3 implementation proposal.

**F2-E1-T6 — Define the mulligan learning-input contract** — **Planned**, later
family scope. The [mulligan diagnostic contract](Mulligan-Wire-Implementation-Contract.md)
omits inputContext; raw hand IDs/order, native hidden-library scoring and full
trace manifests gain no model permission. Specify own-hand representation,
known-deck derivation (if justified), rule/count semantics, pre-mutation timing,
local batch actions and F2-E2/E3/E4 eligibility/version decisions. Acceptance:
concrete supported tuple/allowlist, hidden-order/opponent-hand invariance,
positive/refused examples and behavior-based producer/reader validation plan.
No earlier/later hand reconstruction, default draw-profile permission or global
readiness flip. Separate future scope beyond completed DRAW_COUNT_REQUEST_V1.

**F2-E1-T7 — Design reusable card/deck role representations** — **Planned design**,
from the user's [scope discussion](Benchmark-Scope-Decisions.md). Contribution:
specify representations that may support transfer across similar cards/decks
without leaking information or duplicating existing native classifiers. Audit
engine definitions, DeckPlan/CommanderPlan/ComboPlan and permitted static/contextual
attributes; compare multi-role tags and future learned representations. Own-deck,
public and hidden-opponent information must remain explicitly distinguished.
Deliver a versioned representation proposal, provenance/visibility boundaries,
contextual-role/unknown cases and meaningful validation design before any new
capture/model input. No card taxonomy implementation, embedding architecture,
new eligibility or demonstrated generalization is selected. Depends on the
selected F5 family/objective and relevant F2 capability for runtime adoption;
F4-E2-T1 owns deck-family partition/leakage rules, not this representation.

**F2-E1-T8 — Specify opponent knowledge and belief inputs** — **Planned design**, from the user's [familiar-pod clarification](Benchmark-Scope-Decisions.md#familiar-pod-knowledge-and-uncertainty).
Contribution: represent general format/commander knowledge, pregame disclosures,
optional personal familiarity and current observations without upgrading uncertain
or stale knowledge to hidden-state facts. Pickup-game modelling must work without
an opponent identity or previous encounters; public claims and private memories
have distinct provenance, audience and uncertainty.
Deliver observer-local provenance, current-versus-historical semantics, permitted
prior sources, uncertainty/staleness and update/forgetting rules, plus versioned
capability/refusal boundaries before runtime inputs. Distinguish deck membership,
current location and inferred likelihood. No full hidden-list/hand/order lookup,
shared private knowledge, automatic eligibility or memory architecture is selected.
Acceptance: changed decks and stale/wrong memories, equivalent-information policy
comparisons, private/public observer separation and future-information refusal
are specified for actual-module validation. F4-E2-T1 owns familiarity conditions,
history partitions and any cross-game adaptation schedule; F5-E1-T1 owns eventual
learning updates. Existing diagnostic captures are not promoted by this task.

COV-003 typed-request receipt implementation has its primary home in F2-E2-T1;
this epic reuses it as a dependency. Privacy/timing-specific repairs remain in
F2-E1-T1, including
[off-path history masking](../Simulation-Entity-Off-Masking-Hardening.md),
[zone-origin diagnostics](../Simulation-Zone-Origin-Diagnostic-Hardening.md) and
disclosure association/retirement checks. General dispatch/export integrity has
its primary home in F1-E4.

## F2-E2: Received constraints and effect semantics

**Contribution:** make the actual question and its units/roles interpretable,
without confusing heuristic proposals, cached values and engine legal bounds.
**Status: Complete (scoped), request-only native draw semantics.** The typed
caller/chooser/quantity contract is implemented and tested. Complete effect
graphs, actual draws and strategic/objective sufficiency are not claimed.

**Deliverable:** supported family request schemas and required effect/context
meaning, including quantity units, optionality, repetitions and history where
applicable. A received bound is not automatically a complete legal range.

**Acceptance:** preserve exact original request values and actual entry state;
distinguish outer totals, per-pick bounds, prior returns and retained results;
use explicit unsupported/ambiguous semantics; never derive a preselection input
from its later result. Required semantics must be proved for the chosen family.

| Work item | Status and scope | Evidence / dependency |
| --- | --- | --- |
| F2-E2-T1: Capture audited request/planning/progress inputs | Complete (scoped). V3 and V5–V28 typed requests, outer operations, role collections, received totals, prior-pick histories and named X/payment/calculation entries describe their actual boundaries. These do not grant every pool model permission or complete effect semantics. | [Typed prompts](../Simulation-Prompt-Input-Context.md), [mode bounds](../Simulation-Mode-Request-Contract.md), [repeated choice contract](../Simulation-Repeated-Choice-Contract.md), [zone request/progress](../Simulation-Zone-Request-Contract.md), [spell parameters](../Simulation-Spell-Ability-Request-Contract.md), [remaining callback inputs](../Simulation-Remaining-Callback-Input-Contract.md), [payment inventory](../Simulation-Payment-Boundary-Inventory.md), [V28 calculation entry](../Simulation-Damage-Policy-Calculation-Contract.md). |
| F2-E2-T2: Audit semantic sufficiency for the chosen family | Complete (scoped), revised design. The [scope decision](Draw-Count-Request-Scope-Decision.md) selects exact native draw-count request semantics with declared partial observation. Caller/unit/role/bounds and current executing-request binding are required; absence of replacements/linked effects and a complete effect graph are not claimed. | The earlier [restricted audit](Draw-Count-Semantics.md) and blocker remain historical evidence. Source-backed positive/negative cases define a concrete native request family, not certified runtime examples or learning strength. Native wrapped/subability/repeated callbacks require their own witness/view; no whole-operation/history guarantee. F4/F5 assess objective sufficiency/usefulness. |

## F2-E3: Model-facing action domains and safe bindings

**Contribution:** turn a permitted request into a defined selectable domain whose
options bind unambiguously to state/engine operations. Keep rules legality,
affordability, heuristic filtering and observed candidate coverage separate.
**Status: Complete (scoped), initial native draw domain/binding.** F2-E3-T1's
audit, V30 request binding and scoped family gate are complete.
Diagnostic option associations are implemented under F2-E1-T1; independent
entity/mode pool grants remain outside this initial family. Its input/action
validation is delivered by F2-E4-T3.

**Deliverable:** a scoped action specification with feature-safe option meaning,
binding/ambiguity rules, stale-action handling requirements and an explicit
coverage claim. The specification may define a verified restricted domain; it
must not call an observed heuristic shortlist the full legal-action mask.
F5 implements inference/execution adaptation against that specification.

**Acceptance:** define the domain's origin and permitted use; explain pass/no-op,
duplicates and unknown/truncated pools; separate diagnostic join IDs from model
identities; specify replay/execution binding and required fresh engine checks;
reject invalid/unsupported selections without inventing an earlier choice.

### F2-E3-T1: Audit and specify the next training-contract slice

**Status: Complete (scoped), design only.** The
[audit and first-scope proposal](Training-Contract-Audit.md) delivers all four
subtasks below, with [source/test evidence](../assessments/F2-E3-T1/source-audit.json).
It originally recommended a restricted self up-to draw-count scope. The
[current request-only decision](Draw-Count-Request-Scope-Decision.md) supersedes
its stronger effect restrictions and resolves the dependency designs.
This task produces a concrete design and
readiness/gap inventory, not code for a learner or an automatic implementation
queue. Its output recommends one bounded initial family and identifies decisions
still requiring project-owner review.

| Subtask | Contribution / required output |
| --- | --- |
| F2-E3-T1-ST1 | Inventory existing family/boundary/version semantics from producer and consumer contracts: timing, chooser, received request, observation components, actual alternatives/returns and known loss categories. Distinguish implemented evidence from requirements only. |
| F2-E3-T1-ST2 | Build a per-family readiness matrix: allowed inputs, effect meaning, option-domain origin/permission, bindings, completeness/ambiguity and lifecycle/outcome eligibility. Mark each requirement proved, missing or unsupported and link evidence. |
| F2-E3-T1-ST3 | Recommend one initial supported scope with reasons, excluded contexts, bounded dependencies and unresolved decisions. Do not select a family merely because many records exist, or imply all other families must become complete first. |
| F2-E3-T1-ST4 | Draft the scoped input/action contract and acceptance examples; assign each actual implementation gap to one feature/epic/task and state dependencies. Link F4 benchmark questions and F5 adapter requirements without implementing them. |

**Exit criteria:** a reviewable recommendation, field/domain/eligibility matrix,
positive and negative example specifications, and a bounded owned follow-up
list. Unknowns and tradeoffs are explicit; no runtime or training-readiness
change is bundled into completion of this design task.

**F2-E3-T2: Implement the selected domain/binding contract — Complete (scoped),
V30 native request/domain binding.** ST1 design and ST2/ST3 producer/reader are
complete. [Runtime validation](../Simulation-Native-Draw-Request-Input.md) records
441 selected Java cases, 476 Python tests, legacy bytes
and actual controlled smoke output. This is not full-family certification.
F2-E1-T2 and F2-E4-T2 designs are complete; F2-E1-T3's hand-limit capture is complete; scoped eligibility/capability
validation is now delivered by F2-E4-T3. No F2 task is currently active.
The [request-scope decision](Draw-Count-Request-Scope-Decision.md) defines the
typed native caller witness and value binding. Acceptance includes producer/consumer compatibility,
exact bounds, invalid-return retention, permission/binding tests and unchanged
callback/RNG/event ordering, not just report schemas.

| Subtask | Status / concrete deliverable | Acceptance and dependencies |
| --- | --- | --- |
| F2-E3-T2-ST1 | Complete (scoped), design only. [Interface/version contract](Draw-Count-Interface-Version-Contract.md) selects engine-owned NumberChoiceContext / chooseNumberWithContext, V30 typed received parameters, V31 chooser-only hand limit and opt-in derived export. | Preserves plain/map/non-AI/subclass dispatch; one native recorder/callback; strict profile/role/range and permission-refusal checks; no new ambient state/IDs. Hand-limit/reader ownership and release order are explicit. |
| F2-E3-T2-ST2 | Complete (scoped); native V30 producer implemented. [Validation](../assessments/F2-E3-T2-ST2/validation.json): initial 128/425 overlapping case runs; [ownership follow-up](../assessments/F2-E3-T2-ST2/ownership-followup.json) fixes receiver borrowing and passes 441 selected cases, including 16 draw-count cases. Reader support accompanies publication. | Follow ST1's exact native-class/shared-helper and legacy-subclass fallback. Actual direct/wrapper/subability dispatch, role/range/null/mismatch/copy/closed/failure tests; no inferred family, clamping, hidden query or duplicate callbacks. The carrier binds arguments, not asynchronous freshness tokens. |
| F2-E3-T2-ST3 | Complete (scoped). V30 reader, strict receipt/projection rules and report/coverage support. [Validation](../assessments/F2-E3-T2-ST3/validation.json): 476 Python tests; legacy bytes retained; actual full/filtered and engine-control checks pass. | Exact receipt/projection/actor/range and stage/basis refusal; strict legacy/unknown-version behavior, coverage/report updates and unchanged old artifacts. ST2 alone must not be consumed by an old reader. V31 producer/consumer hand-limit extension belongs to F2-E1-T3; derived eligibility/export to F2-E4-T3. |

**F2-E3-T3 — Optional resolution choice visibility.** Complete for
[design review](Optional-Resolution-Choices.md#visibility-and-binding-review).
The first optional sacrifice adapter may describe only verified diagnostic
evidence from the chooser's perspective. A visible source cannot authorize
pool membership or answer disclosure. Further model permissions and
training eligibility remain outside this task.

## F2-E4: Scoped example eligibility and versioned data contracts

**Contribution:** make it possible to accept/reject a specific recorded example
for a declared learning task without silently upgrading partial/legacy data.
**Status: Complete (scoped), initial native draw family.** Versioned validity
gates and the opt-in ledger/manifest are implemented, with refused rows retained
and generic readiness unchanged.

**Deliverable:** versioned per-family eligibility and compatibility rules,
including permitted inputs/actions, source completeness, ambiguity, failure,
timeout/post-outcome handling and provenance. F4 owns how an experiment scores
and reports eligible games; F5 owns its optimization/reward/training objective.

**Acceptance:** unsupported/legacy absence stays unknown; administrative forced
draws are not draw rewards; incomplete/censored events do not acquire invented
labels; duplicate/cross-game joins fail; readiness is proved for the named family
and version rather than inferred from record presence or the eventual winner.

| Work item | Status and scope | Evidence / dependency |
| --- | --- | --- |
| F2-E4-T1: Validate schema, lifecycle and export compatibility | Complete (scoped). Existing readers validate supported versions, identity consistency, lifecycle/censoring and legacy bytes while preserving trainingReady=false. This is not a certified learning dataset. General exporter hardening/spooling is owned by F1-E4-T2. | [Export/eligibility behavior](../../../tools/decision-records/README.md), [context schema](../Simulation-Input-Context.md), [completeness requirements](../Simulation-Context-Bindings.md#per-family-completeness-contract). |
| F2-E4-T2: Design versioned family eligibility | Complete (scoped), revised design. [Draw-count eligibility](Draw-Count-Eligibility.md) specifies capability/version gates, native caller-witness refusals, compatibility, value/lifecycle checks and optional outcome association under request-only semantics. | Conditional positive/negative specifications reuse actual reader invariants. V30 supplies the native witness and V31 the hand limit; scoped capability/export validation still follows in F2-E4-T3. Replacements/linked consequences alone are not rejection criteria; no runtime readiness changes. |
| F2-E4-T3: Implement scoped eligibility and derived family export | Complete (scoped); [runtime contract](../Simulation-Draw-Count-Family-Export.md) and [completion review](Draw-Count-Family-Completion-Review.md): 498 Python tests, genuine 8 accepted / 4 refused, full/filtered/default/historical compatibility and transactional checks. ST1 specifies optional --family draw-count-request-v1 with schema-1 draw-count-requests.jsonl / draw-count-manifest.json; reuse the existing spool. | Follow [eligibility gates](Draw-Count-Eligibility.md) and [exact output/migration contract](Draw-Count-Interface-Version-Contract.md#reader-migration-and-optional-derived-output): real-unit gates, reason counts, actual chooser, invalid-return retention, legacy/default compatibility, strict version refusal and all-artifact transactional preflight/publication. No global readiness flip or mandatory outcome label. |

F2-E4-T3 is decomposed in the [implementation plan](Draw-Count-Export-Implementation.md):
F2-E4-T3-ST1 implementation decisions (Complete scoped, design),
F2-E4-T3-ST2 row validator/unit tests (selected next),
F2-E4-T3-ST3 CLI/transactional integration, and
F2-E4-T3-ST4 actual producer/positive-population validation, and
F2-E4-T3-ST5 native provenance-type repair found during ST2 (complete), and
F2-E4-T3-ST6 explicit non-AI chooser refusal found during ST4 (immediate).
Review each increment.

## F2-E5: Coverage, invocation accounting and sustained availability

**Contribution:** explain which observed inputs are available, deliberately
sampled, omitted or unknown, so incomplete collection is not mistaken for a
complete training population.
**Status: Complete (scoped).** The deliverables are observed denominators,
bounded source/collector receipts and V29 admission—not universal callback counts
or sustained-game completeness.

**Acceptance:** reconcile only declared unsaturated scopes; preserve explicit
unknown uninstrumented/missing-parent totals; distinguish sampled omissions,
budget exhaustion, unsupported inputs and failures; preserve callbacks, RNG,
privacy and authoritative close. Do not derive unbiased example probabilities
from an admission denominator alone.

| Work item | Status and scope | Evidence |
| --- | --- | --- |
| F2-E5-T1: Report observed input coverage | Complete (scoped): COV-001 denominators, components, omission reasons and boundary/turn attribution with explicit unknown complete-example/unobserved-choice counts. | [Coverage definitions and report validation](../Simulation-Coverage-Reporting.md). |
| F2-E5-T2: Account for original-controller capture/publication | Complete (scoped): COV-001A plus retained-parent target/search ledgers distinguish invocation/capture phases, callback outcomes and collector receipts without a global invocation registry. | [Standalone accounting](../Simulation-Invocation-Accounting.md), [target ledger](../Simulation-Target-Capture-Accounting.md), [search ledger](../Simulation-Search-Capture-Accounting.md). |
| F2-E5-T3: Design, measure and implement bounded admission | Complete (scoped): COV-008 evidence, prefix-default V29 receipts and optional deterministic hash-four admission preserve fixed capture allowances and engine RNG independence. This does not certify every late-game view. | [Sustained availability design](../Simulation-Sustained-Availability-Design.md), [production contract](../Simulation-Production-Admission-Contract.md), [optional implementation](../Simulation-Optional-Hash-Admission.md). |

F2-E5-T2's [failed-finalization follow-up](../assessments/F2-E5-T2/abort-accounting-validation.json)
is Complete (scoped): an actual written combat choice exposed lost shared ledger
receipts when finalization failed. Shared and reactive snapshots now merge
independently in finally, preserving the original failure/ABORTED status and
incomplete scope. The regression fails before repair; 23 focused actual
combat/run/collector/reactive cases pass afterward, including simultaneous
snapshot failures and normal/timeout status/idempotence. No schema, native policy,
event-order or broader denominator claim changes. F3 mulligan activation remains
a separate item; this repair is validated without its new headers.

F2-E5-T3 has three completed historical engineering subtasks:
**ST1** controlled/native availability and policy experiments
([controlled](../Simulation-Admission-Experiment-Assessment.md),
[native](../Simulation-Native-Admission-Assessment.md)); **ST2** prefix V29
metadata ([assessment](../Simulation-Prefix-Admission-Assessment.md)); **ST3**
optional hash-four integration ([validation](../Simulation-Optional-Hash-Admission.md)).
Their stable full IDs are F2-E5-T3-ST1, F2-E5-T3-ST2 and F2-E5-T3-ST3.
F4 consumes these cohorts as historical evidence, not duplicate completed runs.

## F2-E6: Bounded capture cost and ownership evidence

**Contribution:** keep the observation contract practical and correctly scoped
by measuring capture cost, shared storage and retirement rather than silently
dropping inputs or charging the reachable engine as observation overhead.
**Status: Complete (scoped checkpoint set); further research Deferred.**
No performance implementation is currently selected by the remaining research.

**Deliverable:** source-pinned cost/compatibility assessments and typed fenced
ownership/lifetime evidence, with explicit profiler limits and triggers for later
work. These are supporting F2 tasks, not additional top-level features or
learning benchmarks. Runtime fixes for Unicode/numeric detachment are F1-E4-T4.

**Acceptance:** preserve represented information, callback behavior, engine
ordering and full/filtered parity; name allocation/CPU/reachable-byte scopes;
deduplicate shared identities; report incomplete graphs honestly; distinguish
controlled operations, real games, sampled boundaries and exact peaks. T1–T4 constitute the delivered checkpoint set. T5–T8 are deferred extensions,
not unfinished requirements for that scoped completion. They do not block a
learning contract unless its actual resource criteria require them.

| Work item | Status and contribution | Evidence |
| --- | --- | --- |
| F2-E6-T1: Attribute observation production costs | Complete (scoped): OPT-001 phase attribution and subsequent representative pipeline/profile cost gates separate projection, ordering, freezing, publication and writer work, healthy versus unavailable/failure paths. | [Phase assessment](../Simulation-Observation-Cost-Assessment.md), [V29 controlled costs](../Simulation-V29-Controlled-Cost-Assessment.md), [pipeline costs](../Simulation-V29-Pipeline-Cost-Assessment.md), [hash cost gate](../Simulation-Hash-Four-Candidate-Cost-Assessment.md). |
| F2-E6-T2: Preserve bytes with bulk string emission | Complete (scoped): OPT-004's production-writer change has exact-byte/error/native compatibility evidence. It is not a universal game-speed claim. | [Encoder assessment](../Simulation-String-Encoder-Assessment.md). |
| F2-E6-T3: Reuse trusted detached containers | Complete (scoped): OPT-002 lowers repeated-copy allocation with independent mutation tests and explicit first-copy/CPU tradeoffs. Ordinary unmodifiable wrappers remain untrusted. Later numeric hardening has its own F1 owner. | [Trusted-reuse assessment](../Simulation-Trusted-Freeze-Assessment.md). |
| F2-E6-T4: Validate CPU/resource and owner/lifetime checkpoints | Complete (scoped): the V4 workload checkpoint and completed subtasks below provide separate scopes and source receipts; they do not establish exact peaks, full heap ownership or neural training performance. | [V4 workload assessment](../Simulation-V4-Workload-Assessment.md), [follow-up protocol](../Simulation-Observation-Followup-Protocol.md). |
| F2-E6-T5: Attribute CPU/JIT variability | Deferred. Resume only for an actionable matched performance question; preserve controls and measure diagnostic overhead. | [CPU reassessment and triggers](../Simulation-Observation-CPU-Reassessment.md). |
| F2-E6-T6: Repeat on an independent host | Deferred. Requires another independently measured host/JDK/layout and the fixed workload/control protocol; another JVM on this host is insufficient. | [Remaining protocol](../Simulation-Observation-Followup-Protocol.md). |
| F2-E6-T7: Design exact transient-peak measurement | Deferred research. Define ownership/root/liveness semantics and demonstrate the protocol before claiming all-instant peaks; current reachable/allocation counters are insufficient. | [Memory contract](../Simulation-Observation-Memory-Contract.md), [VM capability limits](../Simulation-Observation-Followup-Protocol.md). |
| F2-E6-T8: Reconsider construction/canonical-ordering optimization | Deferred/conditional OPT-003. Requires a demonstrated material benefit and hidden-world/order invariance; no new runtime change is selected. | [Optimization plan](../Simulation-Observation-Optimization-Plan.md). |

Completed subtasks of F2-E6-T4:

| Subtask | Scope and evidence |
| --- | --- |
| F2-E6-T4-ST1 | Within-host matched CPU/warmup/order calibration; unchanged-control variation remains explicit. [Assessment](../Simulation-Pipeline-Calibration-Assessment.md). |
| F2-E6-T4-ST2 | Named boundary/root sharing and retirement. [Assessment](../Simulation-Observation-Memory-Assessment.md). |
| F2-E6-T4-ST3 | Populated stack/resolution identity lifetimes. [Assessment](../Simulation-Stack-Identity-Memory-Assessment.md). |
| F2-E6-T4-ST4 | Typed collector/accounting fields and shared counters. [Assessment](../Simulation-Collector-Owner-Memory-Assessment.md). |
| F2-E6-T4-ST5 | Parent/attempt/provenance, counter/direct/overlapping controlled lifetimes and bounded marker traversal. [Assessment](../Simulation-Parent-Lifetime-Memory-Assessment.md). |
| F2-E6-T4-ST6 | CPU-priority reassessment with explicit deferral; this is a completed decision, not completed CPU/JIT attribution. [Decision](../Simulation-Observation-CPU-Reassessment.md). |
| F2-E6-T4-ST7 | Native heuristic/Monte Carlo process-resource cohort; completed comparative evidence, not the formal F4 learning benchmark. [Assessment](../Simulation-Native-Resource-Cost-Assessment.md). |

## Current execution boundary

F2 is Complete (scoped) for the initial DRAW_COUNT_REQUEST_V1 input/action
contract, per [feature-gate review](Draw-Count-Family-Completion-Review.md).
F2-E4-T3 and its ST1–ST6 increments are complete, including the current-item
provenance and non-AI repairs. No F2 implementation is active. Broader families
require their own selected contracts; general trainingReady remains false.
OptionalDraw audit and F3 source inventory are complete (scoped); F3 family
design is current. F2-E1-T4 is a later combat learning contract, not active capture. F4 campaigns and F5 implementation remain gated.
