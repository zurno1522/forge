# OPT-005: matched within-host pipeline CPU calibration

Balanced, preconditioned controls retain the immutable-reuse allocation benefit
and show substantial CPU variation between unchanged implementations. The
previous SMALL slowdown does not retain its direction across both repeats and
both unchanged controls. CPU attribution remains open; these results support
keeping the accepted allocation optimization with its recorded CPU limits.
They do not establish statistical equivalence, universal zero overhead or
cross-host performance. No production code or observation policy changes here.

## Implementations, ordering and validation

The [checkpoint contract](Simulation-Pipeline-Calibration-Contract.md) compares
PRE_REUSE (AiDecisionEvent from bb925f6c332), INSTALLED (current compiled event)
and RECOMPILED (unchanged current source with the same JDK/Java-17 target).
All three installed/recompiled class files have identical raw javap executable
disassembly, including the private containers; the additional constant-pool-index
normalization also agrees. Class hashes, source hashes, probe classes, accepted
bulk writer, selected common producers, agent jar, commands and JDK are frozen.
The active checkout is never switched.

Six JVMs run PRE_REUSE/RECOMPILED/INSTALLED, then INSTALLED/RECOMPILED/PRE_REUSE.
Each uses the existing actual collector/UTF-8 trials for SMALL/MULTIPLAYER/CAPPED
and NUMBER/MAX_X/DAMAGE. Every trial has a fresh game/controller with the original
four warmup/eight measured callbacks and unchanged traversal allowance. Three
preconditioning sweeps precede nine retained sweeps. Rotation covers all nine
positions for each stratum; the second repeat reverses the base order.

This gives 486 retained and 162 preconditioning windows. The latter keep their
original trial diagnostics but never enter retained cost summaries. All 648
physical files/byte intervals pass hashes, strict UTF-8, ordinary input validation
and source/entry/lifecycle checks. All contexts remain captured/partial; none is
unavailable. Across implementations within each repeat, complete normalized
record sequences, IDs, policy, callback results, charged work, source counts and
failure classifications agree. Only elapsedNanos and independent JSON object key
order are ignored. Initial trial state is rebuilt; no budget is replenished.

The existing agent reports zero transformed classes in every window. Timing
retains actual collector conversion, encoding, UTF-8 writes and final flushes to
the OS file cache. Setup, fixture construction, preconditioning, checksums and
close/footer work are outside retained operation timing. Trials and post-run
validation/archive work are sequential; no benchmark/test/export runs overlap
timing. This is a synthetic callback diagnostic: played games and native pilot
decisions are zero. The preliminary one-JVM smoke is excluded.

## CPU observations

Values below are calling-thread median milliseconds per operation over nine
retained windows. Full per-sweep ranges and all nine strata remain in evidence.

| Repeat / stratum | PRE_REUSE | RECOMPILED | INSTALLED |
| --- | ---: | ---: | ---: |
| A / SMALL NUMBER | 0.180 | 0.156 | 0.429 |
| A / SMALL MAX_X | 0.170 | 0.194 | 0.347 |
| A / SMALL DAMAGE | 0.251 | 0.347 | 0.401 |
| B / SMALL NUMBER | 0.330 | 0.194 | 0.171 |
| B / SMALL MAX_X | 0.420 | 0.191 | 0.178 |
| B / SMALL DAMAGE | 0.375 | 0.215 | 0.167 |
| A / MULTIPLAYER NUMBER | 1.228 | 0.906 | 0.946 |
| B / MULTIPLAYER NUMBER | 1.730 | 1.020 | 1.389 |
| A / CAPPED NUMBER | 1.296 | 1.097 | 2.044 |
| B / CAPPED NUMBER | 2.032 | 1.349 | 1.098 |

Small MAX_X/DAMAGE is higher in repeat A and lower in B for the current controls.
The two unchanged controls also differ materially: A CAPPED NUMBER is
1.097 versus 2.044 ms/op despite identical executable disassembly. Individual
windows remain variable: A INSTALLED CAPPED DAMAGE spans 1.044–4.721 ms/op.
That outlier is retained. The old pooled 0.11–0.15 ms/op difference cannot be
treated as an isolated wrapper cost or erased by choosing favorable sweeps.

The fixed-work arithmetic floor is independently checksummed and stays separate
from capture cost. Compilation indicators cover the whole trial, including
fixture setup/warmup/cleanup, and can include concurrent compilation activity
outside the eight timed operations. They are accumulated approximate compilation
time, not exclusive compiler CPU, proof of a tier transition or an additive
capture stage. GC diagnostics retain their existing through-cleanup scope.

| Repeat / implementation | Floor median CPU, µs | Trials with compilation delta >0 / 81 | Sum whole-trial compilation deltas, ms |
| --- | ---: | ---: | ---: |
| A / PRE_REUSE | 130.66 | 74 | 3,449 |
| A / RECOMPILED | 130.91 | 74 | 3,945 |
| A / INSTALLED | 130.86 | 76 | 3,977 |
| B / INSTALLED | 131.19 | 69 | 3,627 |
| B / RECOMPILED | 149.36 | 71 | 3,228 |
| B / PRE_REUSE | 132.05 | 67 | 4,864 |

Fixed preconditioning and position balance did not produce a demonstrated
steady state. Most whole-trial intervals still observe compilation progress.
The floor exposes some environment variation, but its arithmetic workload has
different memory/I/O behavior; no floor division/subtraction is used to correct
capture results. CPU/wall ratios are preserved for review, not interpreted as
an exclusive cause. This checkpoint narrows attribution without identifying a
precise JIT, debug-metadata, host-frequency or scheduling mechanism.

## Allocation and gap review

Lower allocation persists for all healthy strata against both unchanged current
controls. For example, NUMBER medians in decimal KB/op are:

| Repeat / fixture | PRE_REUSE | RECOMPILED | INSTALLED |
| --- | ---: | ---: | ---: |
| A / SMALL | 148.2 | 112.4 | 112.3 |
| B / SMALL | 148.4 | 112.3 | 112.1 |
| A / MULTIPLAYER | 740.9 | 547.2 | 546.6 |
| B / MULTIPLAYER | 742.6 | 546.6 | 544.9 |
| A / CAPPED | 1,014.5 | 752.1 | 751.0 |
| B / CAPPED | 1,017.4 | 751.9 | 748.1 |

Keep OPT-002's accepted allocation change and explicit first-copy/fallback CPU
tradeoffs. No current/prior production defect or attributable directional CPU
regression is established by this diagnostic. No further runtime optimization
or rollback is selected. The original results remain valid observations within
their original warmup/order scope; this separate cohort is not pooled into them.

OPT-005 still owns precise CPU/JIT attribution and cross-host/resource
distributions. A future attribution protocol must address continued fixture/setup
compilation and short timed windows explicitly; simply calling them warmed is
insufficient. This limitation is not silently promoted to a throughput claim.
Exact transient retention remains separate: the next item is a memory/root-
lifetime design, with observed boundary footprints distinguished from true peaks.
Legacy numeric compatibility follows separately. OPT-003 ordering remains
deferred; coverage and traversal budgets remain unchanged.

Ten new unit cases use actual complete control receipts and an actual physical
file to reject bad rotation, preconditioning relabeling, changed work/features,
mixed repeats, bad floor checksums, incorrect types, missing/unfinished controls,
changed recompilation provenance and archive corruption. All 33 selected Python
cases pass, including the existing pipeline, writer, freeze and native-projection
checks. Benchmark Java is compiled and exercised in the smoke plus six complete
JVMs. Production Java is unchanged; no new whole-reactor/native-game claim is made.

Evidence is under [checks](assessments/OPT-005-pipeline-calibration/checks.json),
[commands/classes](assessments/OPT-005-pipeline-calibration/metadata.json),
[per-repeat costs/ranges](assessments/OPT-005-pipeline-calibration/comparisons.json.gz),
[all window/floor receipts](assessments/OPT-005-pipeline-calibration/measurements.json.gz),
[raw executable disassembly](assessments/OPT-005-pipeline-calibration/disassembly.json.gz),
[archival receipts](assessments/OPT-005-pipeline-calibration/archives.json.gz)
and [source freeze](assessments/OPT-005-pipeline-calibration/source-freeze.json).
All data remains trainingReady=false.
