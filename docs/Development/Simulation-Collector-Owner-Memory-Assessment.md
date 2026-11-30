# OPT-005: typed collector/accounting owner checkpoint

The [field/fence contract](Simulation-Collector-Owner-Memory-Contract.md) is
implemented in development tooling. It accounts for every nonstatic collector,
accounting, input-configuration and action-reference field with an exact
class/name/type contract. Unclassified/retyped fields invalidate exact totals.
Production code, trace data, budgets and engine dispatch are unchanged.

Two sequential instrumentation-off/on JVMs each execute 14 controlled cases:
two/four players, normal/exhausted/capture-failure/writer-failure/callback-failure/
disabled/marked-copy paths. Five Java check programs pass, including 13 new
owner-schema, byte/alias, edge-family and opaque-fence assertions. The measured
run has 538 complete boundary reports; all 60 selected Python tests pass.
Complete normalized physical records, event positions, callback results/errors,
full/filtered data and RNG totals agree between controls. Ordinary reader input
validation passes. These are controlled operations, not completed games or CPU
measurements. Disabled/copy cases configure the collector before disabling or
marking the game; they do not measure arbitrary copy construction costs.

## Findings

| Normal fixture | Collector reachable before callbacks | Collector after retirement | One controller ledger reachable | Declared union after retirement, including retained publication |
| --- | ---: | ---: | ---: | ---: |
| 2 players | 33,720 B | 33,824 B | 13,072 B | 93,480 B |
| 4 players | 53,608 B | 53,712 B | 13,072 B | 269,248 B |

Each controller ledger has zero exclusive bytes within the declared root set:
the collector already reaches that same object/storage. Caller participant and
configuration roots are also shared. Summing independent owner footprints would
double-count them. These are inclusive reachable sizes on the recorded amd64
OpenJDK 21 layout, not newly allocated or JVM-exclusive overhead.

Retirement closes all source/receipt counters and clears designated action/stack
entries; it does not erase source ledgers or collection capacity. The collector
retains those ledgers for final accountingSnapshots(), which SimulationTraceRun
merges after executionFinished(). A deliberately retained collector/publication
therefore remains nonzero. That observation does not establish a production leak
or justify clearing data needed for final reporting.

Game/controller/LobbyPlayer graphs are fenced. Writer storage has its separate
existing measurement; subscriptions and exceptions are explicit opaque fences.
Their closures, backtraces and native/service storage are excluded. Reports list
every such field edge and count excluded identities/edges. The result must be
described as a typed fenced footprint, not unrestricted full-owner retention.

## Gap review

The wider field traversal needs independent validation when a shared container
is reached as both INDEX and JSON. A per-identity visited flag would let the
first traversal skip the stricter one. The walker now validates each family and
counts bytes once per identity; an engine-containing shared-map regression proves
that INDEX traversal cannot confer JSON trust. Default traversal still rejects
unregistered owner classes. Missing primitive fields, changed erased types and
incorrect engine/fence rules also have executable rejection checks.

The default boundary workload and populated stack workload are independently
rerun after this shared-walker change: 63 default cases with 1,398 complete
reports and 18 stack cases with 6,491 complete reports pass their existing
validators. No unresolved defect is identified in this increment's scope.
Priority 2 retains recorder/attempt/target/search/provenance holders, counter-
pending/direct/overlapping/all-player lifetimes and their typed adapters. Opaque
subscription/exception internals, exact peaks, native storage, CPU/JIT and cross-
host questions remain separately scoped. All reports remain trainingReady=false.

Evidence: [checks/source receipts](assessments/OPT-005-collector-owners/checks.json),
[commands/classes](assessments/OPT-005-collector-owners/metadata.json),
[validation](assessments/OPT-005-collector-owners/validation.json),
[designated boundaries](assessments/OPT-005-collector-owners/selected-boundaries.json),
and [all reports](assessments/OPT-005-collector-owners/measurements.json.gz).
