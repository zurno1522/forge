# Strict benchmark child and disposition V1

F4-E4-T3 design for a dedicated supervised JVM running exactly one Commander
game. Desktop matches, general simulation, multi-game and tournament entry
points keep their existing lifecycle. The parent binds a unique attempt ID,
protocol version, manifest digest, child executable and limits before launch.
A new attempt directory is exclusively created. Only the parent publishes a
terminal disposition. Restart recovery must fail closed on an existing attempt.

## Native ownership and terminal transfer

Use the existing FutureTask, native deadline and cancellation/join allowance.
A successful get follows completion of the entire callable, including the
worker-side cleanup and observer finally. Keep the actual result, including an
approved prefix returned on worker-caught Expired. On failed get, request cancel,
join with the existing allowance and check for termination of that *specific*
dedicated thread. Observed thread death after start is a conservative completion
witness, including cancellation before run. A still-live thread might have ended
its callable. To avoid aborting on Future bookkeeping, publish an independent
completion flag in the outermost callable finally, after all native and observer
cleanup. If the thread is alive and completion unproved, the strict child must
terminate. Skip Thread.stop in strict mode. Re-establish interruption when the
waiting thread was interrupted. Do not read mutable game state for diagnostics
after losing exclusive access.

Use a process terminal transfer at the failing native boundary in the dedicated
child. Reserve exit code 86 for EVALUATION_ABANDONED in V1. Runtime.halt avoids
unwinding through fallback or shutdown hooks using the invalid game. Enable
only inside the dedicated supervised entry before starting the game and apply
to nested evaluators in that process. No desktop preference or ordinary profile
may switch this on. If terminal transfer cannot complete the caller must stay
parked until external kill. The parent deadline handles a stuck JVM. Do not rely
on printing, flushing a trace or allocating another game object before abort.

| Source boundary inspected | Strict path requirement |
| --- | --- |
| AiController single-choice wrapper, ETB/heuristic, main MC pool and reactive pool/fallback | Terminate at the shared worker boundary before an empty approval or refinement can return to any wrapper. |
| Native canPlay/assessment finally, worker Expired and worker stats finally | Publish completion outside all of them. Observer failure cannot bypass cancellation/termination. |
| Main/refinement RuntimeException catch, helper RuntimeException/Error observer callbacks, Future execution exception | A process transfer bypasses catches. Failure in pre-cancel diagnostics must still enter cleanup. A regular thrown sentinel crossing these catches is insufficient. |
| SimulateMatch timed future, onTimeout cleanup, unconditional finally/finishAsDraw, log and trace close | Strict child runs the match directly with an independent watchdog/parent. Never call the legacy draw-finalization path on a lost worker or game timeout. |
| Child bootstrap, scheduler and reporter | Only a parent-verified terminal envelope may contribute an outcome. Process exit by itself cannot authenticate a normal win. |

## Supervisor and status

First qualify on Linux with a direct child JVM, a parent-owned kill boundary
covering all descendants (e.g. delegated cgroup v2), monotonic wall timeout
from launch, and separate gameplay timeout from observed match start. Bound
administrative cleanup time. Schedule at most one child initially. Other
platforms require equivalent verified cleanup. A process group alone cannot
prove termination of descendants allowed to start new sessions. If a deployment
cannot enforce its process boundary, refuse strict qualification there.

Freeze the attempt after the child has exited, been waited for, and the
containment boundary is empty. On reap/containment failure stop further launches.
Keep all observed causes. Use first applicable primary disposition in this order:

| Parent disposition | Evidence |
| --- | --- |
| SUPERVISOR_FAILURE | Startup/lifecycle enforcement, durable publication or reap failed. Quarantine any unresolved child. |
| EVALUATION_ABANDONED | Reserved strict child exit 86 observed. Retain a simultaneous timeout as an additional cause. |
| TIMEOUT | Parent observed the gameplay or wall deadline before verified completion. Record the clock and any child exit. |
| CHILD_FAILURE | Abnormal child exit without a more specific disposition. |
| INVALID_EVIDENCE | Clean exit with missing, foreign, contradictory or unsupported required receipts. |
| NORMAL | Verified matching assignment, clean exit, valid engine outcome and required receipts. |

Slots never launched are UNSCHEDULED only in informal planning. Once assigned,
report them as UNSTARTED. A pending slot cannot become a natural draw. If a kill
prevents observation of the child reason, only report observed causes. A replay
has its own identity. Preserve incomplete traces verbatim and keep schedule
records outside the native event stream.

**Review and implementation order.** Source review found diagnostic work on the
failed-get path *before* cancel/join (including decision callbacks and stack
printing). F4-E4-T3-ST2 must guarantee cleanup even if it fails, and qualify
cooperative, noncooperative, pre-start and partial-result native paths.
F4-E4-T3-ST3 owns the process boundary, child entry, real kill/reap tests,
reserved exit and immutable versioned receipts. Expose strict mode only with
both ends qualified. F4-E4-T1-ST2 binds actual four-seat policy evidence.
Use the [native reproduction](Evaluation-Worker-Lifecycle-Review.md) and the
[caller/process test matrix](Evaluation-Worker-Containment-Design.md#meaningful-implementation-acceptance).

## Linux process boundary qualification increment

[process_boundary.py](../../../tools/commander-benchmark/process_boundary.py) runs
one direct process with wall and cleanup limits. A dedicated single-threaded
Linux subreaper adopts orphaned descendants, including those that start new
sessions. After the direct child exits or times out, it kills and waits for
adopted children until the kernel reports ECHILD. If that proof fails, the
command exits unsuccessfully and supplies no verified termination record.
On success it emits process evidence including the child's actual exit code
and observed timeout. This module does not classify a game as NORMAL.

[Actual subprocess tests](../../../tools/commander-benchmark/test_process_boundary.py)
exercise exit 0, reserved exit 86, deadline kill and detached grandchild
termination on both clean exit and timeout. The first detached test uncovered a
kernel without /proc/thread-self/children. The fallback locates direct children
by kernel PPid and still requires the independent waitpid completion proof.

A subreaper suffices for cleanup while the supervisor lives. If that supervisor
itself is killed, its status and remaining children need an enclosing process
owner. F4-E4-T3-ST4 owns fail-closed restart and proof of subtree cleanup across
supervisor loss before campaign qualification. The selected Cloud host mounts
cgroup v2 read-only and disallows creating a new user/PID namespace. A delegated
cgroup or equivalent outer job boundary must be qualified on a supporting host
for crash recovery. ST3 still needs the dedicated game child, gameplay clock,
durable attempt publication and validated artifact handoff.

## Native worker boundary implemented

F4-E4-T3-ST2 installs a process-lifetime opt-in in the AI helper. The completed
callable publishes its witness after the final observer callback. On failed
get, cleanup runs even if diagnostics throw, and the strict boundary checks
worker ownership even if cancellation throws. An unproved live worker triggers
exit 86 before normal fallback. Interactive and general simulation entry points
do not enable the process boundary.

The [forked regression](../../../forge-gui-desktop/src/test/java/forge/ai/BenchmarkEvaluationBoundaryTest.java)
runs the real native worker with success, partial expiry, cooperative cancellation
and a surviving evaluator in one disposable JVM. It observes the completed
controls and the actual reserved exit code. The Maven reactor gate passed 36
native helper, worker-recording and simulation finalization cases on JDK 21.
This qualifies the native helper increment. End-to-end caller/child evidence and
safe recovery after supervisor loss remain prerequisites for a campaign.

The integrated supervisor supports a ready/release handshake. The child flushes
the assignment and marks ready after initialization. The parent starts a monotonic
game deadline before releasing play, inside the launch-to-reap wall envelope.
A real subprocess test waits through initialization longer than the game budget
and then verifies the game deadline kills the released child. Both clock causes
are distinct from native exit 86.

## Parent-to-child development integration

The [single-slot runner](../../../tools/commander-benchmark/README.md) binds the
frozen plan, ordered JARs, resolved properties and deck fingerprints to one real
child. It checks the release handshake, exit, four seat identities, MC activity
and winner. An independently readable parent receipt records the result. The
critical section covers all plans using the same run root. A competing or
interrupted parent cannot consume the waiting slot or overwrite prior evidence.
The report can read those parent receipts directly without native event logs.

F4-E4-T3-ST3 is complete for **development under a live Linux supervisor**.
The failure review found two gaps. Resolved bytecode can disappear from live
build directories; F4-E4-T1-ST4 freezes it. An interrupted supervisor can leave
children after its own death; the active marker refuses subsequent launches,
and F4-E4-T3-ST4 owns actual outer cleanup and restart qualification. Hosted
campaign execution stays gated on that latter proof and the corpus/resource
decisions. The development command is deliberately limited to its qualified
partition.

## Supervisor-loss review

The [slot lifecycle regression](../../../tools/commander-benchmark/test_run_slot.py)
starts the real slot supervisor, waits for its child to enter gameplay, then
kills that supervisor. A second slot on the same run root is refused and its
directory is never reserved. The original assignment survives without a terminal
receipt. A separately running Linux subreaper adopts, kills and waits for the
orphaned game and its detached child. The outer process reports two reaped
descendants. These are
different guarantees supplied by the durable marker and the living outer owner.

**Original F4-E4-T3-ST4 local review.** The deployment gate is recovery when
the outer owner itself is lost. Select the intended host's externally owned
process scope and demonstrate recovery there. Linux is an acceptable target for
unattended jobs. Choose the mechanism based on the host that will run those jobs.
On Linux a delegated cgroup or
service-manager unit can supply this scope. In the current Cloud workspace the
cgroup v2 mount is read-only and there is no user service-manager connection.
A different target OS needs an equivalent tested process lifetime boundary.

The acceptance case kills the outer owner during an active game with a detached
descendant, reopens the original assignment after restart, verifies the specific
scope is empty, and preserves or publishes exactly one disposition before another
slot is admitted. A PID disappearance, timeout, recycled process name or marker
age supplies no such proof. A missing original terminal result remains unknown.
Until qualified, retain an unresolved marker and its artifacts.

**F4-E4-T3-ST5 Complete (scoped), late completion observation.** Review of
supervisor suspension reproduced a deadline race. The regression stops the real
supervisor, lets its real child exit successfully after the wall deadline, then
resumes the supervisor. Previously wait() returned exit 0 and wallTimeout was
false. The common game/wall wait path now checks the monotonic deadline after
observing exit. The record retains both exit 0 and the expired clock. This
conservatively censors any completion first witnessed late, including cases in
which the exact child exit time cannot be established. Expired deadlines take
precedence over a normal-looking outcome. Older receipts retain their original
measurement semantics.

**ST4 Linux service implementation.** A
development slot can record its systemd user service invocation, cgroup and host
identity before launch. Recovery takes the same run-directory lock, verifies
the original subtree is empty or removed, and preserves the existing disposition
or publishes an unknown result before releasing admission. Local tests exercise
actual supervisor loss during receipt publication and refusal during contention.
The service acceptance test kills the main process during gameplay with a
detached descendant and exercises the restart command, receipt and next launch.
It requires a working user manager. Cross-boot recovery and older unbound slots
remain quarantined. [Service commands](../../../tools/commander-benchmark/README.md#recovering-an-interrupted-linux-service)

## Recovery evidence review

**F4-E4-T3-ST6 Complete (scoped).** Killing the supervisor after publication
and changing the winner to another valid seat reproduced a false recovery.
The old recovery accepted the edited result and removed the marker. Service
recovery now uses the same game checks as campaign restart. It reconstructs
the exact command using the saved paths and checks the service assignment,
frozen plan and config, process status, release file, raw child hash, timing
and outcome before unlocking. This uses the original records and does not
require rebuilding a now unavailable runtime.

The regression kills a real supervisor at marker removal, changes winner,
exit code, command or config separately, then restores the original bytes.
Each contradiction keeps the marker. A missing assignment alongside child
evidence also blocks recovery. Interruption before staging still produces
one unknown outcome. Interruption during recovery after publishing that
failure preserves its receipt and any verified first turn on retry.
The tests supply a local scope fixture. ST4 still requires a real user
service, detached child and observed cleanup on the intended host.

## Live service qualification review

**F4-E4-T3-ST4 Complete (scoped) on the reviewed WSL2 host.** The previous live probe changed execution
configurations between recovery and the next admission, which also changed
the plan digest. It now continues with the original control slot and verifies
both receipts under the original plan. It confirms the detached process is
a separate session leader in the service cgroup, holds a Linux process file
descriptor across supervisor death, and checks exit before admitting the
control. It checks refusal of a duplicate attempt and preserves the original
failure bytes. The process descriptor is an additional observation in the
test. Recovery still requires proof for the whole service subtree.

The [host command](../../../tools/commander-benchmark/README.md#check-service-recovery-on-this-host)
runs the actual live test and records the exact source hashes, kernel, Python
and manager versions where available. The Cloud test returned BLOCKED with
exit 2 because the user manager is unavailable. A separate CLI regression
checks a host without the manager executables. The local outer-owner test
verified two reaped processes after supervisor death. It cannot prove systemd
cleanup.

The [operator-supplied service check](../assessments/F4-E4-T3/wsl-service-check.json)
passed all six checks under WSL2, x86-64, Python 3.12.3 and systemd user
manager 255.4-1ubuntu8.18. All ten SHA-256 source digests matched the Git
blobs at `c77e3117ccf`. The report confirms a live detached descendant,
rejected concurrent admission, verified exit, preservation of the unknown
outcome, refusal of a retry and continuation of the original plan. This
qualifies a single service-bound slot on that stack. The probe uses a
protocol peer. Hardware timing, cross-boot recovery, loss of the systemd
manager itself and the campaign controller are outside that proof.
