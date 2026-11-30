# Existing work: primary homes in the feature hierarchy

This is a navigation/backfill map, not a new delivery claim. The owning feature
file defines each completed story/task's exact acceptance, scope and evidence.
Historical COV/HARD/OPT IDs and commits are preserved. A document can explain
several dependencies; the completed implementation itself has one primary home.
Links from other features consume that work rather than count it again.

## Choice recording, correlation and operational integrity

| Existing capability / technical records | Primary story/task | Contribution and limit |
| --- | --- | --- |
| [Standalone choice lifecycles and chooser/stage records](../Simulation-Decision-Records.md#standalone-subordinate-choice-lifecycles) | F1-E1-T1 | Observe start/return/error and actual ownership at audited callbacks, including choices with no main-phase parent. This is not all game invocations. |
| [Parent capture/publication boundaries](../Simulation-Parent-Capture-Boundaries.md), [metadata hardening](../Simulation-Parent-Metadata-Hardening.md), [publication hardening](../Simulation-Parent-Publication-Hardening.md), [assessment closure](../Simulation-Assessment-Context-Hardening.md) | F1-E1-T2 | Keep admitted callback/capture/publication lifetimes correct through timeout, closure and reentrancy; feature-input semantics remain F2 dependencies. |
| [Target and committed-operation provenance](../Simulation-Decision-Records.md#observed-subordinate-target-planning-choices), entity/zone/spell selection records | F1-E2-S1 | Record actual offered prefixes, chooser and selections, preserving unknown or changed origins. The V6–V18 input extensions are owned by F2 rather than duplicated here. |
| [Mode choice records](../Simulation-Decision-Records.md#mode-choices) | F1-E2-S2 | Distinguish offered indices, stored/returned plans and repeated modes. Input/request semantics are dependencies, not complete legal combinations. |
| [Numeric and X records](../Simulation-Decision-Records.md#numeric-and-x-choices) | F1-E3-S1 | Record observed ranges/options and actual values/refinements. Bounds are not automatically full legal domains or effect meaning. |
| [Payment and repeated-operation records](../Simulation-Decision-Records.md#payment-choices) | F1-E3-S2 | Distinguish payment proposals, picks, returns and engine payment facts. Do not infer activation/payment causation from identity equality. |
| [Selected execution and engine-event references](../Simulation-Decision-Records.md#selected-action-execution), finalized targets/modes/X/payment facts and Monte Carlo final-target operations | F1-E4-T1 | Join recommendation, selected action, actual execution and supported resolution facts. Summaries do not become per-candidate search values. |
| HARD-001–007: [coupling assessment](../Simulation-Trace-Coupling-Assessment.md), [remaining hardening implementation](../Simulation-Trace-Hardening-Design.md), [exporter](../../../tools/decision-records/README.md) | F1-E4-T2 | Emission-time correlation, copy lineage, retirement, exceptional-run consistency and disk-spooled validation/export. Design/prototype limits remain attached to their original evidence. |
| [64-bit identifier widths](../Simulation-Identifier-Widths.md) | F1-E4-T3 | Maintain run/game-scoped joins and integer compatibility; raw IDs remain outside model features. |
| [Unicode boundary fix](../Simulation-Input-Text-Unicode-Hardening.md) and [numeric compatibility hardening](../Simulation-Numeric-Compatibility-Assessment.md) | F1-E4-T4 | Keep published values detached and writable with visible failures. Custom-number Java identity/type compatibility changes remain explicit. |

## Observation and training-contract foundation

| Existing capability / technical records | Primary story/task | Contribution and limit |
| --- | --- | --- |
| [Observation contract](../Simulation-Observation-Contract.md), [initial input profile](../Simulation-Input-Context.md), COV-002 [stack inputs](../Simulation-Stack-Input-Context.md), COV-004 [current/disclosure associations](../Simulation-Context-Bindings.md) | F2-E1-T1 | Supply bounded permitted observations and known associations. Captured partial views and diagnostic bindings do not certify model-facing option membership or learning readiness. |
| COV-003 [typed prompt constraints](../Simulation-Prompt-Input-Context.md) and COV-005 [boundary audit](../Simulation-Planning-Boundary-Audit.md) | F2-E2-T1 | Establish received-input semantics and truthful entry/planning classifications for audited families. |
| COV-006 [standalone target entry](../Simulation-Target-Entry-Context.md), [nested target](../Simulation-Nested-Target-Context.md), [search input](../Simulation-Search-Input-Context.md), [mode input](../Simulation-Mode-Input-Context.md) | F2-E1-T1 | Freeze represented inputs at the actual audited boundary; preserve legacy timing as unknown. |
| V5 [mode bounds](../Simulation-Mode-Request-Contract.md), V6 [outer entity operations](../Simulation-Multi-Entity-Operation.md), V7 [entity history](../Simulation-Entity-Selection-History.md) | F2-E2-T1 | Represent received bounds/progress independently of later results; bounded history is not general perfect recall. |
| V8 [zone requests](../Simulation-Zone-Request-Contract.md), [engine sequence inventory](../Simulation-Engine-Zone-Sequence-Boundaries.md), V9 [outer zone operations](../Simulation-Zone-Operation-Contract.md), V10 [child progress](../Simulation-Zone-Pick-Progress-Contract.md), V11 [named/per-type](../Simulation-Named-Typed-Zone-Selections.md), V12 [Heist/Draft](../Simulation-Moving-Zone-Selections.md) | F2-E2-T1 | Establish the audited request/operation/selector distinctions without reconstructing omitted choices or hidden history. |
| V13 [spell-ability selection](../Simulation-Spell-Ability-Choice-Contract.md), V14 [typed requests](../Simulation-Spell-Ability-Request-Contract.md), V15 [spell progress](../Simulation-Spell-Pick-Progress-Contract.md), V16 [remaining callback inputs](../Simulation-Remaining-Callback-Input-Contract.md) | F2-E2-T1 | Add specific received inputs and bounded progress; these profiles are not a universal action representation. |
| V17 [trigger preparation](../Simulation-Trigger-Preparation-Input-Contract.md), [copy targets](../Simulation-Copy-Target-Input-Contract.md), V18 [received role collections](../Simulation-Received-Role-Collections.md) | F2-E2-T1 | Preserve operation roles and timing for supported callbacks, including deliberate unsupported cases. |
| COV-007 [payment boundary inventory](../Simulation-Payment-Boundary-Inventory.md), V19 [floating mana](../Simulation-Mana-Pool-Request-Contract.md), V20 [sources](../Simulation-Mana-Source-Input-Contract.md), V21 [card-payment requests](../Simulation-Card-Payment-Request-Contract.md), V22 [sacrifice](../Simulation-Sacrifice-Pick-Contract.md), V23 [discard batches](../Simulation-Discard-Batch-Contract.md), V24 [discard picks](../Simulation-Discard-Pick-Contract.md), V25 [exile ranking](../Simulation-Exile-Ranking-Contract.md) | F2-E2-T1 | Represent the audited resource/request/iteration boundaries; a payment fact is not an inferred legal alternative. |
| V26 [max-X calculation](../Simulation-Max-X-Calculation-Contract.md), V27 [Draw policy](../Simulation-Draw-Policy-Calculation-Contract.md), V28 [Damage policy](../Simulation-Damage-Policy-Calculation-Contract.md) | F2-E2-T1 | Extend current calculation inputs and decision meaning at named seams, retaining family and semantic gaps. |
| [Origin hardening](../Simulation-Zone-Origin-Diagnostic-Hardening.md), [entity off-path masking](../Simulation-Entity-Off-Masking-Hardening.md) | F2-E1-T1 | Keep diagnostic origins, received inputs and private/history permissions distinct during the corresponding family implementation. |
| Versioned input validation, legacy/full/filtered compatibility and existing [censoring/export rules](../../../tools/decision-records/README.md) | F2-E4-T1 | Validate existing schema/data facts. Future family certification remains F2-E4-T2; the current global trainingReady flag stays false. Generic exporter mechanics remain primarily F1-E4-T2. |
| COV-001 [coverage reporting](../Simulation-Coverage-Reporting.md) | F2-E5-T1 | Report observed denominators, omissions and unknowns without treating missing captures as empty inputs. |
| COV-001A [invocation accounting](../Simulation-Invocation-Accounting.md), [parent target accounting](../Simulation-Target-Capture-Accounting.md), [parent search accounting](../Simulation-Search-Capture-Accounting.md) | F2-E5-T2 | Reconcile named source/capture/publication scopes. This does not enumerate all uninstrumented decisions. |
| COV-008 [availability design](../Simulation-Sustained-Availability-Design.md), [controlled trials](../Simulation-Admission-Experiment-Assessment.md), [native evaluation](../Simulation-Native-Admission-Assessment.md), [V29 prefix](../Simulation-Prefix-Admission-Assessment.md), [optional hash admission](../Simulation-Optional-Hash-Admission.md) | F2-E5-T3 | Establish explicit bounded availability/admission behavior; native experiment execution is supporting evidence, not a completed F4 learning benchmark. |

## Cost, ownership and feasibility evidence

| Existing capability / technical records | Primary story/task | Contribution and limit |
| --- | --- | --- |
| OPT-001 [phase/cost attribution](../Simulation-Observation-Cost-Assessment.md) | F2-E6-T1 | Measure producing the declared information; missing views cannot be reported as a speedup. |
| OPT-004 [bulk string encoder](../Simulation-String-Encoder-Assessment.md) | F2-E6-T2 | Reduce serialization cost with exact-byte/native compatibility. This is a scoped accepted optimization, not a whole-game speedup claim. |
| OPT-002 [trusted container reuse](../Simulation-Trusted-Freeze-Assessment.md) | F2-E6-T3 | Reduce repeated immutable copying with mutation and allocation evidence. Later numeric hardening is F1-E4-T4, not an incidental optimization. |
| OPT-005 [V4 workload](../Simulation-V4-Workload-Assessment.md) | F2-E6-T4 | Extend evidence to the named V4 states/disclosures/accounting scope. |
| OPT-005 [V29 controlled](../Simulation-V29-Controlled-Cost-Assessment.md), [collector/writer cohort](../Simulation-V29-Pipeline-Cost-Assessment.md) | F2-E6-T1 | Later profile/pipeline cost attribution extends the original phase task; these concrete cohorts are not also counted under T4. |
| OPT-005 [within-host calibration](../Simulation-Pipeline-Calibration-Assessment.md) | F2-E6-T4-ST1 | Quantify unchanged-control variability; precise CPU/JIT attribution remains unresolved. |
| [Named-root memory](../Simulation-Observation-Memory-Assessment.md) | F2-E6-T4-ST2 | Deduplicate named supported roots and writer storage at boundaries, not all-instant peaks. |
| [Populated stack identities](../Simulation-Stack-Identity-Memory-Assessment.md) | F2-E6-T4-ST3 | Exercise depth-specific resolve/clear/close index lifetimes with real engine operations. |
| [Typed collector/accounting owners](../Simulation-Collector-Owner-Memory-Assessment.md) | F2-E6-T4-ST4 | Classify exact fields and named fences; avoid counting shared source ledgers twice. |
| [Parent/attempt/provenance lifetimes](../Simulation-Parent-Lifetime-Memory-Assessment.md) | F2-E6-T4-ST5 | Exercise declared target/search/counter/direct/overlapping two-player lifetimes; broader concurrency/control/heap claims remain open. |
| [CPU reassessment](../Simulation-Observation-CPU-Reassessment.md) | F2-E6-T4-ST6 | Complete a scheduling decision without claiming CPU attribution is solved. |
| [Native heuristic/Monte Carlo resources](../Simulation-Native-Resource-Cost-Assessment.md) | F2-E6-T4-ST7 | Supply scoped process-resource and real-run evidence. F4 reuses it but must define its own fair learning comparison. |
| OPT-003 ordering; broader CPU/JIT, independent-host and exact-peak research | F2-E6-T5 through T8 | Deferred/conditional work under the [follow-up protocol](../Simulation-Observation-Followup-Protocol.md), not ready or automatically authorized runtime changes. |

## New or still-unimplemented project outcomes

F2's model-facing domains/bindings, family certification and broader knowledge
permissions remain planned tasks in that feature. F3's source-baseline document
is a completed design observation only; combat/reactive/mulligan recording is not
implemented by it. F4's formal charter/corpus/metric/campaign epics and all F5
learner epics remain planned or blocked. Do not retroactively claim their outcome
from regression games, option diagnostics, a design contract or a profiler run.

General upstream/card maintenance and merge history can be dependencies of these
features without becoming new feature outcomes. The
[potential upstream PR log](../Upstream-PR-Candidates.md) remains the authority for
that classification; this backfill does not open PRs or declare every engine fix
part of the learning implementation.
