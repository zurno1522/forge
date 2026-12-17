# File-based Commander campaigns

**F4-E4-T4-ST1, design only.** Support pausing a batch on a personal computer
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

## Review and next acceptance

F4-E4-T4-ST2 is planned for a development-only pause and resume controller.
Test a clean stop and restart against an uninterrupted schedule, interruption
before and after receipt publication, changed inputs, duplicate controllers
and a quarantined slot. Require the same original assignments, no duplicate
attempts, no altered receipts and no skipped missing outcomes. Live service
loss qualification stays with F4-E4-T3-ST4. The statistical method and
thresholds stay with [F4-E3-T1](Commander-Outcome-Analysis.md#planning-an-evaluation-for-a-weekly-pod).
