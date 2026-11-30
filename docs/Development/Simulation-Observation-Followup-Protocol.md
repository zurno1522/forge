# Observation follow-up priorities and measurement boundaries

These are local measurement priorities. The [five project priorities](Simulation-Learning-Roadmap.md)
remain separate: completing owner/lifetime items 1 and 2 below does not complete
the training-input/action contract or advance the project to the learned pilot.

Reviewed 2026-11-30 after the [populated stack lifetime checkpoint](Simulation-Stack-Identity-Memory-Assessment.md).
The audited COV-006/007 scopes, optional V29 admission, OPT-004 encoder, OPT-002
reuse, matched within-host CPU checkpoint, named-boundary memory, Unicode
hardening and separate numeric hardening are delivered within their documented
scopes. This review does not complete the observation or learning epics.

The previous optimization order has no further selected production patch:
OPT-003 remains conditional/deferred, and OPT-005 retains measurement work.
The priorities below distinguish delivered checkpoints from remaining investigations. Each needs its own
bounded implementation/assessment commit and gap review; they are not silently
included in the completed checkpoints.

## Remaining order

| Priority | Owner and next bounded deliverable | Evidence required to close that scope |
| --- | --- | --- |
| 1: delivered scoped checkpoint | OPT-005 [typed collector/accounting fields](Simulation-Collector-Owner-Memory-Assessment.md) | Account for every nonstatic field as inline storage, traversed owned/borrowed storage, or an explicitly named fence. Reject new/unclassified fields. Deduplicate selected owner roots together, including controller-owned accounting cells also referenced by the collector. Measure real active/retired cases and writer storage separately. This still does not establish JVM-exclusive allocation ownership. |
| 2: delivered scoped checkpoint | OPT-005 [parent/attempt/provenance lifetimes](Simulation-Parent-Lifetime-Memory-Assessment.md) | Extend the typed contract to recorder/attempt/provenance holders, then populate actual target/search material. Separate counter-pending/final removal, direct/nonstack, overlapping and all-player scopes rather than claiming them from untargeted single-chooser casts. Cover disabled/copy/error/timeout retirement and still-readable published data. Use controlled engine operations; Monte Carlo wall-clock games are not deterministic before/after controls. |
| 3: deferred after reassessment | OPT-005 [CPU/JIT diagnostic protocol](Simulation-Observation-CPU-Reassessment.md) | Resume for an actionable performance question; current memory results are not CPU evidence. Retain matched fixtures, rotations and unchanged controls. Correlate bounded phase/thread windows with compilation/execution diagnostics and measure profiler overhead separately. Require a reproducible variant-specific effect before selecting an optimization. |
| 4 | OPT-005 independent-host replay | Repeat the fixed protocol on another independently measured host/JDK/layout with complete provenance. The current evidence comes from one host; another JVM here is not cross-host replication. Keep raw distributions and control variation rather than normalizing away host differences. Existing runners provide the starting protocol, not a completed cross-host result. |
| Research scope | OPT-005 all-instant transient-peak protocol | Define ownership and VM root/liveness semantics before implementing a profiler. First demonstrate that the protocol distinguishes ephemeral caller locals, reused model objects, duplicate versus shared payloads, dead-but-uncollected objects and native storage. No existing boundary/allocation/heap-pool counter closes this question. |
| Conditional | OPT-003 construction/canonical ordering | Keep deferred by the measured approximately 10–15 microsecond ordering cost and unresolved whole-pipeline CPU variation. Require a newly demonstrated cost or meaningful construction-allocation benefit before a runtime change. Preserve hidden-world invariance and current canonical keys. Numeric compatibility hardening is already delivered and is not an incidental ordering change. |

## Source inventory for the next owner contract

The [installed-class field inventory](assessments/OPT-005-followup-protocol/owner-fields.txt.gz)
and [source/class receipts](assessments/OPT-005-followup-protocol/capabilities.json)
pin this review. The following distinctions prevent a wider walker from charging
the reachable engine as observation overhead or asserting ownership from reachability.

| Owner | Storage to classify | Required fence/sharing/lifetime distinction |
| --- | --- | --- |
| SimulationTraceCollector | Five identity indexes already measured; accountingSources, accountingPlayers, accountingReceipt, input configuration, participant map, scalar envelope fields, failure and observation subscription | Game and controller/LobbyPlayer links are engine fences. Source accounting and participant/configuration objects can be borrowed/shared with other owners. Writer instances/storage are separate named roots. A subscription or exception must not open arbitrary Game, native backtrace or service graphs. Classify those edges explicitly rather than silently omitting them. |
| AiObservationAccounting | cells map with long[] counters, state flags and receipt counts | Inspect existing cells; do not call snapshot() and measure a newly allocated proxy. Controller source cells and collector references must share identities in one declared union. Closed means sealed counters, not zero retained cell capacity. |
| AiDecisionRecorder | data, candidates, details, assessment, targetChoices, searchTargetApplications, target/search accounting and targetProvenance | Viewer/candidate/ability/state links require explicit engine/borrowed-edge policies. Closing capture seals admission; it need not erase caller-held recorder data. Nested holder records and in-flight state must be classified before permitting traversal. |
| AiActionTracker / Attempt | actions list, owned attempt headers, identities, alias containers, targetProvenance, selectionGeneration and observation subscription | SpellAbility aliases are live engine references. The exact selectionGeneration Object is a field-owned sentinel; it does not justify admitting every Object leaf. Inspect actual collection backing storage as well as logical counts. Retirement clears attempts; caller-held published maps have a different lifetime. |
| AiTargetProvenance | IdentityHashMap states, Origin records, selected/requested diagnostic maps and schema state | Identity keys are not necessarily owned payload. Track shared provenance between recorder, prepared action and active attempt without adding their inclusive graphs as independent totals. Keep target source/permission semantics unchanged. |

An allow-all forge.ai class rule is insufficient. Unknown subscriptions, callback
closures, arbitrary records/numbers or new fields must produce incomplete results
until their edge policy is designed. A typed field adapter may count a known
holder shallowly and fence a named borrowed edge, but must publish that scope;
it cannot describe the resulting subset as unrestricted full-owner retention.
None of this authorizes lazy state creation, getters with side effects or
production dependency on the development profiler.

## Available VM facilities and what they establish

The current JDK actually exposes the six JFR event schemas below. JDK native
headers and a C compiler are also present; a missing-tool claim would be wrong.
The [capability receipt](assessments/OPT-005-followup-protocol/capabilities.json)
and [raw JFR metadata](assessments/OPT-005-followup-protocol/jfr-metadata.txt.gz)
are availability/source evidence only. No new JFR recording, native heap walk,
CPU result, peak measurement or cross-host run is claimed by this design item.

| Facility | Useful result | Limit relevant to this backlog |
| --- | --- | --- |
| Existing Instrumentation.getObjectSize walker | Exact shallow sizes and identity unions for declared, supported reachable roots at named samples | Misses intervening locals and liveness changes; a maximum sampled union is not the all-instant peak. |
| Thread allocation bytes | Bytes allocated on the observed thread in a declared interval | Allocation is not simultaneous live retention or exclusive observation ownership. |
| JFR ObjectAllocationSample | Weighted allocation samples/stacks | Sampling does not enumerate all object identities or their death times. |
| JFR ObjectAllocationInNewTLAB / OutsideTLAB | Allocation diagnostics for those event categories | New-TLAB events do not enumerate every allocation inside a TLAB; combining the categories does not produce exact live-root history. |
| JFR OldObjectSample | Selected older-object/root diagnostics | Samples survivors rather than all roots/objects at every capture instant. |
| JFR ExecutionSample / Compilation | Sampled execution stacks and compilation activity for diagnostic correlation | Compilation/execution overlap alone does not prove a candidate caused a CPU delta or establish uninstrumented steady state. |
| Checkpoint heap dump / future JVMTI root walk | A separately specified VM-root/heap checkpoint | Safepoints/GC options and optimized-local semantics affect interpretation; one checkpoint does not establish liveness between checkpoints. Borrowed model/native storage still needs ownership rules. A future native agent is a separate development/protocol item, not an automatic exact-peak answer. |

## Review of remaining gaps

Stale scheduling prose still called V29 cost/optional admission and numeric work
“next” after their implementations. The main coverage/optimization plans and
roadmap now point to delivered assessments and this remaining order. This is a
documentation correction, not an undiscovered engine defect.

No current production fix is selected by the broader memory/CPU questions. The
collector/accounting adapter checkpoint is delivered; recorder/provenance
adapters and controlled two-player lifetime fixtures are also delivered within
the [priority-2 contract](Simulation-Parent-Lifetime-Memory-Assessment.md); broader
player/control/concurrency scopes remain open. The [CPU reassessment](Simulation-Observation-CPU-Reassessment.md)
defers new diagnostics without closing attribution; exact-peak research and
independent-host evidence remain open. Controlled-player,
team/search-control permissions, direct/nonstack disclosure lifetimes and durable
historical knowledge retain their separate coverage designs. Full legal sets,
reward/outcome design and a neural trainer/pilot remain later learning work.
All current reports remain trainingReady=false. Do not upgrade them because a
performance or lifetime checkpoint passed.
