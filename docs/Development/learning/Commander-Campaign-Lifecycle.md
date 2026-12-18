# File-based Commander campaigns

**F4-E4-T4-ST1 design and ST2 serial development controller.** Support pausing a batch on a personal computer
and resuming the remaining schedule. Each JVM still plays one new game. No
database, live game checkpoint, replay engine or automatic reboot recovery
is required for the initial version.

## What can be recovered

Forge's [ReplaySession](../../../forge-gui/src/main/java/forge/gamemodes/replay/ReplaySession.java)
records local human perspectives and skips AI-only games. The
[benchmark child](../../../forge-gui-desktop/src/main/java/forge/view/CommanderBenchmarkChild.java)
starts a new match from a seed and four registrations. Repeating the seed
cannot recreate pending decisions, elapsed deadlines or thread scheduling.
A diagnostic rerun gets its own identity and remains tied to the original
seed partition. It never replaces an interrupted game.

An external campaign manager can rebuild progress from the existing plan,
frozen execution config, per-slot assignments, active marker and immutable
parent receipts. A progress display is derived from these records. It can
be discarded and rebuilt. Keep lifecycle management outside Forge and
use the existing [slot runner](../../../tools/commander-benchmark/run_slot.py)
for admission, supervision and receipt publication.

| State on opening the campaign | Required behavior |
| --- | --- |
| Clean pause after a game | Validate frozen inputs and receipts. Continue with the next untouched slot in the original order. |
| Valid terminal receipt | Count it once, including failures. Never launch that slot again. An active marker still requires recovery before admission. |
| Interrupted service-bound game | Under the existing lock, prove the original service subtree empty. Preserve any valid receipt or issue one supervisor failure with an unknown winner. |
| Changed boot or namespace during an active game, unbound marker, inconsistent files or unproved cleanup | Stop admission and retain evidence for review. Never delete a marker based on its age. |
| No remaining slots or time budget exhausted | Publish coverage, reliability and uncertainty over all assignments. Mark a partial schedule incomplete. |

For example, a clean pause after game 639 resumes at game 640. A crash
during game 640 without a published result leaves it unknown after verified
cleanup. The next untouched game is 641. A normal pause should stop new
launches and let the current game reach its normal or bounded terminal path.
A shutdown during an active attempt remains subject to
[ST4 recovery limits](Strict-Benchmark-Child-Contract.md#supervisor-loss-review).

## Study and resource boundaries

Before launch, bind the plan, configuration, exclusion audit and analysis
choices in a versioned campaign manifest. Include the question, candidate
identity, deck profiles, evaluation level, method, confidence, minimum gain,
completion criteria, resource limits and stopping rule. Report any changes
under a new identity. The current runner accepts development plans only.
Opening held-out execution requires a separate qualification step.

The first comparison changes only the focal pilot's Monte Carlo setting.
A future deck or card comparison would hold pilot settings and opponents
fixed and bind two distinct focal list versions. The existing V1 schedule
shares a deck list across both arms. A card comparison needs a separate
schedule design before it can be run. Keep deck strength, pilot execution
and performance in this specific matchup separate.

For personal use, plan around available hours over 7 to 14 days. Let the
owner limit CPU and memory and specify when to admit games. Prefer clean
pauses during gaming or other heavy use. Keep both arms under common limits,
log actual load conditions and avoid changing allowances for a game already
underway. Keep the serial reference configuration for initial qualification.
At an illustrative 77 seconds per game, 14,000 to 15,000 games require
21.4 to 22.9 active hours per day for two weeks. With 12 hours per day the
same target needs an aggregate 43.2 to 40.32 seconds per assignment including
overhead. Measure throughput and completion before proposing concurrency.

F4-E4-T1-ST3 retains common limits for the primary comparison. Longer
diagnostic runs get separate identities. Track decision timeouts even in
completed games, worker abandonment, game deadline, wall deadline and
supervisor failure. Retain overlapping causes with one disposition per game.
A missing measurement is unknown. Hardware tests remain deferred.

## Serial development review

Use [campaign.py](../../../tools/commander-benchmark/campaign.py) as described
in the [walkthrough](../../../tools/commander-benchmark/README.md#pause-and-resume-a-development-schedule).
A dedicated directory binds the V1 plan digest (including deck identities,
seed exclusions, policies and config digest), analysis version, alpha, tool
hashes and fixed schedule. This is a development replay with no gain target.
The full study charter above remains necessary before formal execution.
Session limits govern admission only. SIGINT and SIGTERM request a pause.
The inherited directory lock keeps a replacement controller out while
the supervisor finishes even if the controller is killed.

On restart the controller verifies a contiguous prefix of assignments,
including their commands, process evidence, raw child hashes, reported
outcomes and interrupted starts. It refuses an attempt directory without
a receipt and any unresolved marker. An attempt that timed out or lost
its search worker consumes its original position. Malformed child evidence
and child failures pause admission for inspection. A partial report retains
the entire denominator. Use a trusted, intact local filesystem. The records
are write-once through these tools. They cannot detect wholesale deletion
or coordinated replacement of all evidence.

The protocol tests compare a split two-plus-six session to eight uninterrupted
games, including order, unchanged prior files and the independent V1 report.
They exercise signal handling, loss of a controller while its supervisor
finishes, competing launches, altered evidence and quarantine on either side
of receipt publication. A real development replay of seed 12051302 admitted
one game per invocation. Both arms started at seat 1 and ended normally with
seat 4 winning. Six assignments remained unknown. This is existing development
exposure and supplies no new independent seed.

**Remaining gaps.** Ordinary campaigns cannot clear a stranded marker.
The [single-slot WSL2 pass](Strict-Benchmark-Child-Contract.md#live-service-qualification-review)
allows F4-E4-T4-ST3 to integrate managed slots and test campaign restart. Scheduling by machine load, parallel admission and
hardware sizing remain deferred pending F4-E4-T1-ST3. The statistical
method and thresholds stay with [F4-E3-T1](Commander-Outcome-Analysis.md#planning-an-evaluation-for-a-weekly-pod).

## Receipt inventory review

**F4-E4-T4-ST4 Complete (scoped).** Removing the last game directory used
to turn a completed assignment back into the next game. A plausible edit
to CPU time also passed the consistency checks. The supervisor now records
the SHA-256 digest of the canonical parent receipt under the separate
`receipts/` directory before releasing the active marker. This covers
the disposition, resource measurements and child evidence hash. Restart
requires exactly one matching digest per attempted slot in addition to
the assignment, game and process checks.

CLI tests displace the tail directory and change a valid CPU measurement.
Both halt before launching the next game. Removing the checksum directory
during play leaves the published attempt and active marker in place. The
controller-loss test confirms a surviving supervisor publishes both files.
This protects against independent loss or edits, with the same trusted
filesystem and cross-boot limits as the original development runner.
An existing campaign stays tied to its original script hashes.

## Managed campaign review

**F4-E4-T4-ST3 Complete (scoped) on the reviewed WSL2 stack.** Opt in with a dedicated systemd user unit
per invocation. The controller is its main process. Each game still has
a fresh supervisor. The fork and its descendants inherit the service cgroup.
The manifest pins the supervision mode. A service name can change on
restart. Each managed checksum binds the receipt and original assignment,
including the service identity. A local launch cannot take over a managed
campaign or vice versa.

Under the run directory lock, restart validates the manifest, frozen
inputs, completed prefix, checksum inventory and next slot. Only the next
slot can be active. Recovery requires the original host view and proof
that the old service subtree is empty. Preserve a verified receipt, or
publish one supervisor failure with an unknown winner. Validate the
checksum before removing the marker. Recovery does not spend a new
game admission. A new game gets the new service identity. A standalone
slot command cannot recover a campaign.

The local tests use real forks and child receipts with a fixture for
cgroup files. They exercise staging loss, interrupted first-turn evidence,
repeated recovery on either side of checksum publication, changed scope,
changed previous receipts and refusal while the prior scope is populated.
ST5 covers interruptions during checksum publication.
The [operator-supplied combined result](../assessments/F4-E4-T4/wsl-campaign-check.json)
passed all ten checks on WSL2 with Python 3.12.3 and user manager
255.4-1ubuntu8.18. All eleven SHA-256 digests match Git blobs at
`9106df41001`. The [combined host check](../../../tools/commander-benchmark/Windows-First-Run.md#check-managed-campaign-restart)
repeated the single-slot test with the shared recovery code. After losing
the campaign controller, the fresh service recovered the first assignment
as a supervisor failure with a known start and unknown winner. It played
the control once, verified both receipts and advanced to `0/1/control`.

The check uses a disposable protocol peer. This evidence qualifies same-boot
recovery on this stack only. The Cloud host still lacks a live user manager.
Manager loss, machine reboot, performance and actual game completion rates
remain outside this result. No hardware or study budget changed.

## Checksum publication review

**F4-E4-T4-ST5 Complete (scoped).** A real supervisor killed immediately
before or after linking the permanent checksum left a temporary file in
`receipts/`. In both cases restart failed with an inventory mismatch.
Checksum publication now stages its temporary file in the attempt directory.
Both directories must be on the same filesystem for atomic hard linking.
A temporary file left by a killed publisher can stay with that game's
artifacts without entering the receipt inventory.

Both kill tests now recover the original normal game, including its exact
receipt bytes. When the link already exists, the checksum inode survives.
An unrelated file in the inventory still blocks admission. These tests
exercise actual publication and a simulated empty service scope. They do
not establish recovery after a machine reboot.
