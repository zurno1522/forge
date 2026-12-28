# Qualifying the Commander comparison runner

F4-E4-T1 design increment. Implement a dedicated one-game benchmark entry using
the normal Commander registration and match engine. Reuse Default profile
loading, RegisteredPlayer.forCommander, Match.createGame and native controller
overrides. The legacy simulator wraps a game in a timeout that invokes
finishAsDraw both on expiry and during finalization. A strict child must own its
lifecycle separately. The duel A/B harness has a different format, outcome
convention and registration scheme.

## Evidence required for a result

1. Freeze the parent manifest before launch. Bind run and unique attempt IDs,
   block/rotation/arm, ordered canonical deck digests, focal deck, format/rules
   and information condition, seed, source/build/script/profile fingerprints,
   exact child arguments and runtime limits. Reserve a fresh attempt directory.
2. Register exactly four distinct participants and resolve each seat by its
   actual RegisteredPlayer. Use the same identity for profile loading, setting
   the controller overrides, winner mapping and observing the first turn.
   Reject missing, duplicate or unexpected entries before play. Store participant
   IDs from the registration map, never parse a player display name.
3. Before any chooser runs, record the resolved game flags, profile/default
   properties and per-player override values for all four seats. At the native
   gates attribute reached search, completion, fallback and unavailable activity
   evidence by participant. A frozen assignment can legitimately have no reached
   search. Distinguish measured zero from unavailable measurement.
4. At natural completion require four-seat binding, actual starting participant
   (or explicit pre-start termination), native outcome and authenticated attempt
   identity by parent-owned path plus manifest digest. Validate the required
   child receipt after exit, then publish the parent disposition once. Engine
   events remain in emitted order. Optional full/filtered tracing can supply
   diagnostics from the same game. Each attempt still counts once.
5. Keep host/runner reliability, duration and all scheduled slots visible even
   if the child dies before opening its trace. An exit code of zero alone is
   insufficient. Refuse unknown versions and mismatched/partial receipts. An
   unknown start on a censored slot remains unknown.

## Resource calibration

Use serialized, isolated children first. Record host model, effective CPU quota
and affinity, memory limit, OS/JDK, GC/heap flags, build and storage. Classify
results by actual machine. For F4-E4-T1-ST3, use the observed Codex Linux
allocation as the staging reference for repeatable single-game comparisons. Run one four-player
Commander game at a time with three logical CPUs in the affinity mask, a shared
sustained quota of two CPUs (`cpu.max` of `200000 100000`) and an 8 GiB
environment memory limit (`memory.max` of `8589934592`). The sampled VM
reported an Intel Xeon Platinum 8573C. Record the effective limits alongside
each calibration run because cloud allocations can change. Earlier game timings
lack contemporaneous quota evidence. Personal-PC and parallel training runs
can be measured separately. Release throughput and minimum PC specifications
still require workload measurements.

Measure parent monotonic launch-to-reap wall time, child initialization,
gameplay, terminal cleanup, process CPU and peak resident memory with units and
measurement source. Mark unsupported measures missing. Count cache warmup and
setup separately, interleave H/H and H/M on development seeds, and retain cold
starts, failures and short circuits. Keep trace mode fixed. For each proposed
operating limit report completed/assigned, reached work, median and tail duration,
memory and the fraction censored by cause for each arm. Record timeout durations
as censored; they cannot estimate the uncapped tail by themselves.

Use those observations to propose common game/wall/heap/concurrency limits and
the number of independent blocks affordable within a stated session budget.
Include startup, failed attempts and reap in total cost. If limits mostly censor
one arm, revise on development data or narrow the experiment before freezing.
Publish the limits, measurement precision and claim scope together. No numeric
budget or average-user benchmark has been measured in this design.

**Review.** The existing trace maps lobby identity to 1-based participant ID,
but the controller can disable or pause MC midgame. A settings snapshot alone
cannot establish participation in actual decisions. F4-E4-T1-ST2 owns the
four-seat registration/assignment and exposure evidence. F4-E4-T1-ST3 owns actual
development calibration after containment, a runnable matchup and a designated
reference system are available.

[Simulation source inventory](Benchmark-Evidence-Inventory.md) ·
[Participant identity map](../../../forge-gui-desktop/src/main/java/forge/view/SimulationTraceRun.java)

## Dedicated development child

The [child JVM](../../../forge-gui-desktop/src/main/java/forge/view/CommanderBenchmarkChild.java)
uses normal Commander registration (40 starting life), the native match engine,
a seeded Java Random and explicit per-seat controller overrides. Its first-turn
observer listens to GameEventTurnBegan on the original game. GameEventGameStarted
precedes opening-hand actions and can name a different player. Supplying a
startGameHook would also change engine priority behavior. Neither is used as a
substitute for observing the first turn.

The assigned record contains actual section/card counts and all resolved
AiProps. The terminal record includes per-original-controller picker entries,
returned reasons, rollouts and choices decided by rollouts. These counts cover
native main, reactive, land and attack picker calls. A returned search choice
can still be rejected by subsequent native validation. The outcome record only
claims search participation. Detailed downstream fallback/commit attribution
retains its existing trace owners.

For inspecting four local lists before any study, run the child on the built
desktop classpath with arguments `--inspect output.json deck1.dck deck2.dck
deck3.dck deck4.dck`. Use a fresh output file and the ordinary Forge working
directory for assets. Inspection resolves defaults and snapshots without playing.
F4-E2-T1-ST3 still owns list legality, power qualification and split history.

The Linux supervisor measures reaped-child user/system CPU via RUSAGE_CHILDREN
deltas and reports the largest individual child peak RSS in KiB when the
benchmark sets a new child high-water mark. A preceding helper such as
systemctl can leave the peak unchanged. In that case the benchmark's peak
is unknown. Simultaneous process-tree peak RSS requires separate measurement. F4-E4-T1-ST3 still needs calibrated operating limits on the selected reference.

**F4-E4-T1-ST4, executable classpath review.** A development game launched
against loose target/classes directories lost forge.game.player.PlayerOutcome
during a concurrent reactor compile. The JVM exited 1 and the parent preserved
CHILD_FAILURE. The corrected runtime accepts an ordered digest-pinned JAR list,
copies it into the execution directory and launches from the verified copies.
The [snapshot regression](../../../tools/commander-benchmark/test_runtime_inputs.py)
changes the build after staging, checks that the launch bytes remain intact and
exercises rejection and retry of a changed source. Full assets, environment and
reference-host provenance still require qualification before held-out evaluation.

For reference-host calibration, process evidence now includes the Linux kernel,
architecture and launch affinity count. The supervisor records
`host.cgroupV2Limits` at launch, from its own group up to the visible mount
root. Each level preserves the kernel's `cpu.max` (quota and period in
microseconds) and `memory.max` (bytes). `max` means unlimited at that level.
Null denotes unavailable information. Inspect the tightest visible limits
across levels, allowing for shared capacity and ancestors hidden by namespaces.
A launch snapshot cannot establish exclusive use or unchanged limits throughout
a game. The local process check found three affinity CPUs, `200000 100000`
and `8589934592`. Older receipts cannot be assigned these values retroactively.

Child inspection and assignment records
include the actual VM name/version, available processors and maximum heap. In
two native inspections on the same three-CPU affinity mask, JVM processor limits
of one and two produced counts of one and two; the observed heap maxima were
778,502,144 and 1,073,741,824 bytes. These are OS/JVM observations, not measured
throughput or a claim about average-user machines. Retain external container
quotas, GC/heap arguments and machine identity in the reference configuration.
Older rotation receipts lack these fields and retain unknown host values.

The [Windows hardware report](../../../tools/commander-benchmark/Get-ForgeHardwareReport.ps1) records physical host specifications for optional comparisons. Measure WSL and container allocations on the Linux side.

### First WSL challenge pair

**F4-E4-T1-ST3, development evidence only.** The first upload
repeated rotation 0 of the [owner block](../assessments/F4-E2-T1/repaired-owner-block.json)
on seed 234324971772893. The Doctor occupied seat 1. Emmara started in
seat 4 and Atarka won from seat 2 in both games. Both completed normally.
The six other scheduled games had no receipts in this upload.

| Setting | Slot preparation | Launch through exit | Native match within that interval | Peak child RSS |
| --- | ---: | ---: | ---: | ---: |
| Default heuristics | 2.69 s | 20.38 s | 13.88 s | 737 MiB |
| Doctor Monte Carlo | 2.57 s | 27.58 s | 21.33 s | 782 MiB |

Preparation plus launch through exit totaled 53.22 seconds. The Doctor
returned all 16 search calls and attributed all 16 decisions to 81 rollout
attempts. The reasons were nine overrides, one target override, four retained
heuristic choices and two holds. No opponent used search. The archived
staging pair totaled 119.27 seconds by the same measure, with 31 rollout
attempts and five too-slow returns. The WSL checkout reported
`4ef5b684ad2` and staging used `adaaa10bb84`. CPU allocations, JVMs and
engine code differed. This comparison cannot isolate the effect of hardware
or establish a typical duration, a safe parallelism level or a pilot gain.

**Verification.** Reproduced the outcome, resource and seat reports.
Matched the plan's assignments to the archived block, checked campaign
source hashes, receipt and assignment checksums, raw child hashes, registered
printings, policy settings, starting seats, outcomes and native timings.
The ZIP omits the full runtime configuration and logs, so build identity
and worker warnings cannot be verified independently. Keep the existing
reference budget. Reconcile any cumulative upload by plan, slot and
receipt before counting the remaining rotations. Keep the everyday-use
repeat separate even when the plan and slot IDs match.

### WSL challenge rotation under mixed load

**F4-E4-T1-ST3, local development replay complete.** The cumulative upload
contained the same plan, revision, inspection, campaign metadata, checksums,
assignments, receipts and child records as the [first pair](#first-wsl-challenge-pair)
for rotation 0. Count those games once. Verified all eight slots in schedule
order against the archived owner plan, using the local configuration digest.
All three uploaded reports reproduced from the evidence. Each deck started
once per setting. The same build and log verification limits apply.

The operator recalls that Slay the Spire 2 may have been open and idle
during Run A (Doctor seat 1) and reported other activity during Run B
(Doctor seats 2–4). Neither session establishes a quiet baseline. The `idle` directory
identifies the cumulative run. It does not measure background activity.
The assignments changed between A and B, so their timings cannot isolate
the cost of multitasking or the effect of seating.

| Doctor seat | Heuristic winner | Seconds | Monte Carlo winner | Seconds | Search calls | Rollout attempts |
| --- | --- | ---: | --- | ---: | ---: | ---: |
| 1 | Atarka | 23.07 | Atarka | 30.15 | 16 | 81 |
| 2 | Y'shtola | 32.11 | Atarka | 26.01 | 12 | 51 |
| 3 | Atarka | 23.02 | Atarka | 28.73 | 15 | 83 |
| 4 | Atarka | 32.37 | Y'shtola | 44.59 | 20 | 99 |

Slot preparation plus launch through exit totaled 240.05 seconds, including
186.83 seconds for the six Run B games. Across both sessions, mean costs
were 27.64 seconds per control and 32.37 seconds per candidate. Peak child
RSS reached 948 MiB.
All eight games completed normally. On staging, the same assignments cost
548.30 seconds including two candidate timeouts with the Doctor in seats
3 and 4. This compares observed costs including failures across different
builds and resource allocations. Keep the reference limits unchanged.

Only the Doctor candidate used search. All 63 calls returned. Rollouts
informed 62 decisions, including 28 overrides, four target overrides,
24 retained heuristic choices and six holds. In seat 4 the picker returned
the heuristic once because it lacked a usable simulation for that line.
No call reported `too-slow`. These summaries cannot identify the specific
card involved or rule out worker warnings. One seed and no Doctor wins in
either setting leave pilot strength unresolved.

### WSL everyday-use repeat

**F4-E4-T1-ST3, Run C verified.** Run C repeated [Run A](#first-wsl-challenge-pair)
with the Doctor in seat 1. Both games finished normally, with Emmara
starting and Atarka winning each time. Times include slot preparation
and launch through exit. The native match runs within that interval.

| Setting | A total | C total | C native match | C peak child RSS |
| --- | ---: | ---: | ---: | ---: |
| Default heuristics | 23.07 s | 23.67 s | 14.12 s | 735 MiB |
| Doctor Monte Carlo | 30.15 s | 30.61 s | 21.63 s | 794 MiB |

The pair took 54.28 seconds compared with 53.22 seconds in A, an increase
of 1.06 seconds (2.0%). A's background activity is uncertain and the
receipts do not measure other Windows applications. One repeat cannot
attribute that difference to multitasking. Keep the reference budget
unchanged.

**Verification.** Reproduced the outcome, resource and seat reports and
verified both receipts and child hashes. The plan, reported revision,
inspection and campaign metadata matched A. The assignments differed only
in run paths and service identity. The decoded child records differed only
in native match duration. The Doctor again returned all 16 search calls
with 81 rollout attempts and the same decision counts. The summaries
cannot establish identical play sequences. Count ten local game executions
across A–C, eight distinct scheduled slots and one development seed.

**F4-E4-T1-ST3, repeat upload review.** Both subsequent idle ZIPs,
including the one labeled two attempts, contained the same 39 files as
the eight-game upload. Every file matched byte for byte. Only ZIP entry
timestamps on the three generated reports changed. Count zero additional
executions. Neither upload measures performance after applications closed.
Use a [fresh quiet pair](../../../tools/commander-benchmark/Windows-Local-Runs.md#fresh-quiet-pair-after-a-completed-rotation)
to repeat the first two assignments without resuming the completed rotation.

### Fresh WSL pair and extended rotation

**F4-E4-T1-ST3, local follow-up verified.** The two games in
`quiet-pair.zip` had fresh receipts. The first two receipts in
`everyday-8-attempts.zip` matched Run C exactly. The remaining six
were new. All eight new games completed normally. Reproduced the three
reports for each upload and checked assignments, receipt checksums,
child hashes, outcomes, native timing and search activity. The plan,
reported revision, inspection and campaign metadata matched the original
rotation. Across both rotations and the fresh pair there are 18 distinct
executions of eight assignments on one development seed.

Only the following pairs share the same seat 1 assignments. Totals include
preparation and launch through exit. Differences use unrounded times.

| Session | Default | Doctor Monte Carlo | Pair total | Monte Carlo rollout attempts |
| --- | ---: | ---: | ---: | ---: |
| A, background activity uncertain | 23.07 s | 30.15 s | 53.22 s | 81 |
| C, everyday use | 23.67 s | 30.61 s | 54.28 s | 81 |
| Quiet repeat after app closures | 21.90 s | 29.26 s | 51.17 s | 84 |

Atarka won all six. The quiet pair took 3.11 seconds less than C (5.7%).
Of that difference, 1.89 seconds came from gameplay and the rest from
preparation and process overhead. All 16 search calls returned in each
candidate game. These runs lack concurrent Windows load measurements.
One quiet pair with different search effort cannot establish how much
closing apps saved. Keep the reference budget unchanged.

The extended rotation took 234.20 seconds including C. The operator
confirmed that the six games at 13:17–13:30 ran after closing applications.
For the quiet comparison, use those six games (Doctor seats 2–4, 179.92 s)
and the fresh seat 1 pair (51.17 s). Exclude C. This covers each scheduled
assignment once across two result folders. The totals sum game costs
across sessions and exclude gaps between launches.

| Eight assignments | Default mean | Doctor Monte Carlo mean | Total | Mean per game | Rollout attempts |
| --- | ---: | ---: | ---: | ---: | ---: |
| Original, mixed use | 27.64 s | 32.37 s | 240.05 s | 30.01 s | 314 |
| Quiet, operator confirmed | 25.98 s | 31.79 s | 231.09 s | 28.89 s | 324 |

All eight quiet games completed normally in 8.96 seconds less total time
(3.7%). Search effort and one outcome varied, so the difference cannot
be attributed solely to background activity.

All four control winners matched the first rotation. With the Doctor in
seat 2 using Monte Carlo, the winner
changed from Atarka to Y'shtola. Search calls changed from 12 to 13 and
rollout attempts from 51 to 58. The other three candidate winners matched.
Time-limited search can vary on the same seed. The summaries cannot
identify the play that changed the result or establish its cause. Retain
both outcomes as development observations without adding independent seeds.

## Development cost report

Run [resource_report.py](../../../tools/commander-benchmark/resource_report.py)
on one plan and its parent receipt directory. The outcome and cost reports
use the same slot, plan, path and disposition checks. Costs require the
original process evidence. A dispositions-only export cannot supply them.

* Completion uses **all** assignments in an arm. Missing receipts, confirmed
  unstarted slots and a recovered supervisor failure without measurements
  count separately. Unknown costs never contribute a zero-duration sample.
* Each distinct observed host object gets its own group. An older receipt
  with no host data remains in an unknown group. Identical OS and quota
  observations cannot establish physical machine identity or idle capacity.
* The elapsed total sums measured launch through final reap, including failed
  attempts. CPU sums child user and system seconds. Neither includes setup
  before launch or report processing. Peak RSS is per attempt in KiB.
* The median uses the midpoint for even counts. The nearest-rank 95th
  percentile takes sorted item ceil(0.95 n) starting at one. Always check
  the observed count. A missing peak, release or completion contributes no
  value to the corresponding distribution.
* Normal release-to-reap time includes termination and cleanup. It cannot
  isolate gameplay. Keep timed-out costs in the overall distribution and
  the clock counts separate. They supply no uncensored completion time.
  Reserved exit 86 retains worker-abandonment precedence over a deadline.
  The clock remains in `timeoutClocks` as a secondary observation. Never add
  clock counts to the status totals.

The first pinned development pair on seed 12051302 completed with seat 1
starting and seat 4 (The Ur-Dragon) winning in both arms. The candidate made
85 rollouts on seat 1 alone. Candidate and control launch-to-reap costs were
78.67 and 65.91 seconds respectively. Each arm had three other unplayed
rotations. Use this as a reporting check only. ST3 still requires qualified
containment, a selected matchup, setup costs, repeated blocks and limits.

### Compiled baseline correction

**F4-E4-T1-ST23.** Treat the [matched screen](../assessments/F4-E2-T1/clash-screen-plans.json)
and its CLI and [dedicated child replays](../assessments/F4-E4-T1/clash-child-pair.json)
as evidence for the archived classpath beginning `eded064e1d3c`.
The checkout revision and the CLI revision argument overstated which
fixes were present. Inspecting the archived classes showed that
AITimeoutTracker lacked effectiveDeadlineNanos and that AiController and
AiAttackController lacked the corresponding calls. The AI JAR also
lacked AiOptionalSacrifice. Preserve the actual outcomes and clock
measurements. They cannot establish whether the nested deadline fixes
worked. This finding applies to these specific local binaries.

For the [progress build](../assessments/F4-E4-T1/progress-build.json), compiled all production sources of core, game,
AI, GUI and desktop in dependency order into empty directories using
JDK 21 with Java 17 release compatibility and the same external JARs.
Checked the corrected deadline method and both callers, then reran
native inspection of the four pinned decks. The complete parsed inspection
matched, including properties and printings. Identical inspection output
alone cannot prove identical engine code. The new build and progress
instrumentation changed together, so the replay cannot isolate their
individual effects on elapsed time.

### Matched screen startup review

**F4-E4-T1-ST18.** The [development screen](Commander-Corpus-and-Rotation.md#matched-screen-results)
left only one natural finish. In 46 of the 48 launches, estimated time
to trace creation exceeded the 30 seconds available for everything
outside the 90-second game within the 120-second process window. Median
estimated time was 37.9 seconds. A shorter startup could leave room for
the entire game clock.

[Four diagnostic replays](../assessments/F4-E4-T1/clash-startup-review.json)
reused block 0, rotation 0 of both [frozen lineups](../assessments/F4-E2-T1/clash-screen-plans.json).
Ran serially in the order below on the reference allocation. Each launch
used a fresh Java 21 process, isolated home, 256 MiB initial and 1 GiB
maximum heap, Default heuristics, no search, full CLI tracing and the
original 90/120/8 second game, wall and cleanup limits. Tier 1 adds only
`-XX:TieredStopAtLevel=1`. Checked the classpath, lists and build inputs.
The parent polled for trace creation at 50 ms intervals. This includes
launcher overhead and precedes gameplay. The CLI has no release handshake.

| Lineup | JVM | Trace seen (s) | Launch to reap (s) | CPU (s) | Peak RSS (MiB) | Turns begun | Deadline |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Isshin | Default | 29.82 | 120.17 | 229.34 | 841.4 | 22 | Process |
| Isshin | Tier 1 | 21.90 | 113.23 | 124.87 | 794.6 | 32 | Game |
| Atarka | Tier 1 | 19.54 | 111.03 | 122.35 | 771.2 | 26 | Game |
| Atarka | Default | 28.84 | 120.12 | 229.94 | 739.1 | 24 | Process |

The JVM setting recovered 7.91 and 9.30 seconds before trace creation.
Both tier 1 games still timed out. The CLI reported 91,374 and 91,468 ms
on its stopwatch, which includes game creation and timeout handling.
Both processes exited zero. Neither administrative draw counts as a
verified result. The two baseline processes reached the outer deadline.
The process supervisor did not own the CLI game timer, so its gameTimeout
flag remains false in all four records. The game classifications come
from the two complete traces.

All four starters and all 16 seat comparisons matched the original deals,
mulligan counts and keeps. Checked event order and compared parsed records
after the header, omitting AI events with per-run measurements. The first
1,032 Isshin and 1,265 Atarka non-AI records matched through the end of
the intact original evidence. Both tier 1 traces also matched through the
entire intact baseline sequence, 1,165 and 1,298 records respectively.
Only newline-terminated events counted. These comparisons do not establish
deterministic replay or equal search behavior.

**Decision.** Keep the defaults. Faster trace creation alone did not
restore completion. These are four censored observations on one exposed
seed. Preserve the 48 original attempts unchanged and keep the WSL
development-child results separate.

### Completion without full tracing

**F4-E4-T1-ST19.** [Two untraced launches](../assessments/F4-E4-T1/clash-trace-cost-review.json)
repeated the tier 1 assignments above in reverse order. The only change
to gameplay options was removing `-log-game` and its path. The printed
lineups, profiles and seed matched their traced counterparts. Checked
the same classpath, deck files and build inputs before and after play.

| Lineup | CLI time (ms) | Launch to reap (s) | CPU (s) | Peak RSS (MiB) | Status |
| --- | ---: | ---: | ---: | ---: | --- |
| Atarka | 91,538 | 111.04 | 124.25 | 783.8 | Game timeout |
| Isshin | 91,332 | 113.74 | 125.39 | 731.7 | Game timeout |

Both processes exited zero and printed draw messages during cleanup.
The [CLI](../../../forge-gui-desktop/src/main/java/forge/view/SimulateMatch.java)
reported execution TIMEOUT for both. Neither produced a verified winner
or natural draw. These launches have no evidence of actual openings or
progress through turns. Matching the printed command inputs cannot
establish matching trajectories.

Removing full tracing did not restore completion in these two games.
The clocks cut off all four tier 1 launches. Subtracting their durations
cannot measure the cost of tracing or estimate uncapped game lengths.
Preserve diagnostics separately from the strict benchmark child, which
uses its own release and completion protocol. Keep the current settings
pending a decision on the time budget.

### Player deadlines in the matched screen

**F4-E4-T1-ST21.** Rechecked the [48 controls](../assessments/F4-E2-T1/clash-screen-results.json)
and the four traced and two untraced replays above. Verified the recorded
hashes for all 54 logs and 52 traces. Only the original 48 games contribute
to the decision counts below. All used heuristics with Monte Carlo off.

* All 45 process kills occurred in games where the trace first appeared
  more than 30 seconds after launch by the file timestamp estimate.
  The median was 38.46 seconds. That left about 81.54 seconds at most
  for gameplay in a 120-second process. The game timer starts later.
  These games had begun 16–33 global turns, with a median of 21.
* The 42,951 intact AI_DECISION records comprised 39,088 reactive and
  3,863 main-phase selections. Median elapsed time was 20.8 ms, the
  99th percentile about 460 ms and the maximum 4.395 seconds. There
  were 42,950 COMPLETED records, zero AI_TIMEOUT and one EVALUATION_TIMEOUT.
  The [five-second default](../../../forge-game/src/main/java/forge/game/Game.java)
  applies to a player's thinking session. Nested work can share its
  remaining time. Elapsed selection time alone cannot prove expiry.
* The [worker log check](../../../tools/commander-benchmark/search_report.py)
  found no AI evaluation timeout stack marker in any of the 54 logs.
  All six native game timeouts printed InterruptedException while waiting
  on spell evaluation. Neither a silent worker expiry nor unfinished work
  in a killed JVM can be excluded.

**Atarka block 0, rotation 1.** On turn 28 event 3979 was the administrative
draw. Event 3980 was main-phase decision `3:1202`, marked EVALUATION_TIMEOUT
after 64,588,741 ns. Event 3982 reported a game timeout.
[SimulateMatch](../../../forge-gui-desktop/src/main/java/forge/view/SimulateMatch.java)
registers the draw callback that [TimeLimitedCodeBlock](../../../forge-gui-desktop/src/main/java/forge/view/TimeLimitedCodeBlock.java)
runs before interrupting the game thread. [AiController](../../../forge-ai/src/main/java/forge/ai/AiController.java)
uses the same legacy status for an interrupted wait and an expired wait.
The log and ordering support cancellation by the game clock. Do not
count this record as evidence that the player exhausted five seconds.

Keep the player limit unchanged. ST20 should compare completion and
progress under wider game and process limits. If a game still stops,
capture live progress or worker stacks before inferring a stall from a
partial trace.

### Wider game and process deadlines

**F4-E4-T1-ST20.** Both [approved replays](../assessments/F4-E4-T1/clash-wider-deadlines.json)
finished normally. Repeated the default JVM assignments from the
[startup review](#matched-screen-startup-review), Isshin then Atarka,
on development seed 152906491004734. Raised the CLI game limit from
90 to 180 seconds and the process limit from 120 to 240 seconds.
Kept the five-second player session, eight-second cleanup allowance,
1 GiB maximum heap, full trace, four Default heuristics and serial launch.
Verified both live command lines, host limits and the pinned inputs.

| Lineup | Winner | Global turns | CLI game (s) | Process (s) | CPU (s) | Peak RSS (MiB) | Completed decisions | Longest decision (s) |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Isshin | Y'shtola | 45 | 162.824 | 193.28 | 373.58 | 884.9 | 2,194 | 3.258 |
| Atarka | Atarka | 32 | 138.902 | 171.86 | 333.31 | 847.7 | 1,693 | 1.799 |

The CLI stopwatch includes game creation. The process window runs from
launch through reap. Both exceeded their respective previous limits.
Neither log contained an AI worker timeout marker or interrupted wait.
Both game and run footers reported NORMAL, and both winners matched
the CLI result. The Doctor was the last opponent eliminated in each game.

Verified all four registrations, starting seats, initial deals, mulligan
counts and keeps against each earlier attempt. Comparing parsed records
after the header with AI events omitted, Isshin matched all 1,032 intact
events from the original screen and 1,165 from the default JVM replay.
Atarka matched all 1,265 and 1,298 respectively. This covers both
earlier cutoffs. The launcher polled for trace creation every 50 ms and
file growth every 250 ms thereafter. Turn times in the receipt indicate
when a file size observation first covered the complete turn start
record. Buffering and polling delay these observations. They cannot
measure individual decision latency.

**Interpretation.** The earlier stops are consistent with running out
of time during continuing play. Keep the player limit unchanged. The
longer game used most of the new allowance even without Monte Carlo.
These two games share one exposed seed and cannot establish reliability
for the full screen or the dedicated benchmark child. Preserve the
original attempts, defaults and split reservations. F4-E4-T1-ST3 owns
the next development comparison.


### Dedicated child under wider deadlines

**F4-E4-T1-ST3, one development pair.** The [two receipts](../assessments/F4-E4-T1/clash-child-pair.json)
cover rotation 0 of the Atarka lineup on seed 152906491004734. Used a
fresh development plan and run directory. Verified the executable JARs,
resource trees, four registered decklists, printings, profiles and policy
overrides. Both games started with Doctor/Yasmin in seat 1, followed in
seat order by Y'shtola, Atarka and Emmara. Only the second game enabled
Monte Carlo, on seat 1 alone. Both used a 1 GiB maximum heap and the same
180-second game, 240-second process and 8-second cleanup allowances.

| Doctor pilot | Launch to release (s) | Available after release (s) | Launch to reap (s) | CPU (s) | Peak RSS (MiB) | Deadline reached |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| Heuristic | 44.81 | 180 | 225.00 | 363.68 | 904.6 | Game |
| Monte Carlo | 44.37 | 180 | 224.56 | 354.31 | 845.8 | Game |

The supervisor reached the game deadline in each case with about 15
seconds left on the process clock. Increasing only the process limit
would leave those deadlines unchanged. The release window includes JVM
exit. Neither child published a terminal record, so native match times,
winners, rollout counts and fallback reasons remain unknown. Both starting
seats survived verification. The deadline, resource, rotation and search
reports each retain three unplayed rotations per arm as missing.

**Separate AI timeout.** The candidate log contains one TimeoutException
in the [spell evaluation wait](../../../forge-ai/src/main/java/forge/ai/AiController.java)
and an empty worker stack sample. The waiting thread was in the original
game's priority loop. The worker receives the time remaining in the
shared thinking session. The log identifies neither the acting seat nor
the expensive operation. Further messages followed. The control printed
no worker timeout marker. Neither log printed a picker failure.

During the candidate only, an external observer sampled Linux process
CPU and thread names roughly once per second. Four distinct Game AI Eval
thread IDs appeared in the final 30-second window, including one around
179 seconds after release. This suggests continued evaluation activity.
It cannot count decisions, prove advancement to another turn or attribute
work to Monte Carlo. The samples and logs are diagnostic and separate
from the parent's verified outcomes.

**Review.** The earlier full CLI control finished, but this runner uses
a different launch and recording path. Equal deck registrations, seed
and starting player do not establish identical draws or play. Neither
a speed comparison nor an estimate of win rate follows from two censored
attempts. Keep the old results and settings intact. Prioritize a check
of turn progress and partial search counters before expanding the rotation.


### Turn progress under the game deadline

**F4-E4-T1-ST22.** Replayed the same two rotation 0 assignments from
the dedicated pair with the [clean build](#compiled-baseline-correction)
and [turn diagnostics](../../../tools/commander-benchmark/README.md#follow-a-development-game-turn-by-turn).
The [receipts and observations](../assessments/F4-E4-T1/clash-turn-progress.json)
retain the original seed, seat order and policy assignments. Doctor/Yasmin
started both games. Both received the full 180 seconds after release.
The 240-second process limit and eight-second cleanup allowance were unchanged.

| Doctor pilot | Launch to release (s) | Launch to reap (s) | Last turn start | Native elapsed (s) | Priority calls across the pod | Prior writes (ms) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Heuristic | 48.08 | 228.20 | 34, Atarka | 174.97 | 1,667 | 58.02 |
| Monte Carlo | 35.57 | 215.79 | 40, Doctor/Yasmin | 177.57 | 1,964 | 78.76 |

The longest observed intervals between successive turn starts were
18.49 seconds on turn 25 and 11.70 seconds on turn 24 respectively.
Each interval spans many actions. Neither log printed an AI evaluation
timeout marker or rollout failure. Both games advanced close to the
deadline. The final unfinished turns remain unobserved. Both receipts
remain game timeouts with unknown outcomes and three missing rotations
per arm. This replay adds no independent sample.

Only Doctor/Yasmin in the candidate game recorded searches. By turn
40 the picker had started and returned 16 times, with 16 rollout
attempts, 16 `too-slow` returns and zero rollout decisions. These are
partial counts. The regular search report still has no completed games.

The 33 and 39 measured writes took under 0.05% of elapsed time in
each game. This measures time inside the observer through the previous
flush. It excludes the last write and indirect effects on gameplay,
scheduling and garbage collection. The older binaries differ, so the
earlier pair cannot serve as an overhead control.

**Verification.** A separate four-seat test used deliberately short,
nonconforming libraries of nine basic lands to reach a native finish.
Its 23 turn starts and final record survived. All four search totals
(zero) and the 27,277,546,067 ns match duration agreed with the child.
The supervisor tests also check a nonzero search, a partial write
during termination and disagreement with a valid outcome. Exclude
the fixture from deck results. Keep default limits and the other
assignments unchanged pending review of the fallback reasons.

### Why the picker returned too-slow

**F4-E4-T1-ST24.** In the [turn observations](#turn-progress-under-the-game-deadline)
each of the 16 calls attempted one candidate. The
[picker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java)
returns `too-slow` only when it stops before evaluating two candidates
in round one. Two checks can cause this. The memory check runs only
on heaps up to 768 MiB. A separate JVM probe with the staged JARs and
the replay's Java command reported `Runtime.maxMemory()` of
1,073,741,824 bytes and `constrainedHeap()` and `lowMemory()` both false.
That rules out this guard for the replay. It cannot exclude GC costs.

The remaining check projects the cost of one more attempt using the
first one's duration. It declines the second when elapsed time plus
that estimate exceeds twice the effective search budget. Elapsed time
includes building the candidates. An attempt can include revalidation
and targeting and can fail to return a usable score. A `too-slow` return
therefore establishes neither a successful playout nor a worker timeout.

The registered profile starts at 450 ms per decision and 2,000 ms per
turn. The [controller](../../../forge-ai/src/main/java/forge/ai/AiController.java)
caps the allowance by remaining turn budget and doubles it for end-step
search. The picker also caps its budget at half the remaining AI session.
The snapshots cannot recover the effective budget of any individual call.
A propagated AI deadline expiration has its own `deadline` reason.

The controller pauses search after four consecutive slow returns.
The fourth, eighth, twelfth and sixteenth returns fell in turns 9, 17,
24 and 37. The pauses allow resumption on game turns 12, 23, 33 and
46 respectively. The next observed calls came on turns 13, 23 and 33.
The final snapshot was on turn 40. These are pod turns, including other
players' turns. All 18 [circuit breaker tests](../../../forge-gui-desktop/src/test/java/forge/ai/FlatMcCircuitBreakerTest.java)
passed on the clean build, including pause, recovery and reduced search.

**Review.** Increasing the process deadline alone would not make the
second candidate affordable. A longer game could still finish without a
single search decision. Both pilots reached the game deadline, so these
observations cannot attribute the game timeouts to Monte Carlo. Measure
candidate preparation, first attempt cost and remaining budget separately
before considering changes to the picker or the game window.

### Cost of a second candidate

**F4-E4-T1-ST26.** The [timed replay](../assessments/F4-E4-T1/clash-picker-cost.json)
covers only the Doctor/Yasmin candidate in rotation 0 of the exposed
Atarka matchup. The clean five-module desktop build passed the same
native inspection as ST22. The runner used seed 152906491004734, a
1 GiB heap and the existing 180/240/8 second development limits.
The [timing option](../../../tools/commander-benchmark/README.md#measure-the-second-candidate)
collects measurements in the original controllers. Each turn flushes
the previous interval. The reader reconciles each seat's calls against
the changes in returns, reasons, attempts and decisions.

**Results.** Doctor/Yasmin started. The last complete snapshot was the
start of turn 35 at 179.842 seconds. The game deadline expired after a
full 180-second release window. Launch to release took 41.59 seconds,
and launch to reap took 221.79 seconds. The process deadline did not
shorten play. There were no printed AI evaluation timeouts or picker
failures. The outcome and any work after that snapshot remain unknown.
The other seven slots remain unplayed.

| Measurement across 12 calls | Minimum (ms) | Median (ms) | Maximum (ms) |
| --- | ---: | ---: | ---: |
| Candidate preparation | 0.03 | 0.05 | 212.30 |
| First attempt | 635.01 | 997.83 | 1,279.35 |
| Elapsed at second check | 733.90 | 1,018.25 | 1,284.54 |
| Hard allowance | 396.26 | 900.00 | 900.00 |
| Projected total for two attempts | 1,368.91 | 1,995.79 | 2,563.89 |
| Amount over allowance | 583.80 | 1,095.79 | 1,663.89 |

The first attempt accounted for 11.678 of 12.000 seconds summed through
the second checks (97.3%). Preparation consumed 0.317 seconds. Eleven
calls received 450 ms of soft budget and one received 198.13 ms. The AI
session cap reduced none of those requests. Ten had already exceeded
the hard limit at the check. The other two had time left but too little
for another attempt at the estimated cost. All 12 returned `too-slow`.

Eight of nine main-phase attempts hit the rollout deadline. The other
main-phase attempt and all three response attempts produced a score.
Even among the four scored attempts, the median projected total was
1,765.69 ms. No second candidate ran. These observations describe
one game. They cannot establish that search caused the game timeout.
The 16 earlier returns remain a separate replay without timing data.

**One comparison on turn 13.** The first candidate generated a score.
The picker had spent 743.74 ms including 3.59 ms preparing candidates
and 740.06 ms attempting the first one. That left 156.26 ms of its
900 ms allowance. It estimated that trying the second would take another
740.06 ms, putting the two together at 1,483.80 ms. The projection
exceeded the limit by 583.80 ms. A later call that turn received only
198.13 ms of soft budget after previous searches consumed most of the
2,000 ms turn allowance. Its hard limit fell to 396.26 ms.

**Interpretation.** The [picker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java)
checks its rollout deadline between simulated plays. An expensive
operation can cross the deadline before the next check. A score can
also arrive after the nominal limit if no further check intervenes.
The projection uses the first attempt's elapsed time even when it
returned no score. The cost of completing an interrupted rollout is
unknown. Doubling a measured duration cannot establish a working
budget for comparing two valid plays.

### First rollout stage costs

**F4-E4-T1-ST27.** The [individual measurements](../assessments/F4-E4-T1/clash-rollout-stages.json)
cover the original Doctor/Yasmin controller in seat 1 of the Atarka
development matchup, rotation 0, seed 152906491004734. The clean build
matched the previous inspection of the decks, printings, profile and
JVM settings. The [V3 diagnostic](../../../tools/commander-benchmark/README.md#profile-the-first-rollout-by-stage)
records only the first attempt and uses the existing deadline checks.
The other seven assignments were left unplayed. This is a separate
replay of an exposed assignment. The number of calls and game trajectory
can vary between runs.

**Results.** The last complete snapshot was turn 37 at 171.646 seconds.
The supervisor released the game after 43.97 seconds of startup, granted
the full 180 seconds and reaped the process after 224.12 seconds. The
game deadline expired. No worker timeout or picker failure was printed.
The unfinished turn and outcome are unknown. All 14 observed returns
agreed with the per-seat counters at every turn. They all returned
`too-slow` before the second candidate. Five attempts scored and nine
reached the rollout limit.

| Stage | 5 scored (ms) | 9 cut short (ms) | All 14 (ms) | Share of attempt time |
| --- | ---: | ---: | ---: | ---: |
| Simulator and game copy | 1,710.58 | 5,033.09 | 6,743.66 | 42.58% |
| Simulated follow-up play | 2,318.63 | 4,284.07 | 6,602.71 | 41.69% |
| Apply candidate | 39.47 | 1,952.41 | 1,991.89 | 12.58% |
| Score position | 278.96 | 0 | 278.96 | 1.76% |
| Revalidation and targeting | 0.01 | 182.52 | 182.53 | 1.15% |
| Shuffle hidden information | 9.88 | 26.15 | 36.03 | 0.23% |
| Setup and cleanup | 0.08 | 0.21 | 0.29 | <0.01% |
| Total | 4,357.61 | 11,478.45 | 15,836.06 | 100% |

These are summed wall times inside first attempts. Each attempt's
exclusive stage durations added up exactly before rounding. Excluding
the opening attempt, follow-up play accounts for 46.48% and copying
for 38.29%. The difference between the two depends heavily on a few
calls. In particular, the single end-step search contributed 2,594 ms
of follow-up time. The game cannot establish a suitable budget for other pods.

Of the nine rollout limits, three were first detected at check one,
five at check two and one at check three. The median delay past the
deadline was 142 ms. The six gaps from a previous check ranged from
207 to 2,083 ms. Four of the five scored attempts made no rollout
check. AI session and process limits remain separate.

**What the deadline checks reveal.** The [picker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java)
checks the rollout clock inside loops for simulated follow-up choices.
The clock starts at picker entry, before the first attempt. A long
operation can run past the nominal deadline, and some lines reach
scoring without entering either loop.

- On turn 1, creating the simulator and copying the game took 1,304 ms.
  Applying the candidate took another 323 ms. The first rollout check
  found the 900 ms deadline already exceeded by 738 ms.
- On turn 23 a response produced a score after 1,811 ms without a
  rollout check. Follow-up play took 1,291 ms. The second-candidate
  time check still stopped the comparison.
- On turn 24 an end-step rollout went 2,083 ms between the second and
  third checks. The third check detected the 1,800 ms deadline 1,423 ms
  late. The gap can include more than one operation.

**Overhead and limits.** A separate probe on the same JVM and heap
allocated the timing record, recorded eight stage transitions and two
checks and built its output map. After ten warmup batches, the median
of 21 batch means was 2.88 microseconds per attempt (2,000 iterations
per batch). The probe excludes actual gameplay and file output.
The child recorded 51.55 ms spent writing the first 36 snapshots.
This excludes the final recorded write. The probe and write measurements
are small relative to the 15.84 seconds of first-attempt work.
The replay cannot measure indirect effects on scheduling or garbage
collection. Timing the same seed twice does not isolate overhead.

### Follow-up play and deadline checks with JFR

**F4-E4-T1-ST28.** Two sequential [development replays](../assessments/F4-E4-T1/clash-jfr.json)
used the ST27 build, inspection and exposed Doctor/Yasmin assignment
(`0/0/candidate`, seed 152906491004734). Both used a fresh home and run
root, the same 1 GiB heap and two-CPU quota, V3 stage timing and the same
180 s game, 240 s process and 8 s cleanup limits. Neither replay adds a
sample to an evaluation. Timed decisions can diverge on the same seed.

| Observation | ST27 without JFR | A | B |
| --- | ---: | ---: | ---: |
| Last observed turn | 37 | 39 | 31 |
| First attempts | 14 | 16 | 12 |
| Cut short at a rollout check | 9 | 9 | 7 |
| Scored, including late scores | 5 | 7 | 5 |
| Scored past the rollout limit | 1 | 7 | 3 |
| Total first-attempt time (s) | 15.84 | 18.39 | 12.70 |
| Simulator and copy (s) | 6.74 | 8.96 | 5.89 |
| Follow-up (s) | 6.60 | 6.69 | 4.61 |

Both parents reported game timeouts. Launch to reap took 220.35 and
225.79 seconds. The process limit never shortened gameplay. Neither
log printed an evaluation timeout or picker failure. All 28 observed
calls returned `too-slow`. Every stage sum matched its first attempt
and every second candidate failed the time projection. These calls
cannot account for most of the 180 seconds in either game. Outcomes
and final search totals are unknown.

#### Repeating the profile

Add these two JVM arguments to the [stage profile](../../../tools/commander-benchmark/README.md#profile-the-first-rollout-by-stage)
before freezing a separate diagnostic plan. Use a new private absolute
path each time. A recording can contain JVM settings and local paths.

```text
-XX:FlightRecorderOptions=stackdepth=128
-XX:StartFlightRecording=name=Commander,settings=profile,dumponexit=true,filename=/absolute/path/run.jfr
```

Observe the supervisor's `go` file. At 169 seconds after release,
while the child is still alive, use the matching JDK to run
`jcmd <child-pid> JFR.stop name=Commander filename=/absolute/path/run.jfr`.
A forced termination skips the exit dump. Check `jfr summary` for data
loss. Only aggregate evidence and recording digests are archived here.

For each recording use JDK 21's `RecordingFile` and filter by event start
time from the `go` file modification time. This approximates gameplay
start. It excludes startup and misses the tail after the recording stops.
The V3 file independently covers complete intervals through the last
turn snapshot. Neither stream explains the unfinished turn. Reconcile
the progress, search, rotation and deadline reports with the parent
receipt before interpreting the profile. Comparing replays does not
isolate profiling overhead.

#### What happened inside follow-up play

Count each `jdk.ExecutionSample` with `FlatMonteCarloPicker.rollout`
once by the outer operation under that frame. Exclude initial application,
copy, shuffle and scoring from the table. Split resolution invoked by a
phase advance from direct resolution. Count plays through
`playChosenSpellAbility` separately even when they resolve effects.
A sample records a Java stack, not a duration.

| Direct follow-up samples | A | B |
| --- | ---: | ---: |
| Phase advance including combat, excluding resolver | 101 | 81 |
| Stack resolver invoked during advance | 22 | 28 |
| Direct stack resolver | 44 | 27 |
| Choose another play on the calling thread | 6 | 6 |
| Execute that play | 11 | 9 |
| Other loop work | 0 | 1 |
| Total | 184 | 152 |

Phase advancement was the largest sampled group in both runs. Attacker
declaration appeared in 57 and 23 of the non-resolver samples. In the
response path, the follow-up samples split between direct resolution
(33 and 20) and phase advancement including its resolver (34 and 31).
The resolver also checks state and triggers, even for an empty stack.

When the choosing thread blocks on a future it contributes no running
Java samples. Match `jdk.ThreadStart` under the rollout and
`AiController.chooseSpellAbilitiesToPlayFromList` to execution samples by
the new Java thread ID. Count the worker separately. Sum the calling
thread's `jdk.ThreadPark` durations under `FutureTask.get` for those
choices (profile threshold 10 ms). These waits overlap worker activity
and are already inside elapsed stage times.

A and B started six and eight evaluation workers during follow-up.
All 77 of their sampled stacks (57 and 20) included `canPlayAndPayFor`.
Five and six recorded waits totaled 1.055 and 0.384 seconds respectively.
The longest lasted 636 and 103 ms. Across the whole recorded gameplay
window, GC pauses totaled 3.41 and 2.24 seconds. Neither recording
reported lost events. Samples cannot assign an exact number of
milliseconds to each nested operation.

#### Deadline review

The [picker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java)
checks its rollout limit immediately before each follow-up choice in
`playOut` and `playOutResponding`. A pass can skip both loops and still
resolve a stack, advance phases and score. The checks in
`GameSimulator.resolveStack` enforce the separate AI session deadline.
A late score here means `startOffsetNanos + firstNanos - CLEANUP`
exceeded `limitNanos` on a scored attempt. A recorded check may have
passed earlier. The projection for another candidate is a separate gate.

On turn 23 the response took 1,398 and 1,123 ms against 900 ms with
no rollout check. Both recorded zero application time, consistent
with passing. On turn 13 in B the third check passed at 770 ms, but
the attempt finished after 912 ms. The earlier two-second gap did
not recur. Run A had no recorded end-step attempt. Run B reached its first end-step
check 663 ms late on a 743 ms limit. In A three attempts were already
late immediately after copying, one even before copying. In B none
were late at that boundary. A single extra checkpoint would miss
several paths.

Keep the current policy for now. A new rollout check cannot make a
second candidate fit once the first has exhausted the hard limit.
If testing early exits, check the AI session first and stop at a
completed operation on the disposable copy, before another costly
operation such as applying a play, advancing a phase or scoring. Let
the existing `finally` restore the random stream. Avoid interrupting
stack mutations, changing the order of candidates or extending the
player's deadline. Discard a partial position. Preserve an already
completed score under the existing rules pending a separate comparison
of late wins and fallback behavior. The picker can return a simulated
win immediately, so dropping all late scores would change policy.

### Game copy samples

**F4-E4-T1-ST29.** The [copy breakdown](../assessments/F4-E4-T1/clash-jfr-copy.json)
uses the [same recordings](#follow-up-play-and-deadline-checks-with-jfr).
Select direct rollout stacks under `GameSimulator.forRollout`. Split
the first copy from later copies using the first turn interval, which
contains just one observed attempt in each run. The release timestamp
is approximate. Count execution samples and separately sum
`jdk.ObjectAllocationSample.weight` in bytes. Allocation weights estimate
allocation volume and say nothing about retained heap.

| Direct copy samples | A opening | A later | B opening | B later |
| --- | ---: | ---: | ---: | ---: |
| Player, match and game creation plus player state | 0 | 7 | 1 | 4 |
| Printed card construction via the factory | 16 | 155 | 14 | 106 |
| Other work inside `addCard` | 7 | 52 | 7 | 27 |
| Other zone work | 0 | 1 | 0 | 3 |
| Remapping and combat | 1 | 1 | 1 | 4 |
| Effects and trigger refresh | 2 | 8 | 1 | 9 |
| Stack copy | 0 | 1 | 0 | 0 |
| Total | 26 | 225 | 24 | 153 |

The [copier](../../../forge-ai/src/main/java/forge/ai/simulation/GameCopier.java)
creates the players, match and game, copies the zones, restores links and
effects, refreshes state and triggers, then optionally copies the stack.
Group stacks by the corresponding call site in `makeCopy`. Within
`copyGameState`, distinguish `addCard` from later relationship and
history work. Within `addCard`, identify construction from printed
cards by `createCardCopy` line 434 calling `CardFactory.getCard`.
The method counts in the archive overlap. The call site groups are
exclusive. A zero sample count leaves the cost unresolved.

The opening copy took 1.064 s in A and 0.699 s in B. The remaining
observed copies totaled 7.896 s across 15 calls and 5.194 s across
11 calls. JFR captured 171 of 251 and 120 of 177 copy samples inside
printed card construction (68.1% and 67.8%). The later copies alone
showed 68.9% and 69.3%. This path also accounted for 67.8% and 66.9%
of the copy allocation weights. The cost includes reading card faces
and building abilities. The profiles support investigating repeated
construction before match or stack setup. They cannot establish exact
per-operation elapsed times or the savings of a different design.

Any experiment should compare fresh copies against the current copier
on the same positions before timing them. Check printed and alternate
faces, modified and granted abilities, tokens and commanders, remembered
objects, attachments and pending stack targets. Resolve and mutate one
copy, then check that the live game and a sibling copy remain unchanged.
Check independent hidden-zone shuffles and the restored random stream.
Keep player-specific information and per-game ability objects isolated.
No shared mutable cards, snapshot reuse or pooling is selected.

### Replacement-effect lookup with and without Monte Carlo

**F4-E4-T1-ST30.** Replayed the [all-heuristic control](../assessments/F4-E4-T1/clash-jfr-control.json)
on the same exposed seed, seats, build and settings as the
[two candidate runs](#follow-up-play-and-deadline-checks-with-jfr).
The assignment disabled Monte Carlo on all four seats. No observed
controller started a search and no execution sample included a rollout.
The control used an extra safety dump after 153 seconds. Only the final
recording is counted. JFR reported no data loss.

Startup took 66.98 seconds. The 240-second process deadline left
173.02 seconds for gameplay and expired first. The last snapshot began
turn 23 at 148.11 seconds. No evaluation timeout or picker failure was
printed. The unfinished interval and outcome are unknown. Allowing
the full game window on this launch would have required about seven
more seconds on the process clock. This says nothing about whether
the game would have finished in that time.

Count each gameplay `jdk.ExecutionSample` once per row across all
threads. The last four rows are subsets of lookup samples and can
overlap. The denominators exclude startup and the unrecorded tail.

| Stack contains | A | B | Heuristic control |
| --- | ---: | ---: | ---: |
| All sampled Java stacks | 7,396 | 6,522 | 6,115 |
| `ReplacementHandler.getReplacementList` | 2,537 (34.3%) | 2,237 (34.3%) | 2,133 (34.9%) |
| Card traversal below lookup | 1,997 | 1,721 | 1,552 |
| `CardState.getReplacementEffects` | 1,225 | 1,132 | 928 |
| `AiController.landEntersTapped` | 545 | 502 | 644 |
| `ReplacementHandler.cantHappenCheck` | 1,101 | 883 | 667 |

In the candidate archives, `direct` means the stack contained
`FlatMonteCarloPicker.rollout`. The `worker` group covers threads
started directly under that frame, identified via `jdk.ThreadStart`.
All remaining samples fall under `other`. This last group may
include work delegated indirectly. The control independently confirms
that lookup is common without Monte Carlo.

The [lookup](../../../forge-game/src/main/java/forge/game/replacement/ReplacementHandler.java)
visits cards across the game and fetches replacement effects before
it can skip many cards. The stacks show both AI predictions and rules
processing. They establish a recurring cost, with no proof of redundant
calls or a specific speedup. Sample proportions are neither wall-time
fractions nor estimates of timeout reduction. The different startup
times, game paths and profiling work preclude a throughput comparison.

### Which replacement queries repeat

**F4-E4-T1-ST32.** The [caller counts and planner observations](../assessments/F4-E4-T1/clash-replacement-callers.json)
reuse all three ST30 profiles. Assign each stack to the caller of the
outermost `getReplacementList`, looking through `cantHappenCheck` to
its caller. Each sample contributes to exactly one row above the total.

| Lookup caller | A | B | Heuristic control |
| --- | ---: | ---: | ---: |
| AI prediction of tapped land entry | 545 | 502 | 644 |
| Can tap | 495 | 355 | 227 |
| Can untap | 295 | 235 | 160 |
| Other checks for prohibited events | 311 | 293 | 280 |
| Replacement processing through `run` | 493 | 460 | 401 |
| Other lookups, including combat damage predictions | 398 | 392 | 421 |
| Total | 2,537 | 2,237 | 2,133 |

These samples identify expensive callers. They do not count invocations
or identify repeated requests. The following separate probe counts calls.

#### Land planning

In a two-player test game at the first main phase, give the AI Lightning
Bolt and the first two, three or four lands from Cinder Glade, Mountain,
Forest and Island, in that order. With debug off, pass all those lands
to [LandPlanner.choose](../../../forge-ai/src/main/java/forge/ai/LandPlanner.java).
Wrap the actual `AiController.landEntersTapped` predicate to count calls
and compare results by card identity. Repeat on the same hand after
adding a second Plains to the battlefield. No land was played.

| Lands | Calls per land in one plan | Total calls in one plan |
| ---: | ---: | ---: |
| 2 | 4 | 8 |
| 3 | 10 | 30 |
| 4 | 20 | 80 |

The predicate returned a consistent answer for each physical card
within each plan. With one Plains only Cinder Glade entered tapped.
Mountain won. With two Plains all lands entered untapped and the planner
deferred to its caller. The [decision regression](../../../forge-gui-desktop/src/test/java/forge/ai/LandPlannerTest.java)
also checks two same-name lands whose entry conditions change between
decisions. The callback count is diagnostic and can improve.

The planner asks once to identify equivalent options and again to
schedule each accepted mana source. Recursion repeats those questions
while changing hypothetical source lists. The predicate sees the actual
board. The smallest experiment would pass the answer for one option
to source scheduling within that iteration. This would avoid a second
prediction without retaining answers between branches or decisions.
First verify observable side effects, including the fallback path.

#### Rules constraints

[Land prediction](../../../forge-ai/src/main/java/forge/ai/AiController.java)
asks about a move from the current zone into play at the Other layer,
then checks the tap ability's conditions and sets its activating player.
The [handler](../../../forge-game/src/main/java/forge/game/replacement/ReplacementHandler.java)
models the entering card, applies static abilities, restores hosts and
stored traits and updates parameters. Repeated answers alone cannot
prove that skipping a call preserves this work.

Tap legality depends on combat context. Untap checks depend on player,
exertion and prediction mode. Actual replacement processing also depends
on layer, zone, last known state, effects already used and the ordered
eligible effects. A prohibited event can stop the scan early. The profiles
cannot establish unchanged inputs for those calls. Avoid a shared cache.
ST34 owns any planner experiment and its comparison with the unmodified
heuristic control. No speedup has been measured.

### Printed card copy fidelity

**F4-E4-T1-ST31.** Keep the current printed card factory path.
The [same 26 tests](../assessments/F4-E4-T1/clash-copier-fidelity.json)
passed on that path. Switching to the alternate implementation in a
temporary build produced 13 failures. These failures apply only to
the experiment. No benchmark games used the alternate copier.

[GameCopier.createCardCopy](../../../forge-ai/src/main/java/forge/ai/simulation/GameCopier.java)
normally calls [CardFactory.getCard](../../../forge-game/src/main/java/forge/game/card/CardFactory.java)
for mutable printed cards outside its special token path. The factory
constructs each face, reads variables and replacement effects, sets base
characteristics and builds abilities. The alternate branch copies the
name, type, static and spell abilities, among other fields. It omits
parts of that initialization. Reapplying battlefield state later cannot
recover every missing characteristic, especially for cards in hand.

Two [rollout tests](../../../forge-gui-desktop/src/test/java/forge/ai/simulation/GameCopierPrintedCardTest.java)
distinguish the paths.

- Move Cinder Glade from hand into two copies with one and two basics.
  Take a fresh battlefield snapshot before each move, as land play does.
  The normal path enters tapped only with one basic. The alternate
  path incorrectly enters untapped with one basic.
- Switch a copied Delver of Secrets to Insectile Aberration and check
  its power and flying while the original and sibling stay on the front
  face. The alternate build fails during simulator construction.
  A last-known-information copy tries to read a missing back face.

Existing tests also caught changes to static effects, spell choices,
targeting and flashback. A faster copy with these differences would
evaluate a different position. No runtime comparison is warranted.

To repeat, compile `GameCopier.java` from the ST27 build and an isolated
source copy with only `USE_FROM_PAPER_CARD` changed to `false`. Use
`javac --release 17 -proc:none` with the same classpath. Put each
output directory first in a fresh JDK 21 test JVM. Run the five TestNG
classes listed in the evidence, checking the same method set in both
runs. The normal class matched the ST27 bytecode. Keep the altered
class outside the benchmark classpath.

The profiles do not identify any entire construction step that is
safe to skip. A narrower experiment could separate parsing immutable
printed definitions from instantiating game-bound abilities. Keep
controllers, targets, views, triggers and replacement effects local to
each copy. Require the remaining ST29 isolation checks before measuring
later copies or the number of comparisons completed.

### Should copying count against the rollout budget?

**F4-E4-T1-ST33. Keep copying charged.** Making a copy consumes real
time on the decision thread. Exempting it from one timer would leave
the AI session, gameplay and process clocks running. Reducing the work
itself would help all four clocks.

In the [picker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java),
the initial budget is capped at half the remaining AI session time.
The hard limit for starting a second candidate is twice that budget.
The rollout checks use the same nominal limit but run only at specific
points. The second-candidate test compares elapsed time plus an estimate
of the next attempt with the hard limit. The first copy contributes to
elapsed time once. The estimate includes another copy because the next
candidate needs its own game.

#### Sensitivity to a cheaper copy

Rechecked all 42 observed calls from [ST27](../assessments/F4-E4-T1/clash-rollout-stages.json)
and [ST28](../assessments/F4-E4-T1/clash-jfr.json). All failed the time
test. At that point 36 were already past their hard limit. Six still
had time left but the projected second attempt would not fit.

For each call let `s` be the fraction saved on the recorded `COPY` stage.
Hold every other measured cost and the observed limit fixed. The time
test passes when

```text
checkNanos + firstNanos - 2 × s × stages.nanos.COPY <= limitNanos
```

The savings enter twice because a cheaper first attempt also reduces
the estimate for the next one. Verified all 210 scenarios with
`FlatMonteCarloPicker.canStartNext`, assuming sufficient memory, and
independently with the [report calculation](../../../tools/commander-benchmark/picker_cost.py).
The table counts time tests that would pass on the recorded work.

| Reduction in copy time | Scored first attempts (17) | Interrupted first attempts (25) |
| ---: | ---: | ---: |
| 0% | 0 | 0 |
| 25% | 2 | 0 |
| 50% | 3 | 0 |
| 75% | 5 | 3 |
| 100% | 8 | 10 |

The last row removes even simulator setup inside `COPY`. It gives an
optimistic bound for this arithmetic. Interrupted attempts have no score
and could run longer if they passed an earlier checkpoint. Even a scored
attempt that clears the time test still needs a valid second score.
These are repeated observations of one assignment. They cannot predict
wins, completed comparisons or game throughput.

Keep ST34 ahead of ST35. Revisit budget policy only if faster, correct
copies still leave comparisons rare. Any later experiment should measure
completed comparisons, fallback reasons, AI session expirations and
finished games at unchanged outer deadlines against the charged baseline.
ST3 retains calibration. No timing policy has changed.

### Reusing one land prediction

**F4-E4-T1-ST34.** A single prediction per option merits a follow-up.
The [fixture observations and control replays](../assessments/F4-E4-T1/clash-land-trial.json)
cover a temporary build only. The shipping planner is unchanged.

In both `LandPlanner.choose` and `bestFuture`, the trial stored
`entersTapped.test(land)` in a loop-local boolean. It used that value in
the deduplication key and, for accepted options, scheduled the source
at `turn + (tapped ? 1 : 0)` via `addSources`. The first turn is zero.
It removed the second call in `addLand`. It retained no answers across
iterations, recursion, fallback or later decisions. Debug output was off.

#### Behavior before timing

Run the ST32 first-main-phase position with one Plains and two land
options unless specified. Use fresh games with random seed 994 for
each variant. Observe the real `AiController.chooseBestLandToPlay`,
recording the effects returned by the handler in order before checking
the tap conditions. Distinguish land instances by input position and
replacement IDs by first appearance within a game. The archive lists
distinct ordered observations for each fixture.

| Position | Original planner calls | Trial calls | Additional fallback calls per variant |
| --- | ---: | ---: | ---: |
| One Plains | 8 | 4 | 0 |
| Two Plains | 8 | 4 | 2 |
| Add Forest and Island to hand | 80 | 40 | 0 |
| Add another Mountain to hand | 18 | 10 | 0 |
| Grant Mountain a tapped-entry effect | 8 | 4 | 2 |
| Remove the grant before planning | 8 | 4 | 0 |
| Grant tapped entry and hexproof to lands via a continuous effect | 8 | 4 | 2 |
| Opposing Root Maze and Kismet | 8 | 4 | 2 |
| Opposing Blood Moon | 8 | 4 | 2 |

All nine pairs agreed on the planner result, final physical card,
fallback queries, eligible effects and order, stored replacements and
keywords, hosts, final activating players, timestamp change and next
random draw. The planner chose the first Mountain or deferred, in
which case the caller chose Cinder Glade. Duplicate options still
require a prediction to identify them. The totals were 154 versus 78
planner calls plus ten fallback calls on each side.

Prediction has side effects. In the competing case the first check
assigned Root Maze's tap ability to the opponent. The original second
check therefore saw that player already set. Both paths finished with
the same assignment. This evidence covers the observed state only.

#### Exposed control replays

Recompile the trial with the ST27 classpath and `javac --release 17
-proc:none`. Compare every unpacked AI jar entry. Only
`forge/ai/LandPlanner.class` differed. No fixture observers ran in
the games. Run the [ST30 control](#replacement-effect-lookup-with-and-without-monte-carlo)
with the trial, then repeat with the original jar in another fresh
process. Keep seed 152906491004734, rotation 0, four heuristic seats,
1 GiB heap, two processors, 180 s game and 240 s process limits.
Use JFR profile at depth 128 with dump on exit or request a live stop
by 169 s after release or 228 s after supervisor launch, whichever
comes first.

The three runs agreed on the active seat and all per-seat activity
counters at each of the first 23 turn starts, including 1,038 priority
calls by the start of turn 23. Those counters cannot prove identical
actions. Count Java execution samples from release until that turn's
elapsed time, using the release file timestamp as an approximate origin.
Each sample column after the first is a subset of the preceding one.

| Build | Seconds to turn 23 | Java samples | Replacement lookup | Via land prediction | Via planner | Via addLand |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Earlier original | 148.11 | 5,206 | 1,871 | 644 | 607 | 287 |
| Trial | 65.27 | 2,453 | 823 | 219 | 197 | 0 |
| Fresh original | 70.31 | 2,879 | 1,054 | 410 | 387 | 184 |

Both fresh runs finished on turn 36 with seat 3 winning. All 37
snapshots matched on turn, seat and activity, ending at 1,792 priority
calls. Across each full game the land prediction lookup appeared in
266 of 6,576 samples (4.0%) in the trial and 502 of 6,848 (7.3%) in
the fresh original. Gameplay took 149.23 s and 150.72 s respectively.
Launch to release took 28.42 s and 28.69 s. Total process CPU time
was essentially equal at 305.41 s and 305.27 s.

The earlier original took 66.98 s to start and hit the process deadline.
The fresh original also finished, so the trial cannot be credited with
preventing that timeout. A single pair on one exposed seed cannot
establish a speedup. ST36 should check actual choices and repeat the
comparison in alternating order. Preserve the original name read before
the predicate in a production candidate. The trial reads it afterwards.
No new qualification samples, Monte Carlo results or budget changes.

### Printed card preparation in rollout copies

**F4-E4-T1-ST35.** Retain the current factory. The
[profile counts and copy checks](../assessments/F4-E4-T1/clash-printed-preparation.json)
provide little evidence that another parsing cache would save enough
time to change how many candidates a search compares.

[FileSection.parseToMap](../../../forge-core/src/main/java/forge/util/FileSection.java)
already looks up the script line and separator before splitting. It
returns an unmodifiable case-insensitive map on this path. In an
isolated test build, count lookups and insertions there and inputs to
`splitWithParenthesis` in the [Cost constructor](../../../forge-game/src/main/java/forge/game/cost/Cost.java).
Load the four ST30 deck files in seat order into a four-player test
game. Register the commanders in the command zone and place all other
cards in their owners' libraries. From the first main phase, make four
fresh `GameSimulator.forRollout` copies of the same 400-card position
with an empty stack. Reset counters before each copy and verify the
library count and commander mappings afterwards.

Each copy had 1,037 map lookups, zero insertions and 300 cost strings
split across 64 distinct inputs. Of those, 197 were just `T`. This
measures a warmed fixture. It says nothing about cold loading or
concurrent access. Reusing token strings would still require creating
cost parts and binding abilities to each copy's cards and players.

In the two original candidate recordings, use the [ST29 copy filter](#game-copy-samples)
and count frames beneath `CardFactory.getCard` at
`GameCopier.createCardCopy` line 434. Include opening and later copies.
Count each frame name once per sample. Rows overlap.

| Java execution samples | A | B |
| --- | ---: | ---: |
| Printed card factory | 171 | 120 |
| Script parameter lookup including hits | 3 | 4 |
| Cost construction | 4 | 7 |
| Splitting text within cost construction | 0 | 2 |
| Card.updateStateForView | 56 | 34 |

The view update accounted for 90 of 291 samples and 107.8 MB of
385.8 MB in estimated allocation weight. Sampling cannot establish
how much of that work is redundant. [CardView.updateState](../../../forge-game/src/main/java/forge/game/card/CardView.java)
tracks alternate faces and other game state. [HiddenInfoShuffler](../../../forge-ai/src/main/java/forge/ai/simulation/HiddenInfoShuffler.java)
consults original card views to determine what the player can see.
ST37 should identify repeated updates and their readers before any
attempt to defer one.

#### Copy isolation checks

Repeat the [ST31 tests](#printed-card-copy-fidelity) on the original
copier, adding [GameCopierIsolationTest](../../../forge-gui-desktop/src/test/java/forge/ai/simulation/GameCopierIsolationTest.java)
and [PickerTimingTest](../../../forge-gui-desktop/src/test/java/forge/ai/simulation/PickerTimingTest.java).
The new checks detach equipment and change commander damage, resolve a
pending Lightning Bolt, mutate and forget a remembered Treasure, and
re-deal hidden zones with a fixed seed. Check the live game and a
second copy after those changes. The picker test also verifies that
the live generator is restored and advances by only the decision seed.
All 32 tests passed. The instrumented fixture ran separately.

No new immutable preparation step justified a timed candidate build.
There is no new later-copy timing, search completion result or seed
from this review. The ST33 budget still includes copying.

### Repeated land planner comparisons

**F4-E4-T1-ST36.** Keep the production planner unchanged. The trial
consistently reduced planning work. The evidence for faster games was
mixed. The [observations](../assessments/F4-E4-T1/clash-land-replays.json)
cover four fresh processes on two previously exposed assignments.

Run rotation 0 of the first two Atarka blocks in the
[development screen](../assessments/F4-E2-T1/clash-screen-plans.json).
Use the ST34 classpath, JVM limits and heuristic control, with a fresh
home per process, sequentially in table order. Use the ST34 trial with
the name read before the prediction in both loops. Leave the separate
debug call in place and debug off. In both builds instrument
`AiController.chooseBestLandToPlay` to capture the turn, player, ordered
land IDs at entry, planner result, final choice and fallback prediction
count. Time only `LandPlanner.choose` with `System.nanoTime`, counting
calls in the predicate. Write observations after the choice. Only
`LandPlanner.class` differed between the two instrumented AI jars.
No JFR recording or full tracing ran during this comparison.

| Seed | Build | Startup (s) | Gameplay (s) | Planning (s) | Planner predictions |
| --- | --- | ---: | ---: | ---: | ---: |
| 152906491004734 | Original | 14.28 | 47.99 | 2.795 | 1,211 |
| 152906491004734 | Trial | 12.63 | 57.15 | 1.955 | 617 |
| 238923460962258 | Trial | 12.27 | 29.96 | 0.857 | 280 |
| 238923460962258 | Original | 13.95 | 32.61 | 1.326 | 554 |

All games ended normally with seat 3 winning. The two pairs matched
on all 41 and 31 controller calls, including 24 of 25 and 15 of 19
planner calls deferring to the fallback. They also matched on 88 and
51 fallback predictions and all 37 and 42 progress snapshots after
excluding timing and plan identifiers. The comparison covers the
controller's selection. A land can still be held for a later phase.

The trial took less time on 37 of 44 matched planner calls. Total
planner time fell from 4.121 to 2.812 seconds (31.8%). These calls
share game state and are not independent samples. The first game
took 9.15 seconds longer overall and the second took 2.65 seconds less.
The two original games spent only 5.1% of gameplay in the planner.
Neither pair established a change in deadline outcomes. Reconsider
adoption under ST3 if planning is a material constraint during broader
calibration. No extrapolation to Monte Carlo or held-out results.

The [land tests](../../../forge-gui-desktop/src/test/java/forge/ai/LandPlannerTest.java)
passed all 40 cases on both uninstrumented paths. The controller tests
check the physical land choice before and after gaining a second basic
and when Root Maze and Kismet compete with Cinder Glade. They verify
the overriding ability's host and activating player and check that the
hand stays intact. The controller filters equivalent lands before
planning. The direct planner test separately changes the tapped status
of two same-name cards between decisions.

### Card view updates during rollout copies

**F4-E4-T1-ST37.** Keep the full initialization. The
[profile breakdown and counter results](../assessments/F4-E4-T1/clash-view-updates.json)
show a single full update for each printed card in the fixture. It
also constructs abilities used by the rules engine.

Use the ST35 factory samples. In both recordings every sampled call to
`Card.updateStateForView` under that factory came from
[CardFactory.buildAbilities](../../../forge-game/src/main/java/forge/game/card/CardFactory.java).
Count each Java sample once per matching method. The rows overlap.

| Stack contains | A | B |
| --- | ---: | ---: |
| Full state update | 56 | 34 |
| Updating keywords on the state view | 45 | 26 |
| Computing background mana colors | 32 | 20 |
| Reading mana abilities within the color calculation | 29 | 19 |
| Constructing a SpellAbility within the color calculation | 13 | 4 |

The color calculation accounted for 71.7 MB of the estimated 107.8 MB
allocation weight under view updates. Of that 71.7 MB, 52.3 MB included
the spell ability constructor. Removing a caller could shift this work
to a later lookup. These weights do not measure achievable savings.

#### Which updates can be deferred?

Repeat the [ST35 fixture](#printed-card-preparation-in-rollout-copies)
with temporary identity counters around `Card.updateStateForView` and
`CardStateView.updateManaColorBG`. Count each first and repeated call
by card and state object respectively. Record changes to both mana
properties. Count lazy ability creation in `CardState` while the color
calculation is on the stack. Reset before each fresh rollout copy.
Exclude four immutable Commander effects without printed cards.

All four copies before and four after ST38 produced identical counts.

- Each of 400 printed cards had a fresh `DummyCardView` and one full
  update. Current state references and all three alternate views
  matched their local models. Visibility agreed with the original in
  all 1,600 seat/card checks per copy (20 visible, 1,580 hidden).
- There were 403 first color calculations and zero repeats. 149
  changed at least one display property. 254 left both unchanged.
  An unchanged display value alone cannot establish a redundant call.
- The color calculation initialized 144 land abilities, 165 permanent
  spells and nine Aura spells per copy. These 318 objects are stored
  on card states. The probe counts constructions independently of
  whether the two display values changed.

[GameCopier](../../../forge-ai/src/main/java/forge/ai/simulation/GameCopier.java)
sets the simulation game to headless mode.
[DummyCardView](../../../forge-game/src/main/java/forge/game/card/DummyCardView.java)
already suppresses ability text. [CardView](../../../forge-game/src/main/java/forge/game/card/CardView.java)
still binds faces and refreshes the keyword cache, including changed
keywords. The direct readers of the two mana properties are renderers
and sound code. Their producer calls
[CardState.getManaAbilities](../../../forge-game/src/main/java/forge/game/card/CardState.java),
which assembles spell abilities before filtering. Creation allocates
[ability IDs](../../../forge-game/src/main/java/forge/game/spellability/SpellAbility.java).
Skipping this step could alter initialization order and which card
state supplies a newly created ability.

[HiddenInfoShuffler](../../../forge-ai/src/main/java/forge/ai/simulation/HiddenInfoShuffler.java)
checks original views when deciding which slots may move. Copied
views also need correct permissions. A separate four-seat exile
regression failed on the original copier and passed after
[ST38](Feature-4-Learning-Benchmarks.md#f4-e4-t1-st38--restore-face-down-exile-visibility-in-copied-games).
The library and command fixture alone could not expose this defect.

No full update or color pass was shown to be safely deferrable.
Stop before a timed copy candidate. No new rollout timing, fallback
rate or search-budget change follows from the profiles.

### Dedicated pair after the exile fix

**F4-E4-T1-ST40.** Both games finished within the existing limits.
The [parent receipts and picker observations](../assessments/F4-E4-T1/clash-corrected-pair.json)
cover rotation 0 of one exposed development seed, 152906491004734.
They add no independent seed. The other six slots were unplayed.

Rebuild the five modules from revision `411aef29a6c` as in ST27 and
repeat the native deck inspection. It matched the earlier digest.
Only the GameCopier classes and build label differed in the unpacked
jars. The copier matched the ST38 test build by class digest. Use the
original planner and sequential fresh JVMs with progress, picker timing
and rollout stages enabled, full trace and JFR off. Keep the 1 GiB heap,
two processors and 180/240/8 second limits for gameplay, process and
cleanup. Run the heuristic control first. Change only seat 1 to Monte
Carlo in the second game. The Doctor and Yasmin started both games
against Y'shtola, Atarka and Emmara in that seat order.

| Doctor pilot | Startup (s) | Gameplay (s) | Launch to reap (s) | Peak child RSS (MiB) | Turns | Winner |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| Heuristic | 12.12 | 60.07 | 72.29 | 773.9 | 36 | Atarka |
| Monte Carlo | 12.14 | 79.47 | 91.69 | 779.6 | 32 | Emmara |

The parent verified both assignments and normal outcomes. Final search
counters matched the progress reports. The control recorded no searches.
No evaluation timeout or search failure appeared in the child logs.
The two games took different paths. Their duration difference cannot
isolate search overhead. Earlier timeouts remain in the record. These
completions do not establish an effect of the exile fix or a win rate.

#### Search decisions

The Doctor completed 29 searches with 52 rollouts. Rollout results
determined 17 choices, retaining the heuristic six times, overriding it
four times and holding seven times. The other 12 returned the heuristic
because the projection for a second candidate exceeded the limit.
Eight still had some time left when checked, four were already over the
limit. Three first rollouts reached their internal deadline. These
stops are separate from game and process timeouts.

| Decision mode | Used rollout result | Time fallback |
| --- | ---: | ---: |
| Main phase | 12 | 8 |
| Response | 5 | 3 |
| End step | 0 | 1 |

All eight searches from turn 25 onward fell back. Across first attempts,
follow-up play consumed 9.073 of 14.085 seconds and copying took 3.270
seconds. Repeating the [ST33 calculation](#should-copying-count-against-the-rollout-budget)
with zero copy cost moves only the checks on turns 1, 5 and 9 inside
their limits. All eight late checks would still fail. Keep copying
charged and ST39 deferred. ST41 should check whether late fallbacks
recur across seat rotations before changing the budget. The existing
WSL evidence is sufficient for this Codex comparison.

### Late searches across seats

**F4-E4-T1-ST41.** The [eight scheduled games](../assessments/F4-E4-T1/clash-search-rotation.json)
include the two original ST40 receipts. We checked the build, decks,
inspection, configuration, original observations and receipts before
resuming. We ran the six remaining assignments sequentially on Codex
with the same limits. The first seat started every game. The Doctor
rotated from seat 1 through seat 4, so each deck started one pair.
The heuristic arm went first in seats 1 and 3. Only the Doctor used
Monte Carlo in the candidate arm.

| Doctor seat | Starter | Control seconds / winner | Candidate seconds / winner | Before 25 | From 25 |
| ---: | --- | --- | --- | ---: | ---: |
| 1 | Doctor | 60.07 / Atarka | 79.47 / Emmara | 17/21 | 0/8 |
| 2 | Emmara | 36.57 / Doctor | 42.33 / Atarka | 6/11 | 2/2 |
| 3 | Atarka | 44.33 / Atarka | 70.76 / Atarka | 8/11 | 2/7 |
| 4 | Y'shtola | 180 limit / unknown | 180 limit / unknown | 10/20 | 0/1 observed |

Seconds measure native gameplay on completion. Fractions give choices
decided by rollouts over picker returns. The [window report](../../../tools/commander-benchmark/README.md#compare-searches-before-and-from-a-turn)
assigns returns to the turn played, including global turn 25 in the
later window. All three completed candidate games reached turn 25 and
had searches afterward. Their combined counts were 31/43 before and
4/17 from turn 25. A late fallback was common but not inevitable.

#### Completed candidate games

| Global turns | Main phase | Response | End step | Time rejections | Already over limit | First rollout hit deadline |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Before 25 | 26/37 | 5/5 | 0/1 | 11 | 0 | 0 |
| From 25 | 4/13 | 0/4 | none | 13 | 6 | 4 |

The last two columns overlap with time rejections. Seven late checks
still had time remaining but projected a second attempt would exceed
the limit. The four internal deadlines occurred during follow-up play.
One earlier main-phase search in seat 3 admitted a second candidate
but returned `heuristic-unsimulatable`. ST44 reviews that separate case.

First attempts averaged 352 ms before the boundary and 658 ms after.
Mean follow-up cost rose from 152 to 465 ms while mean copy cost fell
from 143 to 73 ms. Under the [ST33 fixed-work calculation](#should-copying-count-against-the-rollout-budget),
removing all copy cost would admit nine earlier checks and zero late
checks. Keep copying charged and ST39 deferred. The smaller number of
rollout decisions also appears within main-phase play. The four late
responses alone cannot explain it. The one seed and different game
states cannot establish a seat effect, win rate or a better budget.

#### Two incomplete games

Both seat 4 games hit the 180 s gameplay limit. No process deadline
shortened any of the eight game windows. The heuristic game reached
turn 34 at 176.33 s without a printed evaluation timeout. The other
game last reported the start of Atarka's turn 29 at 86.05 s. Its last
snapshot covers 21 returned searches through turn 28, including one
late response on turn 25. No final count or winner is available for
either game. Neither counts as a loss.

Two evaluation timeout stacks in the candidate log show maximum-X
payment checks in `DestroyAllAi`. ST43 takes priority over ST44 because
a slow evaluation could affect either pilot. The optional stacks lack
a card identity and timestamp. They cannot establish what occupied the
remaining 94 seconds. Preserve the game limits pending investigation.

To audit the archived counts, read each call using `callColumns`.
Use only candidate rows with `finalSearchVerified` for the completed
comparison. Split on `turn >= 25` and count `decided` independently of
`gate`. A time rejection has negative `marginNanos`. Only a negative
`remainingNanos` puts the check itself past the limit. The archive
references ST40 for the shared plan and build. The parent receipts,
final counts and progress digests were cross-checked against the
scheduled slots. The child log stacks are diagnostic only.

### Maximum X during mass removal

**F4-E4-T1-ST43.** The two seat 4 evaluation stacks in the
[rotation archive](../assessments/F4-E4-T1/clash-search-rotation.json)
both reached `ComputerUtilMana.determineLeftoverMana` through
`DestroyAllAi.doMassRemovalLogic`. One was ordering required mana
sources. The other was sorting sources and checking untap replacement
effects. These samples show the worker evaluating payments. They give
no duration for any particular payment or for recording X.

Among the 317 distinct card names in the four inspected decks, five
scripts contain `DestroyAll`. Only Atarka's [Steel Hellkite](../../../forge-gui/res/cardsfolder/s/steel_hellkite.txt)
also uses `Count$xPaid` and X in the affected permanent filter.
It can destroy permanents only for players it dealt combat damage to
this turn. The generic handler computes maximum X before filtering
permanents. It tests payments from 1 until the first failure or its
cap of 99, even when nobody took damage from the dragon.

#### Isolated four-player check

Use the ST40 jars, TestNG and the Forge desktop `SimulationTest`
fixture with a 1 GiB heap. Start a fresh four-player game per row with
`initAndCreateGame(false, 4)`. Give the second player Steel Hellkite,
Sol Ring, four Mountains and the indicated number of untapped
`c_a_treasure_sac` tokens in their first main phase. Set that player
as activator of the dragon's DestroyAll ability. Clear X before each
of three calls to `DestroyAllAi.doMassRemovalLogic`. Time only the
handler with `System.nanoTime()`. Repeat in reverse order in a fresh
JVM. In every call the AI declined to activate, X matched the available
mana up to the cap, and all permanents remained present and untapped.

| Treasures | X | Increasing order (ms per call) | Decreasing order (ms per call) |
| ---: | ---: | --- | --- |
| 0 | 6 | 572.5, 102.4, 92.4 | 9.2, 2.1, 1.3 |
| 4 | 10 | 123.3, 109.0, 92.4 | 5.0, 3.2, 3.9 |
| 16 | 22 | 237.5, 175.7, 116.9 | 34.5, 35.9, 30.7 |
| 32 | 38 | 377.0, 343.1, 312.6 | 205.7, 189.3, 169.9 |
| 64 | 70 | 1331.2, 1074.9, 985.7 | 1513.5, 856.9, 768.0 |
| 96 | 99 | 2338.7, 2400.4, 1770.8 | 6401.9, 4014.0, 4332.8 |

Both orders reached seconds per call with 96 Treasures. Warm-up and
host load affect the magnitude. These are stress cases, with no
evidence for a specific Treasure count or even the card in the
unfinished game. No single call reproduced a player timeout. ST45
should measure how often this path repeats and its share of gameplay
before considering an optimization. Skipping X can alter recorded
choices and the ability's state. Searching by halves would assume
that payment success is monotone. Keep the existing algorithm.

### Repeated maximum-X payment checks

**F4-E4-T1-ST45.** The [separate diagnostic replay](../assessments/F4-E4-T1/clash-maximum-x.json)
of `0/3/candidate` spent 39.07 seconds in 54 completed maximum-X
calculations. This is 21.7% of the 180 s gameplay window. All 54
were in the original game. None came from a simulation copy. The
last progress snapshot opened turn 30 at 177.99 s. The parent recorded
a gameplay timeout, with no winner or terminal search counts. The
original eight receipts are unchanged. The replay adds no sample.

| Global turn | Returned calculations | Returned X range | Total seconds |
| ---: | ---: | ---: | ---: |
| 26 | 6 | 23–28 | 3.04 |
| 27 | 10 | 23 | 3.34 |
| 28 | 12 | 23 | 3.18 |
| 29 | 26 | 9–99 | 29.50 |

Use the ST40 inputs with a fresh home and run root. In a temporary
AI jar, change only `DestroyAllAi.doMassRemovalLogic`. Read
`ai.getGame().isSimulationCopy()` and the phase handler's turn before
the call to `ComputerUtilCost.setMaxXValue`. Take `System.nanoTime()`
immediately before and after the call and write those two times, the
returned value, turn and copy flag to stderr after it returns. Recompute
the jar and configuration digests before launching. The archive uses
offsets from the first observed start. Sort the intervals by start and
measure their union. No recorded calls overlapped.

One evaluation timeout stack reached cost adjustment while listing
available mana sources. The other had no frames. The longest completed
call took 5.33 seconds. The log cannot show unfinished calls or prove
which permanent supplied the ability. This timing includes nested
payment work. Do not add its duration to samples from that same work.
ST46 profiles the repeated checks before considering changes to the
payment path. Keep the X selection rules and current limits.

### Payment profile on the isolated board

**F4-E4-T1-ST46.** Repeat the descending ST43 fixture with JDK 21
Flight Recorder, profile settings and stack depth 128. All 18 checks
passed. The recording digest was
`b2047bc55765dbc485aaa6a4f8c962412c726865495554a7fe03aee2fc6108b6`.
No data loss event appeared. Count a stack once per method, requiring
both `DestroyAllAi.doMassRemovalLogic` and `ComputerUtilCost.setMaxXValue`.
That selects 592 of 1,020 execution samples.

| Path within maximum X | Samples | Interpretation |
| --- | ---: | --- |
| `getSourcesForShards` | 471 | Finding and ordering mana sources |
| `getAvailableManaSources` | 331 | Includes the two rows below |
| Filtering possible mana sources | 97 | Line 1760 in ComputerUtilMana |
| Sorting creatures and limited resources | 178 | Line 1900, includes Treasures |
| `sortManaAbilities` | 40 | Later ordering by ability |
| `requiredSourcesFirst` | 3 | Ordering necessary multi-mana sources |
| `CostAdjustment.adjust` | 76 | Includes 29 within the initial filter |
| `ReplacementHandler.getReplacementList` | 156 | Includes 30 within the creature sort |

Rows overlap. These sample counts describe this synthetic workload.
They cannot be converted directly to time saved during a game.
The sort already caches by card identity for each invocation. Sharing
scores across payments risks stale state. Within the sort, 31 samples
reached `cantBlockBy` and 31 reached `assignCombatDamageAsUnblocked`.
All 62 were in the evasion calculation. Each bonus there scales with
net combat damage. ST47 tests the case where that multiplier is zero.

### Zero-damage evasion trial

**F4-E4-T1-ST47.** On a temporary build, guard the evasion terms in
`CreatureEvaluator.evaluateCreature` with `power != 0` after accounting
for prevention. Here `power` is the computed combat damage. Negative
values still affect the score. The simulator's scoring subclass ignores
zero-value debug entries. Avoid caching any evaluation across payments.

Run the ST43 fixture in a fresh JVM without JFR. For each size compare
the two implementations on the same board. Discard one warm-up call
per implementation. Alternate the order within four pairs, starting
with the trial first. Reverse both board order and first implementation
in the second JVM. Each entry below is one call to the mass removal
handler, in milliseconds, rounded after pairing.

| Treasures | Board order | Original | Trial | Faster pairs |
| ---: | --- | --- | --- | ---: |
| 32 | Increasing | 287.3, 245.9, 239.8, 207.2 | 298.5, 428.3, 247.0, 195.4 | 1/4 |
| 64 | Increasing | 679.4, 532.6, 607.5, 765.8 | 537.9, 457.9, 450.6, 544.3 | 4/4 |
| 96 | Increasing | 1283.0, 1370.1, 1412.7, 1469.6 | 1105.5, 1357.8, 1266.1, 1227.4 | 4/4 |
| 96 | Decreasing | 1609.6, 1632.5, 1732.0, 1286.5 | 1381.9, 1601.9, 1623.1, 1439.7 | 3/4 |
| 64 | Decreasing | 493.9, 534.4, 516.5, 539.2 | 439.8, 723.7, 411.6, 454.9 | 3/4 |
| 32 | Decreasing | 83.4, 88.6, 94.4, 79.1 | 70.8, 77.6, 166.7, 102.2 | 2/4 |

All 60 calls including warm-ups produced the expected X, declined
activation and left all sources present and untapped. The ordered
source IDs agreed before each call. The scores for all 210 board
permanents matched across the six setups. Slither Blade scored
141, 111, 126 and 171 at 1, −1, 0 and 3 combat damage respectively.
With power restored to zero and Doran in play, it assigned damage
using its toughness of 2 and scored 156. Both scorers gave Doran 241.

The trial was faster in 14 of 16 pairs at 64 or 96 Treasures but
only 3 of 8 at 32. At 32 the trial median was slower in both orders.
Keep the production evaluator unchanged. This artificial board
does not establish a game-level improvement. ST48 returns to the
second exposed Atarka assignment before more optimization.

### Second exposed Atarka assignment

**F4-E4-T1-ST48.** The [second pair](../assessments/F4-E4-T1/clash-second-assignment.json)
used ST36 seed 238923460962258, opponent order 5 and rotation 0.
We verified the ST40 jars, deck files and inspection digest and ran
sequentially with a fresh home. No trial code or JFR ran. The seats
were Doctor/Yasmin, Y'shtola, Emmara and Atarka. Emmara started both
games. The six other assignments remain unplayed.

| Doctor pilot | Startup (s) | Gameplay (s) | Launch to reap (s) | Turns | Winner |
| --- | ---: | ---: | ---: | ---: | --- |
| Heuristic | 14.63 | 38.80 | 53.58 | 41 | Emmara |
| Monte Carlo | 16.57 | 61.91 | 78.57 | 45 | Y'shtola |

Both parents verified normal completion and the full 180 s game
window. Progress matched the terminal counters. The control had no
searches. Neither log printed a picker failure or evaluation timeout.

Of the Doctor's 14 searches, 10 used rollout results. The picker
retained the heuristic eight times and overrode it twice. All 14
first attempts scored. The four time rejections on turns 3, 7, 11
and 31 occurred with time still left. The second attempt was projected
to exceed the limit. The 30 rollouts include later attempts
whose individual deadline results are unavailable.

The Doctor used rollout results for 5/8 early and 5/6 late searches,
including both overrides after turn 25. The earlier seat 1 game had
0/8 late decisions by rollouts. Mean first-attempt follow-up play
from turn 25 took 127 ms here and 693 ms in that game. Holding work
constant, removing copy cost would put all four rejected projections
inside the limit here, including the late one. This sensitivity varies
by game and ignores the cost of the copies the AI actually needs.

The two games with the Doctor in seat 1 differed in seed, opponent
order, starting player and game path. Neither late fallback nor the
benefit of a budget change can be inferred from the seat alone. Keep
the diagnostic limits, count copying and retain both ST41 timeouts.

### Second Atarka rotation

**F4-E4-T1-ST49.** The [six remaining receipts and calls](../assessments/F4-E4-T1/clash-second-rotation.json)
complete the [ST48 pair](../assessments/F4-E4-T1/clash-second-assignment.json)
on seed 238923460962258. The ST48 records matched exactly before and
after the run. We verified the same jars, deck files, inspection and
limits. Seat 3 started every game. Only the Doctor used Monte Carlo in
the candidate arm. The control went first with the Doctor in seats 1
and 3. All games received the full 180 seconds of available game time.

| Doctor seat | Starter | Control seconds / winner | Candidate seconds / winner | Before 25 | From 25 |
| ---: | --- | --- | --- | ---: | ---: |
| 1 | Emmara | 38.80 / Emmara | 61.91 / Y'shtola | 5/8 | 5/6 |
| 2 | Y'shtola | 42.71 / Doctor | 63.11 / Atarka | 12/15 | 14/17 |
| 3 | Doctor | 53.08 / Atarka | 180 limit / unknown | 10/16 observed | 3/15 observed |
| 4 | Atarka | 20.90 / Atarka | 32.44 / Y'shtola | 9/15 | No searches |

The three completed candidate games used rollout results in 26/38
early and 19/23 late searches. Seat 2 alone supplied 17 of those 23
late searches. Seat 4 reached turn 27 without any returns from turn
25 onward. All 61 returns matched final counts, with 119 rollouts
and 16 time rejections. The controls recorded no searches. No log
printed an evaluation timeout or picker failure.

Seat 3's game deadline interrupted the candidate after turn 43 began.
Its 31 observed returns stay out of the completed totals. ST50 reviews
the 52-second preceding turn. The control finished. Both seat 4 games
finished here after timing out on the first seed. Across the two
blocks, six pairs finished together, one finished only the control
and one finished neither. The three timeouts were gameplay deadlines.
No process limit shortened a game. These are two development seeds
with different starting seats and opponent orders. Their completion
counts do not qualify a reference budget or a pilot.

### Search activity during slow turns

**F4-E4-T1-ST50.** We reviewed 583 observed intervals from the
[16 scheduled games](../assessments/F4-E4-T1/clash-slow-turns.json)
in ST41 and ST49. We checked each progress digest against its archived
game and validated the stream with `progress_report.py`. For every
turn opening with a following snapshot, subtract the opening counters
from the following counters, including a final match snapshot when
present. Exclude startup and interrupted final turns. Keep the longest
observed interval per game. Check outstanding searches at entry by
subtracting returns from starts across all seats.

The longest observed interval in four of eight candidate games had
no search outstanding at entry and no starts or returns. These include
both candidates that reached the game limit. The three timed-out games
had the following observations.

| Seed | Doctor seat and pilot | Longest observed turn | Seconds | Priority calls | Progress write (ms) | Unobserved tail estimate (s) |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| 152906491004734 | 4 Monte Carlo | 28 | 13.42 | 38 | 0.93 | 93.95 |
| 152906491004734 | 4 heuristic | 32 | 44.42 | 71 | 1.69 | 3.67 |
| 238923460962258 | 3 Monte Carlo | 42 | 52.24 | 63 | 1.53 | 0.23 |

Tail estimates subtract the last observed native elapsed time from
the 180 s game allowance. They are approximate because the supervisor
releases the child before the match clock starts. The first candidate
has a large unobserved interval. Its slowest completed turn cannot
explain that tail.

On the second seed, turn 42 opened at 127.53 s and turn 43 at
179.77 s. Starts and returns both stayed at 31. The interval covered
29% of the game allowance without an active picker. The 63 priority
calls span all seats. The active player is not necessarily the one
doing the expensive work. This rules out directly charging that
interval to Monte Carlo search or diagnostic writes. It leaves the
cost of ordinary priority evaluation, game actions and earlier
choices unresolved. No change to the decision limit is justified.

### Turn profiles for the second seat 3 assignment

**F4-E4-T1-ST51.** Neither [diagnostic replay](../assessments/F4-E4-T1/clash-turn-profiles.json)
reached turn 42. The earlier 52.24-second interval remains unexplained.
Both parents verified a normal win by Y'shtola. The Doctor started both
games. The original timeout stands. These runs add no independent seed.

| Observation | A | B |
| --- | ---: | ---: |
| Gameplay (s) | 66.92 | 67.46 |
| Turns | 36 | 40 |
| Choices decided by rollouts / picker returns | 13/27 | 15/24 |
| Longest turn (number, s) | 36, 6.92 | 21, 5.33 |
| Longest turn without an active picker (number, s) | 33, 2.68 | 38, 2.51 |
| Matched progress snapshots | 37/37 | 41/41 |
| Largest timestamp bracket (µs) | 109.21 | 20.11 |

#### Aligning the turn clocks

Repeat the ST28 JFR procedure with the ST49 candidate assignment
`0/2/candidate` on seed 238923460962258. Keep the original planner,
copier, progress format and limits. Use a fresh home and run root
per process. In temporary desktop and AI jars, add two JFR events
with stack traces disabled. Recompute the input digests before launch.

* Bracket each original match start, turn opening and match end
  `System.nanoTime()` call with `Event.begin()` and `Event.end()`.
  Commit the turn number and the same elapsed timestamp used for
  progress. Use a distinct start marker. Match each subsequent marker
  in order against its progress row. Use the end of the opening bracket
  and the start of the next bracket as the sampling interval. Exclude
  samples inside brackets and turns without a closing marker.
* Tag every evaluation worker at entry with the game's
  `isSimulationCopy()` flag. Match the event thread ID to
  `jdk.ThreadStart` from `chooseSpellAbilitiesToPlayFromList`. Separate
  samples preceding a worker's tag from evaluation.

The maximum difference between elapsed time and the difference in
marker starts was 8.14 µs in A and 11.62 µs in B. No sample fell inside
an uncertain boundary. All 1,598 and 1,736 worker IDs matched. No
truncated in-turn stack or JFR data loss event appeared. Respectively
406 and 363 execution samples preceded match start, and 53 and 62
preceded the first turn within the match. Both recordings covered
every turn through match end.

#### Where the JVM sampled work

| Exclusive execution samples during turns | A | B |
| --- | ---: | ---: |
| Original game evaluation workers | 671 | 1,293 |
| Original main thread choosing at priority | 751 | 429 |
| Original stack resolution | 250 | 161 |
| Playing the selected action | 126 | 111 |
| Other main-loop work | 696 | 650 |
| Rollout on the calling thread | 791 | 556 |
| Evaluation workers in copies | 81 | 148 |
| Other picker work | 18 | 26 |
| Worker startup, other threads or other main work | 12 | 13 |
| Total | 3,396 | 3,387 |

Count each `jdk.ExecutionSample` once. Identify rollout frames first,
then tagged workers. For the main thread distinguish picker work,
priority choice, resolution, playing a choice and remaining loop work
in that order. In particular 125 and 72 samples inside rollouts also
contained `MagicStack.resolveStack`. They stay in the rollout row.

Original priority waits in `FutureTask.get` totaled 9.95 and 20.26 s.
Picker waits totaled 1.47 and 2.37 s. These are unions of recorded
main-thread parks clipped to each turn, subject to the profile threshold.
They overlap worker execution. GC pauses totaled 1.60 and 1.57 s.
Adding those durations to sampled work would double count elapsed time.

Replacement lookups occurred in 367 and 619 original worker samples.
Main-thread alternative-cost checks appeared in 380 and 111 priority
samples. Of those, 275 and 23 respectively were directly inside the
zone applicability query. These counts vary greatly even with similar
game durations. Review replacement correctness first under ST52. ST53
owns the narrower question of avoiding irrelevant zone checks. Neither
profile warrants raising a deadline.

### Revised engine replay of the seat 3 candidate

**F4-E4-T1-ST56.** The [receipt and picker calls](../assessments/F4-E4-T1/clash-engine-replay.json)
cover one replay of the [ST49 timeout assignment](#second-atarka-rotation)
on revision `b1cda11b8bb`. Rebuild forge-game with the ST40 compiler
and dependencies. The six changed classes belong to GameAction,
CardProperty and CardState and match the focused test binaries byte
for byte. Other classpath entries were unchanged. The fresh roster
inspection had different JSON key order but identical decoded data.
The same schedule, search settings, and 180/240/8 second limits applied
with a fresh home and run directory, without JFR.

The Doctor started in seat 3. The parent verified a normal win for
Y'shtola in seat 4. Launch to readiness for play took 17.50 seconds,
gameplay 72.30 seconds and launch through reap 89.88 seconds. Peak
child RSS was 917 MiB. Progress covered 42 turns and match end.
Turn 34 was the longest observed interval at 4.89 seconds. Turn 42
lasted 0.58 seconds before the match ended.

The Doctor returned 28 choices and completed 63 rollouts. Rollouts
decided 5/11 before turn 25 and 15/17 thereafter. Eight returned
too slow. Final search counters agreed with progress and the log
showed no evaluation timeout or picker failure. Five inherited
confirmation warnings remain for ST57. Both ST51 profiles also
finished without the production changes. Keep the earlier timeout
and do not infer a speedup or revised success rate from this replay.

### Four fresh development blocks on the revised engine

**F4-E4-T1-ST63.** The [ST58 host](../assessments/F4-E4-T1/clash-development-host.json),
[ST59 plan](../assessments/F4-E4-T1/clash-development-plan.json),
[ST60 receipts](../assessments/F4-E4-T1/clash-development-receipts.json),
[ST61 costs](../assessments/F4-E4-T1/clash-development-costs.json) and
[ST62 search windows](../assessments/F4-E4-T1/clash-development-search.json)
describe one serial development batch with the regular Doctor challenge
pod and ST56 build. For reproduction on the original run root use
resource_report.py, deadline_report.py, search_report.py with
`--evaluation-callers`, and search_windows.py with global turn 25.
For an offline cost projection, sum slotSeconds in each consecutive
group of eight receipts. The four totals in schedule order are
617.95, 938.30, 612.18 and 609.27 seconds.

All 32 games finished. The commands took 2,777.69 seconds, including
2,111.68 seconds of native play. Use the mean slot time of 86.80
seconds (41.47 assignments/hour) for capacity. The 74.10-second
median understates total work. The heuristic arm averaged 79.48
seconds and the candidate arm 94.13 seconds. Sixteen matched pairs
give the observed comparison cost. Other decks, concurrent execution,
full tracing, service management and a busy PC can change that cost.

**Proposed working limits for the next development check**

| Setting | Recommendation and evidence |
| --- | --- |
| Workers and heap | Keep one isolated child with 1 GiB maximum Java heap. Peak observed child RSS was 917.4 MiB. RSS includes non-heap memory and says little about whole-host capacity. |
| Gameplay | Keep 180 seconds. The longest native match was 148.91 seconds. Earlier development timeouts still count in their original runs. |
| Process and cleanup | Keep 240 seconds plus 8 seconds for cleanup. Maximum launch-to-release time was 22.64 seconds, leaving at least 37 seconds of headroom above a full gameplay allowance. |
| AI | Keep the five-second player session and existing picker settings. Time-based fallbacks and worker waits warrant monitoring separately. An increase would change the policy comparison. |

At the observed mean, whole blocks affordable in a session equal
floor(available seconds / 694.4229253). Use full precision from
the receipts near a boundary. The last column instead repeats the
slowest observed block to show sensitivity. Neither is a guarantee.

| Days | Hours/day | Blocks | Assignments at mean | Assignments at slowest block |
| ---: | ---: | ---: | ---: | ---: |
| 7 | 8 | 290 | 2,320 | 1,712 |
| 7 | 12 | 435 | 3,480 | 2,576 |
| 14 | 8 | 580 | 4,640 | 3,432 |
| 14 | 12 | 870 | 6,960 | 5,152 |
| 14 | 16 | 1,161 | 9,288 | 6,872 |
| 14 | 24 | 1,741 | 13,928 | 10,312 |

Even with perfect completion, 13,000 games at the mean require
313.45 hours, or 22.39 hours/day for two weeks. A full 14,000–15,000
assignments would take about 338–362 hours. For a shared computer
use a smaller fixed question or measure another configuration before
promising the original scale. The [ST64 statistical review](Commander-Outcome-Analysis.md#four-block-feasibility-review)
addresses the precision a smaller study can support.

### Fixed reliability campaign

**F4-E4-T1-ST68.** The local serial controller exhausted the
[29-block schedule](../assessments/F4-E4-T1/clash-reliability-plan.json)
on the [ST58 setup](../assessments/F4-E4-T1/clash-development-host.json).
All [232 parent receipts](../assessments/F4-E4-T1/clash-reliability-receipts.json)
passed campaign verification against the original run tree. The terminal
analysis matched the [recomputed report](../assessments/F4-E4-T1/clash-reliability-results.json).
All processes reported the same host limits, including a two-CPU quota
and 8 GiB memory. Those limits cannot establish constant available CPU.

Every child received the full 180-second game window. The slowest
launch to release was 42.33 seconds, within the 60 seconds available
before process time would cut into play. All eight failures hit the
game deadline. Extending the 240-second process limit alone would
recover none of them. Keep the eight seconds of cleanup separate.

| Observed cost | Heuristic | Monte Carlo |
| --- | ---: | ---: |
| Child wall seconds, all 116 attempts | 12,112 | 13,653 |
| Child CPU seconds, all 116 attempts | 22,811 | 25,652 |
| Median launch to release, seconds | 19.14 | 18.99 |
| Finished native match seconds, median | 77.91 | 90.45 |
| Finished native match seconds, p95 | 136.80 | 139.61 |
| Finished native match seconds, maximum | 165.61 | 174.93 |
| Peak child RSS, KiB | 992,136 | 1,003,400 |

Recreate each arm's resource summary by calling `resource_report.measurement`
with each receipt's process and result status, then `observed_costs` on
those rows. Timeouts incur resource costs and have no native finish time.

The session start and terminal report writes were about 27,558 seconds
apart (7 h 39 min). Including setup between children gives 118.78 seconds
per assignment, or 30.31 attempts and 29.26 finishes per hour. Use this
larger campaign for planning on this setup. ST63 timed separate commands
on four other seeds. Median startup also increased from about 14 to
19 seconds in both arms. The difference cannot be attributed solely
to the pilot, controller or host.

| Hours/day for 14 days | Whole blocks scheduled | Attempts | Approximate finishes |
| ---: | ---: | ---: | ---: |
| 8 | 424 | 3,392 | 3,275 |
| 12 | 636 | 5,088 | 4,913 |
| 16 | 848 | 6,784 | 6,550 |
| 24 | 1,272 | 10,176 | 9,825 |

Divide available seconds by the mean block time, round down and apply
224/232 to the resulting attempts. At this pace 13,000 finishes would
need about 444 worker hours. A single worker has 336 hours over two
weeks even without interruptions. These projections concern this host
and configuration only. The [block assessment](Commander-Outcome-Analysis.md#fixed-reliability-results)
addresses the separate question of how often every comparison finishes.

### Interrupted games and search decisions

**F4-E4-T1-ST69.** The [diagnostics](../assessments/F4-E4-T1/clash-reliability-diagnostics.json)
join the 232 ST68 receipts to their progress and logs by schedule ID.
Times below are elapsed seconds on the match clock at the opening of
a global turn. The longest interval runs between consecutive snapshots.
The last observed turn in an interrupted game has no closing snapshot.
Its duration and any unflushed decisions are unknown.

| Block/rotation | Doctor policy | Turn 25 | Last opening | Longest closed turn (number, duration) | Worker waits, main / rollout |
| --- | --- | ---: | ---: | ---: | ---: |
| 9/3 | Monte Carlo | 32.80 | 48 at 165.14 | 46, 25.10 s | 1 / 0 |
| 10/0 | Monte Carlo | 33.90 | 43 at 159.92 | 42, 36.31 s | 2 / 1 |
| 16/1 | Monte Carlo | 41.40 | 39 at 177.74 | 25, 22.43 s | 1 / 0 |
| 20/2 | Monte Carlo | 57.32 | 37 at 178.82 | 31, 15.26 s | 0 / 0 |
| 21/3 | Heuristic | 98.99 | 30 at 157.19 | 23, 20.53 s | 0 / 0 |
| 25/2 | Monte Carlo | 34.82 | 43 at 164.31 | 37, 23.54 s | 3 / 0 |
| 28/2 | Monte Carlo | 78.55 | 33 at 171.96 | 26, 17.79 s | 0 / 0 |
| 28/2 | Heuristic | 72.50 | 36 at 165.49 | 35, 17.94 s | 0 / 0 |

Both arms of 28/2 were already slow at turn 25. The respective
95th percentiles among finishes reaching that turn were 62.04 seconds
for Monte Carlo and 58.94 for heuristic. By contrast the four interrupted
games with worker waits reached turn 25 within 42 seconds. Each later
had a closed turn lasting over 22 seconds. The median longest turn
among candidate finishes was 7.54 seconds and the maximum was 40.38.
Game length alone is a poor diagnostic here. There were 99 finishes
with at least 40 turns, while five interruptions occurred before turn 40.

**Worker evidence.** The 232 logs contained 23 evaluation wait markers
(19 main loop, four rollout). Four interrupted games and eight finishes
had markers. Nine markers had no worker frames and the other 14 reached
the 30-frame cap. Nine stacks showed both `ComputerUtil.predictNextCombat`
and `AiBlockController.assignBlockersForCombat`. Four of these came from
interrupted candidate games in blocks 9, 10 and 25, including one rollout
in block 10. Five came from completed controls in blocks 5, 10 and 15.
The capped sample in 16/1 showed blocker toughness prediction, with
the outer caller unclear. The other four interruptions had no markers.

The AI may consider how opponents could attack when choosing a spell
or estimating life in danger. A predicted combat can therefore appear
outside the combat phase. These samples identify neither the acting
player nor the turn of the wait. They cannot assign an entire slow
turn or game timeout to combat prediction. ST67 now has repeated cases
to compare against ordinary decisions.

**Search evidence.** All 110 verified candidate finishes reconciled
with their final counters. Only the Doctor used Monte Carlo. Every one
of 2,003 searches returned. The picker reported 2,858 rollouts.

| Global turns | Returns | Informed by rollouts | Time stops | Already past limit |
| --- | ---: | ---: | ---: | ---: |
| Before 25 | 1,125 | 345 | 768 | 234 |
| From 25 | 878 | 380 | 479 | 234 |
| Total | 2,003 | 725 | 1,247 | 468 |

Rollouts informed 36.2% of returns, compared with 56.2% in ST62 on
four other seeds. This measures how often the picker used search.
It includes keeping the heuristic 270 times, holding 323 times,
105 overrides, 16 target overrides and 11 picker `wins` labels.
The latter describe picker decisions only. The remaining returns
included 23 unsimulatable heuristic choices, five single candidates
and three deadlines in addition to the 1,247 time stops.

At 779 time stops the picker still had time left or was exactly at
the limit, but projecting another attempt at the first one's cost
exceeded the limit. At 468 it had already passed the limit. All 1,247
returned the heuristic after one attempt. There were no recorded
memory stops. First attempts on those calls consumed 960.05 of the
1,180.65 seconds spent on all first attempts. Across all first attempts,
follow-up play took 581.13 seconds and copying 346.41. Both already
count toward gameplay. These measurements exclude later attempts and
cannot predict the savings from changing how search works.

The six interrupted candidate games separately recorded 119 returns
through the last flush, with 35 informed by rollouts, 77 time stops
and four deadline returns. These are partial counts. A picker deadline,
a worker wait and a parent game timeout measure three different events.

**Reproduction.** On the original run root use `progress_report`,
`search_windows` with global turn 25 and `search_report` with
`--evaluation-callers`. Group picker calls by parent status before
applying `search_windows.counts` and `rollout_stages.summarize`.
Split TIME gates by the sign of remainingNanos. For durations,
difference successive elapsedNanos from the first TURN_BEGAN through
the last snapshot, including MATCH_END when present. For each worker
marker keep the consecutive printed frames counted by the log reader
and compare the visible Forge methods. The archive preserves only
those method names and aggregate diagnostics, omitting raw play logs.

### Combat prediction in spell evaluations

**F4-E4-T1-ST67.** The [replay records](../assessments/F4-E4-T1/clash-combat-timing.json)
retain the original ST68 assignments and limits under separate config
digests. The only classpath change was the AI JAR. Each direct attempt
passed the single-slot checker. Group the [worker log](../../../tools/commander-benchmark/README.md#measure-predicted-combat-in-spell-evaluations)
by original game versus simulation copy. Count outer calls to
ComputerUtil.predictNextCombat, including the no-attacker shortcut.
A slow worker took at least 100 ms. The two ordinary and slow groups
require a normal worker return and a successful wait.

| Worker group | Workers | Used prediction | Calls | Prediction seconds | Worker seconds | Share |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Main, ordinary | 9,707 | 1,439 | 3,997 | 30.31 | 73.53 | 41.2% |
| Main, slow | 706 | 698 | 5,007 | 222.27 | 284.61 | 78.1% |
| Copy, ordinary | 159 | 39 | 146 | 0.62 | 3.42 | 18.2% |
| Copy, slow | 24 | 24 | 146 | 4.79 | 6.92 | 69.2% |
| Copy, interrupted | 1 | 1 | 40 | 1.63 | 2.00 | 81.6% |

In 28/2 the heuristic game timed out again, after reaching turn 36.
Observed prediction time totaled 103.04 seconds over 2,983 calls.
Of those, 94.62 seconds accrued in the slow group. No worker wait
expired. The Monte Carlo game finished in 159.34 seconds with 72.03
seconds of measured prediction. The three candidates from blocks 9,
10 and 25 finished. The only interrupted worker observed was a copy
in 25/2. The timing includes calls made while predicting blocks and
costs. Counts alone cannot establish duplicate work. This makes
ST71 a candidate for design before any optimization.

**Perturbation check.** In 0/0 candidate the disabled run took 92.87
seconds and 42 turns. The enabled run took 103.05 seconds and 43 turns.
They had different winners and the enabled run shared some CPU with a
verification pass. The difference cannot estimate instrumentation cost.
In a separate Java 21 loop writing to a local file, time creation, begin,
0, 8 or 128 empty prediction intervals, finish and one printed row.
After two warm-up batches the median per worker across eleven batches
of 1,000 was 7.32, 6.41 and 21.50 microseconds respectively. The maximum
observed calls per worker was 66. This checks scale only. Scheduling,
JIT behavior and play under a deadline can still change. The interrupted
game's missing tail remains unknown. Keep the original ST68 outcomes.

### Cost of search time stops

**F4-E4-T1-ST70.** The [first-attempt comparison](../assessments/F4-E4-T1/clash-search-costs.json)
uses [search_costs.py](../../../tools/commander-benchmark/README.md#compare-first-attempts-on-search-time-stops)
on the ST62 and ST69 run trees with the global turn 25 boundary.
The following rows cover the 110 finished ST69 candidate games.
Every stage column sums seconds over first attempts only.

| Result | Returns | Median ms | Copy | Apply | Follow-up | Score | All stages |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Projected overrun | 779 | 595 | 155.72 | 60.02 | 215.50 | 42.31 | 480.83 |
| Already past limit | 468 | 975 | 99.20 | 60.55 | 286.83 | 23.77 | 479.22 |
| Informed by rollouts | 725 | 295 | 88.09 | 24.42 | 77.14 | 21.73 | 214.71 |
| Other | 31 | 144 | 3.39 | 0.46 | 1.66 | 0.00 | 5.90 |

Five other returns had no first attempt and are excluded from the median.
All stages includes setup, revalidation, targeting, shuffling and cleanup
where measured. A time stop follows the first attempt when elapsed time
plus that attempt's duration exceeds the comparison limit. Even with
a 900 ms limit, a first attempt above 450 ms leaves insufficient time
under this projection. Preparation can lower that cutoff further.

Main-phase calls contributed 734 stops before turn 25 and 381 from
turn 25, consuming 840.97 of the 960.05 stopped first-attempt seconds.
Before turn 25 copying and follow-up play took 191.41 and 231.77
seconds on these stops. Later they took 46.49 and 173.45 seconds.
Responses contributed 102 stops, end steps 12 and blocked combat 18.
Follow-up includes many operations. The separate ST67 replays cannot
attribute these specific costs to prediction.

All 110 games experienced a time stop. The most expensive five by
stopped first-attempt time contributed 87.22 seconds (9.1%).
In ST62 all 16 games had stops too, with 108.21 stopped seconds.
At the same 900 ms comparison limit, time stops occurred on 109/282
ST62 returns and 1,129/1,830 ST69 returns. Budget mix alone cannot
explain the difference. Seeds, board states and available CPU varied
or were uncontrolled. These samples cannot isolate hardware effects.

The six interrupted ST69 games separately contributed 119 observed
returns, including 41 projected and 36 elapsed stops. Their unflushed
tails remain unknown. Neither time spent on a fallback nor a projected
overrun estimates the value of a different action.

### Timing boundaries

F4-E4-T1-ST10 adds optional monotonic durations. Earlier receipts keep
missing values. The outcome report works independently of these fields.

| Measurement | Scope |
| --- | --- |
| `slotPreparationSeconds` | Supervisor schedule and file checks, staging or reuse, and slot reservation after admission through opening the child log. Excludes service/lock setup, the earlier Maven build and inspection. |
| `launchToGameSeconds` | Parent launch through the decision to signal release. Includes JVM and deck initialization and registration checks. |
| `nativeMatchSeconds` | Java's elapsed time inside Match.startGame for a verified normal game, converted from the terminal record's nativeMatchNanos. A killed JVM provides no completed match time. |
| `supervisorCleanupSeconds` | From the end of the supervisor wait through any necessary kill, wait and descendant reap. Normal JVM shutdown occurs before the parent observes exit. |
| `launchToReapSeconds` | Entire process window including launch, handshake, play, JVM exit and supervisor cleanup. Excludes final evidence checking and receipt publication. |

Setup precedes launch. The other component times overlap the process window.
Do not add them to launch-to-reap cost. The report checks that native gameplay
fits inside the released window before supervisor cleanup begins. Only elapsed
durations are compared across processes. Neither monotonic clock needs a
common epoch. End-to-end campaign timing must also account for costs outside
these windows.

The [verified timing check](../assessments/F4-E4-T1/timing-check.json)
used the corrected Double heuristic, first-run seed 12051302 and slot
`0/0/control`. Preparation took 0.118 s. The process window lasted 73.875 s,
including 20.040 s to release, 53.771 s in Match.startGame and 0.468 ms in
supervisor cleanup. The terminal nanoseconds matched the parent record.
The eight earlier heuristic replays retained zero observations for all
three new durations. This single check does not establish throughput.

### Paired deadline review

F4-E4-T1-ST11 adds an [offline report](../../../tools/commander-benchmark/README.md#check-paired-completion-and-deadlines)
over the same parent attempts as the resource report. Equal arm completion
does not imply the same rotations completed. For example, two different
lost seats leave just two complete pairs out of four even when each arm
finished three games. Count all assigned pairs. Never restrict strength
estimates to pairs that finished.

Check the stored configuration digest against the plan before using
either limit. The child supervisor starts the wall clock at launch and
selects the game clock only if release plus the game limit comes earlier.
Reconstruct the window from observed startup, with one microsecond of
tolerance for subtracted clock readings. Preserve the observed clock when
the two deadlines coincide within tolerance. Check that time spent in
supervisor cleanup cannot make an early timeout look valid. Do not infer
a timeout from the final elapsed value. Cleanup can extend past a deadline.
An incomplete run reports missing receipts and can change as games finish.
The live runner and service qualification inputs are unchanged.

### Paired owner deadline block

The [development receipt](../assessments/F4-E4-T1/owner-deadlines.json)
records the Doctor owner list against Emmara, Y'shtola and Atarka. One
fresh seed, permutation and first arm were sampled before play. The
ordered classpath digest matches the earlier combined owner controls.
The runner used a dedicated child for each slot, a 1 GiB heap and a
two-CPU quota. All eight parent attempts, assignment and child hashes,
seats, printings and activity passed validation. Seat 3 started throughout.
The Doctor rotated through all seats and won zero games in either arm.

All four pairs finished normally with the full 90-second game window.
Native match times ranged from 35.0 to 51.7 seconds for controls and
59.2 to 66.8 seconds for search. Total serial launcher time was 574.9
seconds including preparation. This one block cannot establish a timeout
rate or relative strength. The earlier CLI timeout used a different seed
and tracing workload. Keep the existing limits.

Only the Doctor searched, with 44, 29, 52 and 50 reported rollouts.
Normal completion can include fallback. Candidate rotations 2 and 3
printed five commander-copy and two stack cleanup failures respectively.
Logging is capped at five failure messages per process. The 13 separate
mapping diagnostics in rotation 2 can overlap these messages. Neither
count measures lost decisions. Candidate logs also contain 78 missing
land activator warnings. Resolve F4-E1-T16, T17 and T15 before further
sampling, then review fallback observability under F4-E4-T1-ST12.

### Search fallback review

The [offline search report](../../../tools/commander-benchmark/README.md#review-search-activity-and-printed-failures)
reconciled all eight recorded slots. The four candidate seats returned
91 of 91 calls, with 175 rollout attempts and 58 decisions attributed to
rollouts. Seven returned `heuristic-unsimulatable` and 26 returned
`too-slow`. The picker can reject a candidate during revalidation,
targeting, application or simulation. A failure on another candidate
can leave a valid comparison. Five printed exceptions in one process
and two in another cannot be paired with seven specific decisions.

The [diagnostic receipt](../assessments/F4-E4-T1/owner-search-review.json)
keeps all three replays separate. Each started a fresh JVM with the
original assignment, an isolated home, compiled T16/T17/T15 overrides
and a temporary terminal read of FlatMonteCarloPicker.getTotalFailures().
This JVM counter includes handled whole-decision exceptions and failed
rollouts. Only rotations 3 and 0 finished. Both reported zero failures,
although rotation 0 returned `heuristic-unsimulatable` once. Rotation 2
exhausted its game deadline with no terminal count. No replay printed
mapping, picker failure or missing activator messages. Time-sensitive
search can take a different path even with the same seed. The Python
suite overlapped part of rotation 0. Do not use these times to calibrate
hardware or replace the original outcomes.

**Remaining limit.** A future exact per-game exception count would need
a versioned child field and parent validation. Per-decision attribution
would also require a different observer. Keep both outside this offline
review. No change to clock, service pins, scores or search policy.

### Rotation 2 progress review

**F4-E4-T1-ST13.** One more isolated diagnostic of rotation 2 kept
the same seed and 90/120/8 second limits. A temporary listener sampled
the native JVM picker counters at each real turn start. The last entry
of the [review receipt](../assessments/F4-E4-T1/owner-search-review.json)
retains all 33 samples. The longest gap between consecutive starts was
6.233 seconds. The game ended after 49.65 seconds of native play with
46 reported rollout attempts, 23 returned searches and zero picker
exceptions. No mapping misses or activator warnings were printed.

Seat 3, the owner's Doctor, won this diagnostic. Y'shtola won the original
candidate game. Keep the three observations separate, including the
timed-out replay. Time-sensitive decisions can diverge and these are
one seed. This check found no repeatable stall. It cannot recover the
earlier timeout's cause or exact failure count. Leave the budget intact
and retain deadline variability under reference calibration.

### Native evaluation timeout review

**F4-E4-T1-ST14.** Ran the [optional worker review](../../../tools/commander-benchmark/README.md#check-ai-evaluation-timeouts)
against the two owner blocks. All 16 local log hashes matched their
archived diagnostic hashes. The first eight contained no worker marker.
The repaired build had one marker in `0/3/candidate`, 29 complete frames
and CountersPutAi as the first ability handler. The preceding waiting
thread stack included FlatMonteCarloPicker.playOut and rolloutEndStep.
Rotation 2's candidate game timed out without a marker. These logs cannot
establish whether the same operation was slow twice. The V1 output for
the first block was byte-identical to the earlier report.

### Nested deadline review

**F4-E4-T1-ST15.** The game watchdog covers the whole game. The native
player timer covers a thinking session, keyed by game and player.
AiController arms the calling thread with the earlier of its existing
limit and the session deadline. FlatMonteCarloPicker limits its decision
budget to half the remaining player time and checks twice that budget
between playout steps. A single heuristic call can cross a rollout
checkpoint. It is not a separately scheduled interrupt.

The sampled end-step path enters a copied game's priority decision.
The copy has a separate timer. The calling thread retains its earlier
limit, but chooseSpellAbilitiesToPlayFromList hands only the copy's
deadline to both Game AI Eval and Future.get. A fresh thread has no
inherited limit. The analogous combat pool already bounds invokeAll
by the caller's remaining time, but arms its workers with the session
alone. Existing same-thread nesting and cancellation tests do not check
these handoffs. Reproduce them separately under F4-E1-T19 and T19-ST1.

The sample has no timestamp for the outer player's deadline. Neither
game timeout can be attributed to these handoffs from the log alone.
Keep cancellation, cleanup grace, rollout checkpoints and game scoring
unchanged. Concurrent games sharing a picker in one JVM remain outside
the runner's one-game-per-process design.

### Combat prediction callers and state lifetime

**F4-E4-T1-ST71.** Reviewed the call paths at `855baf0440b`. One
decision can ask about multiple opponents and several hypothetical
sets of blockers. The 2,983 calls in the timed-out 28/2 replay span
1,474 spell evaluations. ST67 measures time inside those evaluations.
It does not establish how many inputs were equivalent.

| Entry point | What changes within one decision |
| --- | --- |
| [ComputerUtil](../../../forge-ai/src/main/java/forge/ai/ComputerUtil.java) | aiLifeInDanger uses seriousness and life payment. Board evaluation asks about one opponent. Danger checks can stop on lethal damage, while a life comparison can inspect every opponent. |
| [AiAttackController](../../../forge-ai/src/main/java/forge/ai/AiAttackController.java) | notNeededAsBlockers can establish a baseline and then try individual attackers in power order. It mutates and sometimes rolls back the same exclusion collection. A single pass with B trials and P opponents can ask up to (B + 1) × P questions before nested work. |
| [EffectAi](../../../forge-ai/src/main/java/forge/ai/ability/EffectAi.java) and [CountersPutAi](../../../forge-ai/src/main/java/forge/ai/ability/CountersPutAi.java) | Candidate creatures or blockers needed for a tap payment can be unavailable for defense. Membership matters even when two lists have the same size. |
| [FlatMonteCarloPicker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java) and [LifeDrawGuard](../../../forge-ai/src/main/java/forge/ai/simulation/LifeDrawGuard.java) | Risk scoring considers both incoming danger and pressure on a specific opponent. The life-draw guard can short-circuit on life and power before checking danger. Direct scoring outside a spell worker falls outside ST67 timing. |

**Lifetime and effects.** [AiController](../../../forge-ai/src/main/java/forge/ai/AiController.java)
clears the process-wide [AiCache](../../../forge-ai/src/main/java/forge/ai/AiCache.java)
and its two controller prediction fields on entry to
chooseSpellAbilityToPlayImpl. The two fields describe the controller's
own attacks. Cached life danger uses player identity, seriousness and
payment. Cached board evaluation uses both player identities. The
cache has no board revision. [GameCopier](../../../forge-ai/src/main/java/forge/ai/simulation/GameCopier.java)
creates a separate game. Neither turn number nor player seat proves
that an evaluation is still in the same game state.

Building the predicted combat checks the phase and attack legality.
[AiBlockController](../../../forge-ai/src/main/java/forge/ai/AiBlockController.java)
filters available blockers, mutates the predicted combat and can draw
from MyRandom in wouldLikeToRandomlyTrade when allowed by profile and
simulation mode. [ComputerUtilCombat](../../../forge-ai/src/main/java/forge/ai/ComputerUtilCombat.java)
can ask about affordable power and toughness changes. Reusing a combat
could skip random draws or apply a stale payment assessment. No
incorrect result from an existing cache was established.

**Decision.** Keep the current behavior. The next measurement should
separate time spent trying different exclusions from repeated requests
with equivalent inputs. Start with counts by caller, opponent iteration,
exclusion changes and early exit within one decision. Retain no card
objects across evaluations. Separate original and copied games and
exclude interrupted work from any proposed reuse. Before any trial,
verify identical attacker and blocker choices, payments, downstream
random draws and expiration cleanup on controlled fixtures. The
[existing fidelity tests](../../../forge-gui-desktop/src/test/java/forge/ai/FlatMonteCarloFidelityTest.java)
exercise danger estimates and copy behavior. They do not prove safe
reuse across mutations or opponents.

### ST72a · Combat forecast inputs and measurement coverage

**F4-E4-T1-ST72a.** Extend ST71 with the two
[marked games](Adaptive-Search-Budgeting.md#st5d2c7b2b--live-advance-profiles).
Run [forecast.py](../assessments/F4-E4-T5/advance-profile/forecast.py)
with the corresponding local events.txt produced by
[ReadLive](../assessments/F4-E4-T5/advance-profile/README.md#one-live-diagnostic-pair).
Count each execution sample strictly between match clock brackets
with a `ComputerUtil.predictNextCombat` frame once at its outermost
request. Split out threads with an earlier JFR ThreadStart under
`AiController.chooseSpellAbilitiesToPlayFromList`. This is a thread
classification only. The ST5d analysis of waits requires the caller
and wait as well. Neither profile had an incomplete execution stack.

| Request | 20/2 evaluation | 20/2 other | 2/3 evaluation | 2/3 other |
| --- | ---: | ---: | ---: | ---: |
| Board evaluation under defender selection | 182 | 159 | 155 | 90 |
| Other board evaluation | 118 | 14 | 357 | 17 |
| Reserving blockers | 15 | 240 | 200 | 107 |
| Picker risk adjustment | 0 | 18 | 0 | 44 |
| Effect AI | 0 | 0 | 15 | 0 |
| Life danger | 0 | 1 | 0 | 1 |
| Total | 315 | 432 | 727 | 259 |

These are whole-match samples, including forecasts outside
rollouts. They overlap the advance study. Of 1,733 samples, 691
(39.9%) were outside identified evaluation threads. A worker-only
measurement misses a material path. Samples cannot tell how often
a method ran, whether the same question recurred or how many
requests ended early.

**What varies at entry.** The following distinctions extend the
[ST71 source review](Commander-Runner-Qualification.md#combat-prediction-callers-and-state-lifetime) at revision `23a70dcbb85`.

* Board evaluation when the AI is present passes one opponent,
  serious and checkDiff both true, payment zero and no exclusions.
  Defender selection skips the loop with fewer than two opponents.
  Otherwise it requests one rating per opponent. A cached rating
  can skip prediction. The final defender choice can consume a
  random draw even when ratings are already available.
* Reserving blockers starts with candidate exclusions minus possible
  blockers. Only a non-aggro pilot requests the baseline. The
  serious flag follows playAggro and checkDiff follows the non-aggro
  profile flag. A trial adds a non-vigilant card before prediction.
  A lethal outcome rolls that back and stops. An unfavorable trade
  can roll back and continue. Accepted exclusions persist. Capture
  membership at request entry, including the baseline, since the
  same collection can have different contents by return.
* Effect AI passes its current options before sorting them, with
  both flags false. CountersPutAi filters possible blockers against
  one opponent before a checkDiff query over all opponents. Neither
  an empty blocker list bypass nor a cached return creates an
  opponent trial. Picker risk asks about incoming danger and can
  reverse the roles to measure pressure against one opponent.
* The defending player, attacking opponent, phase and active player
  determine present vs next-turn legality. With no attackers the
  forecast skips blocking. Otherwise AiBlockController removes the
  supplied exclusions from creatures in play. A null or empty list
  removes nothing. Different exclusion sets can remove identical
  blockers. The serious, payment and checkDiff fields affect how
  each result is consumed and whether later opponents are visited.

**Acceptance and priority.** Checked the two match totals and
tested nested callers, incomplete stacks and thread scope. No
equivalence or reuse claim. Prioritize ST72b before replay. Define
separate opt-in counters for outer requests, actual opponent visits,
baseline vs trial, and effective blocker changes on the controller
and evaluation worker paths. Scope any identity to one game copy
and decision. Distinguish interrupted, empty and nested calls.
Reconcile the original worker totals and test rollback, equal-size
swaps, skipped opponents and cleanup on fixed positions before
measuring overhead. Preserve the existing worker line and disabled
path. Keep any further live trial conditional on that review.

### ST72b · Fixed combat prediction counters

**F4-E4-T1-ST72b scope.** Use a disposable desktop test build
to compare controller and timed worker forecasts with the same
four-player position. Record opponent visits, early exits, empty
and interrupted forecasts, baseline and trial origins, requested
exclusions and the effective blocker pool. Compare scalar membership
within a single decision and game only. Separate nested work from
the original outer worker counts. Require real eligibility and
damage checks, rollback and equal-size swaps, worker reconciliation,
exception cleanup and unchanged behavior outside the probe. Retain
no cards after observation. Leave optimization, production telemetry,
new live games and changes to timing policy outside this item.

**Complete for fixed positions.** The [probe and reproduction steps](../assessments/F4-E4-T1/forecast-inputs/README.md)
use a disposable build. The four-player swap and rollback case made
four requests and visited 12 opponents. Eight visits had no attackers.
Three distinct requests produced only two distinct post-exclusion
creature pools. Excluding a Forest changed the question without
changing the pool. Two same-size exclusions produced different
pools. The lethal case stopped after the second seat. The real
attacker selector kept its only blocker when the trial proved lethal.

The [worker comparison](../assessments/F4-E4-T1/forecast-inputs/worker-windows.txt)
injected a fixed forecast at the legality callback inside a native
worker. The same question ran on the controller. Both original and
simulation-flagged fixtures matched three visits, two empty and zero
aborted. Outer measured windows enclosed both legacy prediction
times. These windows measure slightly different boundaries and do
not establish overhead. The fixture marks a fresh game as a copy to
test classification. It does not test the copier.

**Review.** Sixteen TestNG cases and two log reconciliation tests
passed. Corrected a distinction between nested requests and nested
visits. Scoring can open another outer prediction after the previous
timer closes. Added tests for that case, aborted nesting, cross-game
scope rejection and fresh scopes. The probe records only scalar
identities and memberships for explicitly scoped fixture calls.
Production classes, timing logs, budgets and choices are unchanged.
ST72c next compares seeded fixed positions with recording enabled,
inactive hooks and the stock build. Check decisions and subsequent
random draws, quantify cost and keep live measurement conditional.

### ST72c · Fixed forecast measurement cost

**F4-E4-T1-ST72c scope.** Compare stock classes and the disposable
build on two four-player boards. Alternate recording order within
each seed in the disposable build and repeat both orders without
hooks in stock. Check identical reserve decisions, subsequent block
assignments and the next random draw. Include counter aggregation
and cleanup in the measurement. Report paired spread and keep
worker throughput, near-deadline play and live claims out of scope.

**Complete for the controlled comparison.** [Fixture, retained observations and checker](../assessments/F4-E4-T1/forecast-inputs/README.md#paired-cost-check).
Two fresh JVMs, each with 24 warmup and 48 measured decisions.
Checked class origins. For each life total compare the two calls
per seed with order alternating over 12 seeds. Both stock calls
use unmodified Forge. The study pairs compare hooks inactive with
recording active. Measure from attack controller construction
through reserve selection, counter aggregation and cleanup.

| Life | VM | Median paired change ms [range] | Median paired change % [range] |
| ---: | --- | ---: | ---: |
| 2 | Stock repeat | +0.13 [−2.84, 7.16] | +0.6 [−20.1, 53.0] |
| 2 | Study | +1.93 [−48.16, 49.53] | +19.7 [−84.8, 457.5] |
| 20 | Stock repeat | −0.90 [−85.31, 17.79] | −4.3 [−83.4, 79.8] |
| 20 | Study | +1.57 [−17.55, 11.01] | +5.7 [−53.8, 127.2] |

All 24 positions preserved the reserve mask, next random long and
subsequent blocking mask across both stock and both study conditions.
At two life all 12 kept a Bear back. At 20 life eight released all
three attackers and four released only the Baloth. Each observation
saw seven requests. Opponent visits fell from 15 at 20 life to 13
at two life. Both cases made the same number of requests.

**Review.** Both TestNG processes passed. Two additional tests
reject changed choices, changed random draws and incomplete pairs.
Warmup and VM variability limit interpretation. A median near two
milliseconds does not bound perturbation of a live deadline. Keep
counters offline. Worker overhead, payment-sensitive positions and
repeated trials with tighter timing control remain ST72d prerequisites
for a proposed live probe. ST5d.2c.9 and .10 can proceed with
existing profiles and code first.

### ST72d.1 · Board rating requests and computations

**F4-E4-T1-ST72d.1 scope.** Extend the fixed probe at rating entry
and inside the existing cache supplier. Separate lookups, actual
rating computations, forecast visits and blocking pool construction.
Check cold and warm defender selection, isolation of a simulator
copy, explicit cache clearing and a controlled mutation. Keep any
invalidation change conditional on evidence of a reachable defect.

**Complete for fixed rating observations.** Added independent
per-opponent counts at lookup and supplier entry in the disposable
[probe](../assessments/F4-E4-T1/forecast-inputs/ForecastProbe.java).
Two consecutive preferred-defender requests in a four-player game
made six rating lookups. The first three computed ratings and
started three forecasts, one with attackers. The second three reused
all ratings. A third choice after clearing the cache computed all
three again. A GameSimulator copy with the same player IDs computed
its own rating despite the original rating remaining in the cache.

**Review.** Nineteen TestNG cases and both worker comparisons
passed. In a controlled mutation, adding a Forest to the opponent's
hand left the cached rating at 84. Clearing the cache yielded 99,
consistent with the hand-size term. The same players were used on
both sides. This establishes a stale result for a direct query
without a clear. It does not demonstrate that normal decision flow
skips a required clear. ST72d.2 takes priority to check the native
priority and declaration boundaries on fixed positions before
considering a cache change. Worker and payment checks stay with ST72d.

### ST72d.2 · Rating lifetime at controller boundaries

**F4-E4-T1-ST72d.2 scope.** Test a controlled hand-size change
between preferred-player selection and the native attack controller.
Compare direct declaration with an intervening priority session and
a cleared control. Inspect the chosen defender with unmodified code
too. Distinguish the fixed boundary from evidence that ordinary
gameplay reaches it. Do not change selection policy or cache lifetime.

**Complete for the controlled boundary.** The [four-player comparison](../assessments/F4-E4-T1/forecast-inputs/RatingBoundary.java)
uses an untapped Serra Angel, no opposing creatures or lands and
equal life. One opponent starts with two cards, the others with
zero. The fixture warms the preferred-player ratings before a
different opponent draws four Forests. The lead changes by 60
points. Each 30-point margin exceeds the 15-point random selection
window on turn five. Both the unchanged local Forge classes and
the disposable counter build produced the following attacks.

| Between rating lookup and declaration | Actual defender |
| --- | --- |
| Four draws, direct controller declaration | Original leader |
| Four draws, native AI priority session | Four-card recipient |
| Four draws, explicit cache clear | Four-card recipient |
| GameSimulator copy, Opportunity resolves in phase advance | Original leader |
| Same phase advance with cache cleared after resolution | Four-card recipient |

In the copied case the fixture places Opportunity on the stack
with its recipient as activator and target. It uses the phase
advance and stack resolver used by the picker and stops at the
attack declaration. The ordinary priority session enters
chooseSpellAbilityToPlayImpl, which clears AiCache. A direct
declaration constructs its attack controller without that clear.
PhaseHandler.devAdvanceToPhase can resolve spells without handing
out priority. Its resolver does not normally clear the cache.

**Review and priority.** Both TestNG processes completed with
identical defender observations. The tests assert the fresh controls
and report the two stale paths without requiring stale behavior in
a future fix. The fixture deliberately primes ratings. It bypasses
spell choice and payment. The result shows a controlled effect on
attack selection in the original local code, with no estimate of
ordinary incidence or contribution to fallback counts. Logged
[PR-024](../Upstream-PR-Candidates.md#pr-024--stale-defender-ratings-across-simulated-resolution).
Prioritize ST72d.3 to identify a native rating producer followed by
a state change and declaration without manual priming, before
proposing a fix. Preserve existing decision and cache behavior
pending that review. Do not clear a process-wide cache on all
simulated phase changes on the strength of these fixtures.

### ST72d.3 · Native forecast producer before simulated combat

**F4-E4-T1-ST72d.3 scope.** Exercise one actual follow-up choice
in a GameSimulator copy. Use Liliana of the Veil's ultimate because
TwoPilesAi chooses a preferred player and resolution can change
the ratings before combat. Verify selection, activation cost,
resolution and attack target against a cleared control. No direct
rating calls or manual priming. Distinguish a fixed final follow-up
from an observed live game.

**Complete for the fixed native path.** The
[native follow-up](../assessments/F4-E4-T1/forecast-inputs/NativeForecast.java)
uses GameSimulator.forRollout in a four-player position. The
copied AI selected Liliana of the Veil's ultimate, targeted the
leading opponent, paid six loyalty, resolved the ability and
advanced to declare attackers. No call from the test asks Forge
to rate a player. TwoPilesAi chooses the target and supplies the
earlier ratings as part of its normal work.

An initial board with 16 Forests failed the intended rank change.
The two-pile heuristic groups the highest and lowest mana values,
leaving 14 lands after sacrifice. The final position uses Sol Ring
and eight Forests against ten Forests. The target lost Sol Ring
and one land. With equal hands, life and library adjustments, the
two relevant scores went from 104 vs 80 to 56 vs 80. Each margin
is 24 points. Both original and instrumented builds attacked the
previous leader. With an experimental cache clear after resolution,
both attacked the ten-land player.

**Review and priority.** The two TestNG processes checked real
selection, target, loyalty, sacrifice and declaration. The fixture
models the last permitted follow-up in the picker sequence. It
does not prove how often the full picker reaches that boundary.
Another priority call can reset the cache. A process-wide clear
can also invalidate unrelated evaluations. Prioritize ST72d.4 for
a disposable, game-local rating refresh at copied attack declaration.
Require the fresh target with no global clear and preserve other
players' and games' warm entries. Keep production changes separate
from measurement.

### ST72d.4 · Scoped rating refresh experiment

**F4-E4-T1-ST72d.4 scope.** Use a disposable build only. At
non-overridden copied declarations discard board ratings keyed to
the attacking player instance. Check the native Liliana case and
the copied Opportunity boundary, original-game behavior and warm
entries for other players, other copies and unrelated cache keys.
This experiment does not authorize a default policy change.

**Complete for the isolated experiment.** The [extra preparation
step](../assessments/F4-E4-T1/forecast-inputs/README.md#copied-attack-declaration-experiment)
removes entries for evaluateBoardPosition whose first player is
the attacker by object identity. It runs before constructing the
attack controller in a simulation copy. It leaves declarations
with an attack override and original-game declarations alone.

| Assertion | Diagnostic build | With scoped refresh |
| --- | --- | --- |
| Native Liliana follow-up | Attacked seven-land player | Attacked ten-land player |
| Opportunity on copied stack | Attacked original leader | Attacked four-card recipient |
| One-card increase after warming rating | Rating stayed at 0 | Rating reached 15 |
| Direct original-game comparison | Original leader | Original leader |

**Review.** The three fresh-result tests failed on the negative
control at the intended assertions. All ten TestNG cases passed
with refresh, including the original fidelity suite. Verified
warm ratings for another player on the same copy, a separate copy
with matching IDs and the original game. An unrelated cache key
also survived. The intervention is isolated to the study build.
No gameplay change or new benchmark run was made.

**Remaining gap and priority.** This refresh also discards valid
ratings for an unchanged copied board. More combat predictions may
consume time and random draws. The cache is shared and a key removal
alone cannot exclude a concurrent computation publishing afterward.
Prioritize ST72d.5 to compare unchanged and changed copied positions,
including payments, subsequent draws, elapsed cost and concurrent
evaluation lifetime. Compare a local bypass with invalidation before
selecting a production repair. Avoid additional live campaigns
until reviewed. ST72d retains the worker overhead gate.

### ST72d.5a · Publication during copied defender selection

**Selected under F4-E4-T1-ST72d.5.** Compare ST72d.4 invalidation
with a disposable bypass limited to the initial defender rating
in copied attack declarations. Hold a native supplier after scoring,
change the board, then let it publish before selection. Require
the current target despite late publication, both earlier regressions,
and preservation of other callers' cache entries. Record the observed
interleaving separately from any evidence of real scheduling.
ST72d.5b follows with payment, random state and cost comparisons.
No changes to the production policy, campaign or shared cache API.

**Complete (scoped).** The [publication probe](../assessments/F4-E4-T1/forecast-inputs/README.md#late-rating-publication)
held a zero score. The recipient drew four cards while another
player held two. After release, invalidation alone attacked the
two-card opponent, failing only the final target check (10/11).
Bypassing the outer cache selected the four-card opponent (11/11).
The Liliana and Opportunity cases also chose the current leader.
Original-game behavior and other warm entries survived both builds.

**Review.** The worker finished reading the game before mutation
and finished publishing before lookup. This schedule demonstrates
a weakness of eviction even with synchronized map operations. Its
frequency and reachability in normal play remain unknown. A later
ordinary query still returned the old score with bypass, by design.
ST72d.5c will check downstream reuse and scheduling before recommending
a production boundary. First measure recurring costs in ST72d.5b.

### ST72d.5b · Copied declaration cost and fidelity

**Selected under F4-E4-T1-ST72d.5.** Compare baseline, eviction
and local bypass in isolated builds without the publication gates.
Use fixed seeds, unchanged and changed warmed boards, opposing
creatures, and payable and unaffordable attack costs. Verify actual
defenders, tapped mana sources and subsequent PRNG draws. Compare
elapsed times only after checking the complete paired evidence.
Bound claims to these positions and retain the worker gate.

**Complete (scoped), fidelity gap found.** Four sequential JDK 21
processes ran the [declaration matrix](../assessments/F4-E4-T1/forecast-inputs/README.md#declaration-costs-and-attack-payments).
Each used four warmup and twelve measured seeds with one Serra
Angel, three opposing Grizzly Bears and two cards in the previous
leader's hand. One opponent drew four cards on changed boards.
Propaganda covered all opponents in the taxed cases.

| Board | Attack | Warm baseline ms | Bypass ms | Eviction ms | Cleared ms |
| --- | --- | ---: | ---: | ---: | ---: |
| Unchanged | Free | 10.07 | 15.52 | 13.60 | 9.64 |
| Unchanged | One mana short | 10.23 | 14.59 | 14.26 | 15.81 |
| Unchanged | Paid | 21.88 | 24.93 | 26.74 | 16.86 |
| Changed | Free | 9.79 | 14.00 | 15.02 | 10.75 |
| Changed | One mana short | 13.23 | 17.05 | 21.84 | 9.98 |
| Changed | Paid | 20.92 | 30.30 | 24.76 | 18.21 |

All 288 measured advances matched the expected payment. One mana
produced no attack or tap. Two paid exactly two. On changed boards
both experiments corrected all 24 payable or free attacks each.
All fresh paths matched the cleared control's next random long.
**All 72 differed from the warm baseline, including all 36 unchanged
positions.** An identical attack can still leave the rollout on a
different random sequence.

**Review.** Medians span the whole phase advance. Bypass paired
median increases were 4.06–5.05 ms on unchanged boards. Individual
differences had both signs in every group. One JVM per build and
one fixed board family cannot isolate cache cost or predict live
throughput. The [reader](../assessments/F4-E4-T1/forecast-inputs/declarations.py)
checks each slot and reports warm drift separately from disagreements
among fresh paths. Seven Python tests passed including missing,
duplicate, payment, target and random corruption checks. Prioritize
ST72d.5b.1 before ST72d.5c. Neither experiment qualifies for adoption.

### ST72d.5b.1 · Random consumption during recalculation

**Selected.** Use the existing MyRandom counters and debug stacks
to isolate extra draws on the fixed unchanged and changed boards.
Check that traced results still reproduce the recorded target and
random value. Separate forecast calls from other draws and determine
whether the result can affect later choices. No change to game RNG.

**Complete (scoped).** All 48 [debug replays](../assessments/F4-E4-T1/forecast-inputs/README.md#random-draw-attribution)
matched the recorded free attack and next random long. Every warm
advance used two draws (defender selection and aggression). Each
clear used those two plus three calls from blocker assignment to
`ComputerUtilCombat.lifeInDanger` at line 468. It samples a chance
even when the threshold loop performs zero iterations. Other
profiles can consume more. Skipping a draw globally would shift
other seeded games.

**Review.** After sampling the next long, both paths received the
same artificial tie with the same player IDs and fresh ratings.
Three of twelve seeds changed defender on unchanged boards. The
same three changed after the hand changes. This establishes a
possible later decision effect, with twelve seeds total. It does
not estimate a game-level frequency. The reader checks recorded
targets and next values, full stack counts and paired identities.
Keep the shared RNG untouched. Require valid reuse on unchanged
boards before recommending a repair. ST72d.5c checks other readers.

### ST72d.5c · Downstream rating reuse and scheduling

**Selected.** Compare copied declarations and a native attack
trigger that queries the same opponents before the next priority
reset. Track actual lookups and results, distinguish a stale input
from an observed wrong target, and check whether the picker schedules
concurrent access to a single copy. Use the evidence to recommend
a repair boundary. Exclude production changes and new live runs.

**Complete (scoped).** [Archon of the Triumvirate](../assessments/F4-E4-T1/forecast-inputs/README.md#trigger-rating-check)
attacked with three opponents each controlling Grizzly Bears.
The fixture warmed the ratings and exercised a real attack trigger.
Stack-filtered scores show what DetainAi read after declaration.

| After one opponent drew four | Attack | Recipient scores in detain | Creatures detained by controller ID |
| --- | --- | --- | --- |
| Baseline | Old leader | 80, 80 | 3, 0 |
| Local bypass | Recipient | 80, 80 | 3, 0 |
| Eviction | Recipient | 140, 140 | 3, 0 |

All three unchanged controls attacked the old leader and read
80 twice. The two negative controls failed respectively at attack
identity and detain score. Eviction passed. Detain resolved for
the same two creatures every time. The stale input reached a
second consumer without changing those targets in this example.

**Scheduling review.** FlatMonteCarloPicker calls rollout serially
from the candidate loop. GameSimulator.forRollout creates a copy
per attempt. In rolloutMain, playOut returns before phase advancement
and its next priority call can clear the cache. If the last play
uses the remaining allowance, resolution can flow into combat
without another call. AiController waits for its evaluation Future.
On timeout the supervised process cancels, joins and abandons
(exit 86) if the worker remains alive without completion. The
unsupervised path can continue with a surviving worker where
Thread.stop is unsupported. No ordinary same-copy parallelism
was established on the supervised path. The forced late publication
is a robustness check, not a measured cause of campaign failures.

**Repair review and priority.** Reject the two unconditional
experiments. A declaration-only bypass leaves stale readers and
both experiments shift random draws on unchanged boards. PR-024
retains a proposed copy-local rating lifetime shared by declaration
and triggers. Invalidate old computations on relevant state changes,
including stack resolution, and prevent late publication into a
new lifetime. A timestamp alone has no proven coverage of life,
hand, counters, combat or static effects. Require mutation coverage,
unchanged-board reuse, payment and random fidelity and upstream
review before any production proposal. Keep this separate from
the measurement work. ST72d.6 proceeds on unmodified decisions.

### ST72d.6 · Worker measurement cost

**Selected under F4-E4-T1-ST72d.** Compare stock, inactive and
active hooks in paired fixed native workers on a game and a real
rollout copy. Exercise repeated ratings and actual blocker trials.
Check rating requests versus computations, legacy prediction counts
and times, chosen defender, subsequent blocks and random stream.
Alternate order, retain worker-level observations and compare paired
elapsed differences. Require an unambiguous worker-to-result join.
This measures the probe on fixed inputs only. No live trials.

**Complete (scoped).** Both [worker runs](../assessments/F4-E4-T1/forecast-inputs/README.md#paired-evaluation-workers)
passed. Of 128 workers, 32 warmed the two JVMs. All 96 measured
workers chose the Grizzly Bears' controller twice and used Serra
Angel to block lethal damage. The next random long matched for each
seed and game type across both stock orders and both study orders.
Each of the 24 measured active workers made six rating requests
and three computations. Three prediction visits included two
empty visits and one blocker trial. All outer prediction windows
enclosed the native timer inside the worker duration.

| Game | Stock paired median ms [range] | Recording paired median ms [range] |
| --- | ---: | ---: |
| Original | −4.65 [−21.15, 3.89] | −2.85 [−83.37, 9.24] |
| Rollout copy | +1.01 [−21.36, 29.21] | −1.51 [−16.69, 28.42] |

**Review.** Thirteen study reader tests passed including overlapping
windows, timing bounds, cache behavior and random divergence.
All clocks include the evaluation callback. The native worker
duration excludes thread creation and the controller wait. The
variation in the stock repeat and wide ranges prevent a claim of
low overhead or a speedup. The fixture injects a fixed question,
so it cannot establish the frequency of reuse in games.

### ST72d.7 · Worker CPU time and order effects

**Selected.** Reverse JVM order, retain the paired worker checks
and measure current-thread CPU and elapsed time for the callback
workload including recorder aggregation and close. Separate callback
cost from scheduling effects. Compare both orders to the stock
repeat, report precision limits and decide whether to keep the
probe offline. No new gameplay or production instrumentation.

**Complete (scoped).** The [reverse repeat](../assessments/F4-E4-T1/forecast-inputs/README.md#callback-cpu-measurement)
verified another 128 worker windows, including 32 warmups.
All next random values matched the earlier run and all defender,
blocker, rating and legacy timer checks passed. Each cell below
summarizes twelve paired differences in milliseconds.

| Game | VM | Callback CPU median [range] | Callback wall median | Worker wall median |
| --- | --- | ---: | ---: | ---: |
| Original | Stock repeat | +1.06 [−5.75, 18.11] | +1.66 | +1.71 |
| Original | Recording | −0.84 [−4.81, 5.81] | −2.02 | −1.96 |
| Rollout copy | Stock repeat | +1.12 [−2.62, 10.13] | +1.44 | +1.05 |
| Rollout copy | Recording | +0.69 [−1.48, 5.11] | −0.66 | +1.82 |

**Review and gate.** The copy worker elapsed difference changed
sign between runs. CPU time reduced some spread but variability
on stock repeats exceeds the observed recording differences. The
repeat also added clock reads, so it cannot isolate a JVM order
effect. Fifteen reader tests passed including impossible CPU
intervals, order changes and mismatched replays. ST72d completes
the fixed comparisons. Keep the recorder offline. Defer live use
under ST72 pending tighter precision and a bounded replay plan.
Retain the PR-024 correctness issue separately. Next inspect
existing evidence for ST73 before adding any new measurement.

### ST73a · Existing evidence for turns outside search

**Selected under F4-E4-T1-ST73.** Review the original ST5d.2a
turns 31–33 and 35 in workload90. Reconcile the elapsed total
and search absence with the retained source. Identify any phase,
priority, combat and worker intervals available for those exact
turns. Keep unmatched samples separate. No new games, telemetry,
default changes or attribution by inference.

**Complete for the retained run.** The [interval audit](../assessments/F4-E4-T1/turn-intervals/outside.py)
revalidated the matching parent receipt, progress hash, child,
terminal counters and workload clock for candidate 20/3. To
reproduce, pass the original workload90 directory containing
plan.json and runs to outside.py. The [retained summary](../assessments/F4-E4-T1/turn-intervals/workload90.json)
uses the opening seat and counter differences through the following
boundary. Exclude intervals with a pending search at entry, a new
start, a return, rollout activity or a drained picker call.

| Turn | Active seat | Seconds | Priority calls across seats | Progress write ms |
| ---: | ---: | ---: | ---: | ---: |
| 31 | 1 | 12.904 | 41 | 0.661 |
| 32 | 2 | 19.512 | 55 | 0.492 |
| 33 | 3 | 13.617 | 42 | 0.527 |
| 35 | 1 | 20.855 | 49 | 2.729 |

**Review.** Across 47 turns, 35 complete intervals had no picker
activity and totaled 115.992 seconds. The four selected intervals
accounted for 66.888 seconds. Their 187 priority calls reconcile
to 166 ineligible, 11 bypass, eight empty and two single land
cases. Writing progress used 4.409 ms. Three attack searches
were marked disabled. This indicates neither the cost of combat
nor the number of attacks. V9 has no phase or priority durations.
The child log had no worker timing records and the launch options
did not enable JFR. The 20/2 timeout stack belongs to another game.
Keep this time unattributed. Tests cover pending work, interval
ownership, reordered seats and missing calls.

### ST73b · Recorded games with turn clocks and evaluation waits

**Selected.** Use the two existing ST5d.2c.7b.2b recordings only.
Locate complete no-picker turns independently of timing. Reconcile
their progress and JFR clocks. Measure original evaluation waits,
classify strictly interior execution samples and separate residual
work. Require reliable joins and preserve unmatched or ambiguous
time. Do not transfer findings to the unrecorded workload90 game.

**Complete (scoped).** The [reader](../assessments/F4-E4-T1/turn-intervals/turn_profile.py)
revalidated the two marked V11 games, re-exported their JFR events
with ReadLive and matched every progress boundary to its clock.
Both exports also matched the local ST5d.2c.7b.2b text byte for byte.
Run with JDK 21 on PATH and the two original profile directories in
20/2 then 2/3 order. [Results and source hashes](../assessments/F4-E4-T1/turn-intervals/marked.json).

| Candidate | No-picker turns | Interior seconds | Single evaluation waits | Attack pool waits | Outside measured waits |
| --- | ---: | ---: | ---: | ---: | ---: |
| 20/2 | 35/45 | 66.980 | 1,524 in 7.856 s | 25 in 0.048 s | 59.076 s |
| 2/3 | 36/48 | 51.415 | 1,528 in 12.938 s | 19 in 0.033 s | 38.444 s |

Strictly inside these turn brackets, all original game-thread waits
matched worker launches. This accounts for 11.8% and 25.2% of
interior elapsed time. The longest such turn in each recording
lasted 6.386 and 6.158 seconds. Neither reached the duration of
the shortest selected ST73a turn. The time outside matched waits
includes unsampled activity, scheduling and other waits.

| Candidate | Main samples | Priority | Play | Stack | State | Attack | Block | Other | Inside linked evaluation workers |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 20/2 | 3,337 | 1,025 | 244 | 451 | 967 | 446 | 64 | 140 | 396 |
| 2/3 | 1,950 | 992 | 118 | 179 | 384 | 161 | 3 | 113 | 707 |

**Review.** Exclusive outer action on the original thread determines
the main categories. No pool worker sample matched. One other-thread
sample in 2/3 remains unassigned. Counts are samples, separate from
elapsed time. Seven tests passed for interval and wait boundaries,
worker identity, nested waits and pooled work. Keep exact phase
durations open. Prioritize ST73c for the observed priority path
and the old 20/2 timeout hypothesis before new instrumentation.

### ST73c · Priority samples and the mana sorting hypothesis

**Selected.** Use the same recordings and no-picker windows to
identify work within priority and its linked evaluation workers.
Check mana sorting, canUntap and replacement lookups, including
overlap. Keep the earlier reference timeout and marked runs separate.
No new games or wall-time attribution from sample counts.

**Complete for samples.** Rechecked the reference 20/2 log for
the call chain from predictPowerBonusOfBlocker through sorting,
scoring, canUntap and getReplacementList. [ST73b results](../assessments/F4-E4-T1/turn-intervals/marked.json)
now include ordered stack checks. The two marked games give
the following counts from strictly interior no-picker samples.
Columns overlap. Count each named frame at most once per stack.

| Slot and context | Complete | Sorting | Mana scoring | canUntap | Replacement list | Sort → score → untap → replacement |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 20/2 main priority | 1,025 | 0 | 0 | 6 | 257 | 0 |
| 20/2 linked evaluation | 396 | 8 | 7 | 28 | 162 | 7 |
| 2/3 main priority | 992 | 0 | 0 | 2 | 234 | 0 |
| 2/3 linked evaluation | 707 | 16 | 18 | 75 | 258 | 16 |

**Review.** The four-method path appeared in 23 of 1,103 linked
evaluation samples. None also showed predictPowerBonusOfBlocker
as its ancestor. The earlier timeout log captured only one instant.
The samples cannot quantify elapsed time or rule out rare delays.
All ST73b totals reproduced exactly. Eight tests passed, including
out-of-order, repeated and incomplete frames. Prioritize ST73d for
the common replacement-list callers over a mana-sort optimization.

### ST73d · Callers of replacement lookup

**Selected.** Partition the ST73c replacement-list samples by
the nearest external Forge caller, retaining recursive and missing
caller counts. Reconcile the complete partitions to ST73c and
compare both games before recommending a measurement boundary.
Keep state checks outside priority separate. No engine edits.

**Complete (scoped).** Count each stack once at the innermost
getReplacementList, skipping ReplacementHandler helpers to reach
the nearest retained external Forge frame. Both [partitions](../assessments/F4-E4-T1/turn-intervals/marked.json)
reconcile exactly. No missing caller or repeated lookup frame
occurred in these samples.

| Slot and context | Land enters tapped | Can tap | Can untap | Combat damage prevention | Cannot lose | Other | Total |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 20/2 priority | 171 | 80 | 6 | 0 | 0 | 0 | 257 |
| 2/3 priority | 160 | 69 | 2 | 0 | 2 | 1 | 234 |
| 20/2 evaluation | 0 | 55 | 28 | 31 | 29 | 19 | 162 |
| 2/3 evaluation | 0 | 65 | 75 | 67 | 32 | 19 | 258 |

**Review.** Land entry checks account for 331 of 491 main
priority replacement samples, 331 of 2,017 main priority samples
overall. The worker distribution differs substantially. Re-exported
both recordings, matched every earlier field and tested nested and
missing callers. These counts cannot distinguish many cheap calls
from a few expensive calls. The planner and the fallback both ask
whether lands enter tapped. ST73e checks for repeated work before
considering an optimization.

### ST73e · Repeated land entry questions

**Selected.** On fixed multi-land hands use a disposable build to
count actual land entry checks in one choice by card identity,
distinguishing planner and fallback. Compare the resulting land,
tap answers and subsequent random draw with stock controls. Include
a conditional entry and a changed board. Identify side effects and
scope limits before any reuse proposal. No production cache or
gameplay changes.

**Complete (scoped).** Two [fixed-hand builds](../assessments/F4-E4-T1/turn-intervals/README.md#land-entry-questions)
each passed 41 TestNG tests. All six [land selections](../assessments/F4-E4-T1/turn-intervals/land-questions.txt)
matched stock by index, tap mask and next random long. The three-turn
planner queries the predicate for deduplication, then again to add
a source, including recursive future choices. When no plan wins
the margin, the controller can ask once more per land.

| Land objects | Planner calls per choice | Fallback without Forest | Fallback with Forest |
| ---: | ---: | ---: | ---: |
| 2 | 8 | 0 | 2 |
| 3 | 30 | 3 | 3 |
| 4 | 49 | 4 | 4 |

**Review.** All 190 answers agreed within each choice by card
identity. The same Hinterland Harbor changed from tapped to untapped
after a Forest entered. Two Forests remained distinct. Every choice
selected Harbor, limiting coverage. ReplacementHandler's entry
probe creates a last-known copy, recomputes static abilities and
can write stored keywords and replacements back to the card.
AiController also sets an activating player. Matching booleans
alone cannot prove safe reuse. Never share across decisions.

### ST73f · Single-choice land reuse experiment

**Selected.** Try a lazy identity map limited to one invocation
of chooseBestLandToPlay in a disposable build. Keep the source
predicate, order, legal candidate list and fallback logic. Compare
against stock for conditional entry, duplicate basics, clearly
preferred alternatives and actual battlefield entry. Check land
identity, paid land drop, tap state, random sequence and number of
computations. No production change or live trial.

**Complete for the disposable experiment.** Both JVMs passed all
42 TestNG cases. The [single-choice experiment](../assessments/F4-E4-T1/turn-intervals/README.md#one-choice-reuse)
used one lazy IdentityHashMap per invocation, shared by planner
and fallback. Actual evaluations dropped from 190 to 18 across
six choices. All [outcomes](../assessments/F4-E4-T1/turn-intervals/land-reuse.txt)
matched stock by index, tap mask and next long. The map expired
between calls and both Forests had independent entries.

Three separate games resolved the selected land with no extra
predicate calls before play. Harbor entered tapped without a
Forest and untapped with one. With Island, Mountain and Raging
Goblin, the second land was selected and entered untapped. Each
game charged one land play and refused a second. All three next
longs matched between builds.

**Review.** This is a reduction in predicate calls, with no measured
time saving yet. The planner still models future drops against the
current board. No new assumption about projected land types was
introduced. The tests cannot exclude side effects involving stored
replacement abilities, multiple faces, continuous effects or unusual
play zones. PR-025 retains this as a potential AI optimization.
Keep it out of the baseline. ST73g defines the measurement boundary
for phase timing before any further gameplay.

### ST73g · Measurement design for time outside search

**Selected for design.** Specify the minimum offline clock boundaries,
exclusions, reconciliation, overhead and behavior checks needed to
separate original-game phase, priority and combat time. Include how
to test the land and mana hypotheses. Identify what decisions are
required before any live experiment. No new timing policy or live run.

**Complete for design.** Reuse CommanderBenchmarkProgress's existing
monotonic match start, turn opening and finish timestamps. In a
disposable build keep an ordered list of scalar boundaries on the
dedicated game thread. Bind once to the original Game object by
identity. Reject callbacks from other threads or copies for this
timeline. Keep ordinal, relative nanoseconds, kind and seat only.
Retain no board objects in exported observations. Do not alter
event dispatch, consume random draws, change deadlines or write
synchronously on each callback. If the bounded buffer fills, mark
the game incomplete and discard its timing claims.

| Boundary | Record | Why |
| --- | --- | --- |
| Native turn clock | Start a transition interval at the existing turn timestamp. End the previous turn there. | advanceToNextPhase can select the next phase before firing GameEventTurnBegan. |
| GameEventTurnPhase | Start a new occurrence with its actual phase and ordinal. Close at the next occurrence or turn boundary. | setPhase skips identical values. Cleanup can repeat and replacements can skip phases. |
| mainLoopStep | Bracket each state check, chooseSpellAbilityToPlayWithContext, individual playChosenSpellAbility and stack resolution with completion status. | A priority event precedes game-state bookkeeping. A controller may pass, choose multiple actions or act again. |
| onPhaseBegin | Bracket original attack and block turn-based actions, including engine repair and payment. | Some phases grant no priority. Distinguish declaration from time spent elsewhere in combat. |
| Controller and worker details | Attribute land choice within priority. Count predicate calls by planner and fallback. Retain existing evaluation wait and worker linkage separately. | A wait can contain work on several threads. Never add worker time to the caller's elapsed time. |

**Accounting.** Use consecutive closed turn windows only. Keep
pre-turn startup separate. Use phase occurrence as an independent
dimension from activity. Partition intervals at each boundary,
including transition time before the first phase event. Assign
each segment to the outer main-loop action once or residual if
none. Report nested land checks and worker waits as subsets.
For each turn require the phase partition and the activity partition
each to sum exactly to the native duration. Reconcile priorities
per seat with progress and reject foreign keys, unmatched exits,
time reversals, truncated data and unclosed actions. A zero-length
interval is permitted when clocks tie. Use sequence to break ties.
Retain write cost as a subset. Restrict no-picker analysis to the
ST73a rules. Restarted games require separate identities and remain
outside this scope.

**Qualification and decisions.** First verify the accounting on
closed, repeated and skipped phase sequences and interruption.
Then compare unmodified, dormant and active builds on fixed
four-player positions with passes, actual plays, land entry, combat
taxes and stack resolution. Require identical legal outcomes,
payments, trigger order and next random values. Alternate activation
and JVM order, compare CPU and wall cost with stock repeats, and
separate instrumentation overhead from any later optimization.
Hot per-comparison timers in replacement scans or mana sorting
require separate qualification. Keep them off initially. A future
live diagnostic needs a bounded replay plan specifying slots, caps,
watchdogs, containment, stop criteria and retained evidence. No
production policy, default, new live run or speed claim follows
from this design.

**Review.** Checked the phase advance, repeated cleanup, game restart,
priority loop and progress writer source. Exact historical phase
times remain unavailable. The next fixed gate is ST73h for boundary
accounting before a disposable capture adapter. PR-025 stays
separate pending broader behavior and cost evidence.

### ST73h · Closed turn accounting

**Selected under F4-E4-T1-ST73.** Build an offline reader for
one complete original turn using ST73g's two partitions. Verify
ordered boundaries, seat-level priority calls and closure against
independent start and end values. Test repeated phases, missing
activity, nested land work, interruption and crossed ownership.
Use scalar fixtures only. No production wire format or engine hook.

**Complete for offline accounting.** The [reader](../assessments/F4-E4-T1/turn-intervals/accounting.py)
rejects missing ordinals, wrong owners, crossed actions,
interruption, invalid combat phases, unknown phase names,
nonmonotonic times and mismatched seat totals. It keeps repeated
occurrences separate and accounts for a phase-free prefix.
Review caught a missing phase stream that could otherwise have
classified a whole turn as transition. Such a turn is now rejected.

The 20-unit test interval assigned three units to transition, twelve
to the first main phase and two and three to separate cleanup steps.
Its independent activity partition assigned six to priority, three
to land play and eleven to residual. Three units of nested land
selection were already included in priority. All thirteen tests in
the turn study passed, including zero-duration and rejected cases.

**Review and next decision.** This qualifies the accounting rules
on fixtures only. The verified historical data lacks phase and
action boundaries. ST73i is proposed for a disposable original-game
capture adapter, exercised first on fixed engine positions against
ST73g's controls. It needs a new measurement hook in the phase
loop and a way to bind it to native progress timestamps. Keep the
engine, production logs and replay authorization unchanged pending
selection. PR-024 and PR-025 remain independent candidates. No live
clock adjustment follows from the samples or the land trial.

### ST73i.1 · Disposable original turn capture

**Selected under F4-E4-T1-ST73i.** Generate hooks in a separate
build only. Bind to the original game and progress writer, use its
existing timestamps and the emitted phase occurrences, and record
the ST73g actions on the game thread. Exercise a native four-player
fixture through a turn boundary. Require exact agreement with
progress time and priority counters, rejection of incomplete
captures, and isolation from other games and threads. ST73i.2
owns outcome and cost comparison across classpaths and orders.
Exclude live campaigns, production telemetry and policy changes.

**Complete (scoped).** [Reproduction and fixed capture](../assessments/F4-E4-T1/turn-intervals/README.md#fixed-native-turn-capture).
All three TestNG cases and 17 Python tests passed. The generated
code uses a thread-local scope bound to one original game, one
progress writer and a bounded buffer. Separate hooks bracket calls
at the engine invocation sites. Exceptions still propagate through
the original methods. Serialization follows the measured window.

The first turn produced 50 priority calls (12, 14, 12, 12), 50 state
checks, two plays, two stack resolutions and one attack and block
declaration each. One land choice included eight planner and two
fallback questions. Both partitions reconciled to 1,631,432,839 ns
in the retained example. The next opening used the exact same
timestamp as the close. This is one cold test run, with constructed
rules and no search. It establishes no Commander cost estimate.

**Review.** Verified the real progress writer against a second
phase observer. Rejected crossed identities, swapped seats,
altered phase order, missing closes and changed clocks. Overflow,
restart and interrupted or open actions could not publish. A game
copy, another thread and a foreign writer could not contaminate
the original. The fixture truncates play deliberately at turn two.
ST73i.2 must still check action and trigger order against stock,
including stock variability and dormant hooks.

### ST73i.2 · Fixed turn fidelity and recording cost

**Selected.** Compare stock repeats with dormant and active hooks
on fresh positions, alternating order within seed and reversing
JVM order. Compare payments, actual land and combat outcomes,
spell and trigger ordering, next random value and priority counts.
Reconcile every active interval. Measure elapsed and original
thread CPU time separately, including progress recording and
excluding post-run file export. No campaign or production changes.

**Complete for fixed positions.** [Reproduction and evidence](../assessments/F4-E4-T1/turn-intervals/README.md#fixed-turn-comparison).
All 120 positions agreed within seed on the land, the two Forests
tapped for combat, four damage to the same defender, payment for
Elvish Visionary, its resolution and draw trigger, phase order,
the next random value and priority counts (12, 14, 12, 12).
Every active recording reconciled 232 boundaries with the native
clocks and action sequence. All three possible defenders appeared.
These were short constructed turns with search disabled.

Four JVMs ran in study, stock, stock, study order. After excluding
three warmup seeds per JVM from cost, each row compares 24 pairs
across 12 seeds. Times are medians in milliseconds. Absolute
columns take the magnitude of each difference before aggregation.

| Difference | Thread CPU | Absolute CPU | Wall | Absolute wall |
| --- | ---: | ---: | ---: | ---: |
| Active minus dormant | −3.08 | 17.03 | −6.30 | 33.31 |
| Active minus stock | +1.45 | 40.58 | +11.63 | 39.99 |
| Dormant minus stock | −10.25 | 40.64 | +16.82 | 47.87 |
| Stock repeats within JVM, active position first in subtraction | +6.15 | 16.83 | +11.20 | 27.52 |
| Stock B minus stock A, same position | −39.84 | 39.84 | −40.54 | 48.73 |

**Review.** Between-JVM variation exceeds the signed recording
differences. Active wall time exceeded dormant in 10 of 24 pairs
and matched stock in neither direction consistently. A small
overhead could be hidden. No speed claim or deadline adjustment.
All four TestNG invocations and 21 turn tests passed. The benchmark
suite ran 162 tests with two skips. Review added an ordered actor
check since an incorrect play seat could preserve priority totals.
The reader rejects changed payments, trigger order, random state,
missing pairs and invalid clocks.

### ST73j · Commander diagnostic readiness

**Selected for design and offline checks.** Check how to bind the
temporary capture to the actual child, verify V11 progress and
turn ownership, size the buffer against retained games, and bound
a possible paired diagnostic. Identify gaps before running it.
Preserve existing gameplay limits, campaign and production output.

**Complete for design.** The [capacity check](../assessments/F4-E4-T1/turn-intervals/README.md#whole-game-capacity)
revalidated the four V11 operations games in ST5d.2c.7b.2b.
Each accepted turn requires an opening, a phase and a close.
In PhaseHandler.mainLoopStep every original priority call follows
a state check inside the loop. Each contributes two entry and two
exit records in total. Under this mapping the minimum omits
additional state checks, phases, combat, plays, land and stack work.

| Candidate | Build | Turns | Priority calls | Minimum edges | 8,192 exceeded by turn |
| --- | --- | ---: | ---: | ---: | ---: |
| 20/2 | Reference | 40 | 1,841 | 7,484 | Unknown |
| 20/2 | Marked | 45 | 2,170 | 8,815 | 41 |
| 2/3 | Marked | 48 | 2,260 | 9,184 | 44 |
| 2/3 | Reference | 41 | 1,871 | 7,607 | Unknown |

**Binding.** CommanderBenchmarkChild.play creates the original
game, seat map and progress writer on the dedicated thread. After
the release handshake, Match.startGame reaches GameAction.startGame
and PhaseHandler.startFirstTurn synchronously. Register the disposable
capture against that game and writer before progress.start. Skip
inspection. Keep the native first-turn write, progress.turn and
progress.finish in place. Export after finish. Require an independent
match between the side file, plan, slot, child, progress and receipt.
Use the existing V11 reader before reconciling each closed turn
against seat deltas. A short file, unknown owner, changed policy,
restart, incomplete turn, overflow or unsuccessful game disqualifies
the entire timing record. Preserve the original receipt.

**Proposed diagnostic after offline validation.** Cap the side
buffer at 32,768 entries per game, over three times the largest
observed lower bound. This is a memory guard with no guarantee of
completion. No disk flush during gameplay. Use the existing V11
operations schedule and pod, 2 s turn allowance, same player and
picker limits, JDK 21, 1 GiB heap, fresh homes and one supervised
run_slot child at a time. Preserve 180 s game, 240 s process and
8 s cleanup limits. No JFR in either arm. Compare stock then
captured 20/2 once each. Only after full validation, reverse the
order for 2/3. Maximum four development games with zero retries.
Keep configs, verified input and build digests, receipts, progress
and side files locally. Stop on any validation, containment or
timeout failure. No pooling with prior evaluations. Different game
paths preclude matched performance claims. Report no-picker turns
separately with phase and activity partitions and nested land work.

**Review.** Replayed all four archived inputs. Swapping two paths
was rejected. All 25 turn tests passed, including a counter decrease
hidden by another seat and an exactly full buffer followed by an
empty turn. The fixture uses a V1-only reader, a small buffer and
two openings. These are real gaps for whole games. ST73k takes
priority before any proposed diagnostic.

### ST73k · Offline V11 capture integration

**Selected.** Exercise the larger buffer and native operations
writer on a fixed position. Verify multiple closed turns, all
priority deltas and the terminal clock. Bind the side file to its
own progress and child output. Compile a temporary child adapter
without launching a campaign. Keep V1 fixture compatibility.

**Complete for offline integration.** [V11 replay and verification](../assessments/F4-E4-T1/turn-intervals/README.md#v11-operations-and-side-file).
Compiled the temporary child and exercised the same 32,768-entry
capture and binding with the operations writer in a four-seat
constructed fixture. The retained example recorded 385 boundaries.
Seats 2 and 3 opened turns with 50 and 33 priority calls. Seat 4
opened a partial third turn with zero calls. The three windows plus
2,004,698 ns of startup reconcile to 2,218,620,218 ns. The V11
reader checked terminal counters and timestamps. The side file
binds to both flushed outputs. Side export failure disqualifies
timing and leaves native outcome handling in place.

**Review.** All 30 turn tests and four Java cases passed. A second
local build using compiled class directories in place of three
unavailable temporary jars reproduced all 385 boundaries and
seat counts. Rechecked all 120 V1 positions. Review tightened
the state check immediately before each priority invocation.
A synthetic reorder preserving total calls and clocks now fails.
A removed zero-call turn, changed terminal clock and mixed files
also fail. The existing unmarked 20/2 receipt has no side file
and cannot supply these timings. The V11 fixture has no picker
calls. ST73l needs a mixed search and no-search fixture before
live use. The historical temporary jars and inspection file
also require a separate preflight under ST73m.

### ST73l · Mixed search and original turns

**Selected for fixed testing.** Exercise one real search seat with
the native V11 operations writer and one later turn without search.
Verify search activity and copy isolation, phase order and seat
deltas. Keep the four-seat construction, default search budgets,
and receipt-free fixture scope. Review before ST73m.

**Complete for the mixed fixture.** [Reproduction](../assessments/F4-E4-T1/turn-intervals/README.md#mixed-search-fixture).
On seat 2's first turn the land picker scored its first rollout,
returned too-slow and retained the heuristic land. Its 553,362,059 ns
fit inside 791,279,958 ns of seat 2 priority. The next turn and
partial opening both had zero picker calls. The original game
still recorded 385 boundaries and 50 then 33 priority calls.
The stock search JVM returned the same reason and rollout count.
Both search runs attacked seat 1, agreed on play, payment, trigger
and phase order, and produced the same next random value. With
search disabled the same position attacked seat 4. Keep search
policy fixed when comparing builds.

**Review.** All six Java cases and 32 turn tests passed. Switching
two priority windows between seats preserves per-seat counts but
can leave insufficient time for the picker's measured call. The
new reader rejects this case. It establishes containment at seat
and turn granularity only. This one fallback cannot estimate
search success or prove timing neutrality. The next prerequisite
is the actual Commander runtime and inspection preflight.

### ST73m · Frozen input preflight

**Selected for preparation only.** Audit the retained operations
configuration against present files. Recover missing runtime
inputs or prepare a separately identified matched pair. Check
both builds' deck printings, player profile, original schedule,
limits, resources and classpaths in isolation. No games, policy
changes, held-out seeds or use of old receipts for new builds.

**Complete.** [Build procedure and checked pair](../assessments/F4-E4-T1/turn-intervals/README.md#matched-build-preflight).
Recovered all 99 reference jars by content from the 20/2 runtime.
All eight recompiled stock class files matched the archive exactly
after restoring debug metadata on PhaseHandler and the child.
The marked build changed eight entries across three jars including
two new helper classes. Checked all other entries against stock.

Both fresh inspections agreed on all four registered decks,
resolved printings, Commander legality, Default profiles and JVM.
The new inspections have separate input records. Both schedules
reproduce all 232 original assignments. This is an identity check,
not a request to run the schedule. Preserved the V11 operations
settings, game and process limits and 1 GiB heap.

**Review.** The 34 turn tests passed, including rejection of
changed packaged resources, an unexpected class and stale stock
bytecode. The first review used only the archived file paths.
Checking the runner's content-addressed snapshots recovered the
missing jars without substituting other builds. The fresh inspections
replace the unavailable temporary file for these new plans only.

### ST73n · Paired development turn diagnostics

**Selected under the continuing ST73 investigation.** Follow the
ST73j diagnostic limits on the two existing development assignments
with no new seeds or campaign. Run 20/2 reference then capture,
verify each receipt and V11 evidence, and review the pair before
selecting reversed 2/3. Use fresh homes and the checked classpaths.
Stop on failure. No retries, changes to limits or calibration claims.

**20/2 complete.** [Verified reports](../assessments/F4-E4-T1/turn-intervals/diagnostic-20-2.json).
Both games ended normally on turn 43 with seat 1 winning.
All 44 progress rows agreed on turn, active seat, cumulative
priority counts and availability. Both recorded 1,980 priority
calls, 11 picker returns and 34 turns with no picker use.
Rollout decisions were 7/11 on stock and 9/11 with capture,
with 21 and 20 rollouts respectively. Stock took 88.33 s of
gameplay, capture 106.78 s. Different rollout work and the
fixed-position cost variation limit conclusions about overhead.

All 9,238 boundaries reconciled. Of 80.50 s on no-picker turns,
65.19 s was in priority selection across all four seats. State
checks accounted for 5.16 s, attack declaration 3.58 s and
resolution 3.01 s. Nested land choice took 0.73 s. Turn 31
lasted 10.29 s. Its 83 priority calls took 9.53 s in total,
including only 3.85 ms of land choice. Combat declaration
phase duration alone would overstate declaration cost because
players receive priority in the same phase.

**Review.** Both receipts, inputs, progress, side binding and
two time partitions passed. The capture exceeded the old fixture
cap. No timeout or observation failure was reported. All 36
turn tests passed. Retain the caveat about elapsed variation.
Select the planned reversed 2/3 pair under ST73n, capture first
with fresh homes. ST73o owns the next offline check of priority
call concentration by seat and phase using existing edges.

**2/3 complete.** [Reversed pair](../assessments/F4-E4-T1/turn-intervals/diagnostic-2-3.json).
The capture game took 62.46 s over 48 turns, with seat 1 winning.
Stock took 58.61 s over 51 turns, with seat 2 winning. All 10,419
boundaries reconciled. Capture returned 30 searches with 17 decided
by rollouts. Stock returned 33 with 25 decided by rollouts. The
12 too-slow returns in capture versus five in stock are path-specific.

**Divergence review.** The first search counter difference was
on turn 8. Both land selections succeeded. Stock scored two
rollouts and kept the heuristic while capture returned too-slow
after one. On turn 12 the first nonland MAIN search in stock
selected an override and played it. Capture held and passed.
The availability records first differed on this turn and
cumulative priority counts first differed on turn 14. These
snapshots cannot identify the first hidden state difference
or establish that the recorder caused a different winner.

Of 30.58 s in 35 turns without Monte Carlo, 18.69 s was
priority, including 0.73 s in land choice. The longest of
those turns was turn 45, with 2.25 s in priority out of
3.45 s total. This confirms the priority focus on two different
paths. Keep both diagnostics separate. All four games closed
normally. No extra runs or retries. The effect of recording on
deadline-sensitive paths remains unresolved. ST73p owns a
read-only review of the timing differences at comparable calls
before any broader use of the probe.

### ST73o · Priority call concentration

**Selected for offline analysis.** Use only the two verified
capture games and only turns with no picker activity. Measure
call duration by acting seat and phase, identify the slowest
calls, and check how much time is concentrated in a few calls.
Validate count and duration against the existing partitions.

**Complete.** [Call timing procedure](../assessments/F4-E4-T1/turn-intervals/README.md#priority-call-timing).
Every original priority call was checked against the seat and
turn totals. The table excludes all seats on any turn with a picker.

| Assignment | Calls | Median ms | P95 ms | Maximum ms | Longest ten share | Calls ≥100 ms | Their time share |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| [20/2](../assessments/F4-E4-T1/turn-intervals/priority-20-2.json) | 1,584 | 6.48 | 136.53 | 1,364.04 | 11.51% | 212 | 52.17% |
| [2/3](../assessments/F4-E4-T1/turn-intervals/priority-2-3.json) | 1,646 | 6.44 | 38.90 | 300.73 | 9.72% | 17 | 13.73% |

MAIN1 contributed the most priority time in both, 17.55 s and
4.67 s. On 20/2 turn 31, 34 calls at or above 100 ms contributed
5.12 s. The slowest call that turn took 462 ms. The two longest
calls in that game occurred on turn 42 for seat 4. On 2/3 turn
45 the ten longest accounted for 54.85% of priority time within
that turn. Concentration differs by turn and matchup.

**Review.** All 38 tests passed, including a repeated phase,
nested land choice, threshold equality and a seat mismatch on
an excluded turn. These elapsed times include waits. Identifying
the specific work inside a slow call requires evidence below the
controller boundary. Defer new instrumentation. ST73q owns that
design question after ST73p.

### ST73p · Comparable calls before divergence

**Selected for read-only review.** Use the four closed V11
inputs. Compare the earliest search counter and availability
differences, matching seat, turn, route and recorded work where
possible. Identify why the first differing fallback occurred
and the limits of attribution. No new games or deadline changes.

**Complete.** [Reproduction](../assessments/F4-E4-T1/turn-intervals/README.md#first-different-search-gate).
The first different search count in each pair came on the second
land search. Both arms had the same first candidate index, scored
status, check sequence, two loops, three choices, two passes and
one submission. Each used the 900 ms limit. Forge projects the
second completion by adding the measured first rollout duration
to elapsed time at the check. Copy and follow-up are included.

| Slot, turn | Build | First ms | Copy ms | Follow-up ms | Projected ms | Gate |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| [20/2, 5](../assessments/F4-E4-T1/turn-intervals/opening-20-2.json) | Stock first | 535.97 | 211.66 | 283.82 | 1,072.06 | Refused |
| 20/2, 5 | Capture second | 363.21 | 177.43 | 155.12 | 726.55 | Allowed |
| [2/3, 8](../assessments/F4-E4-T1/turn-intervals/opening-2-3.json) | Capture first | 501.78 | 208.01 | 223.60 | 1,003.65 | Refused |
| 2/3, 8 | Stock second | 246.19 | 100.37 | 117.93 | 492.47 | Allowed |

**Review.** These refusals occurred before the hard deadline.
The untried second rollout's true cost is unknown. All four
land attempts played successfully with SAME_ABILITY. Neither
recording nor stock consistently won the comparison. Both first
launches refused, but two different assignments cannot establish
an order effect. No extrapolation to deck quality or win rate.
The original progress and all 40 turn tests passed. The later 2/3
turn 12 divergence remains outside the matched prefix. Keep
the existing limits and avoid further timing comparisons on
divergent paths.

### ST73q · Inside original priority selection

**Selected for design review only.** Map the original priority
call to existing evaluation waits, land and search measurements.
Determine what is missing to attribute the no-picker tail, and
set a stop condition before further runtime work. Preserve timers
and the completed four-game cap.

**Complete for design.** The outer interval runs from the
PhaseHandler invocation through the controller return. Within
AiController.chooseSpellAbilityToPlaySession, the shared session
deadline covers planning and the selection path. The caller may
wait for main phase, evaluate PlayBeforeLandDrop cards, filter and
choose lands, or enter getSpellAbilityToPlay. That path builds
and deduplicates available cards, handles own triggers and
responses and can evaluate more than one list. Sorting and
preparation in chooseSpellAbilitiesToPlayFromList precede the
worker. Future.get waits only for the remaining deadline.
Cancellation, joining and subsequent controller work occur
outside that wait. A single priority interval can therefore
contain zero or multiple waits.

**Available evidence.** The outer measurements include a nested
chooseBestLandToPlay interval. That excludes some earlier land
filtering and later hold checks. V11 tracks picker calls separately.
The ST73b JFR workers have thread and time evidence from *other*
games. Their waits cannot be assigned to these calls. Existing
AiPriorityWorkers records outcomes for decision observation.
BenchmarkSearchAvailability.finish aggregates skips and drain
publishes counts per seat at the next snapshot. It preserves no
per-call order for skips. On 20/2 turn 31 seat 2 had 20 INELIGIBLE
calls, but seat 1 mixed 16 of those with one LAND_SINGLE and
six BYPASS. Inferring a unique reason for every measured call
would silently manufacture evidence.

**Review and stop condition.** First compute the range consistent
with each reason count using existing calls under ST73r. If
ambiguity remains, retain it. The next direct measurement would
need the enclosing priority ordinal, seat, wait start and end,
return or interruption, and a separate cancellation interval.
Bind only the original controller on the dedicated thread. Keep
nested land and worker time from being counted twice. Retain
unattributed time for direct selection, setup and scheduling.
Require fixed tests for zero, one and repeated evaluations,
interruption, worker completion and unchanged next random state
before considering a new diagnostic. Defer this additional hook
under ST73s pending review of the existing evidence and cost.
The four-game cap is exhausted. No further live run is selected.

### ST73r · Bounds for unordered skip reasons

**Selected for offline evidence.** Within each no-picker seat
and turn, bound time for a reason with k observations using the
k shortest and k longest priority calls. Validate exact counts,
keep bounds separate by matchup, and disclose non-additivity.
Do not assign reasons to individual calls.

**Complete.** [Method](../assessments/F4-E4-T1/turn-intervals/README.md#unordered-skip-reasons).
Counts and clock partitions reconciled for all 3,230 priority
calls on turns without picker activity. INELIGIBLE is a search
availability category. It includes normal heuristic work. It
does not establish that a play was illegal or a search failed.

| Slot | INELIGIBLE calls | Possible seconds | Share of no-picker priority time | All priority seconds on these turns |
| --- | ---: | ---: | ---: | ---: |
| [20/2](../assessments/F4-E4-T1/turn-intervals/bounds-20-2.json) | 1,381 | 47.52–59.77 | 72.89–91.69% | 65.19 |
| [2/3](../assessments/F4-E4-T1/turn-intervals/bounds-2-3.json) | 1,452 | 12.99–17.31 | 69.48–92.64% | 18.69 |

Time in groups with mixed reasons was 46.63 s and 12.04 s.
Each reason's bounds are independent. The slowest calls could
be assigned to different reasons in different feasible orders.
Separately, the Doctor seat (3 then 4) accounted for 20.09% and
26.08% of priority time on these turns. The other three seats
ran heuristics. This is a time breakdown for two game paths.
It gives no measure of player skill or statistical repeatability.

**Review.** All 43 turn tests passed. Recomputed both ST73o
summaries unchanged. A count transferred across seats fails
even if the grand total is unchanged. The benchmark suite ran
162 tests, with two service checks skipped. The original
question about long turns now has direct measurements. Raising
the Monte Carlo allowance cannot remove priority work already
occurring on turns with zero picker calls. Retain the existing
budget. No production changes or additional games.

**Next decision.** ST73s remains deferred. Prefer the narrow
controller and wait measurement specified in ST73q if pursuing
game throughput. It requires separate qualification of the new
hook. The alternative of adjusting the search policy addresses
a different question under F4-E4-T5. No additional evidence
from the four completed games can assign exact worker waits
or evaluate the counterfactual rollout.

### ST73s · Original controller and evaluation worker timing

**Selected under F4-E4-T1-ST73.** Qualify a disposable measurement
on fixed positions after the ST73q design review. Keep the four
completed Commander games and all gameplay limits unchanged.
No additional campaigns, production hooks or policy changes.

* ST73s.1 captures original evaluation preparation, Future.get
  and cancellation with priority ownership. Observe worker entry,
  completion and outcome independently. Reject incomplete evidence.
  Test isolation, repeated evaluations and interruption.
* ST73s.2 reconciles the clocks with native progress and priority
  calls. Verify fixed positions with and without Monte Carlo and
  test missing or inconsistent measurements.
* ST73s.3 compares recording cost and fixed behavior against the
  previous temporary build, including order and random state.
  Review limitations before any live use.

**ST73s.1 complete.** [Fixed wait capture](../assessments/F4-E4-T1/turn-intervals/README.md#fixed-evaluation-waits).
The generator leaves the original child, source tree, shared
deadline expression and exception paths intact. The original
thread binds each evaluation to an open priority record. The
worker receives only a scalar timing object. Preparation begins
before sorting a nonempty list. Launch and get are separate.
Cancellation covers the native cancel and join path. Worker
timestamps cover the callable body to its outcome marker.

**Review.** Five TestNG cases passed. The native interruption test
executed two evaluations under one priority call. The first get
returned. The second was interrupted and its worker terminated
during cancellation. A live worker after join or missing worker
completion prevented publication. Copies and other caller threads
were ignored. Two further native V11 fixtures passed. Each had
83 original priority calls with 25 evaluations without search
and 23 with search. The writer caps evaluations at 8,192 for
the fixture. ST73s.2 must independently reconcile these intervals
and exclude overlapping worker time from the controller total.

**ST73s.2 complete.** [Reader and fixed evidence](../assessments/F4-E4-T1/turn-intervals/README.md#worker-interval-accounting).
Both recorded V11 positions reconcile to their native progress.
All times below are milliseconds for a single cold fixed fixture.
The last column overlaps the get interval.

| Search | Priority | Prepare | Launch | Get | Cancel | Other | Worker inside get |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Disabled | 486.06 | 47.24 | 53.73 | 151.58 | 0 | 233.52 | 140.60 |
| Seat 2 | 1,040.56 | 6.17 | 48.36 | 31.00 | 0 | 955.03 | 21.87 |

**Review.** All 49 turn tests passed. They cover missing zero-worker
calls, mixed identities, nonmonotonic clocks, overlapping evaluations,
cancellation before worker start, interrupted get, worker expiry
and failure. The reader keeps wait time distinct from worker
lifetime and excludes copied search workers. Other time includes
the picker when active. The interruption fixture accounted for
two workers under the same priority ordinal and separated cleanup
from the wait. Neither cold run supports a Commander cost estimate.
ST73s.3 remains the fixed behavior and overhead check.

**ST73s.3 complete.** [Reproduction and paired inputs](../assessments/F4-E4-T1/turn-intervals/README.md#incremental-wait-recording-cost).
All 120 positions passed the ST73i.2 behavior checks. Thirty
active wait recordings each contained 50 priority calls with
11 worker evaluations, all returned. A separate search-enabled
pair agreed on all 385 boundary counts, event order, payment,
combat outcome, search and availability counters and next random
value. Each scored one land rollout, then returned too-slow.

Median paired differences in ms for 24 pairs over 12 measured
seeds, relative to the previous temporary turn recorder.

| Clock | Active | Dormant | Incremental | Median absolute incremental | Incremental A | Incremental B |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Game thread CPU | +9.16 | +5.34 | −2.68 | 6.14 | −1.74 | −4.19 |
| Wall | +6.19 | +3.80 | +1.34 | 18.68 | +5.50 | −13.04 |

**Review.** Fifty-one turn tests passed. Alternating order and
subtracting the dormant difference within each pair left wall
time higher in 12 of 24 pairs. The small signed difference
cannot establish negligible cost. Keep the probe disposable.
The 24 measured active positions accumulated 895.70 ms of
priority, including 219.97 ms from launch to get and 289.02 ms
in get. Only 208.96 ms of get overlapped the measured worker
body. ST73s.4 will separate the remaining get time using these
same recordings. No additional games or JVM measurements.

**ST73s.4 selected.** Reconcile time inside get before worker
entry, during the worker and after worker exit. Handle a worker
that finishes before get or starts after a timeout. Keep launch
and cancellation outside this partition. Use the retained fixed
evidence to review what these clocks can and cannot establish.

**ST73s.4 complete.** [Wait partition](../assessments/F4-E4-T1/turn-intervals/README.md#time-inside-futureget).
The 24 measured positions had 1,200 priority calls and 264
evaluations. Of 289.02 ms inside get, 58.28 ms (20.16%) preceded
worker entry, 208.96 ms (72.30%) overlapped the worker body and
21.79 ms (7.54%) followed its exit. All 264 workers entered.
This is a decomposition of the same wait clock. The separate
219.97 ms launch window includes Thread.start and can itself
overlap worker execution. CPU, scheduling delay and theoretical
savings from reuse cannot be inferred from these observations.

**Review and next decision.** Revalidated all raw positions.
The prior overlap values match the new middle segment exactly.
All 53 turn tests passed. The benchmark suite ran 162 tests with
two service checks skipped. Tests cover workers completing before
get, entering after timeout and never starting. These are fixed
constructed positions with search off for the measured repeats.
The mixed fixtures qualify attachment and fallback behavior only.
Earlier Commander games lack the worker markers. No game was
added to their sample and no production defaults changed.

**ST73t proposed for Commander attribution.** If selected, first
extend the disposable child preflight to the wait classes and
require an independently bound wait export. Reuse ST73j limits
and stop criteria for a new, separately identified pair on 20/2
only. Verify returned and interrupted worker evidence, counts,
behavior and wall cost before any second assignment. Summarize
no-picker turns separately, including the distribution across
priority calls and seats. Keep worker reuse and thread-pool
changes deferred. A safe design would also have to preserve
thread-local state, cancellation, termination and game isolation.

### ST73t · Commander evaluation worker timing

1. **ST73t.1** Verify the disposable wait-enabled child against the
   archived stock build and deck inspection. Bind the additional
   export to the existing receipts and check priority attribution.
2. **ST73t.2** Run one fresh 20/2 candidate pair in stock then
   instrumented order under ST73j limits. Stop on failure, preserve
   both outcomes and review behavior, elapsed time and worker evidence
   by priority call and seat before considering further games.

**ST73t.1 complete.** The [preflight](../assessments/F4-E4-T1/turn-intervals/README.md#commander-worker-recording)
verified 99 jars, all 232 scheduled slots and the same four resolved
decks. Only the expected three modules changed. A separate copy of
the marked build passed four TestNG cases covering the two fixtures,
interruption and worker validation. Both child bindings reconciled
on the fixtures. The mixed position retained 14 evaluations in 33
priority calls on turns without search. All 56 offline tests passed,
including changed exports, a foreign receipt and time shifted between
seats. No change to the production child or timers.

**Review.** The fixed positions cannot establish the cost distribution
in Commander. Proceed to ST73t.2 only, keeping the original receipt
even if worker evidence is incomplete. No retry or second assignment.

**ST73t.2 complete.** [Verified timing report](../assessments/F4-E4-T1/turn-intervals/worker-20-2.json).
Both fresh development games finished normally on turn 38 with
seat 1 winning. The pair exhausted the selected two launches.

| 20/2 candidate | Gameplay | Launch to reap | Priority calls | Search returns | Rollouts | Decided by rollouts |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Stock | 134.63 s | 144.92 s | 1,821 | 25 | 44 | 12 |
| Recorded | 129.22 s | 140.16 s | 1,889 | 20 | 32 | 9 |

Cumulative search results first differed at the turn 10 opening.
Availability matched on 34 of 39 snapshots. Seat 3 first recorded
MAIN_PAUSED on turn 29 in the marked arm where stock had an extra
search return. The marked game also had six REACTIVE_PAUSED skips
on turn 31. Cumulative priority counts first differed at the turn
36 opening. These paths cannot measure instrumentation overhead.

All 1,657 recorded evaluation workers returned normally. There
were no interrupted waits or cancellations here. Interruption is
covered by the separate fixture. The 27 turns without picker
activity consumed 68.84 s, including 56.46 s across 1,302 priority
calls. Each of 1,158 calls started one worker. The other 144
started none, including the longest call (827 ms on turn 38).

| Acting seat | Calls | Workers | Priority | Launch | Wait | Other controller time | Call p95 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 358 | 285 | 16.13 s | 0.22 s | 2.12 s | 13.74 s | 161 ms |
| 2 | 340 | 300 | 13.01 s | 0.19 s | 1.16 s | 11.60 s | 153 ms |
| 3 | 250 | 250 | 14.97 s | 0.20 s | 3.14 s | 11.59 s | 208 ms |
| 4 | 354 | 323 | 12.35 s | 0.18 s | 0.68 s | 11.43 s | 139 ms |

Preparation accounts for a further 0.22 s overall. Launch was
0.79 s (1.39%) and waiting 7.09 s (12.56%). Worker execution
overlapped 96.02% of waiting. The fixed-position launch share
of 24.56% did not carry over to this game. The remaining 48.36 s
(85.66%) includes direct controller work and scheduling. Choosing
a land consumed 1.57 s within priority. Keep all nested times
separate. Neither a thread pool nor longer deadlines are justified
by this sample.

**Review.** Both native receipts, progress and observed clocks
reconciled. The benchmark suite ran 162 tests with two skipped.
The largest gap is now the position of time outside evaluation.
Prioritize ST73u over another pair. Preserve the original campaign,
development seed count and budgets.

### ST73u · Locate remaining controller time

**Selected for offline analysis.** Split ST73t's remaining time
on turns without search before, between and after evaluations,
inside cancellation handling and on calls with no evaluation.
Reconcile the existing land intervals separately without counting
them twice. Check the busiest turns and seats before proposing
any new instrumentation. No more games selected.

**ST73u complete.** [Interval accounting](../assessments/F4-E4-T1/turn-intervals/README.md#remaining-priority-intervals)
reproduced every previous ST73t result. Within the 48.36 s outside
evaluation on turns without search, 43.776 s occurred before the
first evaluation, 0.028 s after it and 2.991 s on calls without
evaluation. These figures exclude 1.568 s of nested land choice.
No repeated or cancelled evaluations occurred in the game.

The interval before sorting the first nonempty list accounts for
77.54% of all priority time on those turns. Seats 1 through 4
contributed 10.77, 11.07, 11.58 and 10.35 s respectively. The
largest residual turns were 31, 27, 28, 34 and 30. Turn 31 alone
spent 9.62 s before evaluation. These are elapsed clocks. They
include scheduling and any other work before the first marker.

**Review.** All 59 offline tests passed, including separate recovery
and retry gaps, land overlap rejection and independent turn totals.
The clock does not identify which methods ran during that interval.
Prioritize checking existing profiles before adding any hooks.

### ST73v · Priority paths in archived profiles

**Selected for offline analysis.** Partition complete original
priority samples from the two ST73b recordings by caller path.
Identify candidate boundaries for the next measurement. Keep
unresolved stacks explicit, reconcile to the original sample
counts and keep this evidence separate from ST73t elapsed time.
No new games or changes to the engine.

**ST73v complete.** The [two archived JFR profiles](../assessments/F4-E4-T1/turn-intervals/marked.json)
were re-exported and verified twice. On turns without picker activity,
follow the complete original game-thread stack from
PlayerControllerAi.chooseSpellAbilityToPlayWithContext through the
native session and implementation. Require the direct Forge path
through AiController.getSpellAbilityToPlay to count
ComputerUtilAbility.getSpellAbilities. Within Card.getAllPossibleAbilities
allow the compiler-generated lambda before the first called method.
Count each sample once by that outer path, even when deeper frames
revisit the same operations. Incomplete stacks remain separate.

| Exclusive path | 20/2 | 2/3 |
| --- | ---: | ---: |
| Enumeration, alternative costs, static zone check | 266 | 355 |
| Enumeration, other alternative costs | 169 | 159 |
| Enumeration, canPlay or isPossible | 332 | 246 |
| Enumeration, other work inside Card | 26 | 20 |
| Enumeration outside Card.getAllPossibleAbilities | 5 | 4 |
| Land choice | 176 | 167 |
| Other priority work | 50 | 39 |
| Unresolved controller path | 1 | 2 |
| Complete priority samples | 1,025 | 992 |

Enumeration accounted for 798/1,025 and 784/992 samples. These
recordings predate ST73t. They do not measure elapsed time in its
43.78 s interval, the number of cards visited or the number of
repeated checks. Both old reports reproduced exactly after removing
the new route fields. All 61 offline tests passed, including nested
calls, incomplete paths and worker exclusion.

**Review and next priority.** Propose ST73w for a disposable
fixed-position measurement of the call to getSpellAbilities in
getSpellAbilityToPlay. Compare its duration and position against
the first evaluation marker per original priority call. Keep empty
results, early returns, multiple calls and other paths distinct.
Count cards and resulting abilities without extra rules queries.
Check that duration fits its enclosing call, that copies and
workers cannot contribute, and that choices, event order and next
random values match stock. Measure recording cost before any new
game. Defer nested timers until the outer measurement warrants them.

GameActionUtil.getAlternativeCosts can check static effects on
the stack, temporarily change a card's state and reevaluate static
abilities. Card.getAllPossibleAbilities sets the activating player
and tests canPlay and isPossible. A repeated stack frame alone
cannot establish that results are reusable across cards or states.
Keep caching, worker reuse, timeout changes and further games deferred.

### ST73w · Fixed ability enumeration timing

**Selected under F4-E4-T1.** Investigate the ST73u interval using
the ST73v caller path. No complete games, production changes, cache
or new budget. Keep nested rules timers deferred.

1. **ST73w.1** Add a disposable fixed-position recorder around both
   getSpellAbilities sites in getSpellAbilityToPlay. Distinguish
   the own-stack copy check from ordinary enumeration, including
   empty results, early returns, repeated work and skipped paths.
   Check original game, thread, priority and seat ownership.
2. **ST73w.2** Bind recordings to the validated wait and priority
   clocks. Reconcile enumeration with evaluation and land intervals.
   Exercise mixed and ordinary positions against stock and the
   previous probe. Preserve event order, choices and next random draw.
3. **ST73w.3** Measure incremental recording cost against the wait
   build in reversed blocks. Review evidence and gaps before proposing
   further measurement.

**ST73w.1 complete.** The [fixed probe](../assessments/F4-E4-T1/turn-intervals/README.md#fixed-ability-enumeration)
found two direct sites in the selected method. The early own-stack
copy check can return before ordinary enumeration. The initial
two-turn fixture captured both paths with 79 ordinary enumerations
and two own-stack passes in 83 priority calls. Three TestNG cases
verified isolation, repeated selections, snapshotting before list
mutation and rejection of unfinished or misowned measurements.

**Review.** An absent method invocation, an invocation without
enumeration and an empty returned list carry different meanings.
ST73w.2 will preserve them and reject overlap with worker and land
intervals. The fixed probe alone cannot show their relative cost.

**ST73w.2 complete.** [Retained fixtures and reader](../assessments/F4-E4-T1/turn-intervals/README.md#enumeration-clock-checks).
Six native fixture runs completed in fresh homes. Each position
matched stock and the previous build on observed event order,
defender, next random draw, priority, availability and search
counters. Both instruments agreed on action order and worker
frequencies. The mixed position returned one search after one
rollout with reason too-slow in all three builds.

| Position | Priority calls | Selection skipped | Ordinary lists | Own-stack passes | Empty lists | Cards across lists | Returned abilities |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Ordinary | 83 | 2 | 79 | 2 | 54 | 1,064 | 90 |
| Mixed | 83 | 4 | 77 | 2 | 54 | 1,037 | 84 |

**Review.** All 65 offline tests passed. Repeated selections,
an early return without enumeration and cancellation were checked
separately with controlled clocks. The ordinary cold run spent
53.81 of 75.84 ms before evaluation in enumeration. The mixed
one spent 14.76 of 96.47 ms there. These include startup effects
and different decision paths. ST73w.3 will compare warmed ordinary
positions, keeping both cold observations separate.

**ST73w.3 complete.** [Cost protocol and retained rows](../assessments/F4-E4-T1/turn-intervals/README.md#incremental-enumeration-recording-cost).
Four fresh JVMs completed 120 fixed turns. Excluding three warmup
seeds per block leaves 24 active pairs and their 24 dormant controls.
All observed actions, defender choices, next random draws and worker
frequencies matched. The enumeration build also reproduced the
ordered sites, gap classifications and list sizes for each seed.

Across 1,200 measured priority calls, 1,176 lists included 864 empty
results and 48 own-stack checks. Enumeration consumed 76.61 of
96.75 ms before evaluation (79.18% pooled, median 76.65% per turn)
and 105.18 of 161.74 ms on calls without workers after land removal.
The total 181.78 ms is part of 853.62 ms of priority time.
Only 11.51 ms came from the own-stack site.

**Review.** All 69 offline tests passed. Compared with the wait
build, median controller CPU rose 26.47 ms active and 26.60 ms
dormant, positive in all 24 comparisons for each mode. The median
paired difference of differences was +0.83 ms CPU and +12.48 ms
wall, with median absolute differences of 8.20 and 32.92 ms.
An active-only explanation does not account for the dormant result.
Do not extrapolate this experiment to Commander or treat the
incremental estimate as the full cost.

**ST73w.4 selected before any instrumentation expansion.** Repeat
the same four fixed JVMs once using the identical compiled classes
and reversed launch sequence in fresh homes. Revalidate every row,
compare both modes and preserve both matrices even if they disagree.
Check the timing concern before considering nested rules measurements.
No new complete games.

**ST73w.4 complete.** [Replication](../assessments/F4-E4-T1/turn-intervals/enumeration/repeat.jsonl).
All 120 positions matched the first run on observed outcomes,
worker frequencies and recorded enumeration paths and counts.
Enumeration used 69.31 of 91.05 ms before evaluation (76.13%
pooled, median 77.80%). Controller CPU differences remained
positive in 18 of 24 comparisons for both modes. The medians
were +23.25 ms active and +20.17 ms dormant. After subtracting
the dormant difference the medians were +2.29 ms CPU and
−5.32 ms wall. CPU differences in the final block were just
+0.36 ms active and +0.31 ms dormant.

**Review.** All 71 offline tests passed. Reversing the launch
sequence exchanged the two activation orders, but both experiments
placed the enumeration build in the outer JVM positions. Neither
the build nor the position can be isolated as the cause.

**ST73w.5 selected for a position control.** Exchange the outer
and inner JVM positions once using waitsB, enumerationB,
enumerationA, waitsA in fresh homes. Preserve the same classes,
positions and within-block activation orders as the repeat. Verify
behavior and estimate the differences with the same sign convention.
Stop after this fixed comparison, even if cost remains variable.

**ST73w.5 complete.** [Position control](../assessments/F4-E4-T1/turn-intervals/enumeration/swap.jsonl).
Reversing which build occupied the outer two JVM positions
preserved behavior and list counts. The three fixed experiments
gave the following results. Each row has 24 measured active pairs
and 24 dormant pairs, using the same positions. CPU and wall
figures are signed median differences per fixed turn in ms.
Adjusted figures subtract each dormant difference from its paired
active difference before taking the median.

| Run | Enumeration before evaluation | Share of that interval | Active CPU | Dormant CPU | Adjusted CPU | Adjusted wall |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Original | 76.61 / 96.75 ms | 79.18% | +26.47 | +26.60 | +0.83 | +12.48 |
| Reversed blocks | 69.31 / 91.05 ms | 76.13% | +23.25 | +20.17 | +2.29 | −5.32 |
| Swapped builds | 79.76 / 100.92 ms | 79.03% | +21.00 | +17.89 | +2.82 | −3.55 |

The positive aggregate CPU difference survived the position swap.
In the two swapped blocks the dormant differences were −3.09 and
+31.94 ms. Position alone does not explain the pattern. Fresh JVM
variation and costs shared by both modes remain unresolved. The
fixed measurements support investigating enumeration. They cannot
establish a share of full Commander gameplay, a causal overhead
estimate or the savings from skipping empty results.

**Review.** All 360 raw fixed turns regenerated the retained rows.
The 71 offline tests passed. The previous ST73s matrix output
reproduced byte for byte after sharing its comparison functions.
The tests compare ability counts and recorded paths, without
asserting the identity of every intermediate ability.

**Next priority proposed under F4-E4-T1-ST73x.** Isolate recording
cost within a single compiled build on fixed positions. Leave
priority and wait recording active in both modes. Alternate only
enumeration recording in matched seed pairs, reverse pair order
and report early and late blocks separately. Preserve existing
behavior checks and verify that disabled spans emit no records.
Retain a separate wait-only build as a check on shared changes.
Review variability before expanding to nested alternative-cost
or playability timers. Hold additional Commander runs, caching
and gameplay changes until the measurement is qualified.

### ST73y · Incremental ability inventory investigation

**Planned under F4-E4-T1.** Review after ST73x and before choosing
individual rules optimizations. Determine whether maintaining a
per-player inventory of potential ability sources could reduce
repeated enumeration across priority calls in four-player Commander.
The empty lists in ST73w give a reason to investigate. They do
not show that an empty list stays empty at the next priority.

Compare the existing rebuild with a conservative inventory that
retains only structural information. Keep native rules checks,
alternative costs, targeting, payment, AI filtering and final
legality at decision time. Map the dependencies of the own-stack
copy check and ordinary selection separately. Account for changes
to zones, visibility, control, card identity and faces, granted or
removed abilities, continuous effects, phase, stack, permissions
and available resources. Include changes caused by other players,
game copies and rollbacks. Uncertain invalidation requires a fresh
rebuild. Never share mutable abilities between players or games.

**Deliverable and decision.** Document what could safely be reused,
what forces rebuilding and what work would remain. Propose an
equivalence check against native ordered candidates, including
ability identity, alternative costs, empty results, observed choices,
event order and next random state. Estimate potential savings net
of update cost, memory and copy overhead. Explicitly recommend
whether to pursue a bounded prototype. This task covers investigation
only. No implementation, policy change or new campaign is selected.

### ST73x · Within-build enumeration cost

**Selected under F4-E4-T1.** Isolate the cost of recording lists
from differences shared by both modes of a disposable build.

1. **ST73x.1** Keep turn and wait capture active in every fixed
   position. Enable enumeration per capture in one compiled build.
   Confirm that switching it off suppresses the list recorder and
   its output while preserving the existing clocks.
2. **ST73x.2** Verify paired behavior, identities and timings
   with reversed activation order and a separate wait-only build.
   Use four fresh JVMs, the ST73w fixed seeds and two orders, and
   exclude the first three seed pairs per JVM. Compare the first
   six measured seeds with the last six and retain signed CPU and
   wall differences. Review variability and any remaining gaps.

Keep search disabled for this fixed cost comparison. No complete
games, production changes, caching or new nested timers.

**ST73x.1 complete.** [Within-build controls](../assessments/F4-E4-T1/turn-intervals/README.md#within-build-enumeration-controls).
Both TestNG fixtures passed. All six fixed turns had 50 priority
calls and 11 normally returned workers. The two enabled positions
matched on 49 enumerations and their ordered paths. The other
four produced no enumeration file. Event order, observed outcomes
and next random values agreed. Compared with ST73w, only the
generated fixture and the switchable TurnCapture changed among
the shared compiled classes. All 73 offline tests passed.

**Review.** The same-build check isolates enabling the recorder.
It cannot isolate the cost of hooks present in both modes. Keep
the separate wait-only control in ST73x.2 and compare like
positions at the same order as well as within each JVM.

**ST73x.2 complete.** [Measurement protocol](../assessments/F4-E4-T1/turn-intervals/README.md#measure-the-same-build)
and [120 retained fixed turns](../assessments/F4-E4-T1/turn-intervals/toggle/matrix.jsonl).
Compiled classes matched across activation orders. All turns
agreed with ST73w on priority counts, defender and next draw.
Both builds matched on worker ownership per call. Enabled turns
also matched ST73w on the recorded enumeration paths and sizes.

Median differences in ms per turn after warmup follow. Each
half has 12 pairs. The adjusted column removes the wait-only
order difference separately in each pair.

| Clock | Seeds | Enabled minus disabled | Wait-only order | Adjusted | Disabled minus wait-only |
| --- | --- | ---: | ---: | ---: | ---: |
| Controller CPU | Early | −3.65 | +2.39 | −2.23 | +22.80 |
| Controller CPU | Late | −3.16 | −1.94 | −0.48 | +21.25 |
| Controller CPU | All | −3.44 | −0.29 | −0.48 | +22.80 |
| Wall | Early | −3.33 | +2.49 | −2.26 | +11.50 |
| Wall | Late | +0.57 | +0.38 | +7.61 | +5.32 |
| Wall | All | −2.55 | +0.38 | +5.03 | +8.28 |

**Review.** All 77 offline tests passed. Adjusted median absolute
differences were 12.08 ms CPU and 21.48 ms wall. The experiment
does not resolve a consistent recording penalty or speedup.
The disabled build comparison had higher CPU in 21/24 pairs.
That comparison spans separate JVMs. Enabling the list recorder
alone cannot explain this difference.

**ST73x.3 selected for offline review.** Use only the retained
turn and wait clocks to compare time inside and outside priority
at the disabled position. Check what these clocks can establish
about the difference between builds. Keep CPU and elapsed time
separate. No new hooks or launches.

**ST73x.3 complete.** The [clock report](../assessments/F4-E4-T1/turn-intervals/README.md#measure-the-same-build)
reused all 24 disabled pairs. Relative to the wait-only build,
the median native elapsed difference was +8.19 ms. The median
inside priority was −2.61 ms and outside was +13.54 ms. Signed
totals across the same pairs reconcile at −100.15 ms inside
plus +81.42 ms outside for −18.73 ms overall. Within priority,
other controller time rose in 21 pairs, while worker launch time
fell in 19. Median differences cannot be summed.

**Review.** All 79 offline tests passed. CPU is only available
for the full turn, so a per-method CPU explanation would exceed
the evidence. ST73x is complete for measurement. Treat timing
as diagnostic and keep new game instrumentation deferred.
Assign the unresolved CPU difference to proposed ST73z before
new probe use. Check JVM warmup, compilation and controller CPU
at matched boundaries if precise overhead becomes necessary.
Prioritize the queued ST73y design investigation.

**ST73y complete for investigation.** The [design and cost review](Ability-Inventory-Investigation.md)
found that retaining the ordered card sources leaves the main
enumeration work in place. On four fixed datasets, even assigning
all otherwise unclassified controller time to gathering sources
gave just 2.83–3.41% of the measured turn before maintenance.
The review found zone mutations that a GameEventZone subscription
alone would miss. Revalidating a subset cannot recover a missing
ability. Defer the inventory prototype and retain full rebuilding.

**Review.** All 82 offline tests passed. The new checks reject
unknown time categories, exclude disabled and warmup turns and
preserve the cost of empty enumerations. No candidate visibility,
game logic or gameplay limits changed. ST73z takes priority before
considering a more targeted measurement. Revisit ST73y only with
evidence of net benefit and the stated equivalence checks.

### ST73z · Fixed controller CPU and JVM warmup

**Selected under F4-E4-T1 for fixed positions only.** ST73x found
a CPU difference even when the enumeration recorder was switched
off. Locate that difference before considering nested rules timers.

1. **ST73z.1** Add matching controller thread CPU snapshots at the
   existing action boundaries of both disposable builds. Bind them
   to the verified elapsed events and full turn clock. Record JVM
   compilation time around the turn separately. Verify the ST73x
   on/off/on controls, monotonicity and interval ownership.
2. **ST73z.2** Reuse ST73x's four JVMs, fixed seed schedule and
   behavior checks in fresh homes. Partition the controller CPU
   difference inside and outside priority and by top-level action.
   Compare early and late positions and both JVM orders. Treat
   JVM compilation as context only. Preserve the earlier evidence.

Stop after the fixed comparison. No production code, new Commander
games, nested ability hooks, policy or timeout changes.

**ST73z.1 complete.** Both [CPU fixture builds](../assessments/F4-E4-T1/turn-intervals/README.md#fixed-controller-cpu-clocks)
passed the six-position switch and wait controls. CPU rows
reconciled to every native edge and enclosing thread CPU total.
All 85 offline tests passed. Reordered markers, exchanged inputs,
decreasing clocks and a disagreement with the outer CPU interval
prevented attribution. Nested land CPU stays inside priority.

**Review.** A clock read at each boundary adds work to both
builds. ST73z.2 will compare matched positions and check whether
the earlier difference still appears before attributing it.
Sampling compilation activity cannot identify a compiled method.

**ST73z.2 complete.** [Controller CPU report](../assessments/F4-E4-T1/turn-intervals/README.md#fixed-controller-cpu-clocks)
and [fixed evidence](../assessments/F4-E4-T1/turn-intervals/toggle/cpu.jsonl).
All 120 positions matched ST73x on observed outcomes, worker
ownership and the recorded list paths and sizes. The two builds
each differed from their corresponding ST73x classes only in
TurnCapture and TurnFixture. The table compares disabled recording
against the wait-only build in the matching position.

| Median controller CPU difference | Early | Late | All | Positive pairs |
| --- | ---: | ---: | ---: | ---: |
| Whole fixture | −19.37 ms | −4.00 ms | −8.08 ms | 6/24 |
| Inside priority | −3.80 ms | −0.36 ms | −1.83 ms | 9/24 |
| Outside priority | −12.75 ms | −4.93 ms | −8.49 ms | 6/24 |

The ST73x +22.80 ms median did not recur. Both reversed blocks
had negative whole-fixture medians (−10.81 and −7.25 ms).
Signed totals across the new pairs were −30.31 ms inside priority
and −178.36 ms outside it. Playing chosen actions, stack resolution,
state checks and declaring attackers all contributed outside.
These are differences between JVMs, not savings from the recorder.

Adjusted on/off medians were +2.98 ms CPU and +8.34 ms wall.
Median absolute differences were 10.85 and 40.06 ms respectively.
Across JVMs the median compilation counter increase during a
position ranged from 341 to 498 ms in warmups, 115 to 150 ms
early and 29.5 to 106.5 ms late. The different clocks and new
instrumentation prevent attributing the change to compilation or
inferring a steady-state effect. This fixture does not establish
the cost of measuring a full Commander game.

**Review.** All 89 offline tests passed. The reader checked that
a changed seed outcome shared by both builds cannot silently pass,
that compiler time cannot regress within a JVM and that even a
balanced CPU total cannot hide impossible land time. The earlier
ST73z.1 test count above has been corrected to 85. No additional
games or timers are selected.

### ST74 · Warmup and measurement reliability

**Proposed next under F4-E4-T1.** The three warmup seeds leave
substantial compilation activity. Design a bounded fixed comparison
with a separate warmup block, a common measured window across builds
and an independent repeat. Specify the maximum work, matching
criteria and what difference would change a decision before running
it. Keep unstable runs visible. Do not pick a favorable cutoff after
seeing the differences. Preserve a cold-start result for real game
startup. Use the existing data to check the design first. Defer
nested rules timers and a new Commander pair until measurement
quality is sufficient for the intended comparison.

**ST74.1 selected for design and offline calibration only.**
Measure how much the median fixed turn still changed between
the early and late halves of ST73x and ST73z. Compare the scale
of variation with list construction using the same wall clock.
Specify a fixed schedule, stop rules and evidence for a possible
follow-up. No new measurements during design.

**ST74.1 complete for design.** [Offline window review](../assessments/F4-E4-T1/turn-intervals/warmup_review.py)
revalidated the two fixed schedules. Each early window has both
orders for seeds 0–5, each late window both orders for seeds 6–11.
The first observed turn is the fixed position in a new JVM after
data loading. It excludes process startup. Keep the previous
Commander launch and gameplay clocks separate.

| Experiment | First fixed turn range | Median wall change from early to late across four JVMs | Median list construction per enabled turn | Median absolute wait-only order difference |
| --- | ---: | ---: | ---: | ---: |
| ST73x | 721–925 ms | −31.62 to −11.86 ms | 6.24 ms | 16.76 ms |
| ST73z | 869–1,217 ms | −37.46 to −6.18 ms | 5.73 ms | 24.13 ms |

All eight JVMs had lower late wall medians. Only seven had lower
CPU medians. The seed sets differ across halves, so the change
cannot be assigned to JVM warmup alone. The single-turn order
variation is larger than the entire measured list construction
time. Avoid drawing a conclusion from one small paired difference.

**ST74.2 proposed for a bounded fixed reliability check.** Use the
ST73x classes without the extra CPU edge reads. Keep the two
compile outputs fixed across all launches. Record their identities,
JDK version, JVM arguments, classpath identity, CPU allowance and
memory limit. The following schedule is a design choice for this
development check. It makes no change to gameplay budgets.

* Each JVM runs four consecutive blocks. Each block contains
  seeds 0–11 in the same order with both positions per seed. The
  first two blocks are warmup. Always report the cold first turn
  and each warmup block. Use the last two blocks for measurement
  regardless of timing. Match the same seed, order and activation
  across measured blocks. Preserve A and B activation order from
  ST73x so half the seeds start enabled in each block.
* Launch toggleA, waitsA, waitsB, toggleB sequentially. Repeat in
  fresh homes as waitsB, toggleB, toggleA, waitsA. Limit the study
  to eight JVMs, 96 turns each, 768 fixed turns in total, with the
  existing 240 s timeout per JVM. No retries, replacement windows
  or new seeds. Preserve incomplete evidence if a JVM fails.
* Validate the full block, seed and order identity including
  monotonic game number. Compare every position with ST73x for
  observed actions, next random draw, priority ownership, wait
  coverage and enabled paths. Retain all mismatches. Check that
  all disabled turns omit enumeration. Any failed or incomplete
  validation prevents a cost conclusion.
* Report both measured blocks separately. For each JVM compare
  the median signed difference between identical positions in
  the two blocks. In each build order report the median enabled
  minus disabled wall cost, the matched wait-only order difference
  and their paired difference as in ST73x. Report CPU separately.
  Preserve individual values, signed medians and median absolute
  differences. A repeated seed remains one fixed position.
* Use 3 ms per fixed turn as a proposed coarse diagnostic tolerance,
  roughly half the previously observed enumeration time. Require
  absolute median block drift below 3 ms in each JVM, absolute
  median wait-only order effect below 3 ms in each measured block
  of each wait-only JVM, and absolute median adjusted wall cost
  below 3 ms in each measured block and build order in both runs.
  Also flag median absolute adjusted differences above the smaller
  observed gross list time (5.73 ms) as unresolved variability.
  Require all checks before recommending more fixed instrumentation.
  This screen cannot establish equivalence or resolve smaller effects.
  If unresolved, keep the result inconclusive and prioritize a
  lower-variance benchmark design over additional timers.

**Review.** All 91 offline tests passed. A controlled slowdown
in just one JVM remained visible with reversed input order, and
opposite order effects did not cancel in the absolute summary.
The prior reader assumes a single seed pass with a fixed game
number. ST74.2 requires block-aware validation before any run.
This plan sets a maximum and an interpretation for a proposed
experiment. No new game execution or policy change is selected.

**ST74.2 selected for the bounded fixed comparison.** Implement
and review block identification and matched controls first
(ST74.2a). Verify the run envelope and fixed behavior before
interpreting any clocks. Then execute the eight-JVM check once
(ST74.2b) and apply the ST74.1 criteria. Preserve failures.
No change to workload policy or complete games.

**ST74.2a complete.** [Fixed block protocol](../assessments/F4-E4-T1/turn-intervals/README.md#repeated-fixed-blocks).
The generated fixture is the only changed class in each ST73x
build. Each repeat has distinct homes. The reader requires both
launch orders and the same build identity across repetitions.
All 95 offline tests passed. A block swap with the same seed,
a missing position, changed build or observed outcome, one
drifting JVM and large opposite differences were all detected.
ST74.2b retains the design limits and stops on validation failure.

**ST74.2c selected during evidence review.** The offline check
requires consistent builds across repetitions but could accept
all four samples of one build from a different compilation.
Before interpreting ST74.2b, require the schedule and both class
manifest digests to agree with the saved launch record on raw
and compact input. Exercise a consistent replacement and a
misordered launch record. Preserve the ongoing run unchanged.

**ST74.2c complete.** The raw and compact readers now check
the recorded schedule and class manifest digests. All 96 offline
tests passed, including rejection of an otherwise consistent
replacement build and a reversed launch record. Both readers
accepted the original launch record and produced byte-identical
reports. This checks consistency with the supplied record. The
compact data alone cannot revalidate raw engine events.

### ST74.2b · Repeated fixed turns

**Complete. Timing inconclusive.** All eight TestNG JVMs finished in
the selected order without retries. All 768 fixed turns (384 warmup,
384 measured) matched the checked ST73x behavior, including action
order, next random draw, worker ownership and enabled enumeration
counts and paths. These are repeated observations of 12 seeds.
This fixture does not check individual ability identities or represent
independent Commander games. [Reproduce the comparison](../assessments/F4-E4-T1/turn-intervals/README.md#repeated-fixed-blocks)
on the retained evidence. The launch used JDK 21, a two-CPU quota,
an 8 GiB memory limit and 1 GiB maximum heap per sequential JVM.

Wall medians in ms per fixed turn. Cold is the first turn of W1.
W1 and W2 are warmup. M1 and M2 use the same positions as warmup.
Drift is the median of the 24 paired M2 minus M1 differences.
The last column uses the original controller thread CPU clock.

| Pass | JVM | Cold | W1 | W2 | M1 | M2 | Wall drift | CPU drift |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| first | toggleA | 798.46 | 106.35 | 55.45 | 54.49 | 44.29 | -6.37 | -6.10 |
| first | waitsA | 1005.39 | 166.12 | 92.09 | 48.04 | 46.99 | -2.39 | -6.26 |
| first | waitsB | 896.76 | 120.80 | 60.29 | 53.07 | 60.02 | 11.79 | 4.48 |
| first | toggleB | 889.44 | 109.53 | 66.42 | 60.74 | 40.47 | -20.43 | -8.50 |
| repeat | waitsB | 805.62 | 90.69 | 98.59 | 76.70 | 57.40 | -16.96 | -10.20 |
| repeat | toggleB | 823.83 | 91.70 | 73.51 | 79.15 | 59.13 | -12.97 | 15.69 |
| repeat | toggleA | 867.37 | 106.60 | 54.11 | 43.46 | 51.23 | 6.79 | -3.17 |
| repeat | waitsA | 1370.90 | 168.80 | 129.84 | 99.82 | 58.55 | -33.04 | -19.77 |

Each group pairs 12 seed differences in ms. Within is enumeration
recording enabled minus disabled. Order is the same subtraction in
the wait-only build. Subtract order from within for each seed before
taking the median. Absolute uses the absolute adjusted difference
per seed. CPU uses the same adjustment separately. The wall criteria
alone determine the result.

| Pass | Order and block | Within | Order | Adjusted | Absolute | Adjusted CPU |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| first | A M1 | -3.86 | -15.51 | 19.18 | 28.94 | 3.96 |
| first | A M2 | 7.25 | -1.87 | 9.13 | 15.40 | 5.25 |
| first | B M1 | -2.17 | 6.27 | -8.93 | 15.14 | 1.08 |
| first | B M2 | 2.08 | -16.94 | 8.10 | 20.47 | 2.18 |
| repeat | A M1 | -2.99 | -5.79 | 13.81 | 28.91 | -2.98 |
| repeat | A M2 | 5.10 | -0.59 | 9.72 | 19.67 | 3.39 |
| repeat | B M1 | -5.93 | 3.70 | 7.67 | 25.54 | -1.94 |
| repeat | B M2 | 2.73 | -3.39 | 1.25 | 14.62 | 0.11 |

**Review.** Seven of eight JVMs missed the 3 ms drift criterion.
Six of eight order medians and seven of eight adjusted medians
missed the 3 ms criterion. All eight median absolute adjusted
differences exceeded 5.73 ms, ranging from 14.62 to 28.94 ms.
Even the 1.25 ms adjusted median in repeat B M2 came with a
14.62 ms median absolute difference. No launch or position was
discarded. An independent calculation using game number and
activation parity reproduced the drift and adjusted medians on
both clocks. The 96 offline tests passed. The Commander runner
suite had 160 passes and two environment-dependent skips.

Matching the seed windows removed a confound from ST74.1.
Timing still moves in both directions even in the wait-only
build. This experiment cannot distinguish the cost of recording
enumeration from that variation. It also cannot establish how
much faster a game would be if enumeration itself were cheaper.
Keep ST73y deferred and preserve engine behavior and time limits.

### ST74.3 · Lower-variance measurement design

**Proposed next under F4-E4-T1, ahead of nested timers.** Use
existing data first. Compare batching matched turns against
isolating a single priority decision. Check the noise of an
unchanged control, the sensitivity to a known added cost and
whether the comparison survives both activation orders. Preserve
position and worker checks. Distinguish controller CPU, worker
waits and elapsed time. Treat a repeated seed as one workload.
Define the smallest effect that matters, independent validation,
a finite run limit and rejection rules before selecting a new
measurement. If the existing data cannot support the design,
record that limit. Further instrumentation and new Commander
runs remain deferred.

**ST74.3 complete for offline design.** [Batch control](../assessments/F4-E4-T1/turn-intervals/batch_control.py)
averages the 12 within-seed order differences per measured wait-only
block, matching the nominal recording order. The code then adds
3 ms to each nominally enabled turn. This checks resolution against
an unchanged build. The added delay is arithmetic and cannot model
a change in scheduling. Each pass retains A2, A3, B2, B3 in order.

| Pass | Wall control means (ms) | Controller CPU control means (ms) |
| --- | --- | --- |
| First | −16.99, −2.49, 6.98, −8.00 | −2.92, −1.36, 0.80, −3.57 |
| Repeat | −12.83, −17.49, −12.62, −4.16 | −2.54, −2.40, −2.67, 0.23 |

Zero of eight wall batches and three CPU batches met the
[predeclared screen](Adaptive-Search-Budgeting.md#st5e--commander-budget-qualification).
The 97 offline tests include a balanced order effect and an isolated
stall in both orders. The compact rows lack individual priority calls.
Whole-turn batches cannot support a 3 ms savings claim here.

**ST74.4 proposed, before nested timer work.** Isolate a reproducible
priority call with the same legal options, ordering, worker ownership
and next random draw. Before timing a change, compare identical
implementations in both orders, at most two calibration and two fresh
validation JVMs, 24 matched pairs per JVM after 24 warmup pairs.
Use the same 3 ms effect and 1.5 ms tolerances on each per-call mean.
Stop on behavioral mismatch, missing worker completion or failed
control. This design does not authorize launches. The budget trial
can measure scored comparisons without inferring small speed changes.
