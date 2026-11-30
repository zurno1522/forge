# OPT-005: CPU priority reassessment after owner/lifetime work

The [collector/accounting checkpoint](Simulation-Collector-Owner-Memory-Assessment.md)
and [parent/attempt/provenance checkpoint](Simulation-Parent-Lifetime-Memory-Assessment.md)
complete the two selected memory follow-ups within their explicit fences and
controlled workloads. The next decision is whether to start priority 3's CPU/JIT
diagnostic implementation.

## Decision

Defer new CPU/JIT instrumentation for now. Keep the existing optimization
implementations and capture policy. No new production optimization, rollback,
capture-budget increase, ordering change or performance claim is selected.
This is a scheduling decision, not closure of the CPU attribution gap.

The memory studies identify shared accounting storage and demonstrate the
declared target/search/attempt retirement transitions. They do not identify a
current-scope leak requiring a production fix. Their instrumentation-off/on
comparisons establish functional record/order/RNG compatibility within the
fixtures; they deliberately do not measure uninstrumented CPU throughput.
Those results cannot prove or disprove a CPU regression.

The existing [matched CPU assessment](Simulation-Pipeline-Calibration-Assessment.md)
still finds substantial variation in unchanged controls, with direction changing
between repeats despite fixed preconditioning and rotations. Its compilation
totals do not establish which methods explain the timed differences. No new
timing evidence in this round changes that conclusion. Existing allocation and
byte-compatibility results remain source-pinned historical observations.

## Conditions for resuming

Resume the separate CPU/JIT protocol when a concrete performance question makes
its result actionable, for example:

- A reproducible simulation slowdown/timeout or GC pressure compared with matched
  unchanged controls, using the same pilot, workload, captured information and
  availability statuses.
- A material coverage/representation expansion whose attributable costs must be
  checked before wider use. Reduced capture availability must not masquerade as
  an optimization.
- A need to substantiate broader performance claims for another host/JDK or an
  upstream proposal. Another JVM on the current host is not independent-host
  validation.

The resumed diagnostic should correlate bounded phase/thread windows with JFR
execution/compilation evidence in separate diagnostic JVMs and measure profiler
overhead. Retain matched controls and raw distributions. Sampling/compilation
overlap alone is insufficient for a causal speedup claim; do not subtract timer
floors or infer stable warmup merely from iteration counts.

## Gap review and remaining scope

Priority 3 remains open/deferred; independent-host replay and exact transient-peak
research also remain open. OPT-003 canonical ordering stays conditional on a
demonstrated benefit beyond its previously measured small cost. The broader
memory limits include larger complex multiplayer workloads, simultaneous
mutation, opaque closure/exception/native internals and unrestricted VM retention.

No new runtime defect or additional current-scope repair was identified by this
reassessment. Deferring research does not certify all observation coverage or
learner readiness: delegated/team perspectives, durable historical knowledge,
full legal sets, reward/outcome design and a neural trainer/pilot remain separate
work. All current reports remain trainingReady=false. The selected memory work
and its documentation are complete; further research is not an automatic gate on
using current tracing or discussing the next learning-design stage.
