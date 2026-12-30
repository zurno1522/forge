# Four-player Commander development runner

**Returning with a working WSL2 setup?** The [local run guide](Windows-Local-Runs.md) covers a two-game Doctor challenge, finishing all four seats, a separate normal-use repeat and packaging results for upload.

**Starting from Windows 11?** Follow the [first-run walkthrough](Windows-First-Run.md) to install Ubuntu, build Forge, play the Doctor Who matchup and open the results in Windows.

Use Python 3.11+ on Linux with procfs, a built Forge desktop classpath and its
normal assets/working directory. Use an isolated development output directory.
The single-game child and live supervisor are qualified for development. The
campaign gate includes outer ownership across supervisor loss, full build and
host qualification and frozen evaluation splits. Balanced-pod claims also require power review.

1. Run the dedicated JVM class `forge.view.CommanderBenchmarkChild` with
   `--inspect inspection.json deckA.dck deckB.dck deckC.dck deckD.dck`. Supply
   absolute paths and a fresh output. This resolves the native deck snapshots
   and Default properties. Inspect formatChecks for the native deck-conformance problem and format-rejected cards at each seat. Use the focal list first.
2. Prepare a config JSON with the fields below. Pin files for the exact local
   runtime. The runner checks the supplied list of files before launch and
   before accepting a normal result. Completeness of that inventory is a
   separate qualification. Use JVM flags in javaCommand and supply the classpath separately. Package build output directories as JARs before freezing the config (for example, `jar --create --file desktop.jar -C forge-gui-desktop/target/classes .`).
3. Prepare a [V1 plan](../../docs/Development/learning/Commander-Corpus-and-Rotation.md#preflight-command)
   using the config digest, inspection deck digests in seat order, partition
   development and the predeclared block/arm order. The schedule command prints
   the slots in intended launch order. Run each slot in order to compare arms.
   Separate runs of a single slot are development diagnostics only.
4. The same run root serializes launches across plans and preserves each
   attempt. After a disrupted supervisor the active marker retains the affected
   slot. Recovery requires establishing termination of its entire process tree.
   Replays need separate identities. The report shows missing slots at any
   point and works independently of full event or decision tracing.

| Config field | Value |
| --- | --- |
| version | COMMANDER_DEV_EXECUTION_V2 for inspected printings. V1 supports earlier development runs. |
| javaCommand | Array beginning with the direct Java executable, followed by its JVM options |
| classPath | Ordered array of absolute JAR path/sha256 entries, including dependencies. The parent copies and verifies them before launch. |
| workingDirectory | Absolute Forge directory from which assets resolve |
| wallSeconds, gameSeconds, cleanupSeconds | Positive finite wall, released-game and administrative cleanup limits |
| propertiesDigest | SHA-256 of the canonical inspected properties object, common to all seats |
| deckFiles | Object keyed by canonical inspected deck digest, each value containing an absolute path, raw file sha256 and (in V2) printingsDigest for the inspected resolvedPrintings object |
| buildFiles | Nonempty array of absolute path/sha256 entries. Omit kind for a file or use DIRECTORY_TREE_V1 for a resource directory. |

The first-run helper uses Forge's inspected collector numbers to write a copy
of each deck in the work directory. V2 checks the registered cards and their
printings against the scheduled deck at each seat before starting the game.
A mismatch produces INVALID_EVIDENCE. Use a new directory after rebuilding.
The new configuration has a separate identity because resolving artwork can
consume random numbers during deck loading.

New first-run configs also bind the shipped card scripts, tokens, editions,
set lookups, block data, formats, AI and list files. Use
`runtime_inputs.tree_hash(path)` for a directory. Preparation checks the
same trees on both sides of inspection. An edit before launch refuses the
slot. An edit detected after play invalidates an otherwise normal result.
Keep the checkout unchanged throughout. Older file-only configs retain their
original checks. Prepare a fresh directory to include the new checks.

For canonical JSON digests use `schedule.digest(value)` (UTF-8, sorted keys,
compact separators, literal Unicode). Use `run_slot.file_hash(path)` for raw
files. Each attempt retains the assignment, command, native log, child JSONL,
process evidence and parent disposition. A nonzero runner exit retains its
observed failure. Exit 2 also covers invalid input or a refused launch.

```bash
python3 tools/commander-benchmark/schedule.py plan.json
python3 tools/commander-benchmark/run_slot.py plan.json config.json 0/0/control runs
python3 tools/commander-benchmark/run_slot.py plan.json config.json 0/0/candidate runs
python3 tools/commander-benchmark/report.py plan.json runs --alpha 0.05
python3 tools/commander-benchmark/resource_report.py plan.json runs
python3 tools/commander-benchmark/rotation_report.py plan.json runs inspection.json
python3 -B -m unittest discover -s tools/commander-benchmark
```

The confidence level above is an example. The [outcome analysis](../../docs/Development/learning/Commander-Outcome-Analysis.md)
specifies the independent-block assumption and the decisions required before a
strength claim.

The rotation report matches the four inspected decklists by digest, then
uses the schedule to translate each starter and winner into a deck. Labels
A through D follow the plan's deck order, with A as the focal list. Check
`arms.control.games` and `arms.candidate.games` for individual results.
A known starter can survive a timeout. A missing winner must be interpreted
alongside the status and outcome.

The resource report reads the parent attempt directory. It preserves missing
assignments, groups observed process costs by arm and visible host settings,
and separates normal completion times from the elapsed cost of all attempts.
See [resource accounting](../../docs/Development/learning/Commander-Runner-Qualification.md#development-cost-report)
for units and limits.

## Windows host sizing

Run [Get-ForgeHardwareReport.ps1](Get-ForgeHardwareReport.ps1) in Windows
PowerShell 5.1 or PowerShell 7 on Windows. It prints shareable JSON with OS,
CPU topology, memory and the Java version available on PATH. Save the output
with `Set-Content -Encoding UTF8 forge-hardware.json` in a pipeline.
The [single-game benchmark reference](../../docs/Development/learning/Commander-Runner-Qualification.md#resource-calibration)
uses three visible logical CPUs, a two-CPU sustained quota and an 8 GiB
environment memory limit. Windows reports host hardware. Check WSL2 and
container limits inside Linux when comparing timed runs.

## Check service recovery on this host

In the Linux checkout run the following as your ordinary user. This uses
a temporary test game and a dedicated service. It deliberately kills its
own test supervisor. It does not touch a Forge run or change OS settings.

```bash
python3 -B tools/commander-benchmark/qualify_service.py > ~/forge-service-check.json
cat ~/forge-service-check.json
```

The JSON includes the tested source hashes and host versions. Diagnostics go
to the terminal. A general test suite can succeed with the live test skipped.
This command reports that case separately.

| Status | Exit | Meaning |
| --- | ---: | --- |
| PASSED | 0 | The live service test verified cleanup, recovery and continuation under the same plan. |
| BLOCKED | 2 | A prerequisite was unavailable. Review the reason before attempting service-bound jobs. |
| FAILED | 1 | The check encountered a failure. Keep the terminal diagnostics for investigation. |

A pass applies to the tested Linux host and source versions. Serial development
campaigns still use their own supervisor. See the [WSL walkthrough](Windows-First-Run.md#optional-check-for-supervisor-crash-recovery).

## Recovering an interrupted Linux service

A development host with a functioning systemd user manager and a unified cgroup
v2 mount can run a slot as the main process of a dedicated service. From the
checkout, with the walkthrough files prepared, run the following in Bash.

```bash
unit="forge-benchmark-$(cat /proc/sys/kernel/random/uuid).service"
runner="$(pwd)/tools/commander-benchmark/run_slot.py"
slot=( "$HOME/forge-first-run/plan.json" "$HOME/forge-first-run/config.json" 0/0/candidate "$HOME/forge-first-run/runs" )
systemd-run --user --wait --pipe --service-type=exec --unit="$unit" --property=KillMode=control-group -- python3 "$runner" "${slot[@]}" --service-unit "$unit"
```

After an interrupted run, use the original slot arguments from the same user,
boot and namespace view. If the service still owns processes, let systemd
finish stopping that specific unit before retrying recovery.

```bash
python3 "$runner" "${slot[@]}" --recover
```

Recovery verifies the recorded cgroup and checks a published game against
its frozen assignment, release, process and child evidence before reopening
admission. Keep the original run directory and files in place. An
interrupted attempt without a receipt gets SUPERVISOR_FAILURE and an unknown
game outcome (exit 1). A refusal exits 2 and leaves the run quarantined.
Ordinary slots and older markers lack service identity and remain quarantined
after supervisor loss. This path needs the live service test on the intended
deployment host before use for an unattended campaign.

## Seed history before a fresh comparison

For new assignments, include the [retained development seeds](../../docs/Development/assessments/F4-E2-T1/development-seeds.json)
and any additional local exposures in the plan's excludedSeeds. Check the plan
with repeated `--prior-inventory`, `--prior-plan`, `--prior-trace` and
`--prior-manifest` options as appropriate. A decision export manifest can
supply the original run seeds when the raw trace is unavailable. Both
`.jsonl.gz` traces and `.json.gz` manifests are accepted. The Windows walkthrough deliberately replays a development
seed, so this fresh-sample check would reject that example.

```bash
python3 tools/commander-benchmark/schedule.py plan.json \
  --prior-inventory docs/Development/assessments/F4-E2-T1/development-seeds.json
```

## Check a proposed Doctor challenge split

Run this offline check on **both** proposals before approving any assignments.
Use the [reviewed lineup and partition rules](../../docs/Development/learning/Commander-Corpus-and-Rotation.md#doctor-challenge-lineup-and-partition-contract).
Each file must be a COMMANDER_PLAN_V1 H/M plan, with the same ordered decks
and digest of the same prepared V2 config. Give each plan the same prior
reservations plus every block seed of the other plan in `excludedSeeds`.

```bash
python3 -B tools/commander-benchmark/split_review.py calibration.json evaluation.json config.json
```

The command always checks the repository development inventory. Supply later
history with the same repeatable options as schedule.py. A prior plan reserves
both its own blocks and its existing exclusions. A previous exposure cannot
be covered by listing it only in the opposite partition. The check compares
effective Java seeds even if two signed longs have different upper bits.

Keep the resulting review alongside both exact plans. It identifies each
schedule by digest and reports independent blocks and assigned game counts.
It checks declared identities in config.json without opening the runtime files.
Sampling provenance, completeness of private history, actual file verification,
study approval and execution remain separate. The runner still accepts only
development plans.

## Comparing intervals on a fixed schedule

```bash
python3 tools/commander-benchmark/paired_report.py plan.json runs --alpha .05
python3 tools/commander-benchmark/study_intervals.py > synthetic.json
```

The first command also accepts a V1 dispositions file in place of runs.
It retains the V1 baseline, counts complete seed blocks and reports a
development-only mixture interval with all assigned blocks. Array order
follows plan order. The second command simulates known effects without
starting Forge. See the [method and limitations](../../docs/Development/learning/Commander-Outcome-Analysis.md#paired-block-interval-review).
Neither command selects a winner or authorizes stopping an evaluation early.

Run the separate [low-win sensitivity study](../../docs/Development/learning/Commander-Outcome-Analysis.md#low-win-sensitivity)
with the same interval implementations and its own fixed simulation grid.

```bash
python3 -B tools/commander-benchmark/study_low_wins.py > low-win-sensitivity.json
```

Each row reports counts out of trialsPerRow. Mean widths are proportions.
Only the synthetic outcomes are sampled. Worker hours use the ST68
observed cost per block.

## Pause and resume a development schedule

After preparing the plan and config, run this command from the repository
root in Linux or Ubuntu under WSL. Set `work` to your prepared directory.
Use a new location for `campaign-runs` even if you already ran a single
diagnostic slot. The example admits at most two games per session.

```bash
work="$HOME/forge-first-run"
python3 -B tools/commander-benchmark/campaign.py \
  "$work/plan.json" "$work/config.json" "$work/campaign-runs" \
  --alpha 0.05 --max-games 2
```

Repeat the command to continue. To limit the admission window use
`--minutes 60` instead of or alongside `--max-games 2`. With neither
option, the controller attempts the remaining schedule. Press Ctrl+C once
and leave the terminal open until the current game ends. The window can
overrun by the last game's runtime and cleanup.

Each output line is JSON. The final line includes the next slot, remaining
count and V1 report over the whole schedule. `SCHEDULE_EXHAUSTED` counts
attempts, including unknown outcomes. Check each arm's `verifiedGames`.
Timeouts and worker abandonment consume a slot. Child failure or invalid
evidence stops the session with exit 1 for inspection. Repeating the
command after inspection continues with the next untouched slot. Exit 2
means the controller could not safely proceed.

Keep the same paths, build, runner, rules, plan, config, and alpha across
sessions. Keep the entire campaign directory, including the separate
`receipts/` checksums. A missing game or changed receipt blocks restart.
Never edit or delete campaign files to resume. An unresolved
`active` marker blocks launch, even if a receipt exists. Ordinary local campaigns cannot recover a killed supervisor or an interrupted
machine. See the [campaign lifecycle](../../docs/Development/learning/Commander-Campaign-Lifecycle.md).

## Managed development sessions

First run the [combined service check](Windows-First-Run.md#check-managed-campaign-restart)
on the target host. Use a freshly prepared plan after updating the runner.
The following Bash example uses a separate campaign directory. Execute the
entire block for each session so the service has a fresh name.

```bash
work="$HOME/forge-first-run"
unit="forge-benchmark-$(cat /proc/sys/kernel/random/uuid).service"
systemd-run --user --wait --pipe --service-type=exec --unit="$unit" \
  --property=KillMode=control-group -- python3 -B "$PWD/tools/commander-benchmark/campaign.py" \
  "$work/plan.json" "$work/config.json" "$work/managed-runs" \
  --alpha 0.05 --max-games 2 --service-unit "$unit"
```

For a clean pause, send SIGINT to just the controller from another terminal
using `systemctl --user kill --kill-who=main --signal=INT UNIT` with the
actual unit name. Stopping the entire service can interrupt gameplay.
When resuming after a crash, the controller checks the old scope before
admitting a new game. A `recovered` line identifies the preserved receipt
or supervisor failure. An unresolved marker blocks admission. Keep the
original files and host session intact. Reboot recovery is unsupported.

## Review personal turns in existing traces

For one or more full, single-game four-player Commander traces, run

```bash
python3 -B tools/commander-benchmark/turn_report.py game.jsonl other-game.jsonl.gz > turns.json
```

The [personal turn review](../../docs/Development/learning/Commander-Corpus-and-Rotation.md#personal-turns-at-elimination)
explains the counts. This reads the simulator's full event log, including
shuffles before game start. Decision-only streams and benchmark child receipts
lack turn and elimination events. Input order is preserved, and SHA-256
identifies the uncompressed trace. An interrupted game needs a complete
execution and run footer to establish its status.

## Review heuristic pod rotations

For a development H/H plan and full `sim` traces from its control rotations,
run the following from the checkout root.

```bash
python3 -B tools/commander-benchmark/control_review.py development.json traces/*.jsonl > controls.json
```

Supply one single-game trace per observed rotation. File order is arbitrary.
The report matches the exact seed and the ordered four list digests and
requires Default heuristic pilots. It reports `MISSING_TRACE` for unused
rotations, preserves timeout and exception statuses, and refuses duplicate
matches, foreign lists, mixed reported revisions or incomplete streams.
The header cannot certify the build, resolved artwork, invocation limits,
or which H/H arm supplied a file. Preserve the launch records separately.
Use the parent receipts for policy comparisons.

The first observed turn identifies the starter. Each opening array entry
counts land plays on one of the player's first three turns begun. Two lands
in one turn remain distinct from a land on each of two turns. Spell counts
exclude copies and abilities. A commander name match can include another
card with the same name. For each destruction with a named cause the
report records the next spell cast by the affected permanent's controller.
A null value means none was observed before the trace ended. The report
does not measure all removal, the controller's intent or the value of a play.

For each loss, `combatDamageThisTurn` lists positive combat hits on the
recipient during the same global turn, up to the loss. A double strike can
produce two entries. `recipientTurnsBegunSinceEntry` counts personal turns
begun after the source card ID most recently entered the battlefield and
before the hit. Leaving clears that history. A missing entry gives null.
Zero means no intervening turn began for that player. They could still have
had priority or known about the threat earlier. The list can be empty for
a noncombat loss. The presence of a hit alone cannot establish lethal damage.

### Compare starting hands across two control lineups

Use two development H/H plan files with the same blocks and one deck
substitution. For the [six-block screen](../../docs/Development/assessments/F4-E2-T1/clash-screen-plans.json)
the two inputs are the objects under plans.atarka and plans.isshin.

```bash
python3 -B tools/commander-benchmark/opening_review.py left.json right.json traces/*.jsonl
```

Supply full single-game control traces in any order. As with control_review.py,
retain launch evidence to verify the arm and common settings. The comparison
matches the exact game seed and ordered deck hashes. For the three unchanged
seats it compares the first seven cards by name in deal order, then compares
the final kept hands by name and quantity regardless of order. It assumes the
standard Commander London mulligan with one free redraw. All four players
must receive seven cards before any redraw. The reader tracks each return
to the same library, requires a full hand return before a redraw shuffle,
and reconciles the final cards and hand size after bottoming. It ignores
setup shuffles before GAME_STARTED and stops tracking each hand at
STARTING_HAND_FINALIZED. Missing observations yield null. The result has
no card names. Use it for diagnostics only. Never filter the paired results
based on hand agreement.

If a wall timeout left a partial trace, keep that attempt in the process
failure accounting. Add `--opening-only` to examine only the events through
the first TURN_BEGAN on **every** supplied trace. This separate
COMMANDER_OPENING_PREFIX_V1 report requires a complete opening and valid
first turn. Its SHA-256 covers the uncompressed header and events through
that turn marker, inclusive. OPENING_ONLY gives no information about
completion or the winner. Missing inputs stay missing. The default command
still requires complete execution and run footers.

### Compare observed activity

Add `--activity` to the control review command for `COMMANDER_CONTROL_ACTIVITY_V1`.
The default output stays unchanged. In each registered seat's `activity`:

- `castsByZone` counts uncopied spell additions by the reported cast origin.
  Missing origins go in `UNKNOWN`. The counts sum to `spellsCast`. A land
  play and an ability activation are separate from a spell cast.
- `landsByZone` counts only confirmed land plays. For each play, use the
  latest observed battlefield entry for the same card ID that turn if
  the destination player matches the actor. Consume it once. A subsequent
  move clears the entry. A missing match or origin goes in `UNKNOWN`.
  Putting a land onto the battlefield without a play adds nothing.
  This is a trace correlation. Replacement effects can obscure the origin.
- `byCommanderName` counts declared attackers and uncopied activated and
  triggered abilities added to the stack. Each partner has a separate entry.
  The attacking or activating player determines the seat. An attack with
  double strike counts once. An additional attack declaration can count again.

A name match can include a different card with that name or an ability granted
by another effect. Abilities that bypass the stack are outside these counts.
An exile cast alone cannot identify which effect allowed it. Review actual
resolution and alternatives before diagnosing the pilot. Counts on interrupted
games describe only the observed part. A trace ending before game registration
has null activity. Missing traces have no seat observations.

## Check paired completion and deadlines

Run this offline against a development plan and the root containing its
frozen config and parent receipts.

```bash
python3 -B tools/commander-benchmark/deadline_report.py plan.json runs
```

In `completion`, `both` counts rotations with two verified normal results.
`controlOnly`, `candidateOnly` and `neither` preserve every other pair,
including games still awaiting a receipt. The report groups by block and
rotation regardless of which arm ran first. Use the arm statuses to
distinguish a missing receipt from a failed game.

For each released child, `releaseSeconds` measures time from launch to the
supervisor's release decision. `gameWindowSeconds` is the smaller of the
game limit and the remaining process time at release. With a 120-second
wall limit and a 90-second game limit, 40 seconds of startup leaves at
most 80 seconds. This window includes shutdown. A shorter window does
not imply a timeout. Without release evidence both fields are null.

`timeoutsByDeadline` counts primary TIMEOUT results by the clock that
expired and whether release had occurred. A worker abandonment retains
its own status even when a clock also expired. The pair row preserves
that secondary observation in `deadlineObserved`. Use resource_report.py
for measured duration distributions and host settings. A full CLI game
log alone cannot supply this supervisor evidence.

## Follow a development game turn by turn

For a **new** development run, add `-Dforge.benchmark.progress=true` as an
element of `javaCommand` after the Java executable **before** computing
the execution config digest. Use a clean build, a fresh plan and a new
run directory. The default is off. This adds no full trace requirement.

The child flushes `progress.jsonl` beside `child.jsonl` at each turn start.
While a game runs, follow that file with `tail -f`. After the supervisor
publishes its receipt, run this command from the repository root with the
original run directory in place.

```sh
python3 -B tools/commander-benchmark/progress_report.py plan.json runs
```

Each `TURN_BEGAN` row reports the active seat and elapsed nanoseconds
since native match start. Per-seat counters cover priority selections
(including passes) and picker activity up to that instant. The next row
includes elapsed time spent producing earlier rows in `priorWriteNanos`.
Extra turns can repeat seats. A killed process may lose the current turn
and its last write. The reader reports incomplete tail bytes separately.
Missing files give null progress. A malformed complete row stops review.

Only a `MATCH_END` agreeing with the verified normal child's search totals
and native elapsed time sets `finalSearchVerified`. Priority counts have
no independent terminal check. The parent does not sign or score this
file. Its SHA-256 identifies the bytes read at review time. Recording
errors go to the child log. Use the deadline and outcome reports for
game dispositions even if progress is unavailable.

### Measure the second candidate

Use `-Dforge.benchmark.searchTiming=true` in a new development config to
enable timed progress. This implies turn recording and selects
`COMMANDER_PROGRESS_V2`. The same `progress_report.py` command accepts
the original V1 stream and the timed stream. A run cannot mix versions.

Each seat's `pickerCalls` contains only returns since the previous
snapshot. The reader checks each interval against cumulative returns,
reasons, rollout attempts and decisions. It assigns calls to the turn
that just ran, with turn 0 covering activity before turn 1. It preserves
order within a seat. A kill can lose everything since the last flush.
The counts and times exclude decisions made by simulated opponents in
copied games. Time spent simulating those decisions is part of the
original picker's elapsed time.

Inspect `progress.pickerTiming.calls` for individual observations.
`durations` gives summary statistics in nanoseconds across calls with a
reading for that field. Divide by 1,000,000 for milliseconds.

| Field | Meaning |
| --- | --- |
| `requestedNanos`, `budgetNanos` | Controller allowance on entry and effective soft budget after the AI session cap. Exhausted budgets report zero. |
| `limitNanos` | Hard allowance for comparing a second candidate. Normally twice the soft budget, subject to V7 turn clipping below. |
| `buildNanos` | Picker entry through candidate construction. Excludes earlier AI heuristics. |
| `firstNanos`, `firstStatus` | Time for revalidation, targeting and any first rollout. Only `SCORED` produced a value. `ROLLOUT_LIMIT` means the playout hit its own deadline. |
| `checkNanos` | Elapsed time since picker entry at the second-candidate check. Includes preparation and the first attempt. |
| `projectedNanos` | Check time plus the first attempt's duration as an estimate of the second. |
| `remainingNanos`, `marginNanos` | Hard allowance minus check time and minus projected time, respectively. Negative margin means the projection exceeded the allowance. |
| `gate`, `reason` | Admission decision for candidate two and the final picker result. Admission does not guarantee a score. |

Null fields indicate checkpoints that were never observed. The time
projection is an estimate, including when the first rollout was cut
short. It cannot establish the budget required to score two valid plays.
The writer keeps scalar observations in memory until the next turn or
match end. No card names, targets or game copies are retained.

### Profile the first rollout by stage

Add `-Dforge.benchmark.rolloutStages=true` to the JVM options **before**
freezing a fresh development plan. This implies search timing and turn
recording. Run the same `progress_report.py` command. The V3 progress
stream uses the same separate file and leaves the outcome protocol alone.

Each original controller records the first attempt of each picker call.
Only that attempt contributes to `stages`, even when more candidates or
rounds run. A null `stages` means the first attempt never started.
`stages.nanos` partitions `firstNanos` into exclusive elapsed times.
Stages can recur. Zero can indicate a stage the attempt never reached.

| Stage | What is measured |
| --- | --- |
| `REVALIDATE`, `TARGET` | Recheck the proposed play and apply any target variant. |
| `SETUP`, `CLEANUP` | Seed the playout, restore the random stream and handle local failures. |
| `COPY` | Create the rollout simulator and obtain the copied game and player. |
| `SHUFFLE` | Randomize hidden information in the copied game. |
| `APPLY` | Apply the first candidate, including any resolution performed by that operation. A pass skips this stage. |
| `FOLLOW_UP` | Simulate subsequent choices, stack resolution, phase advances and combat. |
| `SCORE` | Evaluate the position and apply scoring adjustments. |

`startOffsetNanos` measures picker entry to attempt start. The last
rollout deadline check records its site (`PLAY_OUT` or `RESPONSE`),
elapsed time from attempt start, and lateness. A first check has no
`previousGapNanos`. From the second check onward it gives the elapsed
time since the preceding check. Zero checks means the playout never
tested its deadline. The recorded times use the existing deadline checks.
A propagated AI session timeout instead records `AI_DEADLINE` and the
interrupted stage. A process kill can still lose an entire turn.

`progress.pickerTiming.stagesByStatus` groups stage sums by first
attempt status. Compare scored and interrupted attempts separately.
A cutoff identifies the point where Forge noticed the deadline. The
work that consumed the time may have started in an earlier stage.
The parent receipt remains the authority on whether the game finished.

### Compare searches before and from a turn

Run this offline against the existing progress files. Choose the first
global turn of the later window, counting turns by all players.

```bash
python3 -B tools/commander-benchmark/search_windows.py plan.json runs --from-turn 25
```

The report uses the same validation as `progress_report.py`. For each
scheduled slot, read the parent `status` alongside the timing `coverage`.
The example counts turns 0 through 24 in `before` and includes turn 25
in `fromTurn`. Each window has totals and a breakdown by decision mode.

| Coverage | Interpretation |
| --- | --- |
| `COMPLETE` | Final search counts verified and the game reached the boundary. A zero return count means no picker returned in that window. |
| `ENDED_BEFORE_TURN` | Final counts verified, but the game ended earlier. The later window is null. |
| `PARTIAL` | Only observed returns count. A missing tail may include more searches. The later window stays null until a snapshot covers returns during the boundary turn. |
| `NO_TIMING` | No usable per-call observations, including older V1 streams. |
| `HEURISTIC` | The focal seat was scheduled without Monte Carlo. |

For the fraction of searches decided by rollouts, divide
`decidedByRollouts` by `returned` only when returns exist. Count time
rejections with `gates.TIME`. The subset `timeStopsPastLimit` had passed
the hard limit before the second candidate check. A first attempt
hitting `ROLLOUT_LIMIT` can also be a time rejection. Do not add those
counts. `firstNanos`, `copyNanos` and `followUpNanos` sum first attempts
only. Copy and follow-up costs are null without V3 stages.

## Review search activity and printed failures

From Linux or WSL, run the offline check against a development plan and its existing runs.

```bash
python3 -B tools/commander-benchmark/search_report.py plan.json runs
```

The report checks the frozen config, child hash, registration, policies,
activity and outcome against the normal parent receipts. Keep the original
`child.jsonl` files available. Missing or altered evidence for a completed
game fails review. Every scheduled slot appears. A null `searchSeats`
means no verified completion. An empty list means no search policy was
assigned. A search seat with zero calls is still represented.

Read `started`, `returned`, `rollouts` and `decidedByRollouts` separately.
The reasons count returned decisions. A rejected candidate can yield
`heuristic-unsimulatable` without an exception. A failed alternative can
also leave a successful decision. The picker prints at most five failure
messages per JVM, across both individual rollouts and whole decisions.
`unverifiedFailureLines` counts matching messages in the optional local
`child.log`. Missing logs yield null. The parent does not authenticate
these logs. Keep them separate from scoring and exact exception counts.

### Check AI evaluation timeouts

For the V2 report, add the optional flag.

```bash
python3 -B tools/commander-benchmark/search_report.py plan.json runs --evaluation-timeouts
```

Each exact `AI eval thread at timeout:` marker in a local child log
contributes one sample. `frames` counts up to 30 consecutive complete
Java frames. `firstAbilityHandler` identifies the first class in
`forge.ai.ability` in that sample, or stays null. It cannot identify
the card, player or cause of the slowdown. A truncated stack can have
zero frames. An empty list means no marker appeared. Null means no log
evidence was available for a published attempt.

`evaluationTimeoutMarkers` counts messages. A game with two messages
contributes only once to `gamesWithEvaluationTimeoutsByStatus`. A worker
can time out during normal play. For the actual game or process deadline,
consult the [paired report](#check-paired-completion-and-deadlines).

To distinguish logged waits during a rollout from main-loop waits,
request the V3 report. It includes the V2 worker information.

```bash
python3 -B tools/commander-benchmark/search_report.py plan.json runs --evaluation-callers
```

Each marker adds a `caller` label. `ROLLOUT` means playOut or playOutResponding
called the innermost priority decision directly or through the known
RolloutGuard chooser frames. `MAIN_LOOP` means PhaseHandler.mainLoopStep
did. Both may occur on one stack. The reader uses only the waiting thread’s
TimeoutException immediately before a worker marker, requiring contiguous
frames through CommanderBenchmarkChild.main. Missing, interrupted, unfamiliar
and overlong traces (more than 128 frames) yield `UNKNOWN`. Missing logs
still yield null. Each arm sums labels in `evaluationTimeoutMarkersByCaller`.
These unverified messages identify neither the player nor the reason for
a slow evaluation. The parent receipt remains authoritative for outcomes.

### Measure predicted combat in spell evaluations

For a separate development replay, add
`-Dforge.benchmark.combatTiming=true` to the dedicated child's JVM
options before freezing the execution config. Use a separate run root.
Read one child log at a time with

```bash
python3 -B tools/commander-benchmark/combat_timing.py path/to/child.log
```

A `COMBAT_WORKER_V1` line gives the game type (MAIN or simulation COPY),
turn in that game, coordinator wait result, worker result, worker body
nanoseconds, outer prediction calls, no-attacker returns, exceptional
exits and total prediction nanoseconds. Recursive predictions count
once within the outer interval. The worker result may be EXPIRED even
if the caller received an answer. The log is emitted by the coordinator
after observing completion. It excludes unobserved workers, predictions
outside this spell-list evaluation and any tail lost on process exit.
An empty report provides no timing evidence. A copied turn need not
equal the enclosing game's turn.

Ordinary and slow groups require both statuses to be RETURNED. Slow
means a worker duration of at least 100 ms. Interrupted groups include
both wait failures and abnormal worker exits. Per-worker prediction
distributions cover workers that called prediction, including calls
that found no attackers. The longest total is for one worker across
all its outer calls. Divide predictionNanos by workerNanos to estimate
the share of measured worker time. Do not add these timings to match
duration. Logging and measurement can affect decisions under a clock.
The log is diagnostic and never determines game status.

### Compare first attempts on search time stops

For a plan with rollout stages enabled, run

```bash
python3 -B tools/commander-benchmark/search_costs.py plan.json runs --from-turn 25
```

This uses the same validated progress as search_windows.py. The
`verified` and `partial` groups stay separate by arm. Games without
stage telemetry appear in `withoutStageTiming`. A game with telemetry
and no picker returns still contributes to the group game count.

- `elapsed` means the second-candidate check was already past its limit.
- `projected` means the check was at or before the limit, but the
  estimated finish of the next attempt would exceed it.
- `informed` counts returns decided by rollouts. All remaining returns
  go to `other`, including calls without a first attempt.

Each category reports the number of games contributing a return,
return count, first-attempt cost distribution and stage totals. The
observed count excludes calls without a first attempt. Window/mode
rows overlap on games. `byGame` ranks all observed games by time spent
on first attempts that led to time stops. `atCommonLimit` restricts
the comparison to the most frequent non-null limit in that group.
Check that limits match before comparing groups. No timing is imputed
for hypothetical second attempts.

### Inspect the evidence behind a picker recommendation

In a separate development configuration, add
`-Dforge.benchmark.searchEvidence=true` to javaCommand before freezing
the plan. This selects COMMANDER_PROGRESS_V4 and includes the V3 stage
timings. Use a new run root and the existing reader.

```bash
python3 -B tools/commander-benchmark/progress_report.py plan.json runs > progress.json
```

Under each game's progress.pickerTiming, comparisons groups the calls
by evidence and mode. Each call carries its original reason, decided
flag, derived comparison and pairedRounds. The evidence object contains
the number of constructed candidates, playCap per simulated follow-up
loop, selected index for rollout decisions, pruned indices at selection
and up to 256 completed attempts in round order. Each attempt records
a zero-based candidate index and round, duration in nanoseconds and
whether a score was produced. Index zero is the picker baseline. Indices
reset per call. No actions or raw evaluations are exposed.

- PAIRED counts rounds shared with the baseline, or the most sampled
  surviving challenger when the baseline was selected. A line that
  later failed or was pruned is excluded from this conservative count.
- PRUNED_PAIR applies when the selected line survived and the relevant
  competitor was eliminated after scoring. pairedRounds counts shared
  scored rounds before elimination. It does not identify the leader
  responsible for pruning in a race with more than two lines.
- NO_LIVE_PAIR and UNSCORED_SELECTION flag insufficient comparison
  evidence even if decided is true. A pruned line can have had scores.
- IMMEDIATE_WIN denotes a shortcut in a simulation. FALLBACK and
  NO_COMPARISON preserve the original reason. INTERRUPTED can retain
  finished attempts even when the native picker reset its result counts.
  TRUNCATED marks the capture bound. Neither establishes a preference.

Older versions have no comparisons field. Check finalSearchVerified
before aggregating and keep partial observations separate. A verified
final counter does not authenticate the individual diagnostic rows or
identify an execution. Historical reports that call a returned decision
informed still use the native decided flag. See the
[design](../../docs/Development/learning/Adaptive-Search-Budgeting.md).

### Check where search was available and what the controller played

For an isolated development replay, add
`-Dforge.benchmark.searchAvailability=true` to the Java command **before**
freezing the run config and plan. Use a new output root. Read it with
`python3 -B tools/commander-benchmark/progress_report.py PLAN RUNS`.
This enables V5 progress, including the V4 evidence. Keep the detailed
report private if it contains local process or game information.

For each game, check `progress.finalSearchVerified` and the parent
status first. Under `progress.pickerTiming`, inspect the following.

* `availabilityBySeat` counts priority skips, attack skips, returned
  routes, selections and internal play results. For a seat, priority
  entries equal priority skips plus non-attack picker returns. Exclude
  ineligible, forced, empty and bypassed priority from claims about
  competing alternatives. A paused timing window can occur with no
  castable line. Budget refusal can include a zero configured budget.
* `calls[].disposition` follows each returned call, including fallbacks.
  Check `decided` and `comparison` before attributing a selection to
  search. LAND runs in MAIN mode. Attack refinement has no priority
  execution callback. Its selection and play remain UNOBSERVED.
* SAME_ABILITY and OTHER_ABILITY compare references at controller
  return. PASS keeps a pass, DROPPED replaces a proposed play with
  a pass. AI_TIMEOUT and ERROR record interrupted selections.
  SUCCEEDED and FAILED report the internal play result for the selected
  ability. An observed exception is ERROR. Missing or mismatched
  callbacks stay UNOBSERVED. The controller consumes a pending match
  once and discards it at another selection or snapshot.

Turn progress can end early. Final verification reconciles search totals
with the child. It cannot authenticate individual dispositions, establish
target identity or resolution, or supply preference labels for training.

### Measure first-attempt follow-up work

Run `python3 -B tools/commander-benchmark/search_costs.py PLAN RUNS --from-turn 25 --follow-ups`
on V3 or later progress. The optional flag produces a separate report.
It requires no replay. Each histogram maps the number of simulated
priority selections admitted to the number of first attempts. Zero
includes attempts that never entered a follow-up loop. A refused
deadline check does not call the chooser. An admitted choice can pass,
throw, or fail to play. This count spans loops and measures neither
completed actions nor recursive search depth.

The gate groups distinguish a projected time refusal, an elapsed time
refusal, admission of a second attempt and all other cases. The exact
limit still permits a check. pastLimitNanos covers only first attempts
ending after the picker limit, including setup and cleanup. It excludes
later candidates. Analysis keeps incomplete games separate.

### Measure the first challenger and later samples

Add `-Dforge.benchmark.searchWork=true` to a fresh development run
instead of searchAvailability. This selects V6 and includes all earlier
picker diagnostics. Use the same progress_report.py command. In each
game's pickerTiming, work summarizes the baseline, first challenger,
additional challengers in round zero, and repeat samples. Each captured
attempt under calls[].evidence.attempts has a work object.

| Field | What it counts |
| --- | --- |
| startOffsetNanos | Time from picker start to this attempt, including any earlier attempts |
| loops | Explicit simulated follow-up loops entered across phases and players |
| choices | Simulated priority selections started after deadline checks |
| passes | Those selections that returned no play |
| submissions | Calls to play the chosen ability in a copy |

A choice can throw before returning. A submission can fail. Submissions
exclude the initial candidate itself. Combat, automatic triggers and
other nested engine work still contribute to elapsed time. The configured
play cap applies to each loop. A response loop has its own lower maximum
of three. A loop can start and perform zero choices.

pastLimitNanos is the positive difference between attempt end and the
shared picker deadline, among attempts finishing late. Do not add it
across attempts as independent time. `scoredPastLimit` and
`unscoredPastLimit` split those late attempts by whether they returned
a score. An attempt ending exactly at the limit is on time. A late end
can include cleanup and cannot establish when a score was calculated
or why a line failed. Work summaries include only
captured, completed attempts. An interrupted or truncated record
cannot establish the cost of missing work. The first-challenger sample
is limited to searches that admitted a challenger. No timing exists
for alternatives skipped by the projection.

### Compare the original and bounded turn clocks

For a fresh development run, add **one** of these JVM options to
`javaCommand` before freezing its configuration and plan. Use separate
run roots and identical assignments. The first two options select V7 progress
with all V6 observations. Omitting the option keeps the original behavior.

* `-Dforge.benchmark.turnClock=reference` measures the full picker
  duration while preserving the original extensions and debits.
* `-Dforge.benchmark.turnClock=bounded` caps the soft and hard limits
  after mode adjustments. Each controller shares its own remaining
  allowance across all its picker calls on a global turn. The existing
  AI deadline can shorten it further. A fresh turn restores the
  allowance even on an opponent's turn.
* `-Dforge.benchmark.turnClock=guarded` selects V8. It keeps the bounded
  allowance and adds checks between operations on a simulated game.
  It does not shorten the play horizon or extend the parent timeout.
  A running operation finishes before the picker discards an expired
  sample. An on-time immediate win still takes the existing shortcut.
* `-Dforge.benchmark.turnClock=operations` selects V11. It observes the
  same checks as guarded V8. Use this in a separate development run to
  investigate overruns. Recording and serialization can affect timing.
* `-Dforge.benchmark.turnClock=minimum200` selects V12 for a matched
  development trial against V11. When the remaining turn balance is
  positive but below 200 ms, keep the heuristic choice and skip picker
  entry. Existing eligibility and candidate collection still run.
  Exactly 200 ms permits entry. Skips neither spend picker time nor
  count as slow picker returns.
* `-Dforge.benchmark.turnClock=projected` and
  `-Dforge.benchmark.turnClock=carryover` select V10 for a first-pair
  development trial. They keep V8 behavior outside two-option MAIN
  spell and ability calls, including on the separate LAND route.
  Inside the trial both arms run at most one round and require two
  scored options or a confirmed immediate win. Projected uses the first
  duration to decide if the challenger fits. Carryover gives the first
  attempt half the post-setup interval and permits the challenger to
  use all remaining time. A stopped first attempt ends the comparison.
* `-Dforge.benchmark.turnClock=shortpair` uses V10 carryover with
  at most one explicit follow-up choice per option across both main
  phases and any opponent lookahead. A pass counts. Each new option
  gets its own choice allowance. Existing zero caps stay at zero.
  This limits only explicit choices in the rollout loops. Automatic
  resolution, phase advances and scoring retain their guarded behavior.

V10 records `firstLimitNanos` from picker entry on eligible calls that
start a first attempt. `limitNanos` remains the hard cutoff for the
whole call. A negative `marginNanos` describes the original projection
even when carryover admits the challenger. For stopped attempts check
`work.stopSite` against that attempt's cutoff. A failed challenger
cannot supply a comparison and can return `challenger-unsimulatable`.

Run `python3 -B tools/commander-benchmark/progress_report.py PLAN RUNS`.
Under `pickerTiming.calls[].turnClock`, compare `remainingNanos` at entry
with `chargedNanos` and `elapsedNanos`. Bounded calls debit the full
interval from picker entry through cleanup, including setup, copies
and unsuccessful searches. This excludes surrounding heuristics and
progress file writes. A running engine operation can finish late.
The clock remains active if diagnostic output fails.

V11 and V12 include `pickerTiming.operations`. Use `crossings` to compare the
previous check and first late check with the limit, all relative to
picker entry. `afterStopNanos` is the remaining attempt time after the
late reading. `durationNanos` summarizes intervals ending in paired
`AFTER_*` checks, including late ones. Time between checks can include
setup and nested engine work. A stop before an operation gives no
duration for that operation.

`workerTimeouts` lists copied evaluation waits that timed out during
explicit follow-up choices. Call numbers index the report's list of
calls, and choice numbers index the attempt's choices, both from one.
Round and candidate indices start at zero. A timeout can occur even
when the choice returns in time. If it throws, the end reading includes
cleanup. Raw `work.checks[].offsetNanos` starts at attempt entry.
The reader excludes attempts with truncated check lists (256 readings
retained) from these measurements. Check `excludedAttempts`,
`truncatedCalls` and `interruptedCalls` before interpreting totals.
Unfinished attempts and waits inside automatic engine work can be
absent. Use the parent receipt for game and process timeouts.

For V11 and V12, `pickerTiming.operations.byCaller` groups complete
advances and explicit choices by the inferred rollout path. For example,
`responseToEnd` requests the end step after a response. The destination
can be cut short by game end. Unknown paths remain separate.
`limitExcessNanos` measures time past the picker cutoff at the late
check, and `turnExcessNanos` measures time past the remaining turn
balance at that check. They overlap. Use whole-call charges to account
for all turn excess including cleanup.

For V12, check `pickerTiming.availabilityBySeat`. A seat with declines
has `minimumByTurn` rows showing its remaining nanoseconds and counts
by route. They also appear as priority skips ending in `_MINIMUM` and
attack skips called `MINIMUM`. Count them once. They can recur on the
same balance, because a skipped search spends no picker time. A skip
cannot supply evidence of a paired search, a score or a better action.

The `pickerTiming.turnClock` summary counts deadlines above the remaining
balance and hard extensions clipped below twice the soft budget.
`pastHardLimitNanos` measures positive excess per call with a deadline.
`pastTurnBudgetNanos` uses total actual picker time for each seat and
turn with calls, including early returns. These measures can overlap.
An interrupted game only contributes through the last complete snapshot.
The separate budget report below retains its historical subtotal.

For V8, each completed sample includes `work.stopSite` under
`calls[].evidence.attempts[]`. A null site means the sample finished
within its limit. A site identifies where expiry was **observed**.
For example, `AFTER_APPLY` includes any stack resolution within
application. `AFTER_CHOICE` can leave a selected play unsubmitted.
`CLEANUP` means the end timestamp was late without an earlier stop.
The report groups `stopSites` separately for baseline, challenger
and repeat attempts. Earlier versions cannot establish these sites.

`BOUNDARY` means a baseline expired before the challenger projection.
The first status is `BOUNDARY_LIMIT` at a new checkpoint or
`ROLLOUT_LIMIT` at an existing simulated priority check. The
`stages.checks` counter still measures only priority checks. A late
challenger retains its original admission gate and contributes no
score. The only surviving line cannot win a comparison by default.

### Measure search duration without a local clock

Use a separate development plan and run root for each V9 diagnostic.
For the Doctor probe, select only `20/3/candidate` from the ST68
schedule. Keep the game and process watchdogs at 900 and 960 seconds.
Add one option to `javaCommand` before freezing the inputs.

* `-Dforge.benchmark.turnClock=workload` leaves the ordinary five-second
  priority session in place.
* `-Dforge.benchmark.turnClock=workload90` allows 90 seconds for each
  **whole priority session** of a controller explicitly assigned Monte
  Carlo. This includes heuristic work outside the picker. Opponent
  heuristics and copied games keep their own safety checks.

Both remove local decision and turn cutoffs, rollout deadlines and
time-based reductions in candidate count and rounds. Candidate, sample
and play counts, pruning, immediate wins and memory checks still apply.
Keep these games separate from evaluation results. Even the same seed
can produce different decisions and subsequent board states.

Run `python3 -B tools/commander-benchmark/progress_report.py PLAN RUNS`.
Use `pickerTiming.turnClock.elapsedNanos` for total search time, including
setup, copies, cleanup and interrupted work. Compare with the receipt's
`process.nativeMatchNanos` for the whole game. The `calls` distribution
includes all returns. The `recommendations` distribution excludes
interruptions and fallbacks. Check `comparisons` for scored pairs and
`deadlines` for interruptions. A deadline gives only a lower bound on
the time needed. The profile request and remaining turn balance are
nominal. The balance stays at zero after exhaustion and both
`budgetNanos` and `limitNanos` are null.

### Audit per-deck priority calls and the Monte Carlo turn clock

Run `python3 -B tools/commander-benchmark/budget_report.py PLAN RUNS`
on an H/M development run with progress enabled. Use V2 or later for
picker timing. The reader checks scheduled assignments and final progress
before calculating either measure. The two denominators are independent.

* Control counts come from all-heuristic games in complete four-seat
  control rotations. Match seats to deck digests before aggregating.
  gamesAboveFocal compares entries in the same game. A priority call
  includes passes and can have no legal alternative. Survival, triggers
  and actions taken by other players affect these counts.
* Search durations come from verified candidate games with timing.
  Group the focal player's calls by game and global turn. For each call
  count only elapsed time from picker entry through the check for a
  second candidate. A missing check contributes zero. This understates
  total work, especially on successful comparisons. Count a turn only
  when this subtotal strictly exceeds the configured turn allowance.
  turnsStillOverAfterClipping repeats the comparison with each observed
  interval capped at its own deadline. This arithmetic cannot predict
  how a different policy would play the turn.

The report lists incomplete and excluded slots. It does not infer
search demand from the number of priority calls or compare search cost
across decks when only one received Monte Carlo.

For each actual second-candidate admission, admittedChallengers
retains the picker's original estimate (the first attempt's cost).
Subtract only observed checks so far in that controller's current
turn, including the current check, from the nominal allowance.
alreadyPastTurnAllowance counts checks after that allowance.
projectionExceedsTurnAllowance counts the remaining cases where the
estimate would not fit even with that optimistic balance. Exact fits
are allowed. Other admissions are undetermined because later work
from prior calls is missing. This is a retrospective check of recorded
timings. Changing the clock can change every subsequent choice.

## Prepare the guarded Commander budget trial

For ST5e.2 use a frozen development plan and V2 config for the reviewed
Doctor lineup with the rebuilt desktop and AI jars. The base command
must have one isolated home, `-Dforge.benchmark.turnClock=operations`
and no decision override. Use the original 450/2000 ms Default
inspection, a 180 s game window and 240 s process window. Update the
plan's executionConfigDigest after rebuilding. Keep original receipts
in place. From the repository root run

```bash
python3 -B tools/commander-benchmark/prepare_budget_trial.py "$PLAN" "$CONFIG" "$NEW_DIR"
```

This runs two inspections without playing games. Each new directory
(450 and 750) has its own config, plan and inspection. The child uses
`-Dforge.benchmark.decisionMs=450` or `750` for every original seat.
The command is scoped to V11. Normal games retain their profile.
The new digest binds the effective profile and the reader verifies
the observed requests after mode and remaining-turn adjustments.
A launch still needs its own run directory and the same scheduled
candidate ID in both arms. Keep these replays out of outcome estimates.

With both attempts saved in `450/runs` and `750/runs` beneath
the prepared directory, review the same slot in both arms with

```bash
python3 -B tools/commander-benchmark/budget_trial_report.py "$NEW_DIR" 20/3/candidate
```

The reader checks the frozen commands, schedule, builds, inspections,
registrations, progress and parent outcomes. It reports paired and
pruned comparisons together under `paired`. An immediate simulated
win is a separate result. A later call has less than the full turn
balance at entry. Skipped priority windows remain separate because
they cannot be matched to unobserved choices. A timeout only reports
flushed observations and has no completed match duration.

### Compare turn allowances at a fixed decision setting

For the separate ST5e.4b trial use the same base inputs as above
and a fresh output directory. The following command only inspects
the four settings and prepares eight isolated launches.

```bash
python3 -B tools/commander-benchmark/prepare_budget_trial.py "$PLAN" "$CONFIG" "$NEW_DIR" --turns
```

The benchmark JVM requires operations timing, an explicit
`-Dforge.benchmark.decisionMs=750` and one `-Dforge.benchmark.turnMs`
value of 2000, 3000, 4000 or 5000. Preparation checks all four
seats against the inspected 450/2000 profile. Each setting uses
one inspection and separate directories for blocks 1 and 3.
For a selected replay, set `D="$NEW_DIR/$MS/$BLOCK"` and use
`run_slot.py "$D/plan.json" "$D/config.json" "$BLOCK/$BLOCK/candidate" "$D/runs"`
with Python 3. Run block 1 in ascending order and block 3 in
descending order, one child at a time. Review each receipt before
the next launch. Keep failures and never retry a slot. The old
decision-only comparison rejects these turn trials.

After all eight attempts, run

```bash
python3 -B tools/commander-benchmark/turn_trial_report.py "$NEW_DIR" > turn-results.json
```

The report binds each game to the published development schedule and
its frozen inputs. It distinguishes priority windows skipped before
search from returned decisions, paired comparisons, fallbacks and
controller selections. A paired comparison includes a scored competitor
subsequently pruned. The report separates later MAIN searches from
land plays even though both use the MAIN picker. Counts from a timed-out
game describe its verified prefix only. The comparison with 2000 ms
is inconclusive if either setting lacks two complete games with usable
later MAIN evidence. See the [screen](../../docs/Development/learning/Adaptive-Search-Budgeting.md#st5e4b2--turn-allowance-comparison-design)
for the throughput and coverage criteria. Agreement between repeated
recommendations requires matched positions separately.

### Compare base decision requests with four seconds per turn

ST5e.4c uses a fresh directory and the same inspected development
inputs as the turn trial. Prepare the two profiles with

```bash
python3 -B tools/commander-benchmark/prepare_budget_trial.py "$PLAN" "$CONFIG" "$NEW_DIR" --base-at-four
```

This mode holds `-Dforge.benchmark.turnMs=4000` fixed. Directories
are now keyed by **decision** milliseconds. For an approved replay,
use the same single-slot command and checks above with these
`MS/BLOCK` pairs in the following order. Use `750/1`, `1500/1`, `1500/3`, `750/3`.
Each game needs its own prepared home and runs directory. Review
the four receipts together with

```bash
python3 -B tools/commander-benchmark/turn_trial_report.py "$NEW_DIR" --base-at-four > decision-results.json
```

The ordinary extended limits are 1,500 and 3,000 ms. End-step
scaling and the remaining controller and AI balances still apply.
The report groups games by decision setting and keeps throughput
descriptive. Inspect the assignment breakdown before pooling counts.

### Research timing with no local search cutoffs

For the original asymmetric research profile use `-Dforge.benchmark.turnClock=research`
as the sole turn clock option. Use the workload90 safeguards above.
Set gameSeconds to 900 and wallSeconds to 960 before freezing the
plan. Omit decisionMs and turnMs overrides. Use fresh output and
home directories. This mode enables V15 progress and inherits the
finite search and priority rules of workload90. V9, V13 and V14 remain readable.
V14 and V15 reject a rollout when a copied choice reports a worker wait
timeout. It retains elapsed time and the failed attempt. V13 allowed
such attempts to score. Review each version separately.

V15 also stops an attempt when an evaluation returns a partial
list after cooperative expiry (`workerExpiries`) or the simulated
priority session catches expiry (`priorityExpiries`). A cancelled
evaluation that finishes late cannot contribute a partial return.
Keep these counts separate from `workerTimeouts`, which counts
expired waits. Multiple signals can belong to the same choice.
Worker failures (`workerErrors`) and interruptions of the waiting
thread (`interruptedWaits`) also invalidate the sample. The summary
retains all counts. The failure reason prioritizes a thrown error,
then interrupted wait, worker error, wait timeout, worker expiry
and priority expiry.
An outer live priority timeout remains a separate interruption.

For V14 and V15, each unscored attempt includes `work.failure`. The report
lists these under each game's `failedSamples`. Calls start at one,
rounds and candidate indices at zero. Revalidation or target setup
can fail before the copy. In V14, `ABILITY_NOT_FOUND` includes incompatible
casting choices. V15 uses that reason for no matching ability and
distinguishes a missing chosen mode (`COPIED_MODES`) from a mapped
flashback with a different cost (`FLASHBACK_COST_MISMATCH`). Copied target checks, payment and other play
rejections are separate. Use the disposition to check whether the
controller submitted a live play and how that went. An unsuccessful
simulation alone does not imply a failed live play. V13 cannot
attribute these causes.

`progress_report.py` includes `pickerTiming.priorityTimings` for
original priority entries, including passes and heuristic work,
by seat and global turn. Each attempt's `work.copiedChoices` records
elapsed time and worker timeout counts around explicit simulated
follow-up decisions, including interrupted calls. A worker timeout
can occur before the copied game's nominal two-second ceiling.
These measurements overlap. Never add a picker to its enclosing
priority duration or a copied choice to its rollout.

Use `research_report.py` for one or more distinct scheduled candidate
slots. Each root has a plan.json and a runs directory. Repeat
`--run` for the assignments to review, even if an attempted slot
has no receipt. You can reuse the same root for multiple slots.

```bash
python3 -B tools/commander-benchmark/research_report.py \
  --run "$FIRST" 1/1/candidate --run "$SECOND" 3/3/candidate > timing.json
```

The reader requires matching development schedules, frozen inputs
apart from JVM home and matching recorded host limits. Keep different
machines and background workloads separate. Save the original progress
files alongside timing.json. Only games with verified terminal counts
enter verifiedTiming. Each available interrupted prefix remains in
its own game. Process durations cover all published attempts.

* Search and first-pair times start at picker entry. The first pair
  ends after scoring the first two options in round zero. A final
  recommendation can require more candidates or rounds.
* The thresholds count elapsed times strictly above each reference
  setting, with the usual double request for end step. These counts
  describe observed work. Applying cutoffs would change subsequent
  decisions. Active seat-turn durations include only turns with searches.
* Priority distributions include all four seats grouped by ceiling.
  Skips and play outcomes refer to the focal controller. Worker waits
  use one-based call numbers and zero-based round, candidate and copied
  choice indices. A scored rollout may include a timed-out worker.
* Pooled distributions weight observations equally. Check game and
  seed counts before interpreting the tail. Report truncated calls
  separately because their per-attempt evidence is incomplete.

#### Prepare the reviewed Doctor research matchup

After [building the desktop benchmark](Windows-First-Run.md),
run from the checkout in Linux or WSL2. Use a new directory.
The first command verifies the reviewed Doctor/Yasmin, Atarka,
Emmara and Y'shtola decks, inspects the resolved cards and freezes
the ST68 development schedule. It launches no games. Omitting
`--research` keeps the original first-run decks and limits.

```bash
tools=tools/commander-benchmark
work="$HOME/forge-research"
python3 -B "$tools/prepare_first_run.py" --research "$work"
```

Run one slot at a time. Each command below starts a fresh JVM.
Wait for a verified result before launching another slot. Keep
timeouts in the report. Stop if the prior process exit is uncertain.

```bash
python3 -B "$tools/run_slot.py" "$work/plan.json" "$work/config.json" 1/1/candidate "$work/runs"
python3 -B "$tools/run_slot.py" "$work/plan.json" "$work/config.json" 3/3/candidate "$work/runs"
python3 -B "$tools/research_report.py" --run "$work" 1/1/candidate \
  --run "$work" 3/3/candidate > "$work/timing.json"
```

Both commands use one frozen local configuration and JVM home.
Keep this local series separate from the two isolated-home
development observations. For the raw timing records, retain
`runs` and use `progress_report.py "$work/plan.json" "$work/runs"`.
The ordinary Windows run guide and its ZIP packager cover a
different experiment.

### Preview matched strategy assignments

From the repository root, run the offline check on a development H/M plan.

```bash
python3 -B tools/commander-benchmark/strategy_schedule.py \
  docs/Development/assessments/F4-E4-T1/clash-reliability-plan.json
```

This reads the plan and prints counts and plan digests. It never
launches a game. Within each seed, it makes each deck the focal
deck in turn and verifies the same absolute seats and control versus
candidate order. Rotation numbers are local to a plan. Join by seed
and ordered deck identities across plans. Keep plan digest and slot
together for evidence and storage. Repeated all-heuristic controls
share the same assignment and do not increase independent sample size.
The preview does not qualify runtime inputs or establish comparable
time limits for the two policies.

### Review paired research receipts

Use the same root twice when both receipts are in one run directory.
Otherwise supply the two prepared roots, with the control first.

```bash
python3 -B tools/commander-benchmark/research_report.py \
  --pair "$CONTROL" "$CANDIDATE" 4/0 > research-pairs.json
```

Repeat `--pair` for each intended block/rotation within one focal
plan family. Include incomplete pairs. Each root must contain an
initialized run with its frozen configuration. A missing receipt
does not supply a result. Only two verified terminal records make
a verified pair. Compare the focal priority timings by seat in
both arms. Only the candidate has search timing. Under the original
research profile the control has five seconds per priority and
the Monte Carlo seat has 90. The report labels this comparison
`POLICY_AND_TIME`. Existing candidate-only `--run` reports remain
separate.


#### Matched focal priority clocks

Use `prepare_first_run.py --matched "$work"` after the documented build
to prepare a new Doctor development root. Keep both arms in this root.
Run the scheduled slots serially in their frozen order with
`run_slot.py`. Each matched slot receives its own JVM home under
the new slot directory. Supply the same root twice to `--pair`.

The matched profile uses `-Dforge.benchmark.turnClock=matched`.
The schedule passes the focal seat separately from the Monte Carlo
seat. The parent checks each V4 participant's registered ceiling before
release. Both focal policies have 90 seconds per priority decision.
The other three seats have five seconds each. V16 progress checks the
focal seat on every snapshot and the ceiling on every observed timing.
The V15 copied-choice rules and 2/900/960 second copied AI, game and
process limits still apply. Local Monte Carlo deadlines remain off.

`COMMANDER_RESEARCH_PAIRS_V2` labels this contrast
`POLICY_EQUAL_CEILINGS`. A common ceiling allows different elapsed
times. Never mix builds or historical asymmetric receipts into a pair.
A verified pair checks the setup. Estimating playing strength requires
a separate predeclared evaluation.

#### Original MAIN candidate scans

Use `prepare_first_run.py --scans "$work"` for a fresh matched root
with the same ceilings and `-Dforge.benchmark.turnClock=scans`.
V17 adds a sparse `mainScans` object for each seat on every interval.
The paired report shows `mainScansBySeat` with `scanScope` set to
`GAME` for verified final progress or `PREFIX` for partial observations.
An incomplete trailing line contributes nothing.

`earlyStopFraction` divides stops with unvisited entries by completed
nonempty scans. An exact stop at the last entry counts only in the
denominator. Empty and censored scans remain separate. Among early
stops with known capacity, `capacityFractions` gives the shares below
distinct width, with discovery space, and with both. Missing denominators
give null. Unvisited expanded entries may still fail guards or duplicate
an existing action. These counts cannot establish missed legal choices.

The report checks discovery and extra slots against the registered
profile. Each MAIN return and MAIN_SINGLE bypass needs a nonempty
scan in its seat interval when discovery is active. LAND uses MAIN
picker mode but has its own controller route and adds no such requirement.

#### Review how far a matched search got

For a completed matched candidate, supply its prepared root and
block/rotation. For example, from the repository root run

```sh
python3 -B tools/commander-benchmark/research_depth.py "$work" 7/3 > depth.csv
```

The reader requires a verified normal candidate receipt. It checks
one game independently of its control. Use the paired report to
review both arms. A verified game with zero calls yields the header
alone. Check the exit status before using a redirected file.

* The three elapsed times start at picker entry. `firstTwoNanos`
  requires scores for indices 0 and 1 in the first round.
  `firstSelectedComparisonNanos` uses index 0 and the eventual choice
  (index 1 as the comparator if 0 won). `firstFullRoundNanos`
  requires scores for all initial candidates.
* `pairedRounds` follows the recommendation evidence in the paired
  report. `fullRounds` counts rounds scored across the entire initial
  field. These may differ after pruning. A missing measurement stays
  blank. Truncation suppresses final depth but keeps observed first
  round timings and the count of observed unscored attempts.
* `extensionMs` is a reference for elapsed time, doubled at end step.
  The export cannot reconstruct what the picker would have chosen
  under that deadline. Call numbers are local to the game.

For a local WSL2 on/off diagnostic of `FLAT_MC_PRUNING` on Doctor slots `6/2`
and `7/3`, see section 7 of [Windows-Local-Runs.md](Windows-Local-Runs.md).
