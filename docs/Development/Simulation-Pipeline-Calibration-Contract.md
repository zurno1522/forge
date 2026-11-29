# OPT-005: within-host pipeline CPU calibration

The [trusted-freeze assessment](Simulation-Trusted-Freeze-Assessment.md) shows
reproducible allocation savings but mixed CPU costs. In particular, pooled SMALL
MAX_X/DAMAGE windows are about 0.11–0.15 ms/op higher. First-copy costs, JVM
compilation, fixture position and host variation are competing explanations.
Do not dismiss those observations or treat pooled medians as attributable
wrapper overhead. This checkpoint investigates them without changing runtime.

## Resumed priority order

1. This matched CPU/warmup/order checkpoint under OPT-005.
2. A separate memory/root-lifetime design under OPT-005; sampled reachable graphs
   and heap-pool peaks still do not establish exact transient retention.
3. A separate compatibility design for legacy arbitrary Number leaves. The
   currently accepted implementation preserves their behavior and denies trust.
4. Broader domain/history/control coverage remains under its coverage owners.

OPT-003 runtime ordering work stays deferred by its measured ranking. No capture
cap, permission, admission policy or training-readiness rule changes here.

## Matched implementations and clocks

Run three implementations with the accepted bulk writer and identical current
producer classes: PRE_REUSE (AiDecisionEvent from bb925f6c332), INSTALLED (current
compiled class and private nested classes), and RECOMPILED (unchanged current
source compiled with the selected JDK/Java-17 target into a separate directory).
Verify installed/recompiled executable javap disassembly, separately from
debug/line attributes. Freeze the writer, effective event classes, producer/probe
classes, sources, JDK and command options. Never switch the active checkout.

Use six sequential JVMs: PRE_REUSE/RECOMPILED/INSTALLED, then the reverse order.
Each JVM exercises the same existing SMALL/MULTIPLAYER/CAPPED fixtures through
actual NUMBER/MAX_X/DAMAGE callbacks, collector conversion and UTF-8 writes.
Each trial has a fresh game/controller and the existing four warmup/eight timed
operations. It must not replenish a player budget or turn exhausted capture into
a healthy sample. This is a synthetic fixed-callback diagnostic, not played
games or a policy/search comparison.

Precondition each JVM with three complete sweeps across all nine strata, excluded
from retained cost summaries (the reused trial's diagnostics remain recorded),
then measure nine sweeps. Rotate stratum position so each appears once in every
position over the measured sweeps; reverse the base order for the second repeat.
Preserve all preconditioning receipts separately. No adaptive warmup, percentile
pruning or selective reruns based on observed performance. Model setup, fixture
construction, preconditioning, checksums and close/footer work stay outside the
existing synchronous operation timer; the final measured flush stays inside.

Use the existing agent with profiling disabled and require zero transformed
classes. Report calling-thread CPU, wall time and allocated bytes per operation.
Add fixed-work arithmetic floor receipts before/after each sweep and JVM uptime,
whole-trial compilation-time deltas and existing GC diagnostics. These are
context indicators with named scopes, not measurements of exclusive JIT cost,
host frequency or tracing overhead. Unsupported counters remain unknown.
Do not divide by or subtract the floor to manufacture a corrected speedup.

## Validation and review gate

Require complete matrices, exact declared order/position, all original callback
returns, source/entry/lifecycle counts, captured/partial status, charged work,
policy hashes and full normalized record sequences across implementations within
each repeat. Ignore only elapsedNanos values and independent JSON object key
order; retain array order, IDs and source event indexes. Validate physical byte
intervals/hashes, strict UTF-8 and ordinary input contexts. An unexpected failure
or unavailable capture invalidates this healthy cohort rather than improving its
median. Existing separate failure cohorts retain their own scope.

Validate after each JVM, archive completed raw files losslessly if needed, then
start the next JVM; do not overlap timing with validation, compilation, tests or
other simulation/benchmark work. Artifact compression is housekeeping, not a
runtime feature. Add unit regressions that reject changed work/features, missing
or repeated rows, incorrect rotation, mixed controls and misleading scopes.

Report per-repeat and per-round ranges, cold-to-later transitions and matched
unchanged-control variation. A persistent directional difference supports a
follow-up attribution question; it does not prove its cause. If differences
shrink after preconditioning or also occur between unchanged controls, record
that limit explicitly. No statistical equivalence, universal zero-overhead,
cross-host capacity or steady-state claim follows from this one-host study.

Review resulting gaps before another implementation. Genuine current/prior
measurement defects must be fixed separately; any runtime optimization needs its
own design, commit and compatibility checks. Exact transient heap, broader
resource distributions and numeric-boundary changes stay outside this increment.
All outputs remain trainingReady=false.

## Delivered checkpoint

The [matched assessment](Simulation-Pipeline-Calibration-Assessment.md) records
six complete timing JVMs, 486 retained/162 preconditioning windows, 648 physical
file validations and 33 selected Python cases. Allocation savings persist; CPU
direction varies across repeats and unchanged controls. Continued compilation
prevents a steady-state claim. Precise attribution/cross-host calibration remain
open, and the separate memory/root-lifetime design is next.
