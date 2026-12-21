# First known-matchup corpus and seat schedule

F4-E2-T1 design. Use a single focal list A and three opponents B, C and D.
Record exact main/commander sections, quantities, resolved card versions,
canonical deck digests and the shipped rules/card-script revision. Verify
regular four-player Commander registration, legality, starting life and
banlist snapshot. A partner pair remains one deck/participant. Exclude planes.
The public format condition is a pickup pod without added pregame disclosures.
Personal observations from previous games do not carry across assignments.

## Benchmark purpose

**F4-E2-T1-ST3 decision.** Choose the question before reviewing candidate
results. Comparable deck power determines whether a balanced-pod claim is
supported. Pilot development can proceed in a difficult familiar matchup.

| Purpose | Evidence needed for selection | What a paired pilot result can show |
| --- | --- | --- |
| Challenge pod | Name the familiar opposing lists and the pressure they test. Record known asymmetries and any difficulty the heuristic has executing a plan. | How the focal pilot performs against those exact opponents under the declared settings. |
| Balanced pod | Document a comparable Bracket 3 Clash experience across all four lists. Check strategy, speed, interaction and recovery in independent development blocks. | How the focal pilot performs in this reviewed pod. A broader field still requires F4-E2-T2. |

Use Doctor/Yasmin against Atarka, Emmara and Y'shtola as the first familiar
challenge lineup. Atarka tests flying combat pressure. Keep the Isshin
substitution separate to examine attack triggers. Neither lineup has yet
qualified as balanced. Keep development results in development even if
the same lists later qualify for another purpose.

For both purposes, freeze the lineup and opposing pilots and vary only the
focal policy in a pilot comparison. For a card-swap comparison, hold the
pilot fixed and vary only the declared substitution. Use fresh paired seeds,
rotate seats, verify actual starters and retain every timeout and failure.
Report each lineup separately with uncertainty. Do not pool results across
purposes or count a replay as independent evidence. Choosing a purpose gives
the pilot no additional information about its opponents.

## Partition and power review

Tag archive games and already inspected seeds as development. Record the
selection rationale for the declared purpose. Keep baseline-only development
observations of game length, functional opening hands, plan execution, interaction
and wins by deck/starting position. Consistent early wins merit investigating
the matchup, the pilot and timeout rates before attributing them to deck power.
Deck provenance (including precon) alone cannot decide the bracket. Record list
changes and rationale. Freeze the pod before sampling the evaluation schedule.
Evaluation with these lists estimates performance in a known matchup on fresh
seeds. Future unseen-deck claims need separately held-out deck families.

Keep calibration and evaluation seed sets disjoint from development and each
other. Assign complete blocks, plus their games, traces, decisions and replays,
to one partition. Check effective RNG seeds as well as manifest IDs: the current
CLI initializes java.util.Random from a long, whose internal seed uses 48 bits.
Longs differing only above bit 47 generate the same initial Random stream.
Replays and full/filtered outputs remain attached to the original slot. Record
seed generator/version, sampling provenance and arm-order randomization.

## A block of eight assigned games

Sample a fresh seed and an opponent order uniformly from the six permutations
of B/C/D before running either policy. For order B,C,D the rows are:

| Rotation | Seats 1 through 4 | Focal seat | Arms |
| --- | --- | ---: | --- |
| 0 | A B C D | 1 | H, M |
| 1 | D A B C | 2 | H, M |
| 2 | C D A B | 3 | H, M |
| 3 | B C D A | 4 | H, M |

Use the same seed and seating in both arms of each row. Within a block,
rotation reuses that seed intentionally. Both arms get every focal seat and the
same cyclic neighbors. Randomizing opponent order across blocks allows different
neighbors. Interleave arms according to a predeclared balanced order to limit
machine drift. The independent sample size is the number of blocks. H/H integrity
qualification uses the identical schedule machinery with equal policies in the
two distinct arm slots.

Let the engine select the first player normally. The coin-toss recipient, seat 1
and player who actually takes the first turn can differ. Observe the original
game's first turn and report the seat/deck/start cross-tab by arm, missing starts
and within-pair disagreement. Do not resample a game after seeing who started,
override a legitimate card effect, or claim exact observed balance from rotation.
If exact first-player balancing is required for a later claim, qualify a separate
pregame assignment intervention. This design balances assigned seats and targets
balanced starts in expectation under seat symmetry.

**Review.** Rotation alone would leave opponents in a single cyclic order.
Block-level permutation addresses that design gap. Numeric precision, budget,
actual lists, partitions and seed identities remain unfrozen. F4-E2-T1-ST2 owns
preflight against historical effective seeds, seat/opponent coverage, schedule
identity and split leakage. F4-E4-T1-ST2 owns observed starting-player and
participant evidence. Preserve incomplete games in assigned denominators.

## Preflight command

Run `python3 tools/commander-benchmark/schedule.py plan.json` to print the
materialized schedule. Supply version COMMANDER_PLAN_V1, four distinct canonical
SHA-256 strings in decks (focal first), partition development/calibration/evaluation,
condition H/H or H/M, executionConfigDigest (SHA-256 of the frozen engine, policies, resource, rules and information manifest), excludedSeeds covering historical and other partitions,
and a nonempty blocks array. Each block supplies a signed Java long seed,
opponentOrder (uniform pre-sample 0 through 5 in permutation order of the three
opponents) and a pre-sampled boolean candidateFirst. Launch order alternates
within the block. Preserve the sampling provenance with the frozen plan.
For a prospective plan, pass repeatable `--prior-plan PATH`,
`--prior-trace PATH` and `--prior-manifest PATH` arguments to the same command.
The latter checks each RUN_STARTED input in a V1 or V2 decision dataset
manifest. Both trace and manifest files can be gzip-compressed with a .gz
suffix. An observation sampler seed cannot substitute for the game seed. It checks every block of
each listed plan and the run seed of each supplied trace against the proposed
exclusions, counting truncated runs as exposures. Missing exclusions or an
unknown trace seed stop schedule publication. For raw traces only the header is decoded, so a
damaged later record cannot mask an exposed seed. The curator still inventories
which historical runs and other partitions to supply.

The tool checks supplied identities and effective seed overlap. Corpus curation
still owns completeness of the exclusion set, deck resolution and the independent
sampling procedure. The plan digest scopes slot IDs to their exact assignment.

[Schedule materializer](../../../tools/commander-benchmark/schedule.py) ·
[Behavioral tests](../../../tools/commander-benchmark/test_schedule.py)

Review of the report handoff found that two schedules with identical seeds and seats could otherwise pool results across different builds or operating limits. The required configuration digest now scopes the plan and each result to that execution contract. Reuse the exporter’s deckSha256 for names, counts and sections. Bind exact deck files, printings and ruleset separately in the execution manifest.

## Reviewing seat rotations

Run `python3 tools/commander-benchmark/rotation_report.py plan.json runs inspection.json`
to generate COMMANDER_ROTATIONS_V1. It uses the same immutable parent receipts
as the outcome report and preserves every slot in each arm. The four canonical
deck IDs map to A through D in plan order. A partner pair shares a single
label. Two lists with the same commander keep distinct IDs. Inspection supplies
names only after its deck digests match the plan. Each game's seat order
comes from the scheduled block permutation and rotation.

Use `byDeck` to compare starts, wins, wins when starting and unresolved games
with an observed starter. Missing starts are counted separately. Natural draws
are verified games. A timeout can supply a start but never a win or draw.
The report is descriptive. Its rows do not increase the independent seed count.

## Inspecting candidate decklists

Inspection V3 adds a per-seat `resolvedPrintings` inventory to `formatChecks`.
Each section lists Forge card requests (including edition and collector number),
art indexes and quantities. The existing name/count deck digest continues to
identify the list across printing variations. Archive the inspection for each
prospective list. The first-run helper writes copies from the inspected card requests and pins
the originals, inspection and Commander format file. Execution V2 binds each
inventory digest to its canonical deck ID across seat rotations. Child V3
returns the actual inventory for each registration. The supervisor checks it
before releasing play and again when validating a terminal or interrupted
record. A legacy V1 configuration retains its original list-level checks.
Pinning collector numbers changes deck-loading RNG consumption, so reserve
these runs separately from comparisons on older builds.

New first-run configurations include a DIRECTORY_TREE_V1 SHA-256 for each of
cardsfolder, tokenscripts, editions, setlookup, blockdata, formats, ai and
lists under forge-gui/res. Traverse each directory in sorted name order,
depth first. For each file hash its UTF-8 relative path with slash separators,
a zero byte and the raw SHA-256 of its contents into the running digest.
Reject symbolic links and special files. Empty directories contribute no bytes.
The helper verifies the same inputs before and after inspection. The runner
checks them before reserving a slot and before accepting a normal result.
An edit reverted between checks can escape detection. These checks cover
the listed shipped resources only. Custom profiles, other local assets and
the JVM still need separate provenance for campaign qualification. Earlier
file-only configurations keep their original verification scope.
A [first-run control](../assessments/F4-E2-T1/resource-tree-check.json)
on development seed 12051302 passed inspection, registration and the
post-game checks across all eight trees.

The V2 rules check retained in V3 reports the loaded engine's commander, count, color-identity and
copy-limit conformance result alongside the list of regular-pool cards rejected
by its Commander card filter. Both checks are needed: a structurally legal deck
can contain a banned card. The regular pool covers main, commanders and sideboard.
The Doctor Who file's separate Planes section does not participate in these
regular Commander games.

All four development lists passed both native checks. The Doctor/Yasmin deck had
98 main cards, and Emmara, The Ur-Dragon and Atarka had 99 each. Their resolved
identities, file digests, conformance checks and per-slot outcomes are in the
[development rotation receipt](../assessments/F4-E4-T1/commander-development-rotations.json).
F4-E2-T1-ST3 still needs the frozen corpus, split and historical-seed audit
for the accepted lists. Balanced pods also need a curator's power review. A successful
format check is solely evidence for legal construction under this Forge build.

## Development power review

F4-E2-T1-ST3 retains Doctor/Yasmin, Emmara, The Ur-Dragon and Atarka as the
provisional matchup. We rotated that order right once per row, using regular
Commander, the Default profile on every seat, MC off and full game tracing.
Reserve seed `614738025139` and its 48-bit aliases for development. The four
traces recorded unknown engine revision and working-tree state. Use them for
matchup diagnostics only. The [rotation summary](../assessments/F4-E2-T1/heuristic-rotation.json)
records trace hashes and per-deck play counts. All four traces ended normally.

| Rotation | First to play | Winner | Last turn | Spells cast by Doctor / Emmara / Ur-Dragon / Atarka |
| --- | --- | --- | ---: | --- |
| 0 | Doctor | Doctor | 46 | 14 / 14 / 7 / 14 |
| 1 | Atarka | Atarka | 35 | 12 / 11 / 7 / 9 |
| 2 | Ur-Dragon | Ur-Dragon | 39 | 12 / 9 / 11 / 8 |
| 3 | Emmara | Atarka | 33 | 13 / 7 / 9 / 10 |

All sixteen seat appearances reached seven or more personal turns. Fifteen
recorded three land plays in the first three personal turns. Emmara recorded
two in rotation 0 and still cast fourteen spells including Citywide Bust,
which destroyed creatures across three opposing boards. The Doctor deck
cast both partners in every game and removed permanents with Wreck and Rebuild.
Atarka reached its commander in every rotation. The Ur-Dragon won rotation 2
without casting its commander, consistent with its command-zone ability
and Dragon threats such as Utvara Hellkite. These observations support
further testing of a pod where each deck can develop and interact.

Three winners also started. Emmara lost all four games here but won a
completed pair in the earlier H/H block. The Ur-Dragon won all four heuristic
controls in the earlier H/M block. Recheck these patterns on independent
development seeds with varied neighbors before accepting or replacing a list.
The three seeds provide limited evidence for comparable power. The four new
games share one seed and supply no independent policy pairs.

### Varied neighbors

[Eight additional diagnostics](../assessments/F4-E2-T1/heuristic-neighbors.json)
used two fresh 48-bit seeds from Python's secrets.randbits. The opponent orders
were chosen deliberately to change the Doctor's neighbors. Each row rotates
the preceding seating one place right within its seed. These regular Commander
games used the original deck files, Default heuristic play, full tracing and
a 90-second game limit. They predate the printing pins. The CLI revision was
supplied at launch for the staged build. Development builds and tests shared
the machine during this series. Exclude these timings from resource calibration.

| Seed | Rotation | First | Verified winner | Last turn | Spells by Doctor / Emmara / Ur-Dragon / Atarka |
| --- | ---: | --- | --- | ---: | --- |
| 173614750875403 | 0 | Emmara | Doctor | 33 | 9 / 8 / 8 / 8 |
| 173614750875403 | 1 | Atarka | Unknown (timeout) | 42 | 9 / 15 / 9 / 9 |
| 173614750875403 | 2 | Ur-Dragon | Unknown (timeout) | 28 | 4 / 12 / 6 / 3 |
| 173614750875403 | 3 | Doctor | Unknown (timeout) | 48 | 15 / 14 / 14 / 14 |
| 26668192293484 | 0 | Ur-Dragon | Unknown (timeout) | 40 | 16 / 12 / 12 / 10 |
| 26668192293484 | 1 | Emmara | Unknown (timeout) | 37 | 13 / 11 / 7 / 8 |
| 26668192293484 | 2 | Atarka | Emmara | 34 | 10 / 10 / 5 / 8 |
| 26668192293484 | 3 | Doctor | Unknown (timeout) | 37 | 16 / 7 / 10 / 12 |

Each deck started twice. Each seat reached at least six personal turns and
31 of 32 recorded three land plays in their first three turns. Emmara cast
its commander in all eight games. Atarka did so in seven, the Doctor in six
and the Ur-Dragon in five. In the second seed's rotation 1, Citywide Bust
destroyed five creatures, including Hellkite Charger and Intet, the Dreamer.
That game still reached its deadline. Spells count uncopied spell additions
to the stack through the observed cutoff. Counts include partial games.

Both normal games had a winner other than the starter. The six timeouts
are unknown despite the old CLI's draw summaries. For every row the final
execution and run statuses agreed. Retain both seeds and their aliases in
development. These results show plausible openings and interaction across
different neighbors. They offer too few completed games to freeze a power
bracket or conclude that one deck dominates. Check these same rotations
without full tracing under an idle host before adding more seeds. Preserve
the original dispositions and count replays as diagnostics for the same seeds.
The Atarka pump assessment warning is tracked in
[PR-012](../Upstream-PR-Candidates.md#pr-012--unleash-fury-in-commander-development-play).

### Retained seed inventory

The [development history](../assessments/F4-E2-T1/development-seeds.json)
groups 70 reserved game seeds by evidence source. This includes game
`seed` fields across the retained assessment JSON files, the prompt-input
and reactive-source reviews and the earlier reservation in prepare_first_run.
It conservatively includes earlier formats. The observation sampler uses a
different domain. Keep private or unarchived game histories in additional
inventories. See the [owner history review](#owner-history-review) for the current scope.

The local history review added 23 distinct game seeds to the original 38.
It reconciled 1,074 raw trace headers and 2,079 manifest inputs, including
compressed and archived files. These are exposures with duplicates across
exports, not independent games. Preflight read all 1,074 raw headers and
1,911 standalone manifests directly. The wider inventory also checked bundled
inputs, nine earlier plan blocks and 23 child assignments. Empty outputs
(including writer-failure fixtures) contain no seed evidence. Check surrounding
launch records when available. The corrected pod review added 62798860865694.
The independent rotations added 253290263460188 and 263777206832326. All reservations cover Java's effective 48-bit aliases.

For a new plan include these values or effective aliases in `excludedSeeds`.
Pass one or more `--prior-inventory` files alongside prior plans and raw traces.
Each inventory has version COMMANDER_SEED_HISTORY_V1 and a nonempty `sources`
object mapping evidence labels to nonempty lists of signed Java longs.
Preflight only checks supplied histories. The published development examples
intentionally replay reserved seeds and cannot qualify as new samples.

```bash
python3 tools/commander-benchmark/schedule.py plan.json \
  --prior-inventory docs/Development/assessments/F4-E2-T1/development-seeds.json
```

### Pinned development replay

The [parent-verified summaries](../assessments/F4-E2-T1/pinned-development.json)
retain the first H/M pair separately from eight heuristic replays. Both used
the same five Forge module JARs and inventories, before the targeted Double
correction. Replay used just the control slots of two development H/H blocks,
one game at a time with full tracing off. The report retains the unused arm
as missing. These games add no independent seeds.

| Seed | Winners by rotation 0, 1, 2, 3 | Completed | Same starter as original |
| --- | --- | ---: | ---: |
| 173614750875403 | Ur-Dragon, Atarka, Ur-Dragon, Doctor | 4/4 | 4/4 |
| 26668192293484 | Ur-Dragon, Atarka, Emmara, unknown | 3/4 | 4/4 |

All four decks won at least once. Seven games completed. The final game
reached the 90-second gameplay deadline. Of the two original
games with a known winner, Emmara won its replay again. The Ur-Dragon won
the replay of the Doctor's victory despite the same starter. The dedicated
launcher, printing selection, tracing and background load differed. Some
replays shared resources with development checks. The higher completion
count cannot isolate tracing overhead or establish throughput. Preserve the
original six unknowns, keep this pod provisional and reassess power under the
corrected AI before freezing lists or budgets.

### Corrected heuristic rotations

The [corrected results](../assessments/F4-E2-T1/corrected-rotations.json)
cover eight serial controls with the same printings and Commander format
as the pinned development replay. All 32 seat registrations matched their
scheduled lists, Default profiles and disabled Monte Carlo settings. The
verified normal results recorded zero searches. Both blocks left their
candidate slots unplayed. The rotation report and outcome report agreed
on every disposition count. The archived plan reflects exclusions at launch.
Subsequent history review found no overlap with the fresh seed.

| Seed and opponent order | First players in rotation order | Winners in rotation order |
| --- | --- | --- |
| 26668192293484, order 4 | Ur-Dragon, Emmara, Atarka, Doctor | Ur-Dragon, Atarka, Emmara, unknown |
| 62798860865694, order 2 | Doctor, Atarka, Emmara, Ur-Dragon | Ur-Dragon, unknown, unknown, Atarka |

The replay matched all four previous starts and dispositions. Rotation 2
previously logged five missing Double lookups on Unleash Fury. No corrected
game logged that warning. A controlled lethal position remains the evidence
for the [targeting fix](../Upstream-PR-Candidates.md#pr-012--unleash-fury-in-commander-development-play).
The second block adds one development seed sampled with Python secrets.randbits(48).
Its order was drawn from the previously unused orders 1, 2 and 5 to vary
the neighbors. Neither block supplies paired policy evidence.

The three unknowns hit the 90-second game deadline. The replay's final game
logged three native evaluation timeouts. Two stack samples included PumpAllAi,
shouldPumpCard and combat prediction. The same rotation timed out before the
fix without those messages. Neither fresh-seed timeout logged them. Treat
the samples as a lead for F4-E4-T1-ST3 when calibration resumes. Check how
often native evaluation timeouts occur in both completed and censored games
before attributing cost to a particular effect or changing play.

**Pod decision.** Retain these four lists for development. Earlier traces
showed functional openings, board development and interaction from all four.
Each started twice here, and four of five wins went to the two Dragon lists.
The Doctor deck had no verified wins, with three unresolved games that
could change that assessment. Only one seed is new. Keep the matchup
provisional and check whether the Dragon advantage persists under comparable
completion rates on independent development blocks before selecting lists.
Preserve the original deadlines and outcomes. These runs predate resource
tree checks and shared the host with development work.

### Bracket and deck profile review

**F4-E2-T1-ST3, development only.** Use the Commander bracket system as the
primary filter for a comparable pod. Record the bracket guidance version,
the intended bracket and the curator's reasons for each exact list. Compare
the decks' game plans, speed, consistency, interaction, sequencing demands
and reliance on their commanders within that bracket. Keep these notes in
the benchmark records. They give pilots no additional opponent knowledge.

Forge already has a [CommanderBracketCalculator](../../../forge-gui/src/main/java/forge/deck/CommanderBracketCalculator.java).
It computes a **minimum** from curated lists of Game Changers, mass land
denial, extra turns, chained turns and two-card combinations. Its numeric
rules range from 1 to 4. It cannot establish deck intent, consistency or
competitive optimization. A minimum of 1 means no higher floor was
triggered. Do not automatically assign a deck to Bracket 1 on that basis.

For the [pinned control](../assessments/F4-E2-T1/resource-tree-check.json)
at revision f03b7f93135, verified the file and JAR hashes, loaded each seat
file with DeckSerializer after desktop initialization and called
CommanderBracketCalculator.calculate(deck). Each regular pool contained
100 cards, counting both partners and excluding planes. All four minima
were 1 with no listed matches. A separate positive control with Demonic
Tutor alone gave a minimum of 3 under these data files. This checks the
native lookup for the shipped revision. Review current bracket guidance
separately when selecting a pod.

| Development list | Plan and payoff | Interaction | Proficiency question |
| --- | --- | --- | --- |
| Doctor and Yasmin | Combine exile and cascade with counters or Keeper of Secrets damage. | Beast Within, Cryptic Command, Heroic Intervention | Does the pilot sequence mana and exile permissions to use its payoffs while they are available? |
| Emmara | Tap Emmara for tokens, then turn a wide board into lethal damage with Overrun. | Citywide Bust, Path to Exile | Does the pilot exploit tap outlets and preserve attackers for the finishing turn? |
| The Ur-Dragon | Fix five colors, use eminence discounts and build Dragon threats even before the commander enters play. | Crux of Fate, Fractured Identity | Does the pilot develop colors and deploy threats without waiting for the commander? |
| Atarka | Ramp into Dragons and time the commander's double strike for burst damage. | Beast Within, Vandalblast | Does the pilot preserve attackers and use combat tricks when they change lethal damage? |

**Review.** The shared minimum fails to distinguish these lists. Keep the
four provisional. Before a freeze, document expected speed and consistency
against the same guidance for all four, then compare all-heuristic openings,
interaction, plan execution and completion across fresh blocks. Flag a pilot
that repeatedly misses its own lines separately from a construction mismatch.
Retain matchup outcomes separately from both. A low win rate alone cannot
justify dropping a difficult deck. Recheck the profile and floor after a swap.

### December 2026 expectations and pod selection

**F4-E2-T1-ST3, source review.** Start with the game the pod wants to play.
Record that expectation before comparing lists. The
[December 14 update](https://magic.wizards.com/en/news/announcements/commander-brackets-beta-update-december-14-2026)
and [one-page chart](https://media.wizards.com/2026/images/daily/Commander%20Brackets_12.14.2026_Hsdj38dhhD.pdf)
supply the current defaults for this review. The [original Q&A](https://magic.wizards.com/en/news/announcements/introducing-commander-brackets-beta)
explains why an exceptionally strong list with zero Game Changers can still
belong at a stronger table. Use the December descriptions where the older
names, precon comparisons and combo guidance differ.

| Bracket | Experience the table expects | Approximate setup before losing | Game Changers |
| --- | --- | --- | --- |
| 1 Exhibition | Theme or novelty takes precedence, even at a cost in efficiency | 9 turns | None |
| 2 Battlecruiser | Low early pressure, focused plans and wins visible several turns ahead | 8 turns | None |
| 3 Clash | Consistent engines, frequent disruption and a developed position converted into a win over a turn or two | 7 turns | Up to 3, no Permanent Fast Mana |
| 4 High-Power | Explosive play and abrupt wins from little board presence | 5 turns | Up to 6 total, including at most 3 Permanent Fast Mana |
| 5 Unlimited | Victory is paramount. Includes cEDH and other highly optimized play | Any turn | Unrestricted |

The [format page](https://magic.wizards.com/en/formats/commander#brackets)
allows the table to agree on exceptions. Brackets 1–3 ordinarily avoid
intentional two-card loops, locks or wins and plans to take multiple extra
turns. Brackets 1–4 ordinarily avoid mass land denial. A single Time Warp
with a plan to recur it can matter more than the raw count. A combo made
possible by an opponent's stolen card says little about the original build.
Sol Ring is outside the Permanent Fast Mana category. Format legality is a
separate check, including for Unlimited.

#### What the benchmark should report

1. **Intended experience.** Save the guidance date, pod target, deckbuilder's
   intent when known, curator's reasoning and any agreed departures. Leave
   unknown intent open. Keep these notes outside pilot observations.
2. **List evidence.** Report matched cards and categories, plausible two-card
   lines, extra-turn recursion and land denial with reasons. Distinguish
   possible, intended and incidental interactions. Record conflicts for
   review without silently changing the declared bracket or game legality.
3. **Observed play.** For each deck, review early pressure, disruption,
   consistency and how much warning opponents had before a decisive play.
   Count each player's own turns before elimination separately from the
   winner's turns and the global turn number. Retain censored outcomes.
   Timing is descriptive. A slow pilot or an interrupted game can conceal a
   fast plan. Preserve the pilot, deck and matchup identities separately.

For Doctor/Yasmin, the Doctor Who theme alone tells us little about whether
theme displaced stronger choices. A useful first question is whether the pod
usually sees several turns of incremental pressure (Battlecruiser) or faces
consistent disruption followed by a quick conversion of an established
board (Clash). Compare the Doctor's exile payoffs, Emmara's token buildup,
the Ur-Dragon's discounted threats and Atarka's burst damage on those terms.
Last Night Together gives an extra combat. It does not give an extra turn.
An opposing spell cast through Etali can produce an incidental interaction.
Keep all four assignments provisional until the intended experience and
representative play agree or the curator explains the difference.

#### Version review and gaps

Compared the five category lists in the December article with the branch at
`052e0c23863`. They contain 59 distinct names versus 53 in Forge, with ten
additions and four removals. Matched the pinned main and commander sections
by name, normalizing Tergrid's double-faced spelling. All four 100-card
pools had zero Game Changers under both lists. That finding leaves the
bracket open. Earlier native minima describe the historical build only.

* **F4-E2-T1-ST3, before freezing lists.** Preserve the dated guidance and
  deck rationale alongside the exact rules snapshot. Recheck the difference
  between printed requirements and actual play after each proposed change.
  The previous [rotation](../assessments/F4-E2-T1/heuristic-rotation.json)
  ended at global turn 33 in one game while the players took 7–9 turns
  apiece. A single global cutoff would misrepresent the experience.
* **Forge maintenance, separate from qualification.** The
  [calculator](../../../forge-gui/src/main/java/forge/deck/CommanderBracketCalculator.java)
  tops out at 4 and distinguishes early and late combos. The
  [generator](../../../forge-gui/src/main/java/forge/deck/DeckgenUtil.java)
  skips filtering for a requested maximum of 4. The same gaps exist at
  [upstream 8942980](https://github.com/Card-Forge/forge/tree/8942980ab838742a6d0c4204b0a6dcbce7804572).
  Recheck both consumers before any rule update. The
  [December ban announcement](https://magic.wizards.com/en/news/announcements/commander-banned-and-restricted-december-14-2026)
  separately unbanned Griselbrand and Sylvan Primordial. Both remain in
  this branch's banned list and are absent from the
  [upstream banned list](https://github.com/Card-Forge/forge/blob/8942980ab838742a6d0c4204b0a6dcbce7804572/forge-gui/res/formats/Casual/Commander.txt).
  Reconcile that upstream change before testing lists containing either.

### Personal turns at elimination

F4-E2-T1-ST3 now has a [turn report](../../../tools/commander-benchmark/turn_report.py)
and [twelve reviewed games](../assessments/F4-E2-T1/personal-turns.json).
All twelve trace hashes, player lists, outcomes, global turn counts and
48 personal turn totals reconcile with the earlier rotation and varied
neighbor reviews. These are the same three development seeds using Default
heuristics and unpinned printings. The first four lack a recorded revision.

Each row below gives the first global turn with an observed elimination
and the number of personal turns ended by each player eliminated that turn.
The final column counts the winner's personal turns begun, including an
unfinished winning turn. A dash means an outcome is unknown.

| Seed | Rotation | First loss (global) | Eliminated on that turn (own turns ended) | Last observed global turn | Winner (own turns begun) |
| --- | ---: | ---: | --- | ---: | --- |
| 614738025139 | 0 | 40 | Emmara 10 | 46 | Doctor 13 |
| 614738025139 | 1 | 32 | Emmara 8 | 35 | Atarka 10 |
| 614738025139 | 2 | 37 | Doctor 9, Emmara 9 | 39 | Ur-Dragon 11 |
| 614738025139 | 3 | 27 | Emmara 7 | 33 | Atarka 9 |
| 173614750875403 | 0 | 27 | Emmara 7 | 33 | Doctor 10 |
| 173614750875403 | 1 | 36 | Doctor 9 | 42 | — |
| 173614750875403 | 2 | 27 | Doctor 6 | 28 | — |
| 173614750875403 | 3 | 47 | Doctor 12 | 48 | — |
| 26668192293484 | 0 | — | None observed | 40 | — |
| 26668192293484 | 1 | 30 | Doctor 7 | 37 | — |
| 26668192293484 | 2 | 26 | Ur-Dragon 6 | 34 | Emmara 10 |
| 26668192293484 | 3 | 30 | Emmara 7 | 37 | — |

The report binds engine player IDs to registered participants at
`GAME_STARTED` and uses the original participant order for snapshot arrays.
`firstLoss.participantId` identifies the first loss event. Check all seat
losses on that global turn for multiple eliminations. Count actual turn
owners, including consecutive turns. Forge can emit repeated turn ends
during cleanup. Credit at most one end per turn. First combat damage counts
positive damage received in combat. It excludes other damage and life loss.

In five of the six timeouts an elimination was already observable. Preserve
those observations and leave all six winners and draws unknown. In the
remaining timeout no elimination was seen through global turn 40. Across
the twelve games, the earliest combat damage in each game landed after
the recipient had ended two to five turns. The first eliminated players
had ended six to twelve turns. Emmara was among the first eliminated in
all four original rotations, then won a game with different neighbors.

**Review.** Keep all four lists provisional. The first loss shifted across
seating orders and seeds, and half the games were interrupted. Neither a
deck mismatch nor a seating effect can be isolated from these observations.
Before selection, F4-E2-T1-ST3 should recheck early pressure and recovery
from disruption under the pinned lists on independent development blocks
after F4-E4-T3-ST4 qualification. Record the agreed table experience and
review decisive plays with the curator. Damage timing alone cannot tell
whether a developing board gave opponents enough warning.

### Independent heuristic rotations

The [eight control games](../assessments/F4-E2-T1/independent-rotations.json)
complete the two remaining cyclic opponent orders under F4-E2-T1-ST3.
Each block used one freshly sampled 48-bit development seed after excluding
62 prior values. All four lists started once per block. These are two
independent seeds. No candidate games were played.

| Order / rotation | Starter | First loss (own turns ended) | Last global turn | Winner (own turns begun) |
| --- | --- | --- | ---: | --- |
| 1 / 0 | Atarka | Doctor 11 | 63 | Ur-Dragon 18 |
| 1 / 1 | Emmara | Emmara 7 | 37 | Ur-Dragon 11 |
| 1 / 2 | Doctor | Emmara 7 | 33 | Ur-Dragon 9 |
| 1 / 3 | Ur-Dragon | Emmara 9 | 38 | Timeout |
| 5 / 0 | Ur-Dragon | None observed | 33 | Timeout |
| 5 / 1 | Atarka | Emmara 10 | 56 | Ur-Dragon 16 |
| 5 / 2 | Doctor | Atarka 8 | 36 | Ur-Dragon 10 |
| 5 / 3 | Emmara | Emmara 8 | 40 | Atarka 12 |

**Conditions.** Serial regular Commander with four Default heuristic
pilots, full CLI tracing and a 90-second game limit. A separate process
boundary allowed 120 seconds with eight seconds for cleanup. The CLI
reported both timeouts despite clean process exits. Its forced draws
stay unknown. Both logs show interrupted waits for AI evaluation. These
stacks identify the caller waiting at the deadline. They cannot isolate
the expensive operation. F4-E4-T1-ST3 retains timeout calibration.

The schedule identifies controls. The configuration digest binds the
preparation inputs. The direct CLI launches have separate log and process
hashes and lack paired campaign receipts. The supplied revision identifies
the checkout at launch. The jars came from existing compiled classes and
the trace reports an unknown dirty state. The four lists and printing
inventories matched the corrected rotations on reload. The eight resource
trees matched the prior snapshot. Inputs verified again after play. Use
observed turn events for this table. The [text formatter](../Upstream-PR-Candidates.md#pr-013--multiplayer-outcome-text-assumes-two-players)
rounds half the global count upward.

**Play review.** All 32 seats played one land on each of their first
three turns. Emmara was first eliminated in five games. In order 1
rotation 2, Flameblast Dragon entered and dealt seven to Emmara on turn
27. In order 5 rotation 2, the Doctor had begun one to five intervening
turns since each of the six sources of combat damage on turn 36 entered.
These counts describe the creatures already in play. They cannot measure
available answers or how foreseeable a lethal attack was.

In order 5 rotation 1, Citywide Bust destroyed seven permanents controlled
by the Ur-Dragon. The next spell from that seat was Territorial Hellkite.
Hour of Reckoning later destroyed three more, followed by Scion of the
Ur-Dragon. A Palace Siege trigger preceded Emmara losing two life and
leaving the game. Earthquake took Atarka from two to zero in both games
where the Ur-Dragon won from seat four. In order 1 rotation 0 the
Ur-Dragon pilot never cast its commander.

**Review.** Both Ur-Dragon starts timed out. The other six games gave
five wins to the Ur-Dragon and one to Atarka. The seed, order, matchup
and pilot effects cannot be separated here. Keep this as a diagnostic
pod. Before making a matched-power recommendation, address F4-E1-T11.
On seed 263777206832326, March of the Multitudes returned from stack to
hand after failed payment in rotation 1 (events 2723–2802) and rotation 2
(events 4353–4362). In the latter it later reached STACK_ADDED on turn
33. These failed attempts are absent from completed casts. Retain both
original outcomes and check the same positions after any fix. Review
the intended table experience with the curator before freezing lists.

### Convoke payment review

The [two replays](../assessments/F4-E2-T1/convoke-replays.json) repeated
seed 263777206832326, order 5, rotations 1 and 2 at `20d1c23920c`.
Only ComputerUtilMana.class changed in the prepared AI jar. Other class
and resource contents were checked against the original launch. Both
games used the same CLI settings as before. The original game outcomes
remain in the independent review.

The opening digest covers the sorted player IDs with each mulligan count
and ordered final hand names. The prefix digest covers selected events
through March moving to the stack. For zone changes, taps, player damage,
life lost, turn starts and ends, land plays and stack additions, it hashes
ordered arrays of event type, turn, player ID, source or card name, amount,
tapped flag and destination and origin zone names. Absent fields use null.
A matching prefix checks those facts only. Timing, decision internals and
other game state can still differ.

In rotation 1 both games began with the same hands. On turn 20 the original
Saproling blocked Snapcaster Mage and died. In the replay it survived
without blocking. On turn 24, Emmara, the Saproling and six lands paid
for March at X=5. The spell resolved. The original payment lacked that
second creature. The replay timed out at global turn 57. Keep its outcome
unknown. The [controlled tests](../../../forge-gui-desktop/src/test/java/forge/ai/AiConvokeTest.java)
isolate the effect of a single convoker alongside six lands.

In rotation 2 the hands again matched. The draws had diverged by turn
25. On turn 29 the same four creatures tapped in both games. The original
payment at combat end still needed one mana and failed. The replay paid
in full at attacker declaration and resolved March for X=1. It timed out
at global turn 37. Both amended games reached the 90-second CLI deadline
and exited cleanly. Neither provides another win or a natural draw.

**Review.** The isolated tests establish the duplicate tap and the two
replays demonstrate successful casts. The same seed and opening hands
do not guarantee an identical intervening game. Preserve the originals,
avoid inferring a change in win rate, and keep deadline variability under
F4-E4-T1-ST3. For F4-E2-T1-ST3, the unresolved question is the intended
pod experience. The two Dragon lists converted developed boards into wins
after disruption, sometimes with immediate damage from a new creature.
Review the Doctor/Yasmin list against Clash expectations first. Agree
whether to keep this matchup or try different opponents before committing
to a bracket or freezing a split.

## Clash development and field testing

**F4-E2-T1-ST3 decision.** Target the [December Clash experience](#december-2026-expectations-and-pod-selection)
in four-player regular Commander. Start with manual snapshots. Use official
precons for regression, bracket-specific EDHREC averages for comparable
candidates and individual lists for specific decks. The owner's Doctor/Yasmin
list is the first learning target. Keep the previous two-Dragon pod available
to reproduce its results. Automated retrieval is deferred.

**F4-E2-T1-ST6.** The [snapshot review](../assessments/F4-E2-T1/clash-2026-12-18/README.md)
covers 16 revisions across 12 commander families. Check for identical
playable pools across differing auxiliary sections during partition review.
Preserve each list's source, retrieval date, exact file,
canonical deck and printing digests, commander family and bracket review.
A changed list gets a new revision. Identical card pools with different
printings retain the same canonical deck ID. Verify sections, quantities,
40 starting life, both native format checks and explicit printings on reload.
Record the guidance date separately. EDHREC's classification is automated
and an average can combine cards its contributors never played together.
Keep these curation facts outside pilot inputs.

### What each comparison measures

| Question | What changes | What stays fixed |
| --- | --- | --- |
| Can the four strategies function together? | Development seeds, seats and neighbor order | Average Doctor/Yasmin, Atarka, Emmara and Y'shtola with the same heuristic settings |
| How does the owner's build play in that pod? | Replace only the average Doctor list | Three opponents, pilot settings, deadlines and matched development assignments |
| Does a proposed card swap help against familiar decks? | One specified substitution in the owner's list | Same focal pilot, opposing revisions and pilots, paired seeds, seats and time limits |
| Does a pilot improve in a familiar pod? | Only the focal policy | Exact focal deck, opponent lists and pilots, resource rules and paired assignments on fresh seeds |
| Does it play a wider field well? | Opponent lineups between blocks | The same frozen distribution and paired assignments for both focal policies |
| Does it transfer to unfamiliar strategies? | Separately reserved opponent families | Frozen policies and evaluation rules, with no tuning on that test |

The initial lineup is a development proposal. Watch for flying damage that
Emmara cannot contest, disruption of the Doctor's exile engine and whether
Y'shtola can sequence interaction. Check actual use of the cards and recovery
from removal. Review Isshin as a possible alternative to Atarka if flying
consistently dominates. Record the reason and keep the original results.
A whole-list substitution cannot isolate one card or measure pilot improvement.

### Familiar opponents for card testing

**F4-E3-T2.** Preserve the original use case of testing changes to the
owner's deck against well-known opponents. A challenging matchup can be
useful here even if it falls outside the preferred balance range for pilot
development. Choose the lineup before testing the swap. Report the change
within that lineup separately from performance across a broader field.

The [eight earlier controls](../assessments/F4-E2-T1/independent-rotations.json)
included Atarka, World Render as commander of Draconic Destruction and
also in The Ur-Dragon's main deck. Attribute plays by seat and controller.
Atraxa, Praetors' Voice is a separate candidate and was absent from those
games. Preserve the exact precon revisions when reproducing that matchup.

**F4-E2-T1-ST3 play review.** Check the hypothesis that the heuristic
pilot executes Dragon attacks more reliably than the Doctor's engine.
Atarka grants double strike on attack. Yasmin requires timing an activation
and using the exiled card before permission expires. Check mana, available
plays and end-step untaps before classifying a missed opportunity. A swap
can help the current pilot while offering less to a pilot that sequences
those actions differently. Report which pilot produced each result.

### Development balance review

Use these provisional ranges for each deck's wins among verified natural
results, including draws in the denominator. Show counts by seat and starter,
independent blocks, uncertainty and unknowns alongside the rate. With W wins,
U unknowns and N assigned games, the assigned rate can range from W/N to
(W+U)/N. Leave an empty denominator undefined. A small or inconclusive sample
calls for review of individual games before drawing strength conclusions.

| Completed win rate | Review |
| --- | --- |
| 20% through 30% | Preferred range. Still check execution and game experience. |
| 15% to below 20%, or above 30% through 35% | Check for a disadvantage or advantage specific to the lineup. |
| Below 15% or above 35% | Investigate persistent imbalance, pilot errors, timeouts and engine failures first. |

These are diagnostic flags only. Never drop a list on win rate alone, tune
opponents to compensate for a weak pilot, or use these ranges as learning
targets or improvement thresholds. Review personal turns before elimination,
threat conversion, interaction and whether each plan actually operated.

### Proposed independent development review

**F4-E2-T1-ST3, proposed sampling only.** Use six fresh development seeds,
one per permutation of the three opponent positions. Randomly pair seeds
with permutations before play. For each pair, rotate the Doctor through
all four seats and repeat the same assignments with Isshin replacing Atarka.
Alternate which lineup runs first. Use one build and deadline policy,
Default heuristics at all seats and Monte Carlo off.

**Schedule review.** Use only the control slots of the two H/H development
plans, as in the [Isshin comparison](#isshin-matchup-check). The scheduler
also generates candidate slots. Leave those unplayed and outside the planned
48 controls. Running both arms would double the workload. An in-memory
check with previously exposed placeholder seeds verified 24 distinct
arrangements per lineup, each deck in each seat six times. All 24 pairs
matched by seed and rotation with exactly one seat substituted. No new
seed was assigned and no game was played.

Report completion, starts, personal turns, mana development, deployment
of both partners, spells from outside hand, interaction, recovery and
wins by lineup. Review opening-hand divergence and whether the pilot
executed the plan before attributing differences to deck strength.
Each opponent order has only one seed, so this screen cannot isolate an
order effect or certify balance. If evidence stays inconclusive, retain
the challenge designation and record what remains uncertain.

### Field and matchup follow-up

**F4-E2-T2.** Seat rotation varies position within one pod. To vary the field,
preselect complete opponent triples and their weights, then pair both arms
within each block under the existing seat rules. Report performance for each
lineup as well as the weighted field, including weak matchups. Keep fixed-pod,
rotating-known and unseen-family results separate. Previously reviewed lists
and their close variants belong to known families. Reserve genuinely new
families before development or model selection for any unseen-family claim.

**F4-E3-T2.** A deck may benefit from another opponent answering a shared
threat. Retain all four identities when comparing matchups. Treat associations
between a card being drawn or cast and winning as leads, since surviving
longer creates more opportunities to see cards. Test a proposed swap with
matched deck revisions, pilots and opposing lineups on fresh blocks. Keep
exploration separate from confirmation and report uncertainty for each claim.

**Decision review.** The fixed pod can support a familiar-matchup claim only.
The current one-pod schedule remains sufficient for that question. Pool
weights, family isolation and card experiments need the later tasks above.
No pilot receives a hidden decklist, and no evaluation split is frozen.

### First matched Clash block

**F4-E2-T1-ST3 development evidence.** The [eight control games](../assessments/F4-E2-T1/clash-controls.json)
use the first four [snapshot lists](../assessments/F4-E2-T1/clash-2026-12-18/README.md)
and then replace only the Doctor list with the owner's revision. We sampled
one 48-bit seed with Python secrets.randbits, excluding the previous 64
reservations. Both lineups intentionally share seed 80751215571238 and
opponent order 1 from secrets.randbelow(6). Reserve its effective aliases.
We used the control slots of each development H/H plan and alternated which
list ran first across rotations. There were no policy pairs.

| Focal seat | Starter | Average Doctor pod winner | First loss (own turns ended) | Owner Doctor pod winner | First loss (own turns ended) |
| --- | --- | --- | --- | --- | --- |
| 1 | Doctor | Doctor, turn 41 | Emmara (8) | Atarka, turn 38 | Emmara (7) |
| 2 | Emmara | Y'shtola, turn 34 | Doctor (6) | Atarka, turn 38 | Emmara (7) |
| 3 | Y'shtola | Y'shtola, turn 36 | Emmara (6) | Y'shtola, turn 30 | Emmara (6) |
| 4 | Atarka | Y'shtola, turn 31 | Emmara (6) | Y'shtola, turn 29 | Emmara (6) |

The table uses global turn numbers for finishes. All eight completed
normally. Seat 1 began every game. The three opponents' final opening
hands matched by card multiset across all four pairs. Each opponent had
four distinct opening hands across rotations. We checked the recorded
seed, seat order, trace continuity, four shuffles before GAME_STARTED,
activity totals, outcomes and process exits. Both inspected pods matched
their printing inventories. All observed moves to the stack followed by
a departure had a corresponding spell addition. This is a limited check
for failed casting attempts.

**Execution limits.** Serial Default heuristic pilots, MC off, 1 GiB Java
heap, 90 seconds in game, 120 seconds per process and eight for cleanup.
The direct CLI reported revision 25669947b97 and unknown dirty state. The
prepared classpath matched the snapshot, including the convoke fix. The
configuration digest uses revision, classpath digest, resource trees,
ordered inventory records, the three limits, profile, MC and full trace
settings. The launch process and log hashes are separate. Diagnostics and
tests shared the host during some games. These results cannot establish
hardware costs or serve as paired campaign receipts.

**What the pilots did.**

- The average Doctor cast the Doctor in three games and spells from exile
  eight times across the four games. In the win, Atarka eliminated Emmara
  and Y'shtola. Keeper of Secrets and two Spawn tokens then dealt the last
  12 damage to Atarka. An elimination count alone would miss that outcome.
- The owner's pilot cast the Doctor once across four games. In seat 1 it
  used both Yasmin lands and cast Ponder and Sol Ring from exile on turn
  21. It eliminated Emmara on turn 29 and lost on turn 36 after Atarka
  dealt 26 damage. In seat 2 Yasmin exiled Scalding Tarn during Atarka's
  lethal combat. There was no subsequent main phase for that player.
  The other three games contain both affordability and main-phase timing
  rejections for the Doctor. Neither assessment proves a superior legal play.
- Y'shtola won three games with the average Doctor and two with the
  owner's list. In rotation 2 her damage triggers contributed to Emmara's
  first loss on turn 25 in both games. Atarka won two games against the
  owner's list and also eliminated the average Doctor with commander
  damage in rotation 1.
- Emmara was first out in seven games despite making a land play on each
  of her first three turns in all eight. Counted commander-name triggers
  ranged from zero to two per game. In rotation 0 the average pod saw
  three Emmara casts and zero such triggers. Examine removal, tap outlets
  and attack opportunities before attributing this to the list or pilot.

**Review.** Five wins for Y'shtola and seven early losses for Emmara flag
the lineup for investigation. One seed and one neighbor order cannot
qualify its balance. Preserve all eight games before the permission fix.
The next check should vary development seed and neighbors on the corrected
build and review how often the two Doctor builds and Emmara can execute
their plans. Keep the opponents fixed across the two builds within a block.

### Permission replay

The [diagnostic replay](../assessments/F4-E2-T1/clash-permission-replay.json)
reused average rotation 0, inspectors, settings and seed. Only
ComputerUtilAbility.class changed in the AI JAR. Final opening card
multisets and mulligan counts matched. The three turn 25 decisions each
contained one Twelfth Doctor cast under Yasmin's permission, down from
two. Across the trace a search for a repeated adjacent source attribution
in main-phase candidate descriptions fell from eight hits to zero. The
[PR-015 tests](../Upstream-PR-Candidates.md#pr-015--repeated-play-permissions-in-ai-candidates)
exercise the underlying ability choices directly. Text alone cannot prove
candidate equivalence.

Both games finished normally. The replay ended on global turn 49 with
Emmara winning. The original Doctor win on turn 41 remains in the first
block. These paths diverged even before the three inspected decisions.
The change in winner cannot be attributed to removing duplicate evaluations.

### Reversed Clash lineup

The [second control block](../assessments/F4-E2-T1/clash-reversed.json)
used T12's replay AI JAR on checkout e7ed47ecd70. The other JARs, 90-second
game deadline, 120-second process limit, deck snapshots and heuristic
settings were unchanged. We reversed the opponents to Emmara, Y'shtola,
Atarka and sampled fresh seed 108907648912180 with secrets.randbits(48)
after excluding 65 prior seeds. The two plans share this seed intentionally.
Seat 3 started each game. All twelve opposing final opening hands matched
within their pairs. Activity, process and terminal records reconciled.
Some games shared the host with native tests. This remains development play.

| Doctor seat | Starter | Average pod result (global turn) | Owner pod result (global turn) |
| --- | --- | --- | --- |
| 1 | Y'shtola | Y'shtola (34) | Timeout (42) |
| 2 | Emmara | Atarka (44) | Timeout (49) |
| 3 | Doctor | Atarka (43) | Atarka (33) |
| 4 | Atarka | Atarka (49) | Y'shtola (47) |

Both interrupted games retain unknown outcomes. In seat 1 the owner's
Doctor was already eliminated on turn 34. In seat 2 only Emmara had lost.
Keep these observations separate from the win measure. F4-E4-T1-ST3
retains the runtime question. Both schedules have only one independent
block, with seed, neighbor order and binary changed together since the
first review. Do not pool builds or attribute differences to T12.

**Pilot review.** The average list cast the Doctor in all four games
and the owner's list in two. In the two interrupted games the Doctor's
observed main-phase assessments from Command included first-main
timing rejections and second-main affordability rejections. Those labels
describe the heuristic. They cannot establish that an earlier cast would
have been legal or better. Emmara was first eliminated in five of eight,
including both timeouts. In both seat 1 games she was cast twice yet
began no turn on the battlefield before elimination. Check actual removal
and the timing of tap outlets before changing her pilot.

**Priority change.** Three owner games (rotations 0, 1 and 3) logged
two, one and two pairs of missing Double warnings for Thrakkus the
Butcher. Rotation 3 completed. Investigate the attack trigger prediction
under F4-E1-T13 before using the pod for further qualification. Keep both
original timeouts. There is no evidence tying them to this warning.

### Thrakkus forecast review

The [separate replay](../assessments/F4-E2-T1/clash-thrakkus-replay.json)
reused owner rotation 3 of the reversed lineup. Only ComputerUtilCombat.class
changed in the AI JAR. Deck and printing inspection, resource trees, starter,
all final opening hands and mulligan counts matched. Thrakkus attacked
with Goldspan Dragon on global turn 21 in both games. The doubling resolved
at event 2453 in each. The next Thrakkus attack was on turn 29 originally
and 25 in the replay. Atarka won the replay on turn 53. Keep Y'shtola's
original turn 47 win in the block. One replay cannot identify why the
games diverged.

Both runs logged two pairs of missing Double warnings. The native forecast
tests demonstrate an incorrect estimate but do not explain those messages.
Trace the remaining lookup before returning to opponent selection.

**ST2 verification.** On a temporary diagnostic build both calls originated
in PumpAi.doTriggerNoCost. The [uninstrumented verification](../assessments/F4-E2-T1/clash-thrakkus-confirmed.json)
changed only PumpAi.class from the forecast replay. Both opening digests,
the starter, both Thrakkus attack groups, and both doubling resolution events
(2453 and 3159) matched the forecast replay. Atarka again won on turn 53.
The four Double warning lines fell to zero. All reuses of this assignment
remain development diagnostics. This closes T13 without changing any
original outcome or explaining the two separate timeouts.

### Pilot and matchup review across the Clash blocks

Each row covers four assigned games, including partial evidence through
the timeouts. Keep the [original](../assessments/F4-E2-T1/clash-controls.json)
and [reversed](../assessments/F4-E2-T1/clash-reversed.json) blocks separate.
Rechecked both blocks against the raw traces. Counts of spells and lands
from exile include all permissions. The Doctor column counts games with
at least one cast of The Thirteenth Doctor.

| Block and Doctor list | Doctor | Yasmin activations | Exile spells / lands | Emmara casts / tap triggers | Emmara first out | Atarka hit Emmara on her loss turn |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Original average | 3 | 4 | 8 / 3 | 7 / 4 | 3 | 3 |
| Original owner | 1 | 3 | 4 / 2 | 5 / 6 | 4 | 1 |
| Reversed average | 4 | 4 | 8 / 0 | 10 / 3 | 2 | 3 |
| Reversed owner | 2 | 4 | 8 / 2 | 8 / 3 | 3 | 2 |

**Removal and tap opportunities.** In reversed rotation 0 Magmaquake
dealt three damage in the average game and two in the owner game. Both
Emmaras entered on turn 16 and went to the graveyard on turn 18. Neither
survived to begin another turn after the recast. In original average
rotation 3 Emmara began three turns in play without tapping. Her player
cast Mondrak, Loyal Guardian and Camaraderie on those turns. Those spells
supply no tap outlet. An unused attack by itself cannot show whether
attacking into the available blockers was worthwhile. The Atarka column
records combat damage on the global turn of the loss, including games
where Emmara was eliminated later than another player.

**Yasmin.** Follow the card ID from Library to Exile during her resolution,
then check the spell or land play by the same player. In reversed owner
rotation 1 Frontier Bivouac went into exile at event 8619 and was played
at 8798 before the timeout. In rotation 2 Memory Worm (2579 to 2781),
Nature's Lore (3324 to 3388) and Dreamroot Cascade (4411 to 4503) were
all played. The first two spells preceded the Doctor's entry on turn 25.
Team TARDIS resolved at 3852 and 4561. A land play does not trigger Paradox.
In reversed owner rotation 0 Etali let the Doctor player cast Y'shtola's
Sigil of Sleep (5146). It triggered on damage and left play when the Doctor
player lost. This accounts for an exile cast with no Yasmin activation.

**New gap.** Reversed average rotation 2 chose a Forest from hand with a
Mountain from Yasmin also offered at event 3386. Color needs can affect that
choice. On turn 29 Surge of Brilliance from Yasmin (exile event 4513)
received a timing rejection at 4558 and DrawAi reported TargetingFailed
at 4716. Surge has no targets. That result also covers declining a zero
draw. Check whether the estimate counts the prospective spell itself under
F4-E1-T14 before drawing a conclusion about the pilot.

### Surge forecast review

The [diagnostic replay](../assessments/F4-E2-T1/clash-surge-replay.json)
reused the reversed average rotation 2 assignment. Only DrawAi.class was
changed from the original AI JAR. This isolates T14 from the combat changes.
Deck inspection, starter, opening hands and mulligans matched. So did the
entire recorded observation for second-main decision `2:1321`. The
first-main timing rejection remained. In the second main the assessment
changed from TargetingFailed to CantAfford. The Doctor player had just cast
Charred Foyer. Only Temple of Mystery remained untapped among their lands.
Both decisions passed priority. Atarka won both games on global turn 43.
The [native casts](../Upstream-PR-Candidates.md#pr-017--surge-of-brilliance-before-casting)
show why the count matters in a position with enough mana. This replay
does not establish that the player could have cast Surge at that decision.

**ST3 priority.** Retain Atarka, Emmara and Y'shtola as familiar development
opponents. Both builds show pressure on Emmara from multiple sources. The
evidence does not isolate flying as the sole cause. Before changing any
opponent, check the owner's list once in every seat on the combined build.
Use one fresh development seed, uniformly sampled neighbor order and the
same heuristic and deadline rules. Keep the four controls separate from
the earlier list comparison. Review actual threats, use of commanders and
failures before deciding whether to test the proposed Isshin alternative.

### Combined build owner controls

The [four fresh controls](../assessments/F4-E2-T1/clash-owner-combined.json)
used checkout 6315644b565 and the verified Thrakkus AI JAR with DrawAi.class
from T14. Inspection and all pinned printings matched. We sampled
116477620136340 via secrets.randbits(48) excluding 66 previous effective
seeds. The uniform secrets.randbelow(6) draw gave order 3 again. Seat 1
started all games. Keep these owner-only controls separate from the
two earlier list comparisons. All four traces began with four shuffles
before GAME_STARTED. Activity and starter counts reconciled. None of
the 357 observed command-zone spell groups repeated and there were no
missing Double warnings or observed spell stack departures without a cast.

| Doctor seat | Starter | Result on global turn | First loss | Owner spells cast |
| --- | --- | --- | --- | ---: |
| 1 | Doctor | Emmara on 35 | Doctor on 30 | 6 |
| 2 | Atarka | Atarka on 40 | Emmara on 36 | 13 |
| 3 | Y'shtola | Timeout on 31 | None observed | 11 |
| 4 | Emmara | Y'shtola on 39 | Emmara on 34 | 10 |

- Seat 1 saw six Emmara tap triggers. March of the Multitudes was cast
  for X = 11 (5399) and resolved (5605). Both Atarka and Y'shtola played
  four lands and neither cast their commander.
- In seat 2 Yasmin exiled Birds of Paradise (2666). Keeper of Secrets
  resolved (2783) and its damage ability resolved (2896) before Birds
  entered (2902). Thrakkus resolved at 4889, 6344 and 7348. Atarka dealt
  24 commander damage to Y'shtola in the last combat.
- In seat 3 Yasmin's recorded trigger was cascade (4391). The Doctor's
  Paradox resolved for Yasmin from Command, Nature's Lore from exile and
  Cryptic Command from the graveyard (4371, 4427, 5955). The CLI reached
  its 90-second limit. The trace and game result both say TIMEOUT. The
  process exited cleanly within the 120-second outer limit. Both process
  timeout flags are false because the outer supervisor did not terminate
  the child. The forced draw text is not a natural result.
- In seat 4 Laelia's attack exiled Hidden Nursery (4532) and it entered
  from exile (4589). The owner never cast Yasmin. Skyshroud Claim resolved
  from the graveyard after Snapcaster Mage (6478).

**Decision.** Keep this familiar lineup for development. Emmara converted
a board into a win and the Doctor's non-hand interactions operated. The
results give no reason to replace Atarka solely for flying damage. The
owner has no observed win here. With one unknown in four assignments the
possible assigned win fraction is 0 to 25 percent before sampling
uncertainty. The opponents each won one of three completed games. This
is one independent seed on the combined build. It cannot certify balance,
pilot quality or reliability. Keep Isshin for a separate matchup check
if repeated comparable games show one-sided flying pressure. Check
completion on the owner workload before investing in more opponent
comparisons. Preserve the fixed lists for regression in either case.

### Local exposure audit after the owner controls

**F4-E2-T1-ST3 local review at 8c874040984.** The [development inventory](../assessments/F4-E2-T1/development-seeds.json)
has 67 distinct effective Java seeds. Recursively scanning 697 assessment
JSON files found 256 integer fields named `seed` with 39 distinct effective
values. All but 732629 were reserved. That value drives Python Random in
[study_intervals.py](../../../tools/commander-benchmark/study_intervals.py)
for synthetic outcomes. It never launched a Forge game. Keep it outside
the game inventory.

Rebuilt all five Clash schedules with build_schedule and matched their plan
digests, control IDs, seeds and ordered seat deck hashes. All 20 distinct
control trace hashes and the four documented replay hashes matched local
raw files. Each replay links to the original control hash and seed. All 26
available Clash trace headers passed audit_seed_history, including two
additional attempts to diagnose the Thrakkus caller. These exposures use
just three game seeds. The paired lists intentionally share their block
seed. Keep the whole block and all derivatives in development even if
a replay produced a different winner.

For each of the [16 snapshots](../assessments/F4-E2-T1/clash-2026-12-18/inventory.json)
the file hash matched. Grouping names and summing quantities per section,
then hashing the sorted name/count records with schedule.digest, reproduced
16 distinct canonical 100-card lists in 12 known families. Including the
ten planes reproduced the archived owner's earlier registration hash.
Omitting Planes reproduced the regular pool exactly. Treat both registrations
as one exposed playable pool for regular Commander. Known variants sharing
a family cannot become unseen by changing a printing or a few cards.

**Remaining gates.** Before assigning any calibration or evaluation seeds,
include additional local or private plans, raw headers, input manifests
and seed inventories in the [preflight](#preflight-command). Record the
scope of any unavailable history. The audit covers this checkout and the
Clash diagnostics available here. It cannot establish isolation from other
machines. No evaluation plan, held-out family or training partition is
created by this check.

### Fixed pod review after the deadline block

**F4-E2-T1-ST3.** Keep the owner Doctor/Yasmin, Atarka, Emmara and
Y'shtola lists for familiar development games. Leave power qualification
open. The [seat review](../assessments/F4-E2-T1/clash-pod-review.json)
reconciles 28 assignments on four seeds before T16, T17 and T15. Each
row has one independent seed. Paired rows within a block share it.
The table uses Doctor seat order 1 through 4. D means Doctor, A Atarka,
E Emmara, Y Y'shtola and ? unknown. H is heuristic, M focal search.
The receipt retains the schedule's original A through D labels.

| Block | Doctor list and policy | Starters | Winners | Doctor wins / natural results | Assigned Doctor range |
| --- | --- | --- | --- | --- | --- |
| Original | Average H | D E Y A | D Y Y Y | 1 / 4 | 25% |
| Original | Owner H | D E Y A | A A Y Y | 0 / 4 | 0% |
| Reversed | Average H | Y E D A | Y A A A | 0 / 4 | 0% |
| Reversed | Owner H | Y E D A | ? ? A Y | 0 / 2 | 0–50% |
| Combined | Owner H | D A Y E | E A ? Y | 0 / 3 | 0–25% |
| Deadlines | Owner H | Y E D A | Y E A A | 0 / 4 | 0% |
| Deadlines | Owner M | Y E D A | Y A Y A | 0 / 4 | 0% |

Ranges allocate unknowns in either direction before sampling uncertainty.
One outcome moves a complete row by 25 points. These rows cannot resolve
the preferred 20–30% range. Builds, tracing and launch conditions differ.
The two deadline rows use the same Java classpath as Combined. The search
row includes the two games with [picker errors](Commander-Runner-Qualification.md#search-fallback-review).
Exclude diagnostic replays from these counts. The one Doctor win during
timeout diagnosis cannot change the table.

**Why the owner did not cast the Doctor.** Six of the twelve traced
owner games had no recorded Doctor cast, including two interrupted games.
Revalidated those six trace hashes, participant mappings and outcomes.
For each main-phase selection by that player, match spell candidates
by name and Command origin. Count a decision once even when it evaluated
the same commander twice before the play-permission correction.

| Phase | Decisions | With Doctor | Candidate rows | No Doctor assessment | Result whenever observed |
| --- | ---: | ---: | ---: | ---: | --- |
| First main | 110 | 62 | 90 | 48 | PermanentCreatureAi declined on phase |
| Second main | 96 | 67 | 96 | 29 | Cost check failed |

PermanentAi generally waits until the second main phase.
AiController.canPlayAndPayForFace can return on this preference before
testing payment. A phase decline supplies no evidence of affordability.
A missing candidate supplies no evidence of illegality.

- In original owner seat 2, event 1424 recorded four untapped lands
  including Dreamroot Cascade, Rockfall Vale and Rejuvenating Springs.
  The AI deferred the Doctor and selected Wreck and Rebuild. It went
  on the stack at 1466. Only Rejuvenating Springs was untapped at the
  second-main cost decline at 1569.
- In original owner seat 4, event 1056 showed Steam Vents, Ominous
  Cemetery and Rogue's Passage. None of those lands supplies green
  for the Doctor's {1}{G}{U}. The AI selected Think Twice.

The evidence supports investigating sequencing and color access first.
It does not establish a faulty payment check or that casting earlier wins.
Emmara converted threats into wins on the two latest heuristic blocks.
Both Y'shtola and Atarka remain threats. Swapping only the flying deck
would leave the timing question unresolved. Keep Isshin in reserve and
retain the same opponents while checking the focal policy.

### Precombat decisions before an uncast Doctor

**F4-E2-T1-ST9.** The [action audit](../assessments/F4-E2-T1/clash-sequencing.json)
matched each of the six source hashes and mapped actors through GAME_STARTED.
Of 62 first-main decisions that assessed the Doctor, 55 passed and seven
selected actions. Each of the seven has a successful execution, an uncopied
stack addition and a resolution linked by decision, action and stack IDs.
Each had a later second-main Doctor cost decline in the same turn. One of
the 55 passes had no further second-main Doctor assessment that turn.

- Farseek and Preordain began with two lands and one land respectively.
  Wreck and Rebuild removed Relic of Legends. Impending Flux was cast
  from hand. Ponder was followed by Yasmin from Command before the next
  observed Doctor decline. Spending mana here does not demonstrate a
  sequencing error.
- In reversed owner seat 1 on turn 15, decision 0:537 at event 1505
  chose Rogue's Passage. Its target was Kami of Whispered Hopes, card
  15, the only friendly creature. The AI tapped the Passage at 1511
  and the Kami at 1556. The stack entry at 1562 records the Kami as
  both target and mana source. The effect resolved at 1590 without
  fizzling. No creature attacked at 1602. No permanent remained untapped
  at the Doctor cost decline at 1620.
- On turn 31 the Passage instead targeted Alien Warrior Token 410.
  Four lands paid. The token and Etali attacked. Etali's trigger at
  5098 led to three casts from exile at 5124, 5134 and 5146. The Doctor
  was absent. This illustrates a possible benefit of earlier deployment
  alongside the cost of giving up another play. It cannot establish
  the outcome of a different sequence.

Investigate the attacker's use for payment before changing general
commander timing, the pod or the Doctor's card script.

### Rogue's Passage payment replay

**F4-E1-T18.** The [isolated replay](../assessments/F4-E2-T1/clash-passage-replay.json)
used the reversed build with only ComputerUtilMana and AiCostDecision
replaced. Verified the deck files, format, printings, resource and
classpath hashes before play. The player's observations at original
event 1505 and replay event 1507 matched exactly. The AI now reports
CantAfford for Passage because the plan needs Kami untapped to attack.
The engine still permits the payment. The player passed and declared
no attackers. Kami subsequently helped cast Iraxxa from hand at 1595,
which resolved at 1623. Y'shtola won on turn 45. Retain the original
timeout. Scanning 20 original full traces and this replay found ten
uncopied first-main Passage activations, only one with its target
among the mana sources, in the original game. The replay had none.

### Repaired owner block

**F4-E2-T1-ST10.** The [development receipt](../assessments/F4-E2-T1/repaired-owner-block.json)
records the production class changes at `adaaa10bb84`, fresh inspection,
schedule, eight attempts, deadlines and activity. Verified the classpath,
eight resource trees and four unchanged registrations including printings.
Sampled seed 234324971772893 after excluding 68 prior reservations, opponent
order 1 and control first. Ran serially. Physical seat 4 started throughout.

| Doctor seat | Starting deck | Heuristic winner | Search winner | Search disposition |
| --- | --- | --- | --- | --- |
| 1 | Emmara | Atarka | Atarka | Normal |
| 2 | Y'shtola | Y'shtola | Atarka | Normal |
| 3 | Atarka | Atarka | Unknown | Game timeout |
| 4 | Doctor | Atarka | Unknown | Game timeout |

The full block took 565.6 seconds including preparation. Both arms got
all 90 gameplay seconds in every slot. The control finished four games,
the search arm two. Both timeouts were post-release game deadlines. The
starting seats survived. No wall deadline or evaluation abandonment was
recorded. Two verified pairs cannot measure policy improvement. The
Doctor's assigned win fraction is 0% in the control and between 0% and
50% in the search arm before sampling uncertainty.

The two completed search games returned 38 of 38 calls, 71 rollout
attempts and 27 decisions attributed to rollouts. Activity in the other
two is unknown. No log printed a picker failure, missing activator,
commander map miss or failed payment. One worker timeout appeared in
rotation 3 during a simulated end step. Its stack sample passed through
CountersPutAi, attack prediction and combat damage prevention. The game
continued before the outer deadline. Neither the cause of the game
timeout nor a regression follows from one sample on a different seed.
Keep this block intact. Review worker evidence separately before
more sampling or a change to budgets.

### Flying pressure in the fixed pod

**F4-E2-T1-ST11.** [Game-level review](../assessments/F4-E2-T1/clash-flying-review.json)
of all 20 full controls on three seeds. Rechecked the trace hashes
against the original, reversed and combined receipts. Include observed
events before each of the three timeouts. The two dedicated blocks
have outcomes but lack these full events. Exclude replays.

Map GAME_STARTED players to registered participants. For each individual
attacker declared against a player, match the defending player, turn
and source ID within that attack declaration to blocks and combat hits.
Count double strike once for whether an attack hit, adding both damage
amounts. All positive player combat damage matched, totaling 2,235 across
472 player-directed attacks. Attribute the attack to the declaring seat.
For the Atarka seat count only names with an explicit K:Flying script
line in the flying subset. This omits tokens and temporary abilities.
Neither the keyword on that turn nor the legal blocks can be inferred.

| Defender | Attacks with printed flying | Blocked | Exiled before blocks | Interrupted before damage | Hit | Damage / all combat damage received |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Emmara | 40 | 0 | 0 | 0 | 40 | 439 / 677 |
| Doctor | 26 | 0 | 0 | 0 | 26 | 279 / 448 |
| Y'shtola | 42 | 4 | 1 | 10 | 27 | 316 / 817 |

- Emmara took these hits in 16 games, including nine of 18 recorded
  loss turns. The Doctor took them in nine games, all on or before
  its loss, with hits on nine of 17 loss turns. In the combined block
  the Doctor took no Atarka combat damage and still had no observed win.
- In reversed owner rotation 2, Emmara exiled Tyrant's Familiar attacking
  Y'shtola with Devouring Light (3260, 3279–3280). The only other
  missing blocker entry was also an exile by Emmara, Alphinaud attacking
  Emmara in rotation 1 (6063, 6194–6195). Neither is an unblocked hit.
- In reversed owner rotation 0, ten such attackers against Y'shtola
  had no blockers at 9871. The game timed out still in the blockers
  step after five Steel Hellkite pump resolutions. Leave damage and
  the winner unknown.

**Decision.** Keep Atarka for familiar regression. The repeat pressure
on Emmara and the Doctor warrants one separate development comparison
with the pinned average Isshin list. Atarka also won five of the six
natural results in the repaired block. Those results supply no evidence
of *how* it won. A change of opponent tests the whole matchup. It cannot
isolate flying, establish bracket parity or fix the Doctor pilot.

### Isshin matchup check

**F4-E2-T1-ST12.** [Development comparison](../assessments/F4-E2-T1/clash-isshin-comparison.json)
on `91cd792f491`. Verified the updated tracker and both AI controllers,
classpath, resource trees, deck files, rules and resolved printings.
The trace reports engineDirty UNKNOWN. After excluding 69 reservations,
sampled seed 17163255244618 and opponent order 0. Replaced only average
Atarka with average Isshin. Ran the control slots serially with Default
heuristics, MC off, full traces, 1 GiB heap and 90/120/8 second limits.
Atarka's lineup ran first on even rotations. All eight processes exited
normally. All traces opened with four shuffles before GAME_STARTED.
Seat 4 took the first turn throughout.

| Doctor seat | Starting deck | Atarka pod winner (turn) | Isshin pod winner (turn) |
| --- | --- | --- | --- |
| 1 | Y'shtola | Y'shtola (29) | Y'shtola (36) |
| 2 | Emmara | Atarka (33) | Unknown (timeout on 33) |
| 3 | Atarka or Isshin | Atarka (38) | Y'shtola (32) |
| 4 | Doctor | Y'shtola (37) | Isshin (37) |

Atarka's seat dealt 107 combat damage to the Doctor and 95 to Emmara.
Isshin's seat dealt 10 and 53 respectively, including the partial game.
No Atarka attacker directed at Emmara was blocked. Emmara blocked four
Isshin attackers. Of 48 Isshin attackers first observed at blocks, 43
were attacking Emmara. Counting declarations alone would miss them.
Emmara was first out three times in the original lineup and twice in
the alternative. The interrupted game recorded no elimination.
Ten of twelve shared final opening hands matched. Keep the unequal
hands and the timeout. There are three complete pairs on one seed.

**Observed play.** Rotation numbers are zero-based. Event numbers
refer to that pod's trace.

- In rotation 0 the Atarka lineup lost to Y'shtola's spell triggers.
  The name-based count of 24 includes 14 from card 403 and ten from
  token 480. Both dealt damage on the final turn. In the Isshin lineup,
  Isshin attacked the Doctor alone at 1478. Mardu Ascendancy resolved
  twice. Tokens 408 and 410 entered tapped, attacking Emmara. At 1530
  Emmara blocked only the first. Count attackers first observed at blocks
  separately from declarations.
- In rotation 1 the Doctor player cast Yasmin from Command and then
  Surge of Brilliance from exile on turn 27 in both games. Surge
  resolved at 4093 and 4058 respectively, drawing two cards each time.
  The Isshin game timed out during turn 33. The log records a caller
  interruption in Future.get. The shutdown draw is unscored.
- In rotation 2 with Atarka, Yasmin exiled Ryan Sinclair at 5028.
  Casting Ryan triggered Paradox. Yasmin gained a counter at 5097,
  untapped at 5154 during Team TARDIS, tapped again at 5162 and exiled
  Confession Dial at 5169. Atarka eliminated the Doctor on turn 32.
- In the corresponding Isshin game the Doctor player cast five spells
  from exile and two from the graveyard. Fandaniel's four positive
  end-step resolutions (2640, 3621, 4737, 6242) cost that player
  4, 6, 6 and 8 life. Those losses are separate from damage. Hidden
  Cataract discovered Beast Within, which destroyed Fandaniel at 6430.
  Eye of Nidhogg returned and later gave Alphinaud flying. Alphinaud
  went unblocked for four against three remaining life at 6815–6824.
- Isshin won rotation 3 in the attackers step. Ingris Stingerquill
  triggers dealt damage before blocks. This game completed despite one
  worker timeout marker with no captured worker frames. Its marker
  cannot identify the slow ability or establish why rotation 1 timed out.

**Gap review.** No failed payment, missing activator, map miss or
uncounted departure from the stack appeared in the eight reviews.
The Fandaniel life loss demonstrates a limit of the archived observations.
SacrificeEffect uses a confirmation and then an optional permanent
selection. SacrificeAi confirms and ComputerUtil.choosePermanentsToSacrifice
normally returns an empty proposal for an opponent's optional sacrifice
when declining is not immediately lethal. Eight life at 13 fits that
rule. The archived game cannot establish the actual alternatives.
A [separate same-seed replay](Optional-Resolution-Choices.md#live-trace-review)
recorded five eligible cards and an empty selection at that point.
The recorder does not explain the AI's reasoning.

### Initial deals and kept hands

**F4-E2-T1-ST13.** [Opening review](../assessments/F4-E2-T1/clash-opening-review.json)
of all 12 pairs with full traces across three seeds. Matched trace hashes,
registrations, seed and ordered seats to each block. Compared card names
in draw order for each unchanged seat's first seven Library-to-Hand
transitions. In these traces all four deals finished before any redraw.
Matched each later pregame shuffle to that player's mulligan count and
reproduced all 96 archived final-hand digests from sorted names including
duplicates. Checked that a player keeping without a mulligan retained
the original cards. Published agreement by seat without card identities.

| Substitution | Same initial deals | Same kept hands |
| --- | ---: | ---: |
| Average Doctor to owner, original order | 12/12 | 12/12 |
| Average Doctor to owner, reversed order | 12/12 | 12/12 |
| Atarka to Isshin, owner list | 12/12 | 10/12 |

In rotation 0 Emmara took one mulligan in each game. In the Atarka pod
the redraw shuffles were seats 4, 2, 3. In the Isshin pod they were
4, 3. Emmara's first seven at events 20–26 matched, but the redraws
after events 97 and 77 differed. In rotation 3 Y'shtola took two
mulligans in the Atarka pod and one in the Isshin pod. The Doctor
kept the same cards across each of the four Isshin comparisons.

Pair by the original seed and assignment even when a redraw diverges.
Report observed agreement separately. Excluding these games would
select on events after the deck change. These three blocks cannot
estimate the probability of matching future draws. The two dedicated
H/M blocks lack full opening traces and are outside this comparison.

### Fixed lineup recommendation after Isshin

**F4-E2-T1-ST3 development review.** Keep the owner Doctor/Yasmin,
Atarka, Emmara and Y'shtola for familiar regression. Keep the Isshin
lineup as a separate comparison. It exposed different interactions,
including attackers entering after declarations and an actual win
through attack triggers. In the matched block, switching opponents
reduced observed combat damage to the Doctor, yet Y'shtola won two
games in each lineup. The owner had no natural win in either. Its
assigned win fraction in this block was 0/4 with Atarka and between
0/4 and 1/4 with Isshin before sampling uncertainty. One partial game,
two unmatched kept hands and one independent seed limit interpretation.

Neither lineup is qualified for a balance claim. Avoid choosing an
opponent from these outcomes to make the current pilot win more.
A later power review should use independent seeds, alternate neighbors,
the same build and separate completion by lineup. Check whether the
owner can deploy both partners and use non-hand spells early enough
to affect play. Keep benchmark selection independent of policy tuning.

**Exposure check at af3d8bd807d.** Rebuilt seven full-control plans and
both dedicated H/M schedules. Matched 28 original trace hashes and
16 dedicated assignment IDs across six development seeds. Checked all
35 available full trace headers, including seven diagnostic attempts,
and rechecked all 16 pinned files and canonical pools in 12 families.
Of 42 distinct effective integer seed values in 706 assessment JSON
files, only the synthetic study seed 732629 was outside the 70 local
game reservations. The [prior history limits](#local-exposure-audit-after-the-owner-controls)
still apply. No new partition was created.

### Owner history review

**F4-E2-T1-ST3 complete for reported history at e19e1fe87ab.** The owner
reported no local Forge simulations beyond the documented WSL workflow.
The [first-run plan](../../../tools/commander-benchmark/prepare_first_run.py)
uses development seed 12051302, already reserved. The service recovery
check uses a disposable protocol peer. No additional private game seeds
were reported. This is an owner declaration, with no independent scan of
the owner's machine.

The [inventory](../assessments/F4-E2-T1/development-seeds.json) contains
70 distinct effective Java seeds. A scan of integer `seed` fields in 707
assessment JSON files found 42 effective values. Only 732629 was outside
the inventory. It drives the [synthetic interval study](../../../tools/commander-benchmark/study_intervals.py).
Both [Isshin replay](../assessments/F1-E2-T1/isshin-resolution-review.json)
trace hashes matched. The scheduler's history audit accepted both headers
and both export manifests against the existing reservations. They share
seed 17163255244618 with the original game.

No additional games are needed to reconcile this history. Before assigning
fresh calibration or evaluation blocks, include any subsequent exposures
and run preflight against the prospective schedule. The existing games
stay in development. This review assigns no new seeds or partitions.

## Doctor challenge lineup and partition contract

**F4-E2-T1-ST3, lineup V1 selected.** The [lineup](../assessments/F4-E2-T1/doctor-challenge-v1.json)
has canonical JSON digest `ea287b87d52541f17b94d91e4a0e4e9d784047850014e20124649865631cb8fb`
under [schedule.digest](../../../tools/commander-benchmark/schedule.py).
Use the [December snapshots](../assessments/F4-E2-T1/clash-2026-12-18/README.md)
in this order before permuting opponents. The first entry is the focal deck.

| Role | List | Why it is here |
| --- | --- | --- |
| A | Owner's Thirteenth Doctor and Yasmin Khan | Test sequencing and casting from outside the hand under pressure. |
| B | Average Atarka, World Render | Flying damage can eliminate the Doctor before the partners establish a board. |
| C | Average Emmara, Soul of the Accord | Token production and convoke put pressure on creature and mana planning. |
| D | Average Y'shtola, Night's Blessed | Noncreature spells and life loss can pressure the pod without attacking. |

Use regular Commander, 40 life and the pickup information condition. Keep
opponents on Default, with the [native H/M comparison](Commander-Pod-Comparison.md)
changing only A. Losses can reflect the pilot's difficulty deploying both
partners or finding plays from exile. This matchup supports no bracket parity,
unseen-family or field-wide claim. Isshin, the average Doctor and the owner's
Planes section are outside this lineup. A changed list, registration,
printing, profile or rules snapshot requires a new review.

**Identity review.** Matched the four source file hashes and family records
to the snapshot inventory. Matched the native V3 inspection's Commander
and Main sections, 100 cards per player, legality, life, Default properties
and resolved printings to the [repaired block](../assessments/F4-E2-T1/repaired-owner-block.json)
and prepared files. Rehashed all eight resource trees. The registration
hash binds the file rewritten by Forge's inspection helper with explicit
collector numbers. The source hash binds the original snapshot. Keep the
exact execution configuration digest separate so a different JVM, build or
budget cannot silently inherit results.

### Partition ownership

| Role | Permitted use | Boundary |
| --- | --- | --- |
| Development | All retained effective seeds, later diagnostics, H/H integrity, pilot tuning and candidate qualification | Every exposed block stays here, including partial games and alternate registrations. |
| Calibration | Fresh, preassigned H/M blocks for method and operating-limit checks | Keep separate from training and the final estimate. If used to change the configuration, review the new design before sampling again. |
| Evaluation | Fresh H/M blocks for one frozen question and stopping rule | Open only after independent review of the schedule, budget, reliability and decision criteria. No selection, replacement or extension from observed outcomes. |

The four known families recur by design. Keep every slot, replay, trace,
decision and derived example with its source block. A future training
or model-selection split within development needs its own allocation before
use. Use the [eight-game block](#a-block-of-eight-assigned-games) as the
independent unit. Sample uniformly without replacement from unused effective
48-bit seeds, with independent uniform opponent permutation and first arm
draws per block. Record the generator, version, draw order, fixed block
counts and complete assignments before viewing outcomes. No outcome-driven
stopping or balancing of actual starters.

**Exclusion refresh at fc1a544a922.** All 18 WSL executions reuse development
seed 234324971772893. The 707 assessment JSON files contain 42 distinct
effective values under integer `seed` keys. Only the synthetic study's
732629 falls outside the 70 reservations. A supplementary local scan of
readable trace headers, dataset inputs and plan blocks found no additional
values. It cannot certify private history or unreadable files. Refresh the
inventory before allocation and retain any prior reservations.

**Gap review.** Single-plan preflight relies on caller-supplied exclusions.
ST14 checks the two prospective partitions together before any freeze.
F4-E4 owns runtime qualification and F4-E3 owns study size and decision
criteria. No calibration or evaluation seeds have been drawn.

## Six matched development blocks

**F4-E2-T1-ST15, predeclared.** The [paired plans](../assessments/F4-E2-T1/clash-screen-plans.json)
reserve six new development seeds after the prior 70. The two plans
intentionally share each seed within development. Both V3 inspections
matched the registered decks, printings and Default properties before play.
Use the same classpath and full traces, one child at a time. Launch only
the control slot of each H/H rotation. Begin with Isshin and alternate
which lineup goes first for successive pairs. Preserve failures without
retry. The 48 launches cover all 24 seating permutations per lineup,
with one seat substitution per pair. Check actual starts and hands
separately. Outcomes remain development diagnostics.

### Matched screen results

**F4-E2-T1-ST15, inconclusive for deck strength.** [All 48 attempts](../assessments/F4-E2-T1/clash-screen-results.json)
were retained in the registered order. Only one finished naturally. No
pair had two verified outcomes. Keep both lineups provisional for balance
and keep the Doctor challenge selection unchanged.

| Lineup | Assigned | Process timeout | Game timeout | Natural finish | Observed global turns, median |
| --- | ---: | ---: | ---: | ---: | ---: |
| Atarka | 24 | 21 | 2 | 1 | 23 |
| Isshin | 24 | 24 | 0 | 0 | 21 |

Y'shtola won block 1, rotation 3 from seat 1. Atarka started in seat 3.
With unknowns retained, Y'shtola's assigned win fraction in that lineup
could range from 1/24 to 24/24. Each other deck's range is 0/24 to 23/24.
In the Isshin lineup every deck's range is 0/24 to 24/24. These are bounds
before sampling uncertainty. There are six independent blocks. The 45
external kills interrupted trace writing. Both native timeout draws remain
unscored even though the processes exited normally.

**Comparability.** Each deck started six times per lineup. Within every
pair the same seat started. The [opening review](../../../tools/commander-benchmark/opening_review.py)
verified all 72 unchanged seats received the same initial seven cards in
order. Final hands agreed in 67. Y'shtola differed three times and Emmara
twice. Keep all 24 pairs. All four setup shuffles preceded GAME_STARTED in
each file. Prefix hashes cover records through the first TURN_BEGAN.
Opening evidence supplies no winner.

**Observed play.** Each player completed at least three personal turns.
The following counts include intact events in interrupted attempts.
Exposure lengths differ. Later activity in unfinished games is unknown.

| Doctor/Yasmin observation | Atarka pod | Isshin pod |
| --- | ---: | ---: |
| Median personal turns begun | 6 | 5 |
| At least one land played on each of first three turns | 22/24 | 21/24 |
| Both partner names entered the battlefield under the focal player | 5/24 | 5/24 |
| Games with a spell cast from exile or graveyard | 11/24 | 10/24 |
| Spells cast from exile / graveyard | 9 / 3 | 12 / 2 |
| Combat damage taken by focal player | 114 | 36 |
| Focal permanents destroyed with a named source / followed by a spell | 10 / 9 | 13 / 12 |

Partner counts use names and battlefield entries, without requiring both
partners to be present simultaneously. Spell counts omit copies and
abilities. A later spell by the affected controller is a limited sign of
continued play. It cannot establish recovery of lost board position. The
short observation windows prevent attributing low partner deployment to
pilot errors or a deck's power.

**Verification.** Checked the predeclared plan digest, each trace's exact
seed, policy, ordered deck identities and reported revision, process records,
launch sequence and opening registration. Rechecked the classpath and
build inputs after play. In interrupted traces count only contiguous
newline-terminated events. The results retain byte counts for discarded
tails, full-file hashes and separate opening hashes. Checked the three
complete traces against control_review.py. Seat arrays follow the listed
seat order. Trace creation offsets use file birth time, process duration
and the process record write time. They approximate startup and cannot
measure the exact game release. The [startup review](Commander-Runner-Qualification.md#matched-screen-startup-review)
found that recovering startup time alone did not restore completion.
