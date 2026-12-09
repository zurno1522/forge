# F4-E4-T2: evaluation-worker containment design

**Complete (scoped), approach now accepted; runtime repair not implemented.**
The user accepted benchmark-scoped abandonment/process supervision in the
[scope decision record](Benchmark-Scope-Decisions.md).
Contribution: specify the ownership/failure boundary needed to qualify an
affected benchmark execution path. The [native audit](Evaluation-Worker-Lifecycle-Review.md)
demonstrates real late cleanup with recording disabled; its 77-case gate is
evidence for the problem, not validation of this proposed implementation.

## Required guarantee

A game may resume normal engine access after speculative evaluation only when
that evaluation can no longer access the game's mutable state. When completion
cannot be established, the affected game must not supply a normal benchmark
result or continue normal play. Scheduled games must not inherit its running
workers or mutable process state. These are two separate obligations.

Future.isDone after cancel, daemon status, an empty native return and recorder
retirement establish neither obligation. Thread.isAlive alone also does not
prove native work remains: a thread may still be completing Future bookkeeping
after its callable has finished. A native completion witness must be published
after the callable's last shared-state cleanup, independently of Future
cancellation, with real cross-thread visibility. Recording is optional and
cannot own this correctness mechanism.

## Compared approaches

| Approach | Current game | Later games / latency | Disposition |
| --- | --- | --- | --- |
| Cooperative cancellation, wait for actual completion | Retains exclusive access if the engine waits until all shared-state work is over. | A noncooperative evaluator can prevent completion indefinitely; an external process limit can still terminate the attempt. | Viable simpler correctness policy if unbounded in-process cleanup latency is accepted. Requires an outer supervisor for bounded campaign progress. |
| Isolate speculative mutable state | Engine can keep using the original only if every reachable mutable evaluation dependency is isolated and returned selections bind safely to current state. | Could retain bounded latency; game copying and safe result binding require substantial qualification. | Longer-term engine design. Existing GameCopier is not proof of isolation for this helper or every native dependency. |
| Abandon the affected game and terminate its per-game process | Prevents normal engine continuation only if the native abandonment signal cannot be swallowed by fallback/caller paths. | Process death prevents continued worker access and leakage into later games; startup and memory costs must be declared. | Recommended first **benchmark-scoped** implementation, with explicit failure propagation plus external supervision. |

An executor replacement or longer finite join is insufficient. Removing stop
without defining what follows a surviving evaluator is also insufficient. Async
stop can leave native state inconsistent on runtimes where it works; it cannot
serve as a safe resumption guarantee. A killable process protects later games,
but simply wrapping today's continuing game in a process would still permit an
invalid normal result inside that game.

## Recommended bounded implementation proposal

Limit the first repair to an explicitly requested strict simulation/benchmark
execution mode. Keep ordinary interactive/legacy behavior separately identified;
this proposal is not an engine-wide UI timeout rewrite or a claim that its
existing path is safe. Bind the selected mode and supervisor policy to each
scheduled attempt. No learning input or policy authority follows from this flag.

At the existing native evaluation boundary, retain successful/partial returned
results only after actual callable completion and its cleanup are established.
Worker-caught Expired with a completed Future remains different from timed get
failure. Keep the existing join allowance as the starting compatibility boundary;
do not silently introduce a fresh nested deadline or additional waiting period.
If native completion remains unproved after cancellation/cleanup, strict mode
must atomically mark the game unusable and transfer terminal control before any
normal candidate/refinement/pass/engine continuation. It must not return the
ordinary empty fallback as if the engine could safely continue.

The exact terminal mechanism is an implementation prerequisite. A routine
RuntimeException can be swallowed by native heuristic/MC fallback. F4-E4-T3 must
inventory all relevant catches and cleanup paths, choose an explicit fatal
propagation contract and prove that every supported caller reaches the outer
abort boundary. Renaming an exception is not that proof. Optional observers must
not turn an abort into a fallback, replace the primary failure or need to be
enabled for containment to work. Cleanup must not resume speculative use of the
invalid game or invoke normal engine-finalization callbacks concurrently with
the survivor. Partial trace artifacts can be left incomplete for the parent to
classify; finishing a trace is not worth racing native state.

Run exactly one scheduled game attempt per child JVM. The supervisor owns the
attempt identity, validated source/settings/command/deck/seat references and
disposition even if the child never writes an end record. Receive a minimal
out-of-band abandonment/failure signal and terminate/reap that child; an outer
wall limit is a separate fallback for no signal or a stuck abort path. Do not
reuse the JVM for another game, rerun it under the same successful attempt ID,
or let a late child artifact overwrite a frozen disposition. Process handles
and any spawned descendants need an actual supported-platform cleanup contract.

The parent must establish child termination before treating its resources as
reclaimed or starting a replacement within the declared resource envelope. A
termination failure is a supervisor failure, not a native draw. Hard-killed logs
may be truncated; preserve them as diagnostics with explicit incomplete status.
Keep existing native event order, including pre-start shuffles, in any intact
child stream; the parent schedule is a separate artifact, not reconstructed
engine events or invented AI choice IDs.

## Outcomes, resources and compatibility

The proposed schedule disposition is **evaluation abandoned**, a censored
execution failure with its native cause, separate from natural draw, ordinary
worker-caught expiry, outer wall timeout, child crash and observation failure.
Exact serialized vocabulary/version and precedence when failures coincide are
F4-E4-T3 / F4-E3-T1 contract work before implementation. Preserve both causes
when an outer timeout and inner abandonment coexist; never upgrade an invalid
attempt because a late GAME_ENDED or normal exit also appears. Old consumers
must refuse an unsupported schedule version rather than score it as a draw.
This design does not silently extend current trace headers or scoring rules.

Declare engine evaluation limits, current cleanup allowance, outer wall limit,
JVM initialization overhead, per-process memory/CPU and concurrency separately.
The charter's D4/D8 decisions still determine the accepted resource policy;
no numeric limit or sample size is chosen here. Process startup fairness and
measurement start points must be the same across comparison arms. Completion
and death signals have bounded administrative storage owned by the supervisor;
they must not depend on optional decision-capture budgets or retained Game/SA
references in a parent process.

## Meaningful implementation acceptance

- Native-unit tests: normal and partial completion preserve exact selected
  references/results; cooperative cancellation completes cleanup; noncooperation
  enters terminal abandonment before any later engine/refinement callback.
  Cover recording on/off, get/join interruption and primary/secondary failures.
- Actual-caller tests: heuristic single, main MC pool and reactive pool/fallback
  cannot catch-and-continue the fatal signal. Inspect and exercise other supported
  caller/cleanup paths before claiming the guarantee; mark unqualified paths
  unsupported rather than silently widening the mode.
- Real child-process tests: a surviving evaluator, no child response, abrupt
  exit and a normal child exercise the real supervisor. Verify actual process
  termination/reaping, no later shared-state write, no JVM reuse and exact
  immutable attempt disposition. A fake Future or mocked kill result is not
  sufficient. Include failure to terminate as a separately tested supervisor
  path without leaving an uncontrolled child.
- Reader/accounting tests: every scheduled attempt retains its disposition,
  incomplete artifacts stay incomplete, late result cannot override failure,
  and old readers reject new schedule semantics. Native draw remains a draw;
  abandonment is never a strength/reward label.

## Review and remaining decisions

Review found two critical requirements beyond a generic process proposal:
process isolation alone does not prevent current-game continuation, and Future
cancellation is not the native completion witness. Both are incorporated above.
No runtime behavior has been implemented or claimed validated by this design.

**F4-E4-T3 — Scope accepted; contract design remains:** inventory fatal propagation
and define/version the strict-mode/supervisor interface, then select bounded
runtime increments with the acceptance above. The user accepted the recommended
benchmark-scoped abandon/process boundary; do not request that permission again.
Numeric resource limits, completion/catch/cleanup/status details and actual
implementation qualification remain. Current user direction prioritizes decision
review before more implementation. F4-E3-T1 and F4-E4-T1 retain scoring and overall
runner qualification; four-player scope is accepted but remaining charter choices
still prevent a campaign. F3-E4-T7 and F4-E1-T8 retain independent ownership.
