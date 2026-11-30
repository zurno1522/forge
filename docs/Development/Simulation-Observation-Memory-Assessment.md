# OPT-005: named boundary footprints and selected retirement

The [memory contract](Simulation-Observation-Memory-Contract.md) now has its
first implemented checkpoint. The development-only probe measures identity-
deduplicated root unions, sharing/multiplicity and selected writer/owner storage
at explicit boundaries. It reports reachable Java heap usage under those roots,
not exclusive incremental retention, natural object liveness or all-instant peaks.
No production instrumentation, trace fields or resource policy are introduced.

## Actual scope and compatibility

Three isolated JVMs compare current event construction without rewritten classes,
source-pinned PRE_REUSE (bb925f6c332) with memory hooks, and CURRENT with hooks.
The accepted writer and common producers are fixed; the prior Unicode-prefix
[production defect was fixed separately](Simulation-Input-Text-Unicode-Hardening.md)
before this cohort. Every source/class/agent and completed output has a checksum.
The memory agent transforms four classes only in the two measured variants.
Each variant runs 21 fixtures: three board/disclosure sizes times healthy,
exhausted, capture-failed, writer-failed, callback-error, disabled and copied paths.
Played games and CPU-performance comparisons are zero.

There are 699 complete graph reports per measured variant, 1,398 total. All 63
fixture operations preserve callback count/return/original exception, RNG count,
failure classification and complete normalized record order across controls.
All 126 actual full/filtered files agree in these AI-only fixtures. Delivered
contexts pass ordinary input/boundary validators; only elapsedNanos and JSON
object key order are ignored between independent executions. Failed writer
output remains a distinct failed-delivery case, not a healthy smaller graph.
Previously emitted input values remain equal after retirement.

The recorded VM is amd64/64-bit, compressed ordinary/class pointers enabled and
8-byte object alignment on the declared JDK. Sizes describe that layout. The
independent memory agent and probes are absent from production and CPU studies.

## Boundary observations

The table uses the first healthy input freeze and first large enclosing-choice
freeze per fixture. Values are bytes over the declared source/result roots.
Sharing counts each multiply reached identity once, rather than summing pair
intersections or equating equal-valued copies.

| Fixture | Input union before / current | Frozen input result before / current | Enclosing-event union before / current |
| --- | ---: | ---: | ---: |
| SMALL | 50,320 / 52,048 | 31,648 / 33,376 | 63,336 / 37,936 |
| MULTIPLAYER | 266,408 / 274,784 | 158,856 / 167,232 | 309,704 / 171,760 |
| CAPPED | 359,544 / 370,680 | 214,976 / 226,112 | 417,656 / 230,600 |

The first union grows about 3%, and the retained result about 5%, from owning
wrappers. The enclosing source/result union falls about 40–45% because the
validated context is shared. CAPPED shared bytes at that boundary rise from
36,824 to 228,168; those bytes are not added again for every referring root.
These are individual boundary observations, not a peak or a lifetime sum.

Writer snapshots add selected shallow writer/encoder objects, two real char/byte
backing arrays per full/filtered pair and the current record/event roots. This
JDK uses 8,192-char and 512-byte capacities per sink in these fixtures. Capacity
and logical occupancy are separate. After flush occupancy is zero; after close
the selected backing-buffer links are absent. Distinct sinks and deliberately
aliased writer roots are both exercised. Descriptor/cleaner chains, native
storage and OS file-cache pages are outside these counts.

Writer-entry roots alone can be slightly larger with the new representation:
CAPPED is 253,208 before and 264,416 current. That root set excludes a caller's
other live staging locals and cannot be summed with the earlier freeze union to
infer a pipeline peak. Sampler-owned strong roots and identity maps also affect
the observation; all scoped slots are released, including exceptional paths.

## Lifetime checks and implementation hardening

Populated disclosure fixtures hold 32 facts/proofs before the callback and zero
logical entries after prompt/observer close. Proof Card/zone references are fenced
and counted as excluded identities/edges, never traversed as newly allocated
engine graphs. Backing collection capacity may remain after clear. Healthy parent
publication installs a pending action and live ability aliases; collector/tracker
retirement clears the designated entries while retained immutable inputs remain
readable. The fixture deliberately retains published inputs for this validation;
those comparison roots are not a claim about natural production liveness.
Disabled/copied cases never acquire an input state through sampling.

The walker uses identity throughout, bounds visited references/queue size as well
as objects, excludes static fields and invokes no target toString. JDK List12
storage and index-set sentinels require exact field/identity rules; arbitrary
Object leaves remain unsupported. Unsupported Number/application values or
inaccessible fields yield incomplete reports with null exact totals. They are
not silently omitted. Real fixtures require complete reports. Writer inspection
reads existing fields and selected buffers, avoiding global cleaner/service graphs.

Four standalone Java check runs exercise aliases versus equal copies, three-way
sharing, cycles, engine fences, module-denied/unknown values, reference fanout,
size failures/retry, actual instrumented freeze exceptions, buffer alias/occupancy
and failure cleanup. Graph runs report 22 and 24 assertions, plus the module-denial
and real-buffer programs. Nine new Python tests use real complete cases and reject
incorrect unions/multiplicity, false exactness, stale roots/indexes/proofs,
synthesized states, wrong callback errors and invalid scopes/types/capacities.
All 42 selected Python cases pass. No new whole-reactor/native-game claim is made
for development-only instrumentation; the separate production Unicode fix has
its 75-case pass-after receipt.

## Gap assignment after this item

| Remaining question | Owner and decision |
| --- | --- |
| Exact transient peaks and actual stack-local liveness between samples | OPT-005 VM-level profiler/protocol work. This checkpoint does not close it. |
| Whole collector/recorder/tracker heap and nonempty stack/resolution histories | OPT-005 broader owner/workload study. Here the selected pending-action/alias/proof/cell roots are populated; other collector indexes are sampled empty. The later [populated stack identity checkpoint](Simulation-Stack-Identity-Memory-Assessment.md) measures real cast/resolution/clear/close index transitions, while full owner graphs remain open. Unclassified future values must remain incomplete until a typed adapter is added. |
| Parent target/search material, overlapping captures, concurrent mutation and all players | OPT-005 later fixture/ownership scopes. Current quiescent chooser fixtures do not certify these graphs. |
| Exclusive JVM retention, shared model/constants, native storage and other layouts | OPT-005 separate scopes. Inclusive reachable bytes and Java getObjectSize are insufficient. |
| CPU/JIT attribution | Remains under the separate matched-CPU assessment; memory runs provide no CPU gain estimate. |
| Legacy custom/mutable Number values | The later [separate numeric contract and implementation](Simulation-Numeric-Compatibility-Assessment.md) snapshots published custom numeric sources. Raw unknown Number graphs still remain unsupported; this historical study does not infer their detachment. |

The first named-boundary implementation is delivered within its declared scope.
OPT-003 ordering remains deferred by measurement. Data completeness and learning
readiness retain their coverage/training owners. All reports remain
trainingReady=false.

Evidence: [checks](assessments/OPT-005-boundary-memory/checks.json),
[commands/classes](assessments/OPT-005-boundary-memory/metadata.json),
[all boundary/lifetime reports](assessments/OPT-005-boundary-memory/measurements.json.gz),
[compatibility validation](assessments/OPT-005-boundary-memory/validation.json),
[selected boundary table](assessments/OPT-005-boundary-memory/selected-boundaries.json),
[raw-file receipts](assessments/OPT-005-boundary-memory/files.json),
and [source freeze](assessments/OPT-005-boundary-memory/source-freeze.json).
