# OPT-002: reuse validated detached containers

The [trusted-freeze contract](Simulation-Trusted-Freeze-Contract.md) now has a
source-pinned implementation and measured compatibility review. AiDecisionEvent
owns private final Map/List implementations. Only containers whose own backing
storage was copied and whose complete contents passed the immutable-leaf rule
can bypass another freeze. Public event APIs remain Map/List; no trace key,
Game/controller field, cache, registry, schema, admission or budget is added.

A new capture still builds and freezes its current state. Reusing an already
published immutable subtree does not fetch an earlier engine snapshot or extend
its disclosure permission. Ordinary unmodifiable wrappers and Map.of/List.of
are copied/validated. Nulls, iteration order, equals/hashCode/toString and
readonly views/default methods retain their established behavior. Unsupported
objects and non-String keys remain rejected, including the original key-before-
value validation order when both are invalid.

## Verification and accepted measurement boundary

The reference is bb925f6c332, before runtime changes to AiDecisionEvent and after
the separately accepted OPT-004 writer. Source-pinned before/after event classes
and every private nested class are compiled into isolated directories. The
current accepted writer and remaining producer classes stay identical across
variants. No active checkout is switched; effective source/class/JDK receipts
identify exactly what runs. Profiling and validation are sequential with timing.

The 63 focused unit cases verify source/nested mutations, ordinary wrappers over
mutable backing trees, detachment of later envelopes, accepted scalar/numeric/
null values and order/value semantics. They cover Map entries/views/default
mutations, populated/empty List iterators/sublists/default mutations, no-op
rejections before callbacks, engine/unsupported-value rejection, and unknown or
subclassed Number trust denial. Reuse identity is supplementary to the mutation
and published-value checks. One prototype regression deliberately fails when an
invalid key's nested invalid value is validated first; the final version restores
key-first validation and passes all 63 cases.

Four uninstrumented detached-tree JVMs use opposite before/after orders. For
8/64/256 cards, each has FIRST versus REPEATED enclosing-event freezes and known
versus unknown numeric leaves. Each stratum has one discarded/five retained
rounds, 100 warmup and 300 measured calls per round. Parsing, value checks and
hashing are outside timing. The before/after published-value hashes match in all
240 retained windows. These are detached synthetic trees, not game captures,
learning examples or policy-search benchmarks.

Eight collector/UTF-8 JVMs repeat opposite control/profile and before/after
orders with the same three fixtures and healthy/exhausted/capture-failed/
writer-failed callbacks as OPT-004. All 576 retained window receipts and their
physical byte slices/files pass the ordinary input validators. The complete
normalized record sequence, represented inputs, callback/work/source receipts,
policy hashes and failure classifications agree. Only elapsedNanos and JSON
object key order between independent JVMs are ignored; array/event order and IDs
remain compared. Unavailable and failure windows remain separate from healthy
costs. Pipeline timing includes actual final flushes to the OS file cache.

The first prototype's four detached and partially collected pipeline JVMs are
excluded. They predate the validation-order repair. An empty output directory
left when that driver was stopped blocked the final cohort's second repeat;
it contained no classes, metadata or timed measurements. It was preserved under
its preliminary name and only the uncollected repeat was resumed. Completed
final-source results were retained, not replaced or mixed with the prototype.
Raw files were validated before lossless evidence archival; compression is
housekeeping, not a production feature.

## Measured allocation benefit and CPU tradeoffs

The table pools ten detached round means per variant. Allocation is bytes per
call. FIRST includes the complete defensive copy; REPEATED includes a new small
enclosing event and the same previously frozen input tree.

| Known-leaf tree | First reference B | First optimized B | Repeated reference B | Repeated optimized B |
| --- | ---: | ---: | ---: | ---: |
| 8 cards | 7,776 | 8,400 | 9,688 | 576 |
| 64 cards | 59,712 | 64,365 | 70,584 | 568 |
| 256 cards | 238,400 | 256,880 | 279,992 | 560 |

First-copy allocation increases roughly 8% because of the private owning wrappers.
Repeated-copy allocation falls approximately 94–99.8% in these fixtures. These
are different scopes; the repeated percentage is not an end-to-end claim.

CPU is mixed: pooled known-tree first-copy medians are approximately 16.1→37.8,
23.7→41.3 and 78.3→108.0 µs. Repeated medians fall from about 24.0→1.0,
24.2→0.24 and 95.2→0.17 µs. JVM compilation and fixture order matter, especially
for the earlier small strata. Unknown-number trees keep their defensive-copy
path: the 256-card first/repeated allocation medians are 238,440→244,584 and
280,048→239,088 B. Known immutable sibling subtrees can still be reused, but no
container containing the unknown number earns trust. Its pooled CPU is
76.1→96.3 µs first and 93.3→100.7 µs repeated. This is an explicit fallback cost,
not a zero-overhead guarantee.

The following uninstrumented collector/UTF-8 medians pool eight round means.
KB is decimal. These include useful initial capture work plus subsequent events.

| Fixture / callback | Reference KB/op | Optimized KB/op | Reference ms/op | Optimized ms/op |
| --- | ---: | ---: | ---: | ---: |
| SMALL / NUMBER | 149.2 | 112.6 | 0.529 | 0.497 |
| SMALL / MAX_X | 151.8 | 115.6 | 0.455 | 0.566 |
| SMALL / DAMAGE | 152.3 | 116.0 | 0.415 | 0.563 |
| MULTIPLAYER / NUMBER | 741.4 | 544.9 | 1.772 | 1.628 |
| MULTIPLAYER / MAX_X | 744.1 | 545.0 | 1.964 | 1.661 |
| MULTIPLAYER / DAMAGE | 744.6 | 545.4 | 2.038 | 1.654 |
| CAPPED / NUMBER | 1,015.4 | 744.8 | 2.139 | 1.717 |
| CAPPED / MAX_X | 1,018.1 | 747.2 | 2.000 | 1.764 |
| CAPPED / DAMAGE | 1,018.6 | 747.6 | 2.035 | 1.902 |

Allocation falls about 24–27% across all nine healthy strata. Profiled NUMBER
context-freeze allocation increases 30,696→32,424 B SMALL, 165,216→173,592 B
MULTIPLAYER and 225,696→236,832 B CAPPED. Enclosing event-freeze allocation falls
41,024/207,808/280,568 B respectively to about 3,040 B/op. This separates the
extra first-copy cost from the attributable repeated-copy saving. Inclusive
phase costs overlap and cannot be summed as exclusive stages.

Small MAX_X/DAMAGE pooled CPU is about 0.11–0.15 ms/op higher. Larger fixture
medians are lower, but CPU distributions vary across JVM/order repeats. Do not
attribute every timing difference to the container implementation or claim a
universal game-speed gain. The allocation benefit is reproducible and earns the
representation's first-copy and maintenance cost for this observation path; the
small/fallback CPU tradeoffs remain recorded for OPT-005 calibration.

## Gap review and next ownership

Accept the selected private-container reuse increment with its explicit limits.
It adds no engine-reference cache or trace coupling to the representation; the
collector/encoder still depend only on Map/List JSON values. Fresh-state and
hidden-world permission tests, ordinary native full/filtered/order/RNG checks
and timeout censoring remain part of the verification gate.

Legacy arbitrary Number acceptance remains a later compatibility question.
Those leaves can still be mutable under the original contract. This increment
preserves acceptance and refuses trust for their containing paths; it does not
claim all arbitrary numeric objects are now detached. Rejecting, snapshotting or
reformatting them needs a separate design and consumer/upstream review.

OPT-005 retains exact transient heap/shared-root lifetime accounting, larger
resource distributions, copied-controller construction and host/JVM CPU
calibration. Lower allocation does not increase the fixed traversal allowance
or prove sustained completeness. OPT-003 runtime changes remain deferred:
optimized NUMBER ordering medians here are about 0.010–0.013 ms/op and 13,752 B,
well below the selected capture/serialization costs. No new evidence justifies
changing hidden-world ordering or its tie-breakers. Broader domain/history/
control coverage and a neural learning loop remain separate later designs.

The focused Maven integration selection passes all 244 cases without failures or
skips, including actual fresh-state captures, hidden-world/permission boundaries,
entry/prompt/mode/stack views, decision publication, subordinate callbacks,
execution and collector/writer failures. All 23 selected Python cases pass:
six new detached-cost tests reject changed values, changed work, invalid counters,
missing controls and incomplete/repeated rounds; the existing writer, pipeline
and native-sequence checks remain green. No whole-engine-suite claim is made.

Six native runs pass with only the event implementation changed. Normal damage-
prefix and four-player Commander-hash pairs have identical complete input/event
sequences, event indexes and engine RNG calls/state. Ordinary full/filtered
reports agree in all six runs; initial shuffles remain before GAME_STARTED.
Both one-second timeouts remain censored with zero outcome-eligible decisions.
These native runs establish compatibility, not calibrated throughput/CPU gains.

The generalized benchmark runner explicitly binds the effective event classes.
Review also hardened the writer-only comparator to reject a changed effective
event between writer variants; a negative check using the actual healthy writer
cohort verifies that rejection before pipeline costs can be reported.

Evidence: [checks](assessments/OPT-002-trusted-freeze/checks.json),
[pooled costs](assessments/OPT-002-trusted-freeze/cost-summary.json),
[per-order costs/ranges](assessments/OPT-002-trusted-freeze/comparison.json.gz),
[detached rounds](assessments/OPT-002-trusted-freeze/detached-rounds.json.gz),
[detached commands/classes](assessments/OPT-002-trusted-freeze/detached-metadata.json),
[pipeline rounds](assessments/OPT-002-trusted-freeze/pipeline-rounds.json.gz),
[pipeline commands/classes](assessments/OPT-002-trusted-freeze/pipeline-metadata.json),
[native results](assessments/OPT-002-trusted-freeze/native-results.json.gz),
[native commands/classes](assessments/OPT-002-trusted-freeze/native-metadata.json),
[validation-order regression](assessments/OPT-002-trusted-freeze/validation-order-regression.json),
[excluded prototype](assessments/OPT-002-trusted-freeze/excluded-prototype.json.gz)
and [source freeze](assessments/OPT-002-trusted-freeze/source-freeze.json).
All data remains trainingReady=false; no learner or completeness guarantee is
introduced.
