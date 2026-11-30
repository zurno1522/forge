# OPT-005: parent, attempt and provenance lifetime checkpoint

The [separate contract](Simulation-Parent-Lifetime-Memory-Contract.md) is
implemented in development tools. Exact field policies now cover recorder,
assessment, target/search holders, capture counters, tracker/attempt and
provenance/origin records, including compiler-generated outer references.
No production class, decision policy, schema, capture budget or dispatch order
changes in this increment.

## Cases and validation

Eight cases run in sequential instrumentation-off/on JVMs: targeted resolution,
targeted countering, original search callback error, closure inside search,
overlapping parents from both original AI players, immediate mana execution,
disabled recording and a game marked as a copy after collector setup. The 16
cases produce identical normalized physical records, event positions, shared
full/filtered fields and operation RNG totals. Parent/nested input structures
pass ordinary reader checks. Five executable Java check programs pass, including
21 owner/family/marker/bounded-traversal assertions. The current measurement has
997 complete reports. All 74 selected Python unit cases pass.

The search fixture invokes the final application seam with a controlled real
TargetChoices mutation, not Monte Carlo rollouts. The counter fixture resolves
Stifle's actual CounterEffect against the live activated ability; it does not
claim to measure the AI's decision/cost to cast Stifle. Immediate mana uses the
original controller and engine mana pool. These are controlled operations,
not completed simulation games, gameplay-strength or CPU benchmarks.

## Findings

During a target callback the recorder owns a live target holder. During search,
its application retains one before-plan; that plan is absent from the recorder
graph after return, including original exception and observation closure. Closing
inside the callback does not erase its still-running frame prematurely: the plan
is released when completion unwinds. The physical close remains TIMEOUT, with no
late AI publication. Two overlapping parents are independently live in the
two-player case; all original player ledgers close at finalization.

Prepared attempts exist before execution but have started=false. The actual
controller execution changes that state and holds explicit ability aliases and
selected provenance. After execution, tracker attempts are gone; the already
published decision remains readable. At the counter diagnostic entry,
abilityToStack is empty while stackActions still retains one pending identity.
Its eventual counter event joins the original selected action and stack entry.
Immediate mana succeeds as RESOLVED_WITHOUT_STACK without an invented stack
addition/resolution. Disabled/copied cases do not create parent/input state.

Example typed fenced union sizes on the recorded amd64 OpenJDK 21 layout:

| Case / boundary | Declared root union | Recorder reachable alone |
| --- | ---: | ---: |
| Targeted case before callbacks | 89,464 B | 56,000 B |
| Targeted case inside search | 165,504 B | 132,096 B |
| Targeted case during actual attempt | 210,840 B | 146,880 B |
| Targeted case after retirement | 209,760 B | 146,880 B |
| Two-parent case during actual attempt | 333,848 B | 147,016 B |
| Two-parent case after retirement | 332,768 B | 147,016 B |

The declared roots intentionally retain recorder/input/publication objects for
post-close validation. The nonzero retired union is not natural production
liveness, a leak or JVM-exclusive allocation. Releasing the before-plan also
need not lower total bytes: the completed application stores new after-target
diagnostics. Typed holder counts, individual field lifetimes and identity unions
answer different questions. Opaque subscription/exception internals, full engine
graphs, native storage and shared external model ownership remain excluded.

## Gap review

Borrowed target-state identities are admitted only as exact Object keys reached
through the declared provenance IdentityHashMap; generation/state fields also
require exact Object markers. The permission is per root walk, cleared in
finally, and never confers JSON trust. Tests reject other map/key implementations,
unrelated opaque objects, wrong marker runtime types and JSON aliases. Cycles
through inner holders' this$0 references count their parent once.

The wider raw-key traversal exposed a profiler work-budget gap: null slots in
sparse reference arrays were not charged, and raw identity-key scans also need a
bound. Each inspected slot/field/key scan is now charged or yields an incomplete
report with null exact totals. This changes a development traversal limit, not
the engine's capture budget. Sparse-array and family-alias regressions exercise
the actual walker. Serializer-based input comparison runs after sampling so it
cannot warm collection-view caches in the measured graph; captured life remains
unchanged after a later engine mutation and published input matches physical JSON.

Existing collector, default and stack workloads are rerun after shared-walker
changes: 28 collector cases/538 complete reports, 63 default cases/1,398
complete reports and 18 stack cases/6,491 complete reports pass their existing
validators. Current-scope defects are addressed before this item closes. Remaining
limits belong to broader OPT-005 scopes: larger/multiplayer complex-parent
fixtures, simultaneous multithreaded mutation, unrestricted heap/closure graphs,
all-instant peaks and host/JIT attribution. The two-player original-controller
case does not certify delegated/team perspectives or every direct/nonstack
disclosure rule; those retain their coverage owners. All data remains
trainingReady=false. No CPU optimization or learning-readiness claim follows.

Evidence: [checks/source receipts](assessments/OPT-005-parent-lifetimes/checks.json),
[commands/classes](assessments/OPT-005-parent-lifetimes/metadata.json),
[validation](assessments/OPT-005-parent-lifetimes/validation.json),
[selected boundaries](assessments/OPT-005-parent-lifetimes/selected-boundaries.json),
and [all reports](assessments/OPT-005-parent-lifetimes/measurements.json.gz).
