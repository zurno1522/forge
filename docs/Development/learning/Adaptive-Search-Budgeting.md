# Adaptive search budgeting for Commander

## F4-E4-T5-ST1 · Decision evidence and budget contract

**Goal.** Spend search time where the Doctor has a meaningful choice.
Measure how often search scores competing actions at the same horizon,
how often its recommendation survives execution checks, and how many
verified games fit in the owner's time allowance. Keep pilot win rates
and missing outcomes in the [outcome analysis](Commander-Outcome-Analysis.md).
A change in search coverage alone cannot establish better play.

### What counts as evidence

A decision starts in the original game. A candidate is one line the
picker constructed, including passing or another target when offered.
A rollout is one attempt to score that line in a copied game. In each
round the picker samples candidates with a common seed. Subsequent
actions use the heuristic policy. This is flat Monte Carlo search.

The [picker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java)
can return a rollout decision when only its first line scored. It can
also stop immediately on a simulated win. Keep its existing reason
and decided flag intact. For each invocation, record the constructed
width, configured follow-up play cap, per-attempt candidate and round,
duration, score availability and which candidate the picker returned.
Use indices local to this call. Store no cards, scores, seeds or hidden
state. Distinguish these cases in offline review.

| Observation | Interpretation |
| --- | --- |
| Heuristic return, time, memory, error or deadline | Fallback. Keep the reason and any completed attempts. |
| Single candidate | No comparison was possible. |
| Simulated immediate win | Early exit. A simulated win is separate from the actual result. |
| Selected line and a competing line survived scoring in a common round | Paired evidence. Record how many rounds they share. |
| Selected line survived and the relevant competitor was pruned after scoring | Record their shared rounds separately. Pruning used comparative evidence. |
| Picker decided with no surviving scored competitor or an unscored selection | Insufficient evidence to claim a preference. |
| Missing or truncated diagnostics | Unknown. Never infer a decision from silence. |

Use the original decision and execution IDs for a future authenticated
join. A picker recommendation can still fail revalidation or be replaced
by a guard. Never infer execution from the chosen picker index. Keep
diagnostics out of model features and training labels. Timing, future
outcomes and unobserved alternative scores cannot be inputs at choice
time. This work gives no training permission.

### Bounded policy for a later trial

1. Each live decision gets a new start time. Inherit the earliest
   enclosing player, turn and game limit. Reserve time for validation
   and engine cleanup. Charge setup, copying, follow-up play, scoring,
   interrupted work and cleanup. Never refresh a parent deadline.
2. Estimate complexity from information available to the acting pilot
   before play. Begin with mode and offered width. Record the configured play cap separately.
   Keep measured cost separate from strategic importance. A short
   lethal line can matter more than a long token interaction. Calibrate
   on development data before fixing any thresholds.
3. Budget an initial comparison between the baseline and a challenger
   at the same shallow horizon. Time each rollout separately, with its
   deadline bounded by the remaining decision allowance and a reserve
   for its partner. Simulated actions never get a new parent allowance.
   The current configured follow-up play cap applies per playout loop.
   A future global operation cap must also cover nested follow-up work.
4. Deepen only in comparable rounds with the same hidden-information
   sampling rules, horizon and scoring boundary. Keep the last completed
   comparison if a deeper round runs out. Never compare a partial line
   with a finished one. Preserve immediate-win handling and legal
   heuristic fallback. Check time and action counts at safe boundaries.
   Retain native loop handling and external process containment for
   calls that cannot be interrupted safely.
5. Compare fixed and adaptive settings on separately recorded replays
   of the same development assignments. Track attempts, paired returns,
   skipped opportunities, latency tails, timeouts by arm, completed
   blocks and verified games/hour. Review slow and complex decks for
   systematic exclusions. Freeze a policy before any held-out use.
   Do not tune on winners or extend a sample until it passes.

### Initial boundary

The first delivery observes current picker invocations. No new limits,
recursive search, scoring rules or decision authority. Progress can
end between snapshots. A complete game does not guarantee all legal
actions were offered. Missing invocations during pauses, matching
recommendations to committed plays and measuring actual simulated
depth require additional evidence before treating the report as
decision coverage for a learner.

## F4-E4-T5-ST2 · Picker evidence review

[Optional V4 progress](../../../tools/commander-benchmark/README.md#inspect-the-evidence-behind-a-picker-recommendation)
uses the existing attempt clocks. No extra game queries, random draws
or deadlines. Candidate and round indices expire at the picker return.
The reader checks order, score availability, cumulative counts and
the minimum duration covered by the containing snapshot. Historical
decidedByRollouts totals retain their original meaning.

A native test with one Forest and two creatures confirmed that Llanowar
Elves scored and Grizzly Bears could not be paid for. In that order
the picker returned decidedByRollouts with one usable line. The reverse
order yielded heuristic-unsimulatable. Two playable Bears scored under
the same seed in a separate test. All eight focused Java cases passed.
Reader tests distinguish later invalidation, interrupted and partial
evidence, and reject out-of-order or impossible observations.

**Gap review.** No action should receive a preference label from this
stream alone. It records only returned picker calls. ST4 must also
address unobserved opportunities and post-search changes. ST5 retains
actual depth and cost calibration. Decision timers remain unchanged.

### ST2 follow-up from ST3 · Separate pruning from failed scoring

The first replay exposed two decisions where both lines scored twice
before one was eliminated. Treating them like a failed challenger
understates the evidence. The reader now reports PRUNED_PAIR for a
surviving choice with only a pruned comparison against the baseline
or, for a baseline choice, against a pruned challenger. Prefer live
pairs when available. Never count a failed or eliminated selection
as a surviving choice. Three or more lines can share rounds without
the selected line having caused a specific elimination.

Tests cover pruning in both directions, a surviving third candidate,
impossible elimination histories and selecting a never-attempted line.
The latter is corrupt input. An attempted line with no score remains
observable as UNSCORED_SELECTION. Review found that the loyalty
exception can consider a zero-pair total of zero neutral. ST4 should
check that path before interpreting a returned override as evidence.

## F4-E4-T5-ST3 · Development replay review

Replayed the Doctor/Yasmin candidate in slot 0/0 of the
[ST68 plan](../assessments/F4-E4-T1/clash-reliability-plan.json)
once in a separate run directory. Only the rebuilt AI and desktop jars
and the opt-in evidence flag changed in the execution configuration.
The [diagnostic record](../assessments/F4-E4-T5/decision-evidence.json)
includes the parent receipt, hashes, per-call evidence and final counters.
The revision identifies the recording code. Analysis includes the ST2
pruning correction. The original campaign and all its outcomes stand.

The game finished normally. Across 35 observed turns all 18 returned
calls came from main-phase search for the focal seat.

| Result | Calls | Interpretation |
| --- | ---: | --- |
| Live comparison | 6 | Five shared one scored round and one shared two. |
| Comparison followed by pruning | 2 | The picker held on turn 32 and recommended changing a target on turn 34. Both lines scored twice in each call. |
| Time fallback | 9 | Four first attempts scored but the projected cost blocked a challenger. Five hit the rollout limit before scoring. |
| Heuristic line failed | 1 | Two other lines scored twice each. Neither could be compared to the baseline. |

On turn 22 a baseline took 179 ms and its challenger took 654 ms.
The picker recommended the challenger. Giving each exactly half of
900 ms could lose that comparison. On turn 26 the first attempt took
3,210 ms against the same 900 ms limit and produced no score. The
deadline is checked cooperatively. A smaller timer alone cannot
interrupt an expensive operation already in progress.

**Verification.** Checked runtime inputs and the attempt against the
scheduled slot, reconciled all 18 calls, 40 attempts, eight decisions
and returned reasons with the completed child's counters, and recomputed
shared rounds from raw attempts. The previous ST69 cost report over
the 232-slot campaign reproduced exactly. Eight Java tests passed.
The benchmark suite passed 127 tests and skipped two live service checks.

**Gap review.** Fixed the pruning classification before closing ST3.
One replay tests the reporting path. It cannot establish how many
decisions bypassed the picker, which recommendations were executed,
how expensive recording is or whether play improved. ST4 owns skipped
opportunities, the loyalty exception review and the boundary with
execution. ST5 must measure deadline overruns, actual follow-up depth
and recording overhead before testing a bounded adaptive policy.

## F4-E4-T5-ST4 · Availability and recommendation review

### ST4a · Boundary and loyalty review

Use the original controller as the unit of observation. A call to
flatMcOff can also be a strategy query. Counting those queries would
inflate the denominator. The following increments are selected.

1. **ST4b** Record one disposition per native priority entry and
   separate attack refinement entries. Distinguish paused or disabled
   search windows, budget refusal, empty, forced and ineligible routes.
   A window can close before alternatives are built. Do not run
   speculative heuristics to estimate lost alternatives.
2. For each picker return, compare its ability with the actual controller
   return by reference. Follow only that selection into the next
   playChosenSpellAbility on the same controller. Use its internal
   played boolean, since the public priority loop returns true on
   ordinary failure too. Retire pending associations at the next
   selection or snapshot. Keep a different ability, a pass, missing
   evidence and an exception distinct. Attack refinement has no such
   callback and remains separate. No target, resolution or F1 action
   identity is established by this diagnostic.
3. **ST4c** Reconcile interval and final totals in the reader, retain
   V1–V4 compatibility, then check one isolated ST68 replay. Reject
   inconsistent joins. Require behavior tests for a skipped search,
   successful execution, refusal and stale identity before calibration.

**Loyalty audit.** The normal best-line loop excludes invalid and
pruned candidates. The subsequent MAIN exception for a discovered
loyalty gain when the baseline passes iterates evaluated candidates
again without those checks. Zero shared samples leave diff equal to
zero and can qualify. A later failed or pruned line can also qualify.
The existing reader excludes those choices from paired evidence.
Preserve the measured picker policy. **ST4d** tracks a separate proposed
engine correction with a native reproduction and policy comparison
before changing baseline behavior. No evidence of this exception was
found in the ST3 replay.

### ST4b · Native observations complete

Opt-in V5 progress keeps a disposition alongside each returned picker
call, including heuristic fallbacks. The main and reactive pause
checks reuse timing predicates without generating candidates. LAND
distinguishes single, unavailable and exhausted routes. A budget
refusal can include a zero profile allowance. Empty or guard-rejected
pools return before the main budget gate. Attack counts refer to
refinement entries. The benchmark disables attack refinement.

Eleven Java tests passed. Native land tests exercise the turn boundary
between a pause and an exhausted budget, a successful play, a failed
play despite a true public return, and a superseded selection. The
first test revision assumed a turn number before setting the phase.
It now uses the observed turn. Snapshot draining retires references.
ST4c will check ordered pairing, skip totals and missing callbacks.

### ST4c · Replay and gap review

The [V5 reader](../../../tools/commander-benchmark/README.md#check-where-search-was-available-and-what-the-controller-played)
checks each interval against the change in priority counts, the picker
mode, return order and possible play outcomes. The completed child
verifies the search counters. Matching order cannot detect swaps of
otherwise identical rows. Treat the rows as diagnostics.

The [isolated ST68 slot 0/0 replay](../assessments/F4-E4-T5/availability.json)
finished normally in 36 turns with the same inputs except for the AI
and desktop jars and the availability flag. Rechecked the parent,
child, runtime inputs, four seats and all 12 attempts against progress.

* Seat 1 entered priority 426 times. Of 415 skips, 314 were ineligible,
  39 had an empty pool, 32 took other paths, four had one option, 14
  occurred during paused reactive windows, ten during paused main
  windows and two reached the main budget gate. The 24 paused windows
  have unknown candidate counts. Attack refinement was disabled.
* Nine MAIN and two LAND returns included ten time fallbacks. Six first
  attempts scored, four hit the rollout limit. All ten controller
  selections kept the returned ability and succeeded internally.
* The remaining call on turn 22 scored a pass in 415 ms and failed to
  score its challenger in 560 ms. It returned a rollout decision and
  the controller passed. No pair survived in this replay.

The earlier V4 report reproduced all 18 calls. Replaying the assignment
did not reproduce its turn count or comparison coverage. Search depends
on elapsed time. One run per configuration cannot separate observer
cost from variation or establish a policy effect. ST5b owns repeated
measurements and confirmation of a live comparison followed through
to a play. ST4d remains a proposed policy change. Target and resolution
identity remain with F1/F2. No new training eligibility.

## F4-E4-T5-ST5 · Calibration before changing a timer

1. **ST5a complete for first attempts.** Use V3 and later first-attempt clocks to measure
   how much scheduled work first attempts complete before the deadline.
   Count admissions to simulated priority selection, including a pass,
   and exclude the final refused check. Compare zero and positive counts
   with elapsed and projected time stops. Keep attempts missing stage
   clocks and partial games separate. Reuse the ST68 campaign.
2. **ST5b complete for measurement.** Capture work for challengers, separate simulated
   passes from attempts to play, and include all follow-up loops in a
   shared counter. Compare instrumentation overhead on repeated matched
   assignments before selecting limits. Distinguish play submissions
   from resolutions, combat and triggered work.
3. **ST5c complete for design.** Specify a bounded baseline-versus-challenger trial,
   reserve a share for the challenger and allow unused time to carry
   over. Require comparable scored horizons and track elapsed overruns
   separately from refused starts. Freeze the development comparison
   before running it. Preserve the unmodified reference policy.

### ST5a · First simulated follow-ups

The two deadline checks in playOut and playOutResponding occur directly
before a simulated priority call. A late check throws before the call.
The [offline report](../../../tools/commander-benchmark/README.md#measure-first-attempt-follow-up-work)
therefore counts checks minus one on a rollout-limit refusal. These
observations span the first candidate's loops and can include passes.
No additional clocks or gameplay changes were required.

The [ST68 report](../assessments/F4-E4-T5/first-attempt-work.json)
covers 110 verified Monte Carlo games. The six partial Monte Carlo
games contribute another 119 returns in a separate group. Heuristic
control games have no searches. Of 2,003 verified returns, 1,998 had a
first attempt. The second-candidate gate divided them as follows.

| Second attempt | Returns | Zero admitted follow-ups | First attempt scored |
| --- | ---: | ---: | ---: |
| Projected time refusal | 779 | 157 | 778 |
| Already past limit | 468 | 140 | 213 |
| Admitted | 740 | 437 | 717 |
| Other, including five without attempts | 16 | 0 | 8 |

Of the 468 elapsed refusals, 47 hit the deadline on the first check.
Another 93 had no check at all, including 92 scored attempts. A cap
on simulated choices alone cannot address all overruns. Across all
modes, 473 first attempts ended beyond the limit, with a median excess
of 122 ms and a 95th percentile of 736 ms among those overruns.

**Verification and priorities.** Independently recomputed every
admission histogram from raw progress, checked per-game call counts
and reproduced the earlier ST69 report exactly. Boundary tests cover
deadline equality, refusal before and after a prior call, cleanup and
an overrun without a check. The benchmark suite passed 129 tests with
two live service checks skipped.

ST5b should measure the cost of challengers first. The 779 projected
refusals tell us how many searches stopped while time remained. Their
unattempted challenger costs are unknown. Observed challengers form
a selected sample. Use matched trials before claiming recoverable
comparisons. Do not use realized effort as a pre-decision feature.

### ST5b · Work measurement protocol

Before observing V6 results, select one bounded development check of
the ST68 Doctor/Yasmin slot 0/0 candidate. Use four fresh sequential
processes in V3, V6, V6, V3 order, all from the same jars. Keep original
limits, policies and deck hashes. Use a clean home and output root for
each. V3 retains the earlier stage clocks. V6 adds the per-attempt
evidence, availability observations and follow-up counters. Retain
timeouts, partial output and failures. Do not replace slow games.
Compare process and match time, observed progress write time, file
size, turn counts and search activity. This measures a small matched
workload, with possible timing-driven divergence. It cannot isolate
CPU cost or validate a performance threshold. Inspect scored pairs
and play callbacks on V6 only. No change to actual search budgets.

### ST5b · Measurement implementation review

[V6 progress](../../../tools/commander-benchmark/README.md#measure-the-first-challenger-and-later-samples)
reuses the picker's attempt timestamps. One counter object follows
each captured attempt through main phases, combat follow-up, reactive
choices and optional opponent lookahead. The recorder makes no new
game or clock queries for these counts. It discards work after the
existing attempt bound. The original chooser, deadline and engine
callbacks are unchanged. A submitted play in a copy can fail.

The native fixture casts Grizzly Bears and Runeclaw Bear as competing
lines. With two Forests each copy passed twice. With four, each copy
also submitted the other Bear. All eleven focused Java tests passed.
Reader tests reject overlapping intervals, missing fields and impossible
totals. The reader cross-checks the first candidate against independent
deadline checkpoints and checks the full interval including time
between attempts. Later choices are bounded by the number of actual
loops and the configured play cap. Candidate cost includes copying and
cleanup. A pass can include a timeout inside the simulated chooser.
The report does not claim that every simulated choice was voluntary.

### ST5b · Matched replay results

All four [development replays](../assessments/F4-E4-T5/work-replays.json)
finished normally. Checked each assignment against the same original
schedule, configuration differences, receipt, child counters and raw
progress. Recomputed all V6 work totals independently.

| Order | Version | Turns | Picker returns | Process seconds | Match seconds | Process CPU seconds | Progress bytes | Prior writes ms |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | V3 | 36 | 11 | 126.27 | 102.95 | 241.97 | 36,750 | 30.17 |
| 2 | V6 | 43 | 22 | 143.24 | 125.10 | 274.62 | 72,885 | 90.14 |
| 3 | V6 | 36 | 11 | 155.28 | 127.28 | 293.58 | 53,637 | 65.34 |
| 4 | V3 | 39 | 16 | 133.68 | 114.22 | 255.71 | 42,857 | 51.90 |

Prior writes include turn snapshots through the last observed turn and
exclude the final write and in-picker bookkeeping. Detailed games used
more CPU and elapsed time in both repetitions. Even the two games with
36 turns and 11 picker returns differed by 29.01 process seconds while
observed write time differed by 35 ms. Timing-sensitive choices, host
load and different game paths remain confounders. Keep V6 opt-in.
These four executions are repeats of one assignment.

The two V6 games yielded 33 returns, 27 time fallbacks, and six
challengers. The two scored pairs were a MAIN recommendation kept
and played on turn 10 and a RESPOND pass on turn 43 of run 2.
The remaining four challengers produced no score and finished 7–360 ms
past the limit. Both lines used the same 900 ms decision deadline.
On turn 22 of run 2, a 136 ms pass preceded an 834 ms challenger.
A fast first line can therefore underestimate the cost of the second.
Conversely, the turn 10 challenger needed 107 ms after a 309 ms first
line. No observations exist for the 27 unattempted challengers.

**Gap review.** The observed paired play closes the ST4c callback
check. The number of comparable lines is too small to fit a timing
model or establish an acceptable overhead. ST5c should test whether
a bounded first pair is feasible before trying to predict cost or
deepen search. Include the cost of setup and the effect of later
pauses. Treat selection survival and resolution identity separately.

The final focused build passed eleven Java tests. The benchmark suite
passed 132 tests with two live service checks skipped.

### ST5c · Proposed bounded comparison trial

**Decision to test.** Can an initial comparison at a common, shorter
horizon produce more usable decisions within today's limits? Start
with the focal seat's MAIN spell and ability searches, including a
baseline pass when offered. Leave land, attack and reactive routes
on the existing picker. Preserve eligibility, heuristic ordering,
hidden-information sampling, scoring, immediate wins, legality checks,
pause rules and all outer timeouts. Keep the existing picker as the
default and the reference arm.

**Budget and horizon.** Start the clock at the same picker entry as
today. Compute a single absolute cutoff using the earliest applicable
decision, remaining turn, AI session and enclosing game limit. Use
only limits actually available in the child. The supervisor still
owns process containment. Charge candidate construction and initial
setup before splitting the remaining time. For the first pair, reserve
half of what remains for the challenger. The first attempt can finish
early. The challenger then has the entire remaining interval. Never
grant an independent full allowance to simulated choices.

For the experimental arm, sample candidate zero and the first
challenger under the same round seed with at most one explicit
follow-up selection each across all their loops. Preserve any lower
existing cap. A pass consumes a choice. Keep phase advancement,
normal rules processing and the same evaluator boundary on both
lines. Do not flatten a game into a score midway through resolving
an action. A deadline or unusable score invalidates that comparison.
A completed pair is the only basis for a comparative recommendation.
Preserve the separate immediate-win shortcut. For the first experiment,
leave decisions with more than two constructed lines on the original
policy to avoid silently dropping other options. Report their counts.
Only four of the 33 V6 returns were two-line MAIN spell or ability
calls. Two fell back and two had no surviving pair. The proposed
trial can therefore expose a safety problem but may yield very few
eligible comparisons. Report insufficient evidence if that happens.

**Safety review.** Check before and after each expensive safe boundary
including copying, initial application, simulated priority work, phase
advancement and scoring. Always run cleanup and restore prior clocks
and randomness on return or exception. Preserve the ordinary engine
fallback and explicitly record the limiting boundary. Keep the picker
single-threaded. An in-flight engine operation can still overrun.
Before allowing deeper rounds, define how to retain the last complete
pair when a later round fails and how to keep an incomplete target
change from leaking into the committed play. Do not pool scores across
horizons. A later multi-round experiment must also address wider calls.

**Evidence and limits.** For a 900 ms allowance, the recorded 179 ms
baseline and 654 ms challenger could fit with carryover if setup and
other work used at most 67 ms. The V6 turn 42 failure finished at
1,260 ms after only one admitted challenger choice. Limiting depth
alone would not have stopped that overrun. The proposed one-choice
limit is a test hypothesis. The recordings cannot predict the score
of a shortened or skipped line.

**Comparison plan.** First use deterministic clocks and real copied
game fixtures for exact-fit admission, carryover, turn/session clipping,
failed copies, late scores, pass lines with no follow-ups, refusal
after an attempted play and cleanup on expiry. Verify ordinary play
and the unselected routes are unchanged. Then run one complete
development rotation of the existing ST68 seed block 0, with each of
its four Monte Carlo seat assignments using both policies in separate
runs. Alternate which policy goes first by rotation, use identical
V6 detail plus policy and cutoff diagnostics, and verify both manifests
before launch. Retain all eight scheduled outcomes, including missing
or interrupted work. No held-out seeds and no substitutions.

Report absolute counts and rates of scored pairs for eligible calls,
post-search changes, plays and passes, missed windows, games completed,
pause frequency, deadline excess and latency tails by policy. Also
report per-game counts so a policy cannot improve its rate simply by
reaching fewer decisions. A single rotation checks feasibility. It
cannot establish stronger play or justify changing defaults.

**Gap review and next decisions.** This is a proposed change to how the
AI evaluates actual plays. It could favor a short-term tactic over a
longer setup, or refuse a first line that could otherwise complete.
ST5d owns the opt-in implementation and fixtures if this tradeoff is
accepted. ST5e owns the matched trial after ST5d verification. The
loyalty exception correction stays independent. Combining it with the
trial would obscure the effect of the new budget.

### ST5c follow-up · Equal time across decks

**Complete for the offline review.** The owner wants equal time across deck
strategies. Check the existing clock and search-depth rules against the
ST68 development data. Reconcile the nominal budgets, summarize priority
entries by scheduled deck in complete all-heuristic rotations, and
look for evidence of overruns within a player's turn. Separate late
operations from time granted by the current formula as far as recorded
clocks allow. Keep the audit offline. Verify rotation, incomplete games,
different seats and the exact turn boundary before using the result.

**Clock review.** All 896 participant registrations in the 224
completed ST68 games shared the same 450 ms decision setting, 2,000 ms
turn setting and 6/14 follow-up settings. A native picker test varied
all seven DeckPlan archetypes over the same two spells, mana and
profile. Each used the same turn setting and decision deadlines.
[Playout length](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java)
can increase for combo plans, combo-like hands or larger hands. That
changes how much the picker tries to do within the clock. A CONTROL
classification alone does not request the combo limit.

**Observed demand.** The [offline audit](../../../tools/commander-benchmark/README.md#audit-per-deck-priority-calls-and-the-monte-carlo-turn-clock)
uses two distinct samples from the [232-slot campaign](../assessments/F4-E4-T5/budget-review.json).
First, 27 complete all-heuristic rotations gave 108 games with all
four decks at the same table. Six completed games from two incomplete
control rotations were excluded along with the two timed-out controls.

| Deck | Median priority entries per game | Games with more entries than Doctor/Yasmin |
| --- | ---: | ---: |
| Doctor/Yasmin | 431 | — |
| Atarka | 447.5 | 62 |
| Emmara | 403 | 43 |
| Y'shtola | 467.5 | 70 |

An attack-focused strategy can receive frequent priority. Survival,
passes, triggers and other players' actions affect these counts.
These data cannot establish decision difficulty or meaningful combat
choices. Attack search was disabled and only Doctor/Yasmin played
the Monte Carlo role in the candidate arm.

**Turn accounting gap.** The [controller](../../../forge-ai/src/main/java/forge/ai/AiController.java)
clips the soft budget to time left, then the picker doubles it for
the extended deadline. END_STEP also doubles the request after the
initial clip. For example, ST68 slot 20/3/candidate, turn 38 had
406.46 ms left and received an 812.92 ms deadline. The check for a
challenger occurred after 416.30 ms, already past the turn balance.

Across 110 completed candidate games, 115 of 1,106 player-turns
with picker returns exceeded 2,000 ms in recorded time through the
second-candidate checks alone. These occurred in 64 games. Even after
clipping each observed interval to its own deadline, 21 turn subtotals
still exceeded 2,000 ms. This separates an allocation problem from
cooperative checks that can fire late. It cannot attribute the rest
of the excess or predict how many games a change would rescue. Count
the six timed-out candidate slots separately.

**Verification.** Recomputed per-deck totals, same-game comparisons,
medians and both turn counts directly from raw snapshots and registered
commanders. Reader tests exercise rotation, missing terminal evidence,
different seats, exact fits and lateness. The analysis leaves gameplay
and campaign receipts unchanged.

### ST5c · Equal-time trial decision

The same turn allowance applies to every Monte Carlo controller. Its
balance resets on each new global turn, including an opponent's turn,
and is shared across that controller's decisions on that turn. This
does not promise identical CPU use, numbers of decisions or total
time per game. Preserve the 2,000 ms profile setting and the existing
outer AI and game limits. Do not award extra milliseconds for deck
identity, commander, archetype, inferred combo potential, card prices,
bracket or configured playout length. The last value can itself depend
on the deck. Treat it as a diagnostic, never a proxy for entitlement.

**Retrospective check.** Of 740 admitted challengers in the 110
verified Monte Carlo games, two admission checks were already past the
turn allowance based on the observed subtotal. Another 21 projections
would have exceeded the balance even ignoring all time after prior
checks. The other 717 remain uncertain. This uses the same first-line
estimate as the original picker. It does not measure how long those
challengers actually needed. Enforcing a turn balance alone can
reduce comparisons. Evaluate the cost of that constraint separately.

**Revised order.** This supersedes the earlier plan to test a shorter
horizon and a changed clock in one step.

1. **ST5d.1, common clock.** Implement an opt-in limit that clips
   the final extended deadline to the remaining turn and AI allowance
   after any mode adjustment. Apply it to each participating controller
   and route. Include setup, copying, interrupted calls and cleanup in
   elapsed search charges. Keep ongoing engine work safe and explicitly
   report any excess. At 300 ms remaining a twofold extension or end
   step can never authorize 600 ms. A new decision on that same turn
   inherits the debited balance. Test equality, exhaustion, reset,
   different controllers, modes, and identical positions under all
   deck plans. Compare to the original clock with unchanged horizon.
2. **ST5d.2, allocation and depth.** With the same outer limits in both
   arms, test a first pair with carryover, then iterative deepening as
   a separate increment. The one-choice horizon is a feasibility
   probe. Retain the last complete pair for deeper rounds. Test
   position-based allocation separately, using observable facts such
   as offered choices, legal targets or attackers and defenders.
   A forced decision should spend little even in a combo deck. A
   consequential combat decision must have access to the same remaining
   time as a spell decision. Do not use observed future costs for allocation.
3. **ST5e, matched trials.** Keep the ST5c seat rotation and compare
   one change at a time. Report timeouts, scored comparisons, number
   of decisions, passes, bypassed searches and latency. The Doctor
   role alone cannot establish fairness across strategies. Before
   generalizing, schedule each deck in the Monte Carlo role with
   the same policy, opponents, seed blocks and seat rotation. Review
   attack refinement in a separately identified workload since the
   existing benchmark disables it. Do not combine those results with
   the original campaign.

The reference picker, heuristic opponents, game timers and held-out
assignments remain unchanged. The deck-specific 6/14 cap is a
baseline behavior. The eventual depth experiment must use the same
horizon rule across strategies and compare like-for-like horizons.

### ST5d.1 · Common clock diagnostic

Use the frozen ST68 development assignment `20/3/candidate` where the
turn 38 over-allocation was first measured. Run once with
`-Dforge.benchmark.turnClock=reference`, then once with
`-Dforge.benchmark.turnClock=bounded` on the same build, with separate
homes and receipts. Keep the original pod, seat, seed, timeouts, search
horizons and heuristic opponents. Retain failures and partial progress.
Compare grants and actual debits for every observed call. A matched
assignment can diverge in timing and game state, so this diagnostic
cannot establish a win-rate change or even guarantee the same turn 38.

**Complete for the opt-in clock.** The [V7 settings and report](../../../tools/commander-benchmark/README.md#compare-the-original-and-bounded-turn-clocks)
keep the comparison separate from ordinary games. The bounded arm
clips the mode-adjusted soft request and the final hard extension to
the balance. Both arms retain the existing AI protection of half its
remaining time for the soft request. The same hard deadline governs
admission and the existing in-rollout checks. Construction can exhaust
the budget before the first attempt starts. The controller debits
elapsed picker time even for a single option, interrupted attempt or
error. Disabling diagnostics cannot disable the selected clock.

**Matched results.** Both processes finished normally in 49 turns,
with seat 3 starting and seat 2 winning. The Doctor was in seat 4.
The [receipts and call observations](../assessments/F4-E4-T5/turn-clock.json)
use the same slot and runtime jars. No game or process deadline fired.

| Measure | Reference | Bounded |
| --- | ---: | ---: |
| Native game seconds | 99.41 | 105.78 |
| Picker calls across 11 turns with searches | 21 | 23 |
| Deadlines above the current balance | 3 | 0 |
| Hard extensions shortened by the balance | 0 | 5 |
| Calls finishing after their hard deadline | 5 | 7 |
| Turns over 2,000 ms of measured picker time | 3 | 3 |
| Largest turn excess in ms | 192.27 | 279.26 |
| Fallbacks | 15 | 17 |
| Recommendations backed by a scored pair | 5 | 4 |
| Recommendations without a surviving pair | 1 | 2 |

All 15,363,797,267 ns measured in the bounded picker were charged.
The reference arm charged 1,480,934 ns less than it used. A shorter
deadline can increase the count of late returns even for the same
amount of work. The two games produced different search counts. The pair verifies
accounting and provides no reliable estimate of a change in strength,
fallback rate or speed.

**Gap review.** In all three bounded turn excesses the first rollout
stopped at a simulated priority check and the controller charged all
elapsed time. Turn 22 had six MAIN candidates and turn 42 had three.
On turn 42 the picker had 179.55 ms left. Copying took 111.18 ms
and applying the play took 301.25 ms. Turn 34 crossed the limit in
BLOCKED follow-up work. None of these calls qualifies for the
two-line MAIN experiment. Of the six eligible calls, two had pairs,
two fell back and two had no surviving pair. The earlier turn 38 case
did not repeat exactly.

**Verification.** The 17 focused Java tests include every picker mode,
land searches, all deck plans, an exhausted turn, reset and an AI
deadline during revalidation. The Python suite passed 140 tests with
two live service tests skipped. Rechecked both frozen commands and
profile settings, slot equality, parent dispositions, terminal counters
and every observed per-seat balance against the underlying snapshots.

### ST5d.2 · Implementation order after the clock trial

1. **ST5d.2a, safe stopping points.** Separate this from changing
   the horizon. Inventory the existing clock checks around copy,
   shuffle, application, automatic phase processing, priority and
   scoring. Distinguish starting a step after expiry from crossing the
   deadline inside that step. Check the former at safe boundaries
   and record the stop site for both members of a pair. Test real
   copies, pass lines, interruption, cleanup and restoration of RNG
   and clocks. Preserve the V7 reference and bounded arms for comparison.
   Never interrupt a rules operation midway through resolution.
2. **ST5d.2b, first pair.** After setup, split the remaining interval
   between two MAIN lines, transfer unused time to the challenger and
   test the common one-choice horizon. Use the same outer clocks in
   both arms. Require usable scores at the same boundary. Report the
   other routes and widths separately.
3. **ST5d.2c, wider and reactive calls.** Before generalizing the
   stopping rules, measure which expensive operations started in
   time but ended late. Include the turn 22, 34 and 42 cases above.
   Evaluate the cost of declining to start another operation with
   little time left, including lost comparisons. Use only facts
   available before the operation. Keep the equal allowance.
4. **ST5d.2d, depth and allocation.** Test retaining the last completed
   pair during deepening, then position-based allocation independently.
   ST5e still owns the matched rotation and cross-deck evaluation.

### ST5d.2a · Rollout boundary inventory

**Inventory and retrospective check complete.** Re-read both V7 streams
using the [attempt report](../../../tools/commander-benchmark/README.md#measure-the-first-challenger-and-later-samples).
A late attempt ends strictly after the hard limit, using its offset
from picker entry plus its duration. This includes cleanup.

| Attempt group | Attempts | Late with a score | Late without a score |
| --- | ---: | ---: | ---: |
| Reference baseline | 21 | 1 | 3 |
| Reference first challenger | 7 | 0 | 1 |
| Bounded baseline | 23 | 0 | 5 |
| Bounded first challenger | 7 | 0 | 2 |

The late reference score was from a four-line MAIN call on turn 30
that fell back. The two late bounded challengers came from two-line
MAIN calls on turns 22 and 42. Those calls are distinct from the
wider calls that exhausted the turn balance on those same turns.
Neither challenger returned a score. Their end times cannot tell us
whether a deadline, a failed play or another condition prevented a
score. Keep original comparison labels in retrospective reports.

**Code review.** The [picker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java)
selects the deadline before entering the sampling loops. The
[simulator](../../../forge-ai/src/main/java/forge/ai/simulation/GameSimulator.java)
checks the enclosing AI deadline during resolution. That deadline can
be much later than the picker's. The following checks belong outside
the rules operations in the next experiment.

| Boundary | What the current picker sees | Safe action on expiry |
| --- | --- | --- |
| Candidate admission and revalidation | First start or projected fit, then a live heuristic and possible targeting | Refuse the next step and preserve the committed targets |
| Copy and shuffle | First-attempt stage durations | Check before copying and after each operation, discard the private copy on expiry |
| Apply and resolve | MAIN application normally resolves the stack in one call | Wait for return, record the late boundary and skip subsequent work |
| Priority | Checks before choosing in both follow-up loops | Check after choosing and after play and resolution. Account for a choice stopped before submission |
| Advance and lookahead | Automatic combat or turn advancement can run even on a pass | Check on both sides of each advance, including the optional opponent turn |
| Score and cleanup | A terminal or evaluated score can return after expiry | Check before scoring and when the result returns. Always clean up and restore the original RNG |

**ST5d.2a implementation requirements.** Use one attempt-local cutoff and
record a stop site for each line independently of first-attempt
profiling. Keep the existing priority-check count separate because
the V6/V7 reader uses it to reconcile choices. The rollout currently
stores the deadline in a static field and resets it to an unlimited
value on exit. Avoid sharing the experimental cutoff across nested
calls. A confirmed immediate win and a comparative recommendation
have distinct evidence requirements. Verify those paths, including
late scores, on real copied positions before enabling carryover.

### ST5d.2a · Guarded rollout diagnostic

Run development slot `20/3/candidate` once with the V7 bounded clock
and once with the V8 guarded clock, in that order and in separate
processes on the same build. Preserve the ST5d.1 decks, assignments,
horizon, profile, and game and process limits. Retain both outcomes.
Check whether each late attempt in V8 records a stopping point,
whether a late score enters a comparison, and whether measured work
still reconciles with each controller's turn balance. Report actual
excess and fallback counts separately. Do not pool earlier replays.

**Complete for the guarded experiment.** The
[benchmark option](../../../tools/commander-benchmark/README.md#compare-the-original-and-bounded-turn-clocks)
is `-Dforge.benchmark.turnClock=guarded`. Each sample receives its
own [deadline](../../../forge-ai/src/main/java/forge/ai/simulation/RolloutGuard.java)
in place of the shared static clock. Only the guarded experiment
checks the additional boundaries. It restores approved targets after
search and restores the live RNG even on a stop. An expired attempt
contributes no score. An on-time immediate win can still bypass the
comparison. The original and bounded arms keep their prior admission,
priority checks and scoring behavior.

**[Development replay results](../assessments/F4-E4-T5/guarded-rollouts.json).**
Both games completed normally with seat 3 starting, Doctor in seat 4,
and a verified final snapshot. Atarka won the bounded game and Emmara
won the guarded one. Both used the same rebuilt jars and pod. The
differing paths prevent a decision-by-decision comparison.

| Measure | Bounded V7 | Guarded V8 |
| --- | ---: | ---: |
| Global turns | 55 | 56 |
| Native match seconds | 93.26 | 88.11 |
| Doctor priority calls | 599 | 581 |
| Picker calls | 19 | 24 |
| Fallbacks | 15 | 17 |
| Recommendations with a scored pair | 4 | 7 |
| Two-line MAIN searches with a pair | 2 of 6 | 2 of 6 |
| Completed attempts past the hard deadline | 6 | 6 |
| Late attempts returning a score | 1 | 0 |
| Turns above 2,000 ms of search | 1 | 2 |
| Largest turn excess in ms | 486.64 | 95.12 |

All six guarded late attempts recorded a stopping point. Five were
baselines. On turn 22 the first stopped after choosing a follow-up
without submitting it, and another stopped after revalidation before
copying. Two stopped after resolution, including the third candidate
on turn 46. One stopped after scoring and one after copying. The
bounded late score occurred on a call that fell back. Neither arm
granted more than the available turn balance. One pair of games
cannot establish a change in speed, playing strength or fallback rate.

**Verification and gaps.** Compared both plans against the original
assignments and verified the frozen commands, receipts, counters,
per-turn debits, attempt end times and V8 stop sites. There were no
truncated searches. All 80 selected Java tests passed. The benchmark
suite passed 144 tests and skipped two live service checks. Real
copies exercised expiry during a pass, after attack declaration,
before follow-up submission, and after scoring a challenger. The
campaign disables attack refinement and these two games returned
only land and MAIN searches. Keep reactive and attack evaluation in
ST5d.2c and ST5e.

### ST5d.2b · First-pair feasibility next

Keep the guarded clock and two-line MAIN eligibility. Three of the
four guarded fallbacks in that subset had an on-time first score.
The second-candidate projections were 1,462, 1,106 and 1,176 ms
against 900 ms. These are estimates, not measurements of the skipped
line. The fourth call had only 70.56 ms left on turn 49. Copying
alone took 164.98 ms. Changing follow-up depth cannot recover that
call. ST5d.2c owns the question of when to decline such starts.

Test the half-reservation and transfer of unused time to the second
line before measuring a shared one-choice horizon. Distinguish the
two effects and preserve the last completed comparison as a separate
depth task. Check exact-fit and exhaustion after setup, zero-choice
passes, failed application, interrupted copies and late scores.
Keep a separate count of projections refused, first lines stopped,
and challengers started and scored. Require comparable results from
both lines or retain the heuristic, except for a confirmed immediate
win. Keep broader searches on the guarded policy for these trials.

### ST5d.2a follow-up · Search cost without local time limits

Before changing allocation, run only the Doctor Monte Carlo assignment
`20/3/candidate` from the ST68 development schedule. Keep the three
heuristic opponents and ordinary rollout counts, pruning, lookahead,
memory checks and legality checks. Measure all picker calls including
construction and cleanup. Remove the local decision, projection, rollout
and turn time limits together. The ordinary five-second enclosing AI
session remains in the first run. If it interrupts searches, run the
same assignment separately with a 90-second outer priority session
for the focal controller only. Preserve copied-game safety checks.
Use independent 900-second game and 960-second process watchdogs.
Retain interruptions and report them separately from observed completions.
The earlier guarded run is context only. This diagnostic grants no
permission to change the default clock or combine samples with the campaign.

**[Measured durations](../assessments/F4-E4-T5/workload.json).** Both
games finished normally on the same assignment with fresh JVMs and
matching deck inspection, profile, classpath and seed. The V9
[workload options](../../../tools/commander-benchmark/README.md#measure-search-duration-without-a-local-clock)
only affect opt-in runs. The longer session also covers the Doctor's
heuristics inside priority. Copied-game checks and all three heuristic
opponents retain their own settings. Attack refinement stayed disabled.

| Doctor priority session | Turns | Native game | Picker total | Outside picker | Scored comparisons returned | Interrupted |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 5 s | 44 | 131.86 s | 74.40 s | 57.46 s | 10 | 10 |
| 90 s | 47 | 241.80 s | 83.94 s | 157.86 s | 18 | 0 |

In the five-second run, the ten interrupted calls consumed 49.71 s.
Every one had already scored the first two candidates. Each returned
an AI timeout at selection. An interrupted duration is a lower bound
on the cost of finishing the search. The other ten returned eight
plays and two passes.

With the longer session all 146 recorded attempts scored. Seventeen
searches compared a line that was later pruned and one retained a
live pair. Eleven kept the heuristic, seven changed it and all 18
selected plays succeeded. The median search took 3.44 s and the
longest took 13.39 s for 20 attempts across five candidates. Turn 45
spent 18.00 s on three searches. Thirteen searches exceeded two
seconds and seven exceeded five seconds. Eleven of twelve turns with
searches exceeded the usual two-second allowance in **each** game.

**First pair versus full search.** Measure from picker entry through
the end of the second successful sample in round zero. This includes
setup and copying. In the longer run the median was 1.04 s. Eight of
18 reached that point by 900 ms and 17 by two seconds. All four
two-candidate MAIN calls (excluding land) reached it in 481–679 ms.
Three of those started with less than 1 ms left on the nominal turn
clock. These are retrospective costs on the observed positions.
Earlier cutoffs can change later positions, admission and turn balances.
A first pair can inform allocation even when later sampling is expensive.
It cannot establish that the final recommendation was already known.

**Gap review.** Both receipts, assignment lists, progress digests,
terminal counters, turn balances and individual durations reconciled.
Neither search log truncated evidence. All 82 selected Java tests
passed with a writable temporary profile. The benchmark suite passed
148 tests and skipped two live service checks. The five-second log contains
two worker timeout traces in copied-game follow-up choices. The longer
run contains none. ST5d.2c should distinguish a worker's own timeout
from inherited expiry and identify the affected sample before using
these logs to judge validity. ST5d.2b stays next for first-pair feasibility.
ST5d.2d owns retaining a completed round if deeper sampling stops.
Keep the enclosing AI deadline authoritative.

The games diverged. Of the 109.94 s difference in match duration,
100.39 s fell outside the picker. Turns 31–33 and 35 alone took
66.89 s without a picker call in the longer game. Assign that
unexplained time to F4-E4-T1-ST73 to identify the phases involved.
These two runs do not establish
a new default, an expected throughput change or a strength advantage.

### ST5d.2a extension · Four additional workload games

Before ST5d.2b, check the first observation against four different
development seeds with the Doctor in each seat once. Select ST68
candidate slots `0/0`, `1/1`, `2/2` and `3/3` in order. Run one JVM
at a time under the earlier workload90 conditions. Retain the 90 s
priority safety ceiling and 900/960 s game and process watchdogs.
Keep failed assignments and incomplete observations visible. No
replacement seeds. Use the original `20/3` game as separate context.
Verify the frozen inputs, receipts, progress, scoring and elapsed time.
Distinguish the first two scored lines, a complete first round and
the eventual search result. Report per-game and pooled costs without
inferring strength or selecting a production clock.

#### What a comparison measures

A **candidate** is one option, such as a spell with a particular
target or passing. Forge puts its heuristic choice first. The second
option can be holding mana open. Its position in the list does not
establish that it is the runner-up. A **rollout** plays one option
on a copy of the game and tries to score the resulting position.

Within a **round**, Forge uses a common random seed across options.
The first pair has a score for each of the first two options. Forge
continues through the other candidates. On a subsequent round it
uses a new seed and samples surviving options again. The second pair
in this assessment means a second score for each of those same two
options. It need not coincide with the end of the second round.
Repeated samples, pruning and the preference for the heuristic all
influence the final recommendation. An immediate win can end a
search early. See the [picker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java).

For example, the first MAIN search on turn 26 of the original
`20/3` workload90 game produced these cumulative times from entry.
Option numbers here start at one. The underlying events use zero.

| Round | Option 1 | Option 2 | Option 3 | Option 4 | Option 5 | Option 6 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1.04 s | 1.88 s | 3.26 s | 3.95 s | 4.69 s | 5.57 s |
| 2 | 6.29 s | 7.05 s | 8.16 s | 8.90 s | 9.51 s | 10.36 s |

Forge selected option six after pruning the other five. Stopping
at the first pair would have missed it entirely. In the separate
five-second game all ten interrupted searches had scored **every**
candidate once. Nine also scored the first two options a second
time. The V9 evidence records which samples scored and the final
selection. It lacks numerical scores and intermediate rankings,
so we cannot reconstruct the winner at an earlier stopping point.

#### Four-game results

[Per-search timings and aggregate counts](../assessments/F4-E4-T5/workload-seats.json)
cover the four additional games. The original two games are separate
context. All four new assignments finished normally. The Doctor won
in seat three. Each seat has a different seed and opponent order can
vary, so the differences cannot establish a seat effect or playing strength.

| Doctor seat | Turns | Game | Picker | Calls | Paired recommendations | Simulated wins | Other returns |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 1 | 34 | 182.07 s | 102.70 s | 18 | 17 | 0 | 1 unscored baseline |
| 2 | 31 | 68.24 s | 34.80 s | 14 | 14 | 0 | 0 |
| 3 | 35 | 381.47 s | 322.85 s | 30 | 25 | 4 | 1 priority timeout |
| 4 | 45 | 211.08 s | 128.66 s | 18 | 18 | 0 | 0 |

The picker used 589.02 s of 842.86 s in game. Of 796 recorded
attempts, 794 scored. Of 74 paired recommendations, 50 involved
a competitor later pruned and 24 retained a live pair. Four further
searches ended on a simulated win, three after a single sample.
These are four searches in one game. For all 78 recommendations,
the median was 3.83 s and the maximum was 37.13 s.

The table below follows the **74 paired recommendations** from entry.
Each row counts calls where that milestone was observed. One call
scored the first two options but failed to score a later alternative.
Durations are cumulative and cannot be added together.

| Milestone | Observed | Median | By 900 ms | By 2 s |
| --- | ---: | ---: | ---: | ---: |
| First two options scored once | 74 | 0.96 s | 35 | 60 |
| All options attempted once | 74 | 1.57 s | 20 | 49 |
| All options scored once | 73 | 1.56 s | 20 | 48 |
| First two options scored twice | 74 | 2.40 s | 5 | 31 |
| Final paired recommendation | 74 | 3.86 s | 0 | 18 |

**Breadth matters.** In 12 of the 35 paired searches with more than
two options, Forge selected the third or a later option. Each recorded
a successful play. In nine of the 74 paired searches, the eventual
recommendation had no score yet at two seconds. Cutting off after
two options would hide viable actions. These observations cannot
tell which play would have won the game.

In the narrower two-option MAIN group, 20 of 21 calls returned a
paired recommendation. The other could not score its first option.
Ten of the 20 scored a pair by 900 ms and 18 by two seconds. These
are durations from picker entry. A turn shared across several
decisions can have less time remaining. Neither count predicts
completion under a different policy.

**Long tail.** On turn 27 in seat three the nine-option MAIN search
had scores for all nine after 18.66 s. It finished five full rounds
by 75.61 s and scored eight more options in round six. The enclosing
90 s session expired after 89.51 s inside the picker, with 53 scores
and no recommendation. This duration is a lower bound. The same
game logged two worker timeouts inside simulated follow-up plays.
Neither can be attributed to a specific decision from the log alone.

Verified identical classpath and deck inspection against the original
probe and checked the frozen plans, commands, assignments, parent
receipts, terminal counters, progress digests and turn debits.
Independently reconstructed milestones and selected indices from raw
attempts. No evidence was truncated. The first game contributed
18 searches and the third contributed 30. Pooled search timings
give more weight to games with more decisions. These four games
share a pod and remain development evidence only.

#### Gap review and priority

* **ST5d.2b stays next** for exactly two MAIN options. Here a first
  pair covers the complete first round. Preserve the equal turn
  allowance, reservation and carryover trial. A successful pair only
  establishes that a comparison was possible.
* **ST5d.2c** should measure time to sample all initial candidates
  on wider searches. Record how often a proposed cutoff excludes the
  eventual recommendation. Keep worker timeouts separate until they
  can be attributed to a particular simulated action.
* **ST5d.2d.1 proposed before changing depth.** Measure how often the
  preferred option after a complete round agrees with the eventual
  recommendation. Use a local index and completed round number in
  development only. Preserve the production tie, bonus, pruning and
  override rules. Exclude incomplete rounds and distinguish early
  wins. Do not export scores or hidden state. This evidence is needed
  to assess the cost of stopping early. Timing alone cannot predict
  decision quality. Test retaining the last completed round inside
  the local budget before position-based allocation. Always honor the
  enclosing AI deadline.
* **ST4e proposed for copied-play failures.** On turn 28 in seat one,
  the first rollout entered application, recorded no follow-up or
  scoring time and returned `NO_SCORE`. Its alternative scored.
  The picker fell back in 439 ms and the live controller successfully
  played the same ability. Investigate the copied action's application
  result and revalidation separately before attributing this to a
  timer or an engine defect. The observation does not certify matching
  targets or resolution.

### ST5d.2b.1 · Retrospective timing test

Before running a new policy, use the four existing V9 streams to
test the timing assumptions for the first two-option MAIN round.
Keep all 21 eligible calls including unscored attempts. Compare the
existing projection with reserving half the post-setup interval for
the second option and transferring unused first-option time. Check a
fixed split without transfer and a common deadline as controls.
Measure 900 ms with a fresh allowance and separately with the
observed nominal turn balance. Report the sensitivity to the deadline.
Use the recorded sample endpoints, including cleanup. Keep the
original workloads separate from any later live policy test.

**[Timing results](../assessments/F4-E4-T5/first-pair-timing.json).**
All 21 observations came from the four workload90 games. Twenty had
scores for both options. The unscored baseline in seat one remains
in the evidence and cannot contribute to any successful pair count.
Only the first round is tested. No new games or changed timeouts.

Use picker entry as time zero. Let S be time to the start of the
first attempt, A the end of that attempt, B the end of the second
and D the hypothetical hard cutoff. Charge all gaps between attempts
to the second interval. The table counts scored pairs that fit.

| Fresh D | Projection | Fixed halves | Half with carryover | Shared cutoff |
| --- | ---: | ---: | ---: | ---: |
| 450 ms | 2 | 2 | 2 | 2 |
| 900 ms | 9 | 7 | 9 | 10 |
| 1,500 ms | 17 | 16 | 17 | 17 |
| 2,000 ms | 18 | 17 | 18 | 18 |

* Projection requires the second admission check plus the duration
  of attempt one to fit by D, and the observed B to fit by D.
* Fixed halves requires A − S to fit in the first half of D − S
  and B − A to fit in the second. An odd nanosecond goes to the
  second option.
* Carryover keeps the first half constraint and permits B through D.
* Shared cutoff only requires B through D. This retrospective upper
  bound uses the observed costs of both samples, which are unknown
  at admission. It cannot guarantee safe stopping within an operation.

At 900 ms the projection admitted 13 of the 20 scored cases. Four
finished late. One rejected pair would have fit. On turn 30 in
seat three, the first attempt finished at 480 ms and both finished
by 873 ms. The 957 ms projection and the half reservation both
exclude it. On turn 11 in the same seat the first ended at 164 ms
and both ended by 885 ms. Carryover covers the slower second
option here. A fixed split misses it.

**Turn balance.** Fourteen calls entered with zero nominal time
remaining because the diagnostic had allowed earlier work to continue.
Clipping D to the observed balance leaves three scored pairs for
projection, three for carryover, one for fixed halves and three for
the shared cutoff at 900 ms. A live bounded run could take different
actions and leave different balances. These counts measure sensitivity
to earlier spending. They do not forecast an actual fallback rate.

**Where time went.** The four child JVMs spent 842.86 s in matches
out of 909.58 s from launch to process exit. The separate 13.26 s
of slot preparation precedes launch. Within matches, the picker
used 589.02 s. Stage timings cover the first attempt of each of
80 searches, totaling 59.25 s. Simulated follow-up used 37.92 s
and copying used 9.09 s. These figures do not measure the stage
mix of later rollouts. The Python supervisor starts Java, monitors
the child and checks files. The Java picker owns the search clock.
Startup and preparation are separate from picker time.

**Review.** Verified raw V9 progress, parent receipts, sample endpoints
and stage totals against the earlier evidence. All 82 selected Java
tests passed. Matching the projection on these cases gives no evidence
that half reservation alone improves coverage. Keep the live ST5d.2b
trial separate. Check both a slow first option and a slow second
option, exact equality, actual turn clipping and cleanup. Measure
operations saved on failed pairs as well as returned comparisons.
ST5d.2c retains wider-call coverage. ST5d.2d.1 retains the intermediate
recommendation question. No production budget change follows from this
small, single-pod timing test.

### ST5d.2d.1 · Convergence pilot

Selected for analysis before the live timing trial. First reconcile
the four V9 games. Their final choice and attempt flags cannot give
intermediate rankings or outcomes for options after removal.

Use an isolated development build on ST68 Doctor slot `1/1/candidate`
(the quickest of the four prior games). Keep the existing workload90
safeties and 900/960 s watchdogs. Attempt 20 paired rounds without
pruning, preserving early wins and failed attempts. Use only complete,
fully scored matrices for the 20-round comparison. Report exclusions
and deadline costs. No pooling with campaigns or setting changes.

1. Reuse the native selector after every full round. Record the chosen
   index separately from the ordering of heuristic-adjusted means,
   including ties. Check terminal recommendations against V9 results.
2. Replay the native pruning rule on the same prefixes through six
   rounds, freezing sample counts for eliminated options. Compare with
   the unpruned recommendation at six and 20 rounds.
3. Check agreement on disjoint samples of 1, 2, 4, 6 and 10 rounds
   per option from the same position. Treat this as repeatability,
   without inferring confidence in a game win or an optimal move.
4. Count battlefield permanents and creatures at entry. Compare per
   rollout duration as well as whole search cost and candidate count.
   Treat these as descriptive measures. No hidden cards, numeric
   scores or model features should be exported.

#### Commander convergence results

The [ordered study data](../assessments/F4-E4-T5/convergence-commander.json)
are from one deliberately short prior assignment. The new game ran
331.57 seconds, including 288.19 seconds in search. The same seed and
lineup do not imply the same later positions. The game produced 20
searches, 56 candidate options across those searches and 1,120 scored
rollouts. Each search completed 20 rounds. No logs were truncated and
no worker timeout was logged.

In the four earlier games, 24 of 74 paired recommendations used a
different index from the heuristic. That counts final overrides. This
experiment measures changes **within** a decision. It compares each
prefix of completed rounds with the last one from the same position.

| Complete rounds per option | Same recommendation as round 20 | Same full ranking as round 20 | Cumulative time across searches |
| ---: | ---: | ---: | ---: |
| 1 | 18/20 | 20/20 | 17.00 s |
| 2 | 20/20 | 20/20 | 32.95 s |
| 4 | 20/20 | 20/20 | 66.38 s |
| 6 | 20/20 | 20/20 | 98.03 s |
| 10 | 20/20 | 20/20 | 158.12 s |
| 20 | 20/20 | 20/20 | 288.09 s |

Time runs through the final sample in each prefix. It includes work
on earlier rounds and instrumentation, and excludes final selection
and cleanup after the last sample. It cannot predict the duration of
a game that stopped at that prefix.

The ranking counts how many options have a strictly higher running
mean after the heuristic bonus. Ties share a rank. The actual selector
also uses a stricter single-sample override threshold, paired wins and
other policy rules. Calls 4 and 6 kept the heuristic after one sample
despite a higher-ranked alternative. Both switched to the second
option after two rounds and stayed there. No full ranking changed.

**Pruning check.** On the same samples, the ordinary rule would have
dropped 28 options in 13 searches. Freeze an option's samples at
elimination, stop pruning when only one remains or after six rounds,
and use the same native selector. All 20 resulting choices agreed
with the unpruned choices at six and 20 rounds. These positions alone
cannot establish how the rule handles closely matched plays.

**Repeatability check.** For each sample size and position, shuffle
whole rounds 200 times with a separate deterministic generator.
Select independently from each of two disjoint groups in each split.
Keep the same sampled world across options within a round. Average
agreement equally over positions. Agreement was 99.5% at one sample
per option and 100% at two, four, six and ten. Repeated splits reuse
the same data. Even perfect agreement cannot validate the evaluator.

**Verification and gap review.** The isolated Java study build reused
the picker selection code for every prefix and the terminal result.
The V9 reader verified the plan, receipts, final counters and sample
order. All 20 terminal choices matched the final index recorded by
the picker. Those checks establish consistency, not optimal play.
The slot had two land, thirteen MAIN and five response searches.
Sampling a quick assignment can miss expensive or uncertain decisions.
Keep broader pod and seat testing under ST5e. Investigate sensitivity
to hidden draws and control board size separately before selecting
a stopping rule.

#### Controlled battlefield cost

**Controlled cost check.** Separate from Commander, use the stock
picker on four-player constructed fixtures at second main. Fix two
basic lands and two vanilla creature options for the pilot. Give each
opponent 2, 8 or 16 permanents, either all basic lands or half lands
and half vanilla creatures. Hold library size and sampling fixed.
Run two warm-up blocks and six measured blocks with rotated order,
eight rollouts per call. Check counts, target position and absence of
live play before reporting per-call and first-copy costs. These fixtures
isolate simple changes to size and composition, without estimating
the cost of individual card text or Commander interactions.

The [two timing runs](../assessments/F4-E4-T5/convergence-board.json)
used the stock picker, Grizzly Bears and Runeclaw Bear with two
Forests for the pilot, and four 30-card Forest libraries. Each
opponent had either Forests only or an even mix of Forests and
Grizzly Bears. No pruning or local timer. Warm-up costs kept
declining during the first six measured blocks, so a fresh JVM
repeated the experiment with 12 warm-up and 12 measured blocks.

| Total permanents | Lands only | Mixed board | Creature count on mixed board | Blocks where mixed cost more |
| ---: | ---: | ---: | ---: | ---: |
| 8 | 14.0 ms | 18.1 ms | 3 | 10/12 |
| 26 | 27.1 ms | 62.2 ms | 12 | 12/12 |
| 50 | 34.7 ms | 122.2 ms | 24 | 12/12 |

Each time is the median of the second run's 12 picker durations
divided by eight attempts per call, including shared setup. At
50 permanents the ratio of medians is 3.5. The median within-block
ratio is 3.24. Both runs found the mixed board slower in every
measured block at sizes 26 and 50. Absolute times remained sensitive
to run order and warm-up. At 50 permanents first-copy medians were
10.02 ms for lands and 9.17 ms for the mix, so the first copy alone
cannot explain the observed cost difference.

**Review.** The second run checked all 576 measured rollouts and
576 warm-up rollouts for scoring, order and fixed candidate count.
Hand and battlefield sizes remained unchanged after each search.
The live game also shows limits to a simple count. Searches 8–10
each had 37 permanents, 12 creatures and two options, yet median
attempts took 209, 85 and 468 ms. These were different positions
and routes. ST5d.2c should separate follow-up work, phase and
trigger activity before using board counts to allocate time.

#### Hidden draw sensitivity and pruning

**High-variance check.** The early live positions showed little
variation. Add a separate constructed stress case, never pooled with
Commander. Compare a fixed Rumbling Baloth with Collected Company in
second main using four Forests, 30 cards left and 3, 5, 7 or 9
Leatherback Baloths among Forests. Use three seed streams per
composition and 100 unpruned rounds. Compare disjoint groups through
50 and pruning through six. Treat the three repetitions as repeated
samples of four test positions. Verify both plays score each round
and the 100-round selection matches the picker. Neither score ordering
nor agreement measures long-term play quality.

The [stress-case data](../assessments/F4-E4-T5/convergence-variance.json)
use the two options in that order. Collected Company can put up to
two eligible creatures among the top six cards onto the battlefield.
Rumbling Baloth is the fixed heuristic baseline. These are constructed
four-player positions with four Forests per player, no other starting
permanents and no opponent cards in hand. The other libraries contain
30 Forests each. Each search samples new hidden worlds from one
position. The cap of 100 was set directly in the isolated study,
outside the normal profile range.

**Convergence.** Over 12 runs of 100 rounds, every one of the 2,400
attempts scored. Nine runs changed choice at least once, with 38
changes over 1,188 successive round transitions. Seven changed
ranking. Eight runs had settled on their eventual recommendation
by round six, ten by round 20 and eleven by round 50. The last switch
occurred at round 64. At round ten all 12 happened to match round
100, yet four later switched away and back. A match at a single
checkpoint can overstate stability.

**Decision repeatability.** Each cell is the percentage of two
disjoint groups from the same 100 rounds returning the same choice.
Use 200 randomized splits per run and sample size, maintaining the
pairing across options. Each column averages the three seed streams
for that library. With 50 samples per group, the groups are exact
complements. The splits share data and cannot be treated as hundreds
of independent games. Even the 100-round recommendation differed
across seeds in the five-hit case.

| Samples per option per group | 3 hits | 5 hits | 7 hits | 9 hits | Overall |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 76.8% | 57.5% | 54.0% | 54.3% | 60.7% |
| 2 | 63.8% | 52.5% | 57.8% | 73.0% | 61.8% |
| 4 | 65.0% | 50.8% | 66.7% | 91.0% | 68.4% |
| 6 | 72.0% | 52.5% | 72.3% | 96.0% | 73.2% |
| 10 | 85.0% | 52.2% | 81.3% | 99.2% | 79.4% |
| 20 | 92.7% | 53.7% | 95.7% | 100% | 85.5% |
| 50 | 100% | 46.0% | 99.8% | 100% | 86.5% |

**Pruning.** The default rule can begin after two samples. It
compares the leader's mean advantage with a threshold using the
estimated standard error of the paired differences. Two samples can
give an unrepresentative estimate of variability. In six runs the
rule removed an option. In one of those six it removed the option
that won at the same six-round horizon with pruning disabled.

Run 7 had seven hits in 30 cards. The rule dropped Collected Company
after two rounds. Without pruning, that spell became preferred at
round five, lost the lead at 13 and regained it at 17 through round
100. The ordinary picker reproduced the result on a fresh fixture
with the same random stream. Pruning produced four attempts and
selected Rumbling Baloth. With pruning disabled, both 12 and 200
attempts selected Collected Company.

**Verification.** Rebuilt each position for all three stock-picker
conditions, with the local time budget disabled in all three.
The random generator immediately before search used seed
`34000 + 100 × hits + trial`, trials one through three. Each replay
matched its corresponding recommendation, and all pruning sets
matched, across 36 checks. Of three disagreements between pruned
six and unpruned 100, two occurred without any pruning. They came
from additional samples. No optimal play or win rate is established.

#### Decision repeatability targets

The owner accepts **at least 85% agreement for initial development** and
would prefer **90% or more**. Apply these as study-level goals for how
often two searches from the same position recommend the same action.
Agreement alone cannot establish good play or confidence in a deck's
win rate. Keep the same time allowances across deck strategies.

For ST5d.2d.2, compare current, delayed and disabled pruning using
the same positions and round limits. Within a position, compare two
independent random streams under the same rule. Reuse those streams
across rules to isolate pruning effects. Average agreement equally over
positions within each declared workload. Report the denominator, results
by scenario and the spread across positions. Count missing comparisons,
timeouts and fallbacks separately. Never credit two fallbacks as agreement.
Check against unpruned choices at the same limit so consistently dropping
a promising option cannot count as an improvement on repeatability alone.

The [constructed pilot](../assessments/F4-E4-T5/convergence-variance.json)
illustrates why the distribution matters. At 20 samples per action, mean
split agreement was 85.5%, with 9 of 12 runs reaching 85% and 8 reaching
90%. At 50 samples it was 86.5%, with 10 runs reaching both targets.
The five-hit case averaged just 46.0% at 50. These splits reuse rounds
and the two halves at 50 are complementary. Check independent streams
before generalizing. Keep the constructed cases separate from Commander.

ST5e should report the cost of reaching each target on fresh Commander
positions, including any shortfall within the safety limits. Use measured
game throughput for the [calendar trade-off](Commander-Outcome-Analysis.md#planning-an-evaluation-for-a-weekly-pod).
These goals specify neither a minimum rollout count per call nor a reason
to extend a running search or campaign.

**Priority after review.** Keep the live two-option allocation test
separate. Insert ST5d.2d.2 before any change to pruning or the final
budget. Compare the existing rule with delayed pruning and no pruning
at equal horizons on fresh development positions. Report same-horizon
reversals, total work and interruptions separately. Include both
uncertain draws and lower-variance alternatives. Preserve all parent
deadlines. ST5e owns independent deck, seed and seat validation.

### ST5d.2d.2 · Delayed pruning comparison

**Development protocol.** Compare the two-round rule, first pruning
after four rounds and disabled pruning. Run each at both six and 20
rounds per option. Use a disposable picker build with only the first
eligible round varied. Keep all other selection, rollout and safety
behavior. Rotate execution order. No changes to profiles or live play.

Rebuild the four-player stress fixture with a 32-card library and
2, 5, 6 or 10 eligible creatures. The extremes provide less ambiguous
alternatives. Use 20 disjoint seed pairs per position, sharing each
stream across all six conditions. Verify scored samples, option order,
live zone counts, prune counts and matched results when nothing
was eliminated. Retain the per-search observations. Report agreement
out of 80 pairs, changes from no pruning out of 160 searches, work,
interruptions and scenario differences at each limit. Compare savings
in rollouts rather than extrapolating game duration from these fixtures.

#### Results on fresh streams

The [fixture and checker](../assessments/F4-E4-T5/delayed-pruning/README.md)
cover [960 searches](../assessments/F4-E4-T5/delayed-pruning/trials.csv).
All 17,680 attempts scored. No timeouts, fallbacks or missing pairs.
Workload mode removed local picker time limits. Each search retained
a 90-second AI deadline, with 960 seconds for the test process.
Use the rollout totals to compare work. The picker charges include
JVM warm-up and cannot forecast campaign duration.

Each row covers the same 160 streams grouped into 80 disjoint pairs.
Agreement means the two searches in a pair returned the same action.
A reversal means a different choice from disabling pruning on that
stream at that cap. The unpruned choice is a comparison point only.

| Cap per option | First pruning round | Agreement | Reversals | Rollouts | Work saved vs off | Picker seconds |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 6 | 2 | 61/80 (76.25%) | 1/160 | 1,328 | 30.8% | 18.26 |
| 6 | 4 | 62/80 (77.50%) | 0/160 | 1,682 | 12.4% | 23.81 |
| 6 | Off | 62/80 (77.50%) | — | 1,920 | — | 28.06 |
| 20 | 2 | 65/80 (81.25%) | 5/160 | 2,774 | 56.7% | 40.63 |
| 20 | 4 | 66/80 (82.50%) | 2/160 | 3,576 | 44.1% | 48.91 |
| 20 | Off | 64/80 (80.00%) | — | 6,400 | — | 88.20 |

**Agreement by position.** Each cell counts matches among 20 pairs.
The hit count is the number of creatures Collected Company could
find in the 32-card library.

| Hits | 6, round 2 | 6, round 4 | 6, off | 20, round 2 | 20, round 4 | 20, off |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 2 | 20 | 20 | 20 | 20 | 20 | 20 |
| 5 | 12 | 13 | 13 | 13 | 12 | 10 |
| 6 | 10 | 10 | 10 | 13 | 14 | 14 |
| 10 | 19 | 19 | 19 | 19 | 20 | 20 |

With pruning off, raising the cap from six to 20 changed 22 of 160
choices. The five-hit case accounted for 13 of them. At 20 rounds
exactly 20 of its 40 streams chose each action. Delaying pruning also
split those choices evenly, but swapped the answers on streams 19
and 22. Both swaps increased paired agreement while disagreeing with
the reference. This illustrates how agreement alone can mislead.

**Sensitivity.** As a supplementary check, average over possible
pairings within each position. At 20 rounds the expected agreement
was 77.02% for the two-round rule and 78.97% for both other rules.
The observed one-pair gain from delaying pruning is too small to
establish superiority. These four deliberately balanced stress cases
have a different mix and sampling method from ST5d.2d.1. Neither
study estimates the frequency of such decisions in Commander.

**Verification.** The unmodified picker reproduced the original and
disabled conditions for all six stream and cap combinations with
reversals and eight controls. All 28 replays matched on choice, work
count and elimination. A separate aggregation verified the agreement,
reversal and work totals. The checker also rejected missing, duplicate,
unmatched and inconsistent trials.

**Decision and gaps.** Delaying pruning used 802 additional rollouts
at the 20-round cap and avoided three reversals. In the five-hit case,
both rules still eliminated Collected Company on stream 19 at round
seven, and both dropped Rumbling Baloth on stream 22 by round four.
No condition reached the 85% initial target overall. Keep current
defaults. Proceed with the separate ST5d.2b live timing trial.
Plan ST5d.2d.3 before selecting an adaptive stopping rule. Compare
20 and 50 rounds on fresh independent streams near the five- and
six-hit boundary with the same controls. Measure whether extra samples
settle those choices and retain both directions of reversal. ST5e
owns representative workload weighting, deck and seat validation.

### ST5d.2b.2 · Live first-pair allocation

**Selected development scope.** Isolate the time split before changing
follow-up depth. Use the ST5d.2a assignment and outer limits. Compare
one projected pair with one reserved pair in separate JVMs, in that
order. Restrict both to exactly two constructed MAIN spell or ability
options. Leave land, wider and other routes on the guarded clock.
Preserve the normal follow-up horizon and immediate-win shortcut.
Charge setup before dividing the remaining time, including cleanup
in each attempt. Require two usable scores for comparative results.

Test exact fit, exhausted setup, failed lines and boundary stops on
copied positions, then reconcile the receipts, turn debits, limits,
admissions and scored pairs against the progress records. Keep the
shorter horizon separate for ST5d.2b.3. No profile or campaign change.

**[Live results](../assessments/F4-E4-T5/live-first-pair.json).** Both
games finished normally with verified terminal counters, identical
assignments and classpaths, a 180-second game clock and 240-second
watchdog. Each arm spent its own measured time on each turn. The two
games diverged, so matching turn numbers do not imply matching states.

| Measure | Projected | Carryover |
| --- | ---: | ---: |
| Global turns | 59 | 55 |
| Native match seconds | 99.77 | 167.03 |
| All picker calls | 22 | 27 |
| MAIN wider or ineligible / LAND / RESPOND | 11 / 4 / 0 | 6 / 7 / 7 |
| Two-option MAIN calls | 7 | 7 |
| First attempts stopped at a boundary | 1 | 4 |
| Challenger refusals for time | 2 | 0 |
| Challengers started / scored | 4 / 4 | 3 / 2 |
| Eligible calls with a scored pair | 4 | 2 |
| Eligible picker seconds | 3.35 | 2.72 |
| All routes with a scored pair | 8 | 8 |
| Turns above balance / largest excess ms | 1 / 4.03 | 3 / 89.48 |

The projected arm declined its second option at projected totals
of 1,026 and 903 ms against 900 ms. The reserved arm stopped four
first attempts, including two on turn 46 with only 78 and 38 ms
left at entry. Its one challenger that used more than a fixed half
finished 10.48 ms late after phase advancement. It contributed no
score. Neither arm granted more than the turn balance. Elapsed time
can still exceed a grant inside one operation.

**Review.** The two-line scope excluded the separate land route even
though its picker mode is MAIN. The V10 reader checks this against
the controller disposition. It verifies the split from the actual
first start, flags late attempts against the correct cutoff and
rejects a comparison when a challenger fails. Reconciled all observed
charges against the original per-seat, per-turn balance and receipts.
This small diagnostic gives no reason to adopt carryover. Keep
ST5d.2b.3 next to isolate follow-up depth. Prioritize the two short
turn 46 starts under ST5d.2c when assessing admission with little
time left. Keep the existing pause and fallback policy.

Validation passed 85 focused Java tests and 150 benchmark tests.
The two live service checks were skipped on this host.

### ST5d.2b.3 · One follow-up per option

Use the same development assignment, carryover and outer clocks as
ST5d.2b.2. Compare the normal horizon against one explicit follow-up
per attempt across phase and opponent loops, in separate processes
on one build. A pass consumes that choice. Preserve lower caps, both
options, phase progression, resolution, evaluation and the guarded
fallback. Account for choices even without progress output. Verify
both receipts, score coverage, pauses and per-attempt caps. This
diagnostic cannot establish whether the shorter evaluation is stronger.

**[Live results](../assessments/F4-E4-T5/live-short-pair.json).** Both
receipts were normal and the final snapshots reconciled. The new
control and short trial used the same build, profile, pod and assignment.
Keep this control distinct from the previous carryover game. Timing
can change the game path even on identical assignments.

| Measure | Normal carryover | One choice |
| --- | ---: | ---: |
| Turns | 46 | 49 |
| Native match seconds | 102.95 | 96.18 |
| All picker calls | 13 | 19 |
| Other MAIN / LAND / BLOCKED / RESPOND | 3 / 3 / 0 / 0 | 8 / 4 / 2 / 1 |
| Eligible first pairs | 7 | 4 |
| First attempts stopped | 5 | 2 |
| Challenger starts / scores | 2 / 2 | 2 / 1 |
| Eligible paired recommendations | 2 | 1 |
| Follow-up choices / passes / submissions | 8 / 8 / 0 | 3 / 3 / 0 |
| Skips during MAIN or reactive pauses | 4 | 22 |
| All routes with a scored pair | 4 | 3 |
| Largest excess above turn balance in ms | 345.39 | 130.31 |

**Review.** All four eligible short searches recorded a cap of one.
No expired sample supplied a score and no deadline exceeded the
available balance. Even with no explicit follow-up, a first attempt
on turn 42 stopped after phase advancement in each game. A challenger
on turn 22 of the short game also stopped there. Inspect these under
ST5d.2c alongside the earlier low-balance starts. Time spent inside
a rules operation can carry a sample beyond a deadline.

The copied-position tests cover passes across phases, a fresh choice
for the second option, actual play without diagnostics and a lower
zero cap. All live follow-up choices in the eligible subset were passes.
**ST5e gap** — include positions with multiple available follow-up
spells when checking which recommendations a short horizon changes.
Neither timing nor comparative quality can be generalized from this
sample. Keep the horizon opt-in and continue with ST5d.2d.3.

Validation passed 87 focused Java tests and 151 benchmark tests.
The two live service checks were skipped on this host.

### ST5d.2d.3 · Sensitivity at 20 and 50 rounds

**Selected scope.** Use the ST5d.2d.2 picker build and four-player
fixture at five and six hits. Use 20 fresh seed pairs per position
with a new seed generator root of 1039417. Run each search with a
20- and a 50-round cap under the two-round, four-round and disabled
pruning rules. Preserve process and search limits and verify that
the random streams are disjoint from the earlier experiment. Compare
within-position repeatability, switches across caps, reversals against
no pruning in each direction, and rollout counts. Retain all outcomes
and check the sensitivity to re-pairing. These are the two uncertain
positions only. Keep them separate from the earlier four-position mean.

**[Fresh observations](../assessments/F4-E4-T5/delayed-pruning/sensitive.csv).**
All 480 searches completed, with 27,100 scored attempts, no timeouts
and no fallbacks. Each cell below counts same-action recommendations
in 20 disjoint pairs. Each row uses the same 80 streams across
both positions. Reversals count choices differing from no pruning
at the same horizon, split by the direction of the change.

| Cap | First prune | Five hits | Six hits | To Baloth | To Company | Rollouts | Picker seconds |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 20 | 2 | 9/20 | 12/20 | 3 | 3 | 2,192 | 25.95 |
| 20 | 4 | 10/20 | 12/20 | 0 | 1 | 2,648 | 30.40 |
| 20 | Off | 11/20 | 12/20 | — | — | 3,200 | 37.31 |
| 50 | 2 | 8/20 | 17/20 | 5 | 3 | 4,972 | 61.18 |
| 50 | 4 | 9/20 | 18/20 | 1 | 1 | 6,088 | 74.01 |
| 50 | Off | 9/20 | 18/20 | — | — | 8,000 | 98.54 |

**Five hits.** Without pruning, 19 of 40 streams preferred Collected
Company at each cap, yet 18 changed choice between caps. Nine went
each way. The average agreement over possible pairings was 48.85%
at both caps. The drop from 55% to 45% in the original pairs is
sensitive to pairing. The data do not show that more samples harmed
the decision.

**Six hits.** Without pruning, 30 of 40 streams preferred Company
at 20 rounds and 38 at 50. All eight switches went toward Company.
Agreement rose from 60% to 90% in the original pairs. Averaging over
possible pairings gives 61.54% and 90.26%. These pairings reuse the
same observations. With only 20 original pairs, one match changes
the observed percentage by five points.

**Pruning and cost.** At 50 rounds, delaying pruning from two rounds
to four reduced reversals from eight to two, using 1,116 additional
rollouts. It saved 23.9% of the unpruned work. Both remaining
reversals were at five hits. Across caps, 15 of 40 choices switched
at five hits for either pruning rule. At six hits, seven switched
with early pruning and eight with delayed pruning. All three rules
fell short of 85% over these two positions together. This targeted
test cannot determine the Commander-wide rate or win probability.

**Review and priority.** Keep defaults. ST5d.2c proceeds first for
wider searches and operations crossing deadlines. Add ST5d.2d.4
before choosing an adaptive stopping rule. Distinguish a close
evaluation from an unstable large advantage on development fixtures.
Check if a measure available at the proposed stopping point predicts
later switches, price additional work and preserve the uncertain
category. Do not assume all disagreements have the same gameplay
cost or relax the agreement target. Keep action assessment separate
from game outcomes. No new score fields in live traces.

**Verification.** The [checker](../assessments/F4-E4-T5/delayed-pruning/README.md)
reconciled the two horizons, matched random streams and disjoint
effective seeds across studies. It rejected missing and duplicate rows,
a colliding Java seed and an altered early stop. Independent aggregation
verified the counts and re-pairing results for both studies. The
unmodified picker reproduced all 36 checked outcomes, elimination
records and work counts, including every reversal and the controls.

### ST5d.2c.1 · Breadth before depth

**Selected retrospective.** Reconcile all four V9 development games.
Separate two-option responses, end steps, lands and wider MAIN calls.
Compare scored coverage through the first two options, through every
initial option and through the first score of the eventual pick.
At 900, 1,500, 2,000 and 5,000 ms from entry, compare a shared cutoff
with equal reservations carrying unused time forward. Test 900 ms
clipped to recorded turn balances separately. Keep failed scores,
unpaired wins and interrupted searches visible. Use only recorded
durations for this feasibility check. Do not change a runtime policy.

**[Measured breadth](../assessments/F4-E4-T5/breadth-timing.json).**
All 80 calls matched the four verified progress streams. The table
covers 35 paired recommendations with more than two candidates.
Their first pass through the list took a median 2.21 seconds. Of
27 wider MAIN decisions, 12 selected option three or later. None of
the eight wider land decisions did.

For a fresh cutoff D measured from picker entry, count the attempts
that finished by D, including cleanup. The reservation comparison
stops at the first attempt that would exceed its cumulative share.
With first start S and N options, the deadline for option i is
`S + floor((D − S) × i / N)`, using one-based indices. This transfers
unused time forward. A failure within time still costs its duration.
It prevents full score coverage but need not prevent later attempts.
These are retrospective limits on recorded work. They cannot predict
the selected play or the cost of a different game path.

| Cutoff | First two scored | All attempted | All scored | Eventual pick lacked a score | Of those, pick after two | All scored with reservations | Pick lacked score with reservations |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 900 ms | 18 | 3 | 3 | 18 | 11 | 3 | 32 |
| 1,500 ms | 25 | 8 | 8 | 11 | 8 | 8 | 25 |
| 2,000 ms | 27 | 16 | 15 | 6 | 5 | 11 | 22 |
| 5,000 ms | 35 | 28 | 27 | 2 | 2 | 27 | 7 |
| 900 ms clipped to observed balance | 5 | 0 | 0 | 28 | 12 | 0 | 35 |

Fifteen of 35 calls entered with no nominal turn time left in the
unbounded workload. Do not interpret the clipped row as a live failure
forecast. At 900 ms in the shared-cutoff row, the eventual choice was
missing in 16 of 27 wider MAIN calls and two of eight wider land calls.
Both choices still missing at five seconds were MAIN plays. Their
first scores arrived at 6.34 seconds for option three and 9.43 seconds
for option five. Scoring the first two options left both uncovered.

**Other routes.** At 900 ms, first pairs fit in five of nine RESPOND
calls, zero of one END_STEP, two of nine two-option LAND and ten of
20 paired two-option MAIN calls. At two seconds the counts were
eight, one, six and 18. These 39 and the 35 wider calls cover all
74 paired recommendations. The evidence also retains four immediate
wins, the two-option failed baseline and the nine-option deadline
without a recommendation. Do not label those six as paired outcomes.

**Review.** Reconciled every timing group against the earlier
[workload milestones](../assessments/F4-E4-T5/workload-seats.json).
Independently checked all 35 cutoff rows by computing the smallest
total budget each recorded prefix required. On turn 25 in seat one,
option three failed but option five scored and was selected. ST4e
should include this alongside the turn 28 failure. A strict split
would have excluded the eventual pick in 32 of 35 calls at 900 ms.
Keep broader allocation off. ST5d.2c.2 next checks low remaining
balances against the live guarded traces. ST5d.2c.3 owns missing
operation-level start times and attribution of copied worker timeouts.

### ST5d.2c.2 · Low turn balances

**Selected retrospective.** On the four verified V10 games, model
declining a call when the controller's remaining turn balance at
entry is strictly below 50, 100, 200, 450 or 900 ms. Use known
balance only. Record observed costs, comparisons, immediate wins,
noncomparative results and actual stops in each affected subset.
Keep the two carryover runs distinct. Recheck guarded V8 late
examples separately. These are development observations with no
replay of downstream actions or redistribution of unused time.

**[Live balance review](../assessments/F4-E4-T5/low-balance.json).**
All 81 V10 calls reconciled to their final snapshots and per-turn
debits. The four games used the same assignment. The counts below
describe the observed calls that each threshold would decline before
search. Decisions, pause streaks and the next available balance can
change after a refusal. The charged time is observed cost, not a
prediction of net savings.

| Minimum at entry | Declined | Scored attempts | Paired recommendations | Charged ms | Calls beyond balance | Excess ms |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 50 ms | 1 | 0 | 0 | 53 | 1 | 14 |
| 100 ms | 2 | 0 | 0 | 93 | 1 | 14 |
| 200 ms | 6 | 0 | 0 | 870 | 5 | 302 |
| 450 ms | 6 | 0 | 0 | 870 | 5 | 302 |
| 900 ms | 9 | 4 | 1 | 2,901 | 6 | 648 |

There were no immediate wins in the four games. Of the six starts
below 200 ms, one came from projection, four from the first carryover
game, none from the second and one from the one-choice game. Three
stopped after copying and one each after revalidation, before phase
advance and after phase advance. Separately, the earlier V8 turn 49
started with 70.56 ms and took 165.68 ms through a stop after copying.
The archived late cases cannot establish V8 coverage at that threshold.

**Review.** No starts occurred between 200 and 450 ms. This sample
cannot distinguish those minima. Requiring 900 ms would have declined
a three-option MAIN comparison on turn 46 that scored all three in
360 ms with 573 ms remaining. Five low-balance overruns account for
302 ms of 648 ms total excess. A single wider turn 42 MAIN attempt
spent 1,162 ms against 817 ms and stopped after a choice. The exact
excess reconciled both by summing charges per turn and by comparing
each call to its remaining balance.

**Priority.** Keep defaults and investigate operation duration first
under ST5d.2c.3. Twelve of 34 recorded boundary stops followed phase
advancement, but only one of those 12 had less than 200 ms at entry.
A stop site alone cannot show when the operation began. Add ST5d.2c.4
as a proposed matched admission trial after attribution. Test a
200 ms minimum against the current clock on fresh development
assignments, reporting declined pairs, bypass reasons, pause behavior
and remaining time on subsequent calls. Do not use a future cost or
a deck identity to make admission decisions.

### ST5d.2c.3 · Operation timing and copied worker waits

**Selected scope.** Observe the existing guarded clock on development
assignments `20/3/candidate` (prior low-balance examples) and
`2/2/candidate` (prior copied worker waits). Keep V8 eligibility,
sample counts, scoring, pauses and timeouts. Add opt-in V11 evidence
of ordered attempt-local checks, including the last on-time reading
and first late reading. Measure a copied controller's evaluation wait
timeouts around each explicit rollout choice. Preserve the difference
between worker timeout, picker stop and enclosing deadline. No new
model inputs, action labels or authority to interrupt engine work.

Verify ordered bounds, timing reconciliation, no scores after a stop,
choice attribution, legacy isolation, incomplete records and reader
rejection of inconsistent evidence. Check original assignment identity
and parent receipts. A worker message without a linked choice stays
unattributed. Keep the proposed 200 ms admission change separate.

**[Observed intervals](../assessments/F4-E4-T5/operation-timing.json).**
Both assignments finished normally with verified final counters.
The two runs used the same build and profile with 180 s game and
240 s process limits. They repeated existing development seeds.
The first ran for 125.73 s of match time, the second for 56.14 s.
Timing-dependent play can change the board, even on a repeated seed.
The first receipt was checked during the second launch window, so
these are observations of particular intervals, not speed comparisons.

| Assignment | Searches | Paired | Fallback | Attempts | Explicit choices | Late stops |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 20/3 | 43 | 22 | 21 | 73 | 98 | 10 |
| 2/2 | 15 | 7 | 8 | 25 | 43 | 4 |

All 14 late attempts were discarded. The table counts each measured
interval, including repeated operations in the same attempt. Excess
runs from the picker limit to the first late check. It excludes the
time taken to return after that check.

| Operation | Intervals | Crossings | Total excess (ms) | Longest crossing interval (ms) |
| --- | ---: | ---: | ---: | ---: |
| Phase or turn advance | 79 | 3 | 573.73 | 659.18 |
| Follow-up choice | 141 | 4 | 397.81 | 536.76 |
| Copy | 97 | 2 | 140.17 | 154.93 |
| Resolution | 96 | 3 | 115.85 | 124.62 |
| Revalidation | 98 | 1 | 105.98 | 114.47 |
| Follow-up play | 51 | 1 | 11.12 | 25.52 |

Advance and choice together account for 72% of the 1,344.66 ms
excess. On turn 31 of 2/2, one advance began with 374.2 ms left
and ran for 659.2 ms. Across all 14 stops, the time from detection
to attempt end totaled 0.70 ms. Nested work during an advance
remains part of that interval.

**Separate limits.** Five seat-turns exceeded their shared two seconds
by 340.59 ms combined. Three calls entered below 200 ms. All three
scored nothing and exceeded the remaining balance by 246.49 ms
combined. Two crossed during a copy and one during revalidation.
The smaller balance could only explain part of the problem. Eleven
of the 14 late attempts came from calls starting with at least 200 ms.

Neither run recorded a copied worker wait timeout or logged a
`TimeoutException`. The two historical waits occurred with the
unbounded local workload probe and cannot be assigned retroactively.
The V11 diagnostic observes actual timed-out waits on the copied
controller during explicit follow-up calls. It cannot see every
nested worker or an attempt abandoned by an enclosing deadline.
These games had no interrupted calls or truncated evidence.

**Verification and gap review.** Rechecked assignment, lineup, profile,
parent result, final counters, turn debits and each interval against
the original readings. Native tests forced a real timed-out wait in
copied and live controllers. Other tests covered successive choices,
two real candidates, equality at the cutoff, delayed cleanup, counts,
corrupt timing, truncated observations and V8 schema isolation.
94 focused Java tests passed. The benchmark suite ran 157 tests
with two environment-dependent skips and no failures.

Keep the guarded policy opt-in. ST5d.2c.4 remains the next development
comparison. Separate admission from changing heuristic candidate
collection or recording a slow search. Add ST5d.2c.5 for the residual
long advances and choices. Check which phase transitions and nested
operations dominate before trying to interrupt any of them. Include
worker attribution under the longer workload probe if the earlier waits
recur. Keep ST5d.2d.4 responsible for close-decision evidence. No
change to defaults, training inputs or the repeatability targets.

### ST5d.2c.4 · Minimum remaining turn time

**Selected trial.** Compare V11 operations with an opt-in V12
`minimum200` on fresh runs of existing Doctor development assignments
`20/2/candidate` and `2/3/candidate`. Alternate policy order. Keep
the same diagnostic intervals, guarded timing, profile, engine build
and parent limits. Avoid held-out games and campaign changes. Decline
only a picker entry with positive remaining turn time strictly below
200 ms. Collect candidates and apply existing eligibility checks first.
Retain the heuristic choice, charge no search, and leave slow streaks
alone. Treat exhausted time and pauses as separate bypasses.

Check the boundary on real controller choices, reset on a new turn,
bypass reasons and accounting, including malformed reports and
unaffected older versions. Verify receipts. Compare paired searches,
skipped opportunities, pauses, seat-turn excess and subsequent
balances. Declined calls have unknown scores and unknown pairing.
Check what the reference actually scored below the threshold. Divergent
paths cannot establish what any particular declined call would have
done. Keep this separate from choosing production limits.

**[Matched admission results](../assessments/F4-E4-T5/minimum-admission.json).**
All four games completed normally with verified final counters.
Each pair shared a seed, starting seat, lineup and build. The rows
follow execution order. A paired recommendation has a common scored
round with a surviving alternative. The pruned column counts cases
where the only scored comparison was against a pruned option. Pauses
count turns with a recorded pause bypass. Excess sums the time above
each two-second seat-turn allowance.

| Assignment | Clock | Turns | Searches | Paired | Pruned | Fallback | Declined | Pauses | Excess ms |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 20/2 | Reference V11 | 48 | 27 | 8 | 0 | 19 | 0 | 15 | 524.00 |
| 20/2 | Minimum V12 | 35 | 15 | 4 | 1 | 10 | 0 | 6 | 9.46 |
| 2/3 | Minimum V12 | 42 | 22 | 6 | 1 | 15 | 2 | 3 | 7.44 |
| 2/3 | Reference V11 | 41 | 25 | 7 | 0 | 18 | 0 | 3 | 990.96 |

In the first minimum game the rule never fired. The difference in
duration and search coverage illustrates how much paths can diverge.
In the second, two MAIN entries on turn 38 were declined with the
same 35.45 ms left. Their potential scores remain unknown. The next
search came on turn 41 with the full two seconds. A fixed minimum
prevents any further search on that seat-turn once the balance falls
below it. The skipped work cannot fund another search under this rule.

The reference calls below 200 ms both fell back with zero scores.
One BLOCKED search spent 42.60 ms against 42.38 ms. One MAIN search
spent 339.63 ms against 141.00 ms. Together these explain 198.85 ms
of 1,514.96 ms of turn excess (13.1%). Two late phase advances alone
accounted for 491.20 and 792.33 ms of turn excess. The large difference
between the two policies' totals cannot be attributed to admission.

**Review.** Keep the threshold experimental. The trial preserves
the normal candidate collection, heuristic fallback and pause policy.
Repeated declines remain visible even when no search starts. Verified
the four frozen assignments, search and priority counts, remaining
balances, turn resets and reported excess against raw charges. The
reader rejects underfunded starts, false decline counts at exhausted
or sufficient balances, and V12 reasons on older data. No copied
choice wait timed out. The 20/2 reference logged a separate live
worker wait during priority, assigned to F4-E4-T1-ST73.

The 96 focused Java tests all passed, including a playable MAIN
fallback, repeated land declines at a slow streak of three, equality
at the minimum and the next turn's reset. The Python suite ran 159
tests with two environment-dependent skips and no failures.

**Priority.** ST5d.2c.5 should first classify the long intervals in
these six games by their actual callers. ST5e retains any broader
admission comparison if enough independent positions can exercise
the boundary. A new trial would need matched positions or controlled
time to quantify lost comparisons. Preserve the existing defaults.

### ST5d.2c.5 · Locate residual costs by rollout caller

**Selected retrospective.** Use the six checked V11/V12 games only.
Group complete advance and choice intervals by the invoking rollout
path. Identify the requested phase destination, including opponent
lookahead after the first MAIN score. Separate time over the picker
limit from time over the remaining seat-turn allowance. Verify
against the Java call sites, earlier duration counts, stop totals
and independent reconstruction from raw progress. Keep absent or
ambiguous evidence distinct. A requested destination does not imply
that the simulated game reached it. The records cannot partition
combat, trigger processing or resolution nested inside one advance.
No new clock, policy, game, JFR run or learning field.

**[Caller review](../assessments/F4-E4-T5/rollout-callers.json).**
The reporter follows the branches in `FlatMonteCarloPicker`.
A MAIN search, including the land route, can advance to the second
main phase before its first score. After that score, the next turn
belongs to the lookahead path. A RESPOND search scores held mana
before requesting the end step. END_STEP first requests the next
turn's first main phase and can later request its second main phase.
The table keeps only complete intervals between adjacent checks.
Picker excess and turn excess overlap. Both stop at the first late
reading and exclude the remaining cleanup.

| Requested work | Intervals | Late | Median ms | Maximum ms | Picker excess ms | Turn excess ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Response to end step | 57 | 4 | 22.06 | 1,307.88 | 1,649.47 | 792.26 |
| MAIN to second main | 107 | 8 | 96.62 | 881.62 | 1,402.15 | 491.11 |
| End step to first main | 5 | 0 | 97.92 | 106.33 | 0 | 0 |
| Next turn to second main | 4 | 0 | 202.66 | 245.34 | 0 | 0 |
| MAIN follow-up choice | 274 | 12 | 30.51 | 914.75 | 1,435.21 | 9.35 |
| Next-turn choice | 21 | 1 | 33.66 | 164.98 | 7.06 | 7.06 |
| Response choice | 23 | 0 | 12.35 | 26.69 | 0 | 0 |

Two advances in the V11 reference games account for 1,283.37 ms of
the 1,872.45 ms of whole-call turn excess across six games (68.5%).
The 20/2 MAIN advance took 498.02 ms and the 2/3 RESPOND advance
took 937.93 ms. Neither was the longest interval for its caller.
The result is sensitive to these two observations and to the balance
at entry. Slow MAIN choices frequently crossed the local picker limit
while still fitting the turn allowance. No classified interval came
from opponent lookahead. Reducing that horizon would not have removed
the measured overruns on these paths.

**Verification.** Re-read all six original progress streams, verifying
their digests, receipts, final counters and counts against ST5d.2c.3
and ST5d.2c.4. Independently classified each interval from the mode
and event prefix, matched both duration distributions and every
reported late total, and reconciled turn excess per seat-turn and per
charge. There were no unknown callers, interruptions or truncations.
Tests exercised actual report aggregation for own and opponent turns,
held mana before response advancement, separate turn transitions and combat
phases, unrecognized paths, and the two different limits. The
benchmark suite ran 162 tests with two environment-dependent skips
and no failures.

**Review and priority.** ST5d.2d.4 takes priority for close decisions
and the 85% repeatability goal. Keep ST5d.2c.6 for targeted diagnosis
before changing phase advancement. First check whether existing
profiling evidence can separate combat decisions, stack resolution
and triggers within the two paths above. If it cannot, specify a
bounded observation trial with overhead checks before adding probes.
These intervals alone cannot justify cancellation inside a phase,
shortening the simulated horizon, or a general timeout increase.

### ST5d.2d.4 · Early margin and later switches

**Selected before replay.** Reuse the two sensitive fixtures, all 40
streams each, pruning off, at 20 and 50 rounds. Read final paired
values from the stock picker's existing development trace. Verify
recommendations against ST5d.2d.3 and exact prefix agreement. Keep
raw development logs local. No score fields in live progress or
training data. No change to selection, pruning or clocks.

Use Company minus Baloth in each round. Subtract Forge's 80-point
heuristic bonus from the mean. At round 20 call an absolute adjusted
gap of at most 25 points close. Call it separated only if its size
minus 1.5 paired standard errors exceeds 25 and the adjusted leader
is the recommendation. Otherwise retain uncertainty. The cutoffs
come from the existing pruning rule. They have no calibrated confidence
or game-value interpretation. Check the majority gate separately.

Report switches in both directions and the later margin by early group,
per position. Price a retrospective rule that spends the extra 30
rounds only on close and uncertain cases. Recompute the original
disjoint-pair agreement including every stream. Check for large late
disagreements. Neither a 50-round choice nor the evaluator is ground
truth. Retain the 85% and 90% targets and keep the trial separate from
live gameplay.

**[Replay evidence](../assessments/F4-E4-T5/delayed-pruning/README.md#early-margin-study).**
All 160 searches (11,200 attempts) completed. All choices matched
the previous unpruned trials. Both score arrays matched exactly
through round 20 on every stream. There were no timeouts, fallbacks
or majority vetoes. The holdings differ by one eligible creature
in the focal player's 32-card library.

| Hits | Round 20 group | Searches | Switched to Baloth | Switched to Company | Switched and close at 50 | Switched and uncertain at 50 |
| ---: | --- | ---: | ---: | ---: | ---: | ---: |
| 5 | Close | 18 | 4 | 4 | 6 | 2 |
| 5 | Uncertain | 20 | 5 | 5 | 9 | 1 |
| 5 | Separated | 2 | 0 | 0 | 0 | 0 |
| 6 | Close | 9 | 0 | 5 | 3 | 2 |
| 6 | Uncertain | 27 | 0 | 3 | 3 | 0 |
| 6 | Separated | 4 | 0 | 0 | 0 | 0 |

At five hits the early close group switched about as often as the
uncertain group (8/18 and 10/20). At six hits the corresponding
counts were 5/9 and 3/27. None of the 26 changes ended with a
separated lead. Their largest absolute adjusted gap at round 50
was 37.60 points. The observed changes do not demonstrate a large,
well-established evaluator advantage being overturned.

**Cost and review.** Only six of 80 searches qualified for stopping
at 20. This would have saved 360 of 8,000 rollouts (4.5%) with the
same final choices in this sample. Agreement in adjacent stream
pairs would still be 9/20 at five hits and 18/20 at six hits,
27/40 combined (67.5%). Six early stops provide little evidence of
safety. Keep the rule offline. Independent integer arithmetic and
enumeration of possible stream pairs reproduced the categories,
changes and agreement. Tests cover nominal ties, the two boundaries,
variance, majority veto and its exception, incomplete or inconsistent
logs and changed round order with identical means.

**New gap and priority.** Repeating the same seeds cannot determine
whether full sampling would separate these options. Add ST5d.2d.5
to verify the three observed Company scores against actual shuffled
draws and calculate expected agreement under uniform independent
sampling for these two positions. Do that before more live runs.
ST5d.2c.6 retains profiling within advances and ST5e retains
matched Commander positions. No change to thresholds or gameplay.

### ST5d.2d.5 · Draw distribution and expected repeatability

**Selected scope.** Verify the round-by-round score mapping using
the fixture's Java shuffles. Then enumerate the possible paired score
counts under a model of independent uniform six-card draws from
each 32-card library. Compare 20 and 50 rounds with 100, 200, 500
and 1,000 as cost illustrations only. Include the 80-point bonus,
strict majority, ties and the never-worse exception. Check small
counts against exhaustive ordered samples. Report expected score
before and after the bonus, choice frequency, agreement across two
independent searches and cost in rollouts. No extra games, live
changes or inference about general decks. The model must be kept
distinct from a finite, deterministically seeded Java trajectory.

**[Draw model results](../assessments/F4-E4-T5/delayed-pruning/README.md#draw-model).**
Replaying the shuffle order reproduced all 5,600 paired scores,
including 1,600 repeated prefix pairs. Rumbling Baloth always scored
125. Collected Company scored −6, 220 or 446 for zero, one or two
creatures respectively. These are evaluator points in this fixture.
The expected Company lead before the heuristic bonus is 72.68 at
five hits and 107.73 at six. The bonus changes the comparison to
−7.32 and +27.73. Each one- or two-creature result wins its round,
each miss loses. The never-worse exception cannot overturn a failed
majority here.

| Rounds | Rollouts | Company, five hits | Agreement, five hits | Company, six hits | Agreement, six hits |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 20 | 40 | 44.069% | 50.703% | 78.328% | 66.049% |
| 50 | 100 | 39.035% | 52.405% | 88.324% | 79.374% |
| 100 | 200 | 32.314% | 56.256% | 94.717% | 89.991% |
| 200 | 400 | 27.439% | 60.180% | 99.023% | 98.065% |
| 500 | 1,000 | 16.813% | 72.028% | 99.988% | 99.976% |
| 1,000 | 2,000 | 8.371% | 84.660% | >99.999% | >99.999% |

**Interpretation.** At six hits the earlier 18/20 agreement at 50
rounds is compatible with a considerably lower underlying rate.
The model reaches 85% by 100 rounds in that position and narrowly
misses 90% there. At five hits even 20 times the 50-round work falls
short of 85%. The difference comes from repeatedly sampling near
the heuristic override threshold. More simulations can help and still
be a poor use of a shared allowance. These calculations describe
repeated picker decisions under the stated assumptions. They do not
estimate which card wins more games or establish that the bonus is
appropriate. Never count identical heuristic fallbacks as agreement.

**Review.** The Java replay rejected a changed score. The nine
fixture tests passed, including exhaustive verification of all
906,192 possible six-card sets at each hit count, independent
ordered searches at small caps and a 226-round tie check. The
calculation assumes each fresh shuffle is independent. Forge's
deterministic sequence reproduced the observations but that alone
cannot prove independence. No general stopping rule is selected.

**Priority.** ST5d.2c.6 is next to check available profiling evidence
before adding any timers. Assign ST5d.2d.6 to assess the contribution
of the override bonus separately from draw variance in these fixtures
before recommending a change to the scoring rule. Keep target checks
and action quality separate in ST5e. Preserve normal budgets.

### ST5d.2c.6 · Existing profiles and nested phase work

**Selected review.** Inventory the retained development profiles,
raw recordings and phase code against the V11/V12 advance intervals.
Check if they can separate combat, triggers, resolution and worker
waits inside the two dominant paths. If the clocks or identifiers
cannot be joined, state the limitation and define a bounded follow-up
with correlation and overhead checks. No new instrumentation or games
in this review.

**Inventory and review.** The six V11/V12 launches used no flight
recording. Only the outer advance has timestamps. The workspace's
remaining raw ST46 recording concerns a separate maximum-X fixture.
None of the following evidence can identify an inner operation on
the two long advances.

| Evidence | What survives | Missing link |
| --- | --- | --- |
| [ST28](../assessments/F4-E4-T1/clash-jfr.json), 0/0 candidate | 101 and 81 execution samples in phase advances excluding the resolver, plus 22 and 28 inside it. Attacker declaration appeared in 57 and 23 non-resolver samples. | V3 stage data and aggregate stacks on different executions. No per-advance boundaries. |
| [ST51](../assessments/F4-E4-T1/clash-turn-profiles.json), 0/2 candidate | Original turn brackets and copied-worker tags. 791 and 556 caller-thread rollout samples. | Turn boundaries do not separate attempts or individual advances. |
| [ST67](../assessments/F4-E4-T1/clash-combat-timing.json) | Combat prediction in evaluation workers, including 4.79 s within 6.92 s across 24 slow copied workers with successful waits. | Predicting combat inside a spell evaluation differs from declaring attackers inside a phase advance. No assignment to a V11/V12 interval. |

The response path alone contributed 28 + 6 and 26 + 5 ST28
advance samples outside and inside the resolver respectively.
Those counts overlap the advance totals. They cannot be added
to the attacker counts or treated as fractions of elapsed time.
Rechecked the ST28 totals, later profile scopes, and JVM flags for
all six executions.

[PhaseHandler.devAdvanceToPhase](../../../forge-game/src/main/java/forge/game/phase/PhaseHandler.java)
checks state-based effects and processes triggers, runs the supplied
resolver, ends the current phase and begins the next one. Beginning
a phase can declare attackers or blockers and deal damage.
[GameSimulator.resolveStack](../../../forge-ai/src/main/java/forge/ai/simulation/GameSimulator.java)
checks state and adds triggers even with an initially empty stack.
A resolver frame alone cannot establish how much time was spent
resolving a spell. Advancing to the end step can also cross combat.

**ST5d.2c.7 proposed diagnostic.** Before changing the horizon,
validate correlation on a disposable build using the existing V11
checks. Reuse the ST51 turn brackets. Add JFR markers immediately
around the existing clock reads at BEFORE_ADVANCE and AFTER_ADVANCE.
Include attempt-relative time, direction and caller thread. Match
ordered pairs within a turn against V11 checks, requiring an
unambiguous match to the same seat, call, round, candidate and
advance ordinal. Test duplicate and missing markers, exceptions,
ambiguous matches, truncated stacks, unclosed intervals and data
loss. Leave unmatched intervals unknown. Do not infer a match from
a seed, duration or chronological proximity alone.

Measure overhead before any further live replays. Alternate marker
off/on with JFR off/on on fixed MAIN and RESPOND fixtures using
identical work, seeds and JVM settings. Check unchanged scores,
choices and visit counts. Report absolute and relative elapsed
differences, including the full range across repeats. Stop to review
any behavioral change or evidence that recording itself changes
which operations can finish within the limit.

If qualified, limit live diagnostics to one pair each on existing
20/2 and 2/3 candidate assignments, alternating reference and
instrumented order. Keep V11, original budgets, deadlines, and
receipts. Do not retry to obtain a particular slow path. Attribute
only samples strictly inside the brackets on the same thread.
Use exclusive categories for combat declarations, damage, trigger
processing, state checks, stack resolution and residual work by
innermost matching frame. Keep parks and GC intervals separate
from running samples. Link workers only with a matching start and
wait, otherwise leave their costs unassigned. These runs cannot
recover the cause of historical events.

**Priority.** ST5d.2d.6 proceeds first using existing score evidence.
ST5d.2c.7 starts with the offline qualification. Keep the normal
engine and progress formats unchanged.

### ST5d.2d.6 · Sensitivity to the heuristic bonus

**Selected comparison.** Hold the verified score pairs and unpruned
20/50-round caps fixed. Compare the 80-point default to 0, 40 and
120 points in an offline calculation. Keep the strict majority and
a deadband of one quarter of each bonus as in Forge. These bonuses
leave every individual win or loss unchanged for the three observed
score differences. Record choice changes against the default by
direction, majority vetoes, switches across caps, observed agreement
and exact model expectations. Test the rule against independently
enumerated short searches. The objective is to separate preference
from stability. Do not tune the bonus against agreement or modify
normal profiles.

**[Offline sensitivity results](../assessments/F4-E4-T5/delayed-pruning/README.md#bonus-sensitivity).**
Each row uses the same 40 streams at a position. The agreement columns
count matching adjacent pairs out of 20. The model column uses independent
uniform draws at 50 rounds. Switches compare the two horizons within a
stream. No alternative bonus was used to play a game.

| Hits | Bonus | Company at 20 | Company at 50 | Agreement at 20 | Agreement at 50 | Model at 50 | Switches |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 5 | 0 | 38 | 39 | 18 | 19 | 98.37% | 1 |
| 5 | 40 | 33 | 38 | 13 | 18 | 86.43% | 5 |
| 5 | 80 | 19 | 19 | 11 | 9 | 52.40% | 18 |
| 5 | 120 | 4 | 1 | 16 | 19 | 95.49% | 5 |
| 6 | 0 | 39 | 40 | 19 | 20 | 99.97% | 1 |
| 6 | 40 | 37 | 40 | 17 | 20 | 99.62% | 3 |
| 6 | 80 | 30 | 38 | 12 | 18 | 79.37% | 8 |
| 6 | 120 | 13 | 13 | 11 | 11 | 57.45% | 12 |

At five hits, zero and 120 both yielded 19/20 agreement at 50
rounds. One selected Company 39 times, the other once. Compared
to the default, removing the bonus changed 20 decisions toward
Company, while 120 changed 18 toward Baloth. At six hits the
corresponding changes were two toward Company and 25 toward Baloth.
The majority veto fired only at zero, once with five hits at 50
and once with six hits at 20. No individual win classification
changed because the smallest winning gap was 95 and the largest
deadband was 30.

**Review and priority.** Independently reconstructed all 640 choices
and 16 exact probabilities using score totals and multinomial counts.
All 11 fixture tests passed, including ordered searches under each
bonus. The original trace still agrees with the unmodified default.
Changing the bonus shifts the unstable region. High agreement alone
can reward opposite preferences. Retain 80, keep the 85% and 90%
goals, and assign the action-quality check to ST5e. Before comparing
bonuses in live games, require matched positions with different
heuristic favorites, action direction and held-out outcome evidence.
Proceed with ST5d.2c.7 offline qualification.

### ST5d.2c.7a · Offline advance marker qualification

**Selected first stage of ST5d.2c.7.** Use disposable copies on the
desktop test classpath and no changes to engine sources. Test a MAIN
creature choice before combat and a RESPOND instant versus pass with
a spell on the stack. Both use two candidates, one unpruned round,
no opponent lookahead, and the existing guarded boundaries with a
generous local limit to isolate overhead. Keep both candidate scores,
choice, check sequence, work counts and seeds invariant. Use the
original 450/900 ms limits as timing comparisons only.

After warm-up, run eight blocks of three seeds per mode. Alternate
marker order within blocks and use off/on/on/off twice for JFR.
Compare elapsed picker charges and advance times. Require a one-to-one
join on offset, direction and thread within fixed calls, reject lost
or ambiguous data, inspect truncated samples, and report spread.
If original cutoff classifications differ or fixed work changes,
defer live profiling until reviewed. The fixture has a single
controller and sequential calls. ST5d.2c.7b retains full turn and
seat correlation, worker joins and conditional live diagnostics.

**Results.** [Fixture, extracted observations and checker](../assessments/F4-E4-T5/advance-profile/README.md).
After 24 warmup calls all 96 measured searches completed both rollouts.
The MAIN scores were 1,157 and 1,169. RESPOND scored 144 and 217.
Both kept candidate zero with the heuristic bonus. All work sequences
matched. Each of 48 recorded advances matched uniquely, with both
check offsets and durations consistent with JFR. The widest read
bracket was 696 ns. Seventeen complete caller samples were strictly
inside, with no reported loss.

Each row gives the median paired picker change and full range over
12 pairs. Marker pairs use the same block. JFR pairs use adjacent
blocks with markers off. Percentages use the individual control.

| Mode | Enabled | Change ms | Change % |
| --- | --- | ---: | ---: |
| MAIN | Markers without JFR | −8.8 [−147.8, 112.0] | −12.2 [−54.1, 44.8] |
| MAIN | JFR alone | −130.2 [−330.1, 30.3] | −62.7 [−92.5, 68.3] |
| MAIN | Markers with JFR | −6.3 [−46.9, 238.7] | −8.2 [−45.3, 255.5] |
| RESPOND | Markers without JFR | −21.2 [−105.8, 25.1] | −17.6 [−66.6, 113.1] |
| RESPOND | JFR alone | −85.6 [−431.0, 113.5] | −54.8 [−88.8, 165.4] |
| RESPOND | Markers with JFR | +9.7 [−55.1, 45.9] | +12.0 [−55.8, 174.6] |

**Review and priority.** No first rollout exceeded 450 ms and no
search exceeded 900 ms. Both RESPOND calls at block 3 seed 0 exceeded
450 ms (485.5 and 460.0 ms). Marker pairing preserved classifications.
One JFR comparison crossed the nominal soft threshold in the faster
direction. Timing drift is substantial and this cannot establish
a recording speedup or a safe overhead bound. The TestNG run and
six checker tests passed. Prioritize ST5d.2c.7a.1 ahead of live
diagnostics. Repeat once in a fresh VM with eight warmup blocks,
reverse the adjacent block order and retain the same work and gates.

### ST5d.2c.7a.1 · Reverse the recording order

A fresh JVM ran the [same probe](../assessments/F4-E4-T5/advance-profile/README.md#reversed-recording-order)
with 96 warmup calls and 96 measured searches. Swapping adjacent
blocks placed recording first, then off/off/on, repeated twice.
All 192 candidate scores, work signatures and picks matched the
first VM. The checker joined all 48 recorded advances. The widest
bracket was 720 ns and six complete caller samples were strictly
inside. The last block with JFR had none. No data loss was reported.

The paired median and range use 12 comparisons per row as before.
Combined compares both enabled against both disabled in adjacent
blocks with the same seed and mode.

| Mode | Enabled | Change ms | Change % |
| --- | --- | ---: | ---: |
| MAIN | Markers without JFR | −9.57 [−48.65, 59.63] | −20.0 [−48.8, 159.7] |
| MAIN | JFR alone | +0.03 [−29.77, 38.82] | −0.2 [−56.0, 114.5] |
| MAIN | Markers with JFR | +0.12 [−39.42, 28.88] | +1.1 [−54.2, 123.2] |
| MAIN | Combined | +0.71 [−30.13, 21.04] | +1.7 [−30.2, 67.6] |
| RESPOND | Markers without JFR | −0.94 [−15.41, 16.88] | −5.4 [−45.4, 99.5] |
| RESPOND | JFR alone | +5.72 [−17.04, 27.12] | +28.2 [−44.6, 148.5] |
| RESPOND | Markers with JFR | −1.24 [−17.85, 31.55] | −5.0 [−43.9, 69.5] |
| RESPOND | Combined | −0.27 [−12.54, 58.66] | −1.5 [−32.8, 321.3] |

**Review.** One TestNG run and eight checker tests passed. No
classification changed in the repeat. Even the slowest call took
only 99.65 ms. The combined comparison in the first JVM had one
soft crossing in RESPOND, with a faster instrumented call. Changing
both warmup length and order prevents isolating the cause. The new
data support using markers for attribution, with insufficient
evidence for deadline neutrality near the cutoff. A single
instrumented response took 58.66 ms longer than its control.

**Priority.** ST5d.2c.7b.1 first checks exclusive caller attribution
on the 23 existing samples across both fixtures and tests nested
classification and sparse sampling. Keep ST5d.2c.7b.2 for turn,
seat and worker correlation and the conditional live pairs. Keep
live results diagnostic only and flag changes to work or deadlines.

### ST5d.2c.7b.1 · Attribute fixed caller samples

[Retained frames and procedure](../assessments/F4-E4-T5/advance-profile/README.md#caller-attribution).
Re-exported eight recordings and verified identical clock and sample
records before matching frames by recording, time and caller thread.
Every sample had the expected phase advance and rollout caller.
Count the innermost matching operation once per execution sample.

| VM and mode | Advances sampled / marked | Attackers | Blockers | Damage | State checks |
| --- | ---: | ---: | ---: | ---: | ---: |
| First MAIN | 9/24 | 6 | 0 | 2 | 1 |
| First RESPOND | 7/24 | 4 | 3 | 1 | 0 |
| Repeat MAIN | 5/24 | 4 | 0 | 1 | 0 |
| Repeat RESPOND | 1/24 | 0 | 0 | 1 | 0 |

**Review.** All 23 caller samples were classified. One interval
contained two samples. The other 74 unsampled intervals have unknown
composition. No sample was classified as trigger processing, stack
resolution or residual work. RESPOND can advance across combat.
Resolving the initial stack outside that advance falls outside the
measurement. Recorder wrappers can invoke native AI directly, so
their presence alone does not establish capture overhead. These
counts cannot estimate CPU shares or explain the earlier live stalls.
Twelve tests passed including nested attribution, duplicate sample
rejection, missing roots and multiple samples per advance.

**Priority.** Split ST5d.2c.7b.2 before replay. First ST5d.2c.7b.2a
checks whether the retained V11 progress can identify every attempt
and worker wait. Test turn and attempt matching against existing
progress, including incomplete or ambiguous intervals. Then
ST5d.2c.7b.2b handles the disposable live probe and conditional
pairs. Preserve the earlier limits and separate waits, GC and
unmatched work from caller samples.

### ST5d.2c.7b.2a · Progress and turn linkage

[Audit and matching code](../assessments/F4-E4-T5/advance-profile/README.md#match-progress-to-marker-identities).
Rechecked six original parent receipts, terminal counters and
progress hashes against [operation timing](../assessments/F4-E4-T5/operation-timing.json)
and [minimum admission](../assessments/F4-E4-T5/minimum-admission.json).

| Progress | Slot | Calls | Attempts | Advances |
| --- | --- | ---: | ---: | ---: |
| V11 | 20/3 | 43 | 73 | 61 |
| V11 | 2/2 | 15 | 25 | 18 |
| V11 | 20/2 | 27 | 41 | 32 |
| V11 | 2/3 | 25 | 36 | 25 |
| V12 | 20/2 | 15 | 24 | 17 |
| V12 | 2/3 | 22 | 32 | 20 |

All 346 readings were unique by direction and attempt offset
within the same game and turn. They identify 173 intervals by
turn, picker seat, one-based call within that seat and turn,
zero-based round and candidate, and one-based advance in the
attempt. The historical games have no corresponding JFR markers.
The matching test uses controlled event windows. It rejects
clock-edge overlap, different caller threads, reordered calls,
duplicate offsets, incomplete evidence and loss. Calls without
advances still count when numbering calls.

**Review.** Seventeen tests passed. All six games reported zero
copied worker timeouts at choice checks. RolloutGuard measures
only timeout count deltas around explicit choices. There is no
worker ID or successful wait duration for work inside an advance.
ST5d.2c.7b.2b therefore needs explicit wait and thread start
evidence in the disposable build. Use verified V11 progress and
match start, turn and end clock brackets. Attribute only complete
intervals and keep unidentified workers separate. The first pair
is 20/2 with reference first. Review before 2/3 with order reversed.

### ST5d.2c.7b.2b · Live advance profiles

[Reproduction procedure](../assessments/F4-E4-T5/advance-profile/README.md#one-live-diagnostic-pair)
and [paired results](../assessments/F4-E4-T5/advance-profile/live-results.json).
One reference and one marked development game per existing Doctor
candidate assignment. Reference first for 20/2. After that review,
marked first for 2/3. Kept V11 operations, the original budgets and
schedule, and a fresh home for each game. Only the disposable marked
build recorded the clock, checks and AI waits. Gameplay times include
runtime noise and divergent game paths. Input verification for the
first pair overlapped part of the second marked game.

All four receipts reported normal wins by seat one. The decisions column
counts picker returns decided by rollouts over all returns.
Excess measures lateness at AFTER_ADVANCE relative to the picker
limit and remaining turn balance separately, in milliseconds.

| Slot | Build | Turns | Game s | Decisions | Rollouts | Advances | Advance s | Late | Limit excess | Turn excess |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 20/2 | Reference | 40 | 77.47 | 4/18 | 26 | 23 | 3.650 | 4 | 537.0 | 55.1 |
| 20/2 | Marked | 45 | 98.05 | 4/19 | 25 | 24 | 3.232 | 1 | 15.1 | 0 |
| 2/3 | Marked | 48 | 88.51 | 8/22 | 31 | 21 | 2.347 | 2 | 96.3 | 0 |
| 2/3 | Reference | 41 | 68.87 | 8/23 | 35 | 22 | 3.388 | 3 | 562.5 | 0 |

**20/2 review.** All 24 intervals reconciled, with samples in
23. The late check came on turn one, 129.4 ms in the advance
and 15.1 ms beyond the picker limit. Three samples were in state
checks and one in trigger handling. The longest advance (484.7 ms)
completed inside its limit. The paths differed despite identical
starting seats. Accepted for the planned reversed pair only.

**2/3 review.** All 21 intervals reconciled with samples.
Two late advances in MAIN on turns 24 and 47 lasted 345.4
and 323.1 ms. The 64.0 and 32.3 ms excesses occurred with
turn time remaining. Attacker selection accounted for 30 of
those 38 samples. State checks accounted for seven and damage
for one. Neither marked game reproduced a turn overrun at
AFTER_ADVANCE. No replay was repeated to chase a stall.

| Marked slot | Caller samples | Attackers | Blockers | Damage | State | Trigger | Resolution | Residual |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 20/2 | 160 | 51 | 4 | 3 | 62 | 24 | 3 | 13 |
| 2/3 | 116 | 55 | 1 | 2 | 34 | 15 | 0 | 9 |

Twenty attack pool waits matched 33 worker starts, spanning
84.31 and 11.22 ms per game respectively. No execution sample
landed on a linked worker during those waits. No single evaluation
wait was observed inside an advance. Recorded caller parks overlapped
46.09 ms in the first profile and none in the second. GC pauses
overlapped 67.26 and 139.36 ms. These durations can overlap each
other. They do not establish the cost of unobserved waits.

**Acceptance and gaps.** Verified schedule slots, runtime hashes,
terminal counters, advance durations and excesses against the
operation reader and independently counted strictly interior
samples. Re-exported both recordings with a completion count to
reject partial extractions. All 21 tests passed. The marked games
ran longer while showing less advance lateness, so these pairs
cannot establish an overhead bound or a performance improvement.
Across both builds there were 52 too-slow and six no-time returns.
Deadline outcomes and repeatability are separate. Preserve defaults.

**Next.** ST5d.2c.8 checks immediate Forge callees inside attacker
selection and state checks, including both late 2/3 advances,
using the same two profiles. Separate repeated combat predictions
from static ability work before assigning follow-ups. No new
profiling games selected.

### ST5d.2c.8 · Inside attacker selection and state checks

Reprocessed both [verified profiles](../assessments/F4-E4-T5/advance-profile/live-results.json)
with the [caller reader](../assessments/F4-E4-T5/advance-profile/live.py).
Every interval retains the same top-level counts, durations, waits
and identity. Subdivide only the 202 samples in attacker selection
and state checks. Count each sample once in the table.

| Operation | 20/2 | 2/3 | Of which late 20/2 | Of which late 2/3 |
| --- | ---: | ---: | ---: | ---: |
| Static ability checks | 52 | 26 | 3 | 6 |
| Other state checks | 10 | 8 | 0 | 1 |
| Predict next combat while reserving blockers | 20 | 21 | 0 | 15 |
| Other work reserving blockers | 5 | 1 | 0 | 0 |
| Choose a defender during attack setup | 15 | 22 | 0 | 11 |
| Other attacker selection | 11 | 11 | 0 | 4 |

For state checks require the immediate Forge callee of the innermost
state operation to be `GameAction.checkStaticAbilities`. For attack
declarations follow the outer `AiController.declareAttackers` branch
under the declaration. The reserve branch requires a direct call
to `notNeededAsBlockers` from `AiAttackController.declareAttackers`.
Require a nested `ComputerUtil.predictNextCombat` for the prediction
subset. The setup branch follows the constructors to their direct
`choosePreferredDefenderPlayer` call. This keeps simulated attacks
under the decision that requested them.

**Review.** All 23 tests passed. The 78 static checks account for
81% of the state samples. In the two late 2/3 advances, prediction
and defender selection account for 26 of 30 attacker samples. The
20/2 late advance had three static checks and a trigger sample,
which belongs outside this table. Late columns cover the entire
advance that finished late. These counts cannot establish repeated
identical requests, safe reuse, CPU percentages or the amount of
work after the cutoff.

**Reprioritization.** Move F4-E4-T1-ST72 ahead of new timing trials.
Start with ST72a, an offline inventory of opponent and blocker
exclusion inputs to combat predictions in both selection and
evaluation. Distinguish separate forecasts within a list from
repeated calls across game states. Account for changes to the
candidate list during iteration. Review defender selection as a
separate path under ST5d.2c.9. ST5d.2c.10 owns an inventory of
static recalculation callers and invalidation requirements. No
cache, shortcut, additional live pair or new allowance selected.

### ST5d.2c.9 · Defender selection inside advances

**F4-E4-T5 scope.** Reconcile the 37 defender samples from ST5d.2c.8
against the retained marked games. Separate board evaluation,
combat forecasting and blocker assignments from the final choice.
Inspect cache scope, decision inputs and random tie handling before
recommending any change. Exclude replay and heuristic modifications.

**Complete for the two marked games.** Reprocessed the original
[intervals](../assessments/F4-E4-T5/advance-profile/live-results.json)
with the [caller reader](../assessments/F4-E4-T5/advance-profile/live.py).
Each setup sample entered evaluateBoardPosition and reached
evaluateBoardPositionChanged. Count the direct remaining-life
prediction under that rating only. A nested prediction under a
different scoring operation has a different owner.

| Slot | Setup samples | Assigning predicted blockers | Other prediction | Other board work |
| --- | ---: | ---: | ---: | ---: |
| 20/2 | 15 | 12 | 0 | 3 |
| 2/3 | 22 | 20 | 1 | 1 |
| Of which late in 2/3 | 11 | 10 | 0 | 1 |

The other prediction checked whether an opponent could attack next
turn. In both games the largest sampled cost during defender choice
was predicting how the AI would block an opponent's attack. These
samples do not measure cache hit rates. Faster paths can go unsampled.

**Source review.** AiAttackController chooses a preferred player
during construction. With at least two opponents it asks for one
rating each. Beyond board position it considers low life, monarch,
initiative and loss restrictions. The final draw among players
within ten plus turn number of the best score can consume randomness.
Actual attack declaration can target a planeswalker or battle.
ComputerUtil caches a rating by AI and opponent identity. AiController
clears the shared cache on entering chooseSpellAbilityToPlayImpl.
The key lacks a board revision. Skipping a rating or reusing a
defender across mutations could affect both risk and downstream
randomness. These profiles cannot establish an incorrect cached hit.

**Review and priority.** All 26 reader tests passed including a
nested forecast under unrelated creature scoring. All previous
interval fields and counts reconciled. Extend ST72d's proposed
measurement to distinguish board rating requests, computations,
and blocker assignments before any reuse trial. ST5d.2c.10 next
checks direct static work, its invalidation points and the effect
of trigger resets on repeated state checks. Keep defaults unchanged.

### ST5d.2c.10 · Static recalculation during state checks

**F4-E4-T5 scope.** Reconcile the 78 marked caller samples under
static checks by immediate Forge operation. Trace how the engine
discovers and applies effects, how state changes cause subsequent
checks, and what evidence would be needed to skip work. Use the
existing two recordings only and preserve engine behavior.

**Results.** Reprocessed all 45 [marked intervals](../assessments/F4-E4-T5/advance-profile/live-results.json).
Start at the innermost state operation. Follow its immediate
checkStaticAbilities call through overloaded methods to the next
named Forge operation. For the initial application of a continuous
effect distinguish direct affected-card filtering from the rest
of card selection and other application work.

| Slot | Filter affected cards | Other selection | Other continuous work | Scan game cards | Other static work |
| --- | ---: | ---: | ---: | ---: | ---: |
| 20/2 | 29 | 3 | 7 | 4 | 9 |
| 2/3 | 4 | 0 | 5 | 9 | 8 |
| Of which late in 20/2 | 0 | 0 | 0 | 1 | 2 |
| Of which late in 2/3 | 3 | 0 | 1 | 0 | 2 |

Of the 78 samples, 48 reached applyContinuousAbilityBefore
and 33 reached CardLists.getValidCards directly under affected-card
selection. The latter occurred in 29/52 samples in one game and
4/26 in the other. It did not dominate both workloads.

**Invalidation review.** [GameAction](../../../forge-game/src/main/java/forge/game/GameAction.java)
can recheck state up to nine times as deaths, attachments,
control and other state-based actions change the board. After
resetting active triggers in play it recalculates again so an
Always trigger exposed by the reset can fire. Each active pass
clears previous effects, collects visible and hidden abilities,
orders dependencies and applies layers. An effect already applied
in one layer retains its affected cards across later layers
within that pass. Newly acquired abilities may join the process.
A normal check can run commands, repair controller and pairing
state, and process Always and Immediate triggers even when
runEvents is false.

[StaticAbilityContinuous](../../../forge-game/src/main/java/forge/game/staticability/StaticAbilityContinuous.java)
can depend on the host, controller, selected zones, phased cards,
prior layers, hypothetical entering cards and defined objects.
A stable permanent count or identical list of IDs cannot establish
that filtering or the second pass is redundant. The JFR method
names do not distinguish the two state call sites, the ability
responsible, the number of valid candidates or repeated equivalent
inputs.

**Review and priority.** Reconciled all prior fields and verified
the new categories sum to the original counts for each interval.
All 27 attribution tests passed, including nested filtering on an
unrelated path. Keep engine ordering and static checks intact.
Defer ST5d.2c.11 until a controlled study can separate state loop
and post-reset checks and verify layered effects, trigger order,
zone transitions and entering-card fidelity. Prioritize ST72d
on fixed combat positions because predicted blocking was prominent
in both profiles. No additional live pair selected.

## ST5e · Commander budget qualification

**F4-E4-T5, selected development sequence.** Keep production settings,
the original ST68 outcomes and the held-out split unchanged. Test one
variable at a time. These priorities follow the owner budget review.

1. **T1-ST74.3 first.** On the retained wait-only controls compare
   matched batches to the 3 ms screen. Add 3 ms per nominally enabled
   turn offline to check sensitivity. Require every batch to stay within
   1.5 ms of zero and recover the added cost above 1.5 ms in both orders.
   Assess whether a single priority call can be isolated. This gates
   small speed claims. Counting finished, scored comparisons under
   different time allowances does not depend on resolving 3 ms.
2. **ST5e.1.** Verify that guarded searches clip the extended grant
   to the turn and AI balance, charge the whole call, exclude late
   scores and preserve fallback. Cover a second request on the same
   turn and review any gaps before changing the request.
3. **ST5e.2.** Add a dedicated benchmark option for 450 or 750 ms
   with the guarded operations recorder. Verify the effective profile
   from inspection through picker and report for every seat. Keep the
   2,000 ms per-controller allowance each global turn, the normal mode
   multipliers and all other properties. No change to ordinary Forge.
4. **ST5e.3.** One matched feasibility check. Use the published ST68
   20/3 candidate in fresh homes, 450 then 750, one child each on
   identical jars, pinned decks, seat order and seed. Preserve the
   original 180 s game and 240 s process limits. No retries. Stop on
   invalid input or evidence. Retain interruptions and partial counts.
   Review actual budget grants, overruns, scored pairs, time stops,
   recommendations, controller selections and play results separately.
   Do not infer strength, repeatability or precise speed from two games.
5. **ST5e.4 planned.** Before adjusting the turn balance, check for
   lost opportunities later on the same turn, including reactive calls.
   Only test a different balance in a separate matched design. Keep
   ability generation and static work under T1 pending ST74.3.
6. **ST5e.5 planned.** Check independent streams and positions with
   real follow-up spells, rotate decks and seats, track missing pairs,
   pruning reversals and action quality against the original policy.
   Seek 85% initial and 90% preferred agreement. T1-ST3 retains
   reference qualification, throughput and completion. No default
   change or F5 training follows from this feasibility check.

### ST5e.1 · Guarded clock review

**Complete for the guarded operations recorder.** The existing
TurnClock clips both grants, including the end-step extension,
against the controller balance. The soft grant also reserves half
the remaining outer AI allowance. The picker records elapsed time
in its finally block and the controller charges the result. A call
with only 1 ns left returned the playable land without a rollout,
blocked a second request and reset on the next global turn.
Late challenger scores were rejected. The 91 focused Java tests
and 26 clock and evidence reader tests passed on the unchanged
baseline. No additional production clock is needed for this trial.
Operations can still overrun before reaching the next guard.

**Review.** The child inspects and signs the resolved Default
properties. Changing just the picker would leave an incorrect
registration. ST5e.2 must bind the effective request to the
inspection, frozen command, all registrations and progress.

### ST5e.2 · Isolated 450 and 750 ms requests

**Complete.** [Trial preparation](../../../tools/commander-benchmark/README.md#prepare-the-guarded-commander-budget-trial)
uses the same guarded operations build for both values. The child
assigns the effective property to each original controller before
registration. Only that property may change in the two inspections.
The existing clock still clips grants. A live land choice with 1 s
left requested 750 ms and received a 1 s extended grant. A fresh
game read 450 ms. The 92 Java tests passed. The runner suite passed
162 with two live service checks skipped.

**Review.** Both inspections reproduced all four seats and printings,
including the unchanged 2 s turn allowance. The preparation tests
reject a stale seat, a different turn budget, rollout setting or
printing and a conflicting command. Prepared inputs preserve all
232 assignments. ST5e.3 uses just the selected slot in each arm.

### ST5e.3 · Matched decision budget trial

**Complete for one development assignment.** Both children used
the guarded operations build at 1f6e1f8e53b and the [same assignment](../assessments/F4-E4-T5/decision-budget-trial.json).
Seat 3 started and seat 2 won both games. Only Doctor/Yasmin in seat
4 searched. Each child had a 1 GiB heap on the two-CPU, 8 GiB host.
Both received 2 s of search per controller per global turn, 180 s of
gameplay and a 240 s process window. No retries or concurrent tests.

| Observed | 450 ms | 750 ms |
| --- | ---: | ---: |
| Turns | 46 | 49 |
| Native match seconds | 84.95 | 103.42 |
| Search seconds charged | 9.54 | 22.68 |
| Picker calls / reported rollout attempts | 14 / 21 | 28 / 53 |
| Recommendations with a scored pair | 6/14 (42.9%) | 15/28 (53.6%) |
| With at least two paired rounds | 0 | 2 |
| Too slow / no time | 7 / 1 | 9 / 4 |
| Kept heuristic / hold / override | 5 / 0 / 1 | 8 / 4 / 3 |
| Controller accepted proposed ability / passed | 13 / 1 | 19 / 9 |
| Successful play reports | 13 | 19 |
| Grants exceeding remaining balance | 0 | 0 |
| Calls exceeding granted time | 3 | 7 |

One 750 ms recommendation retained its comparison through pruning.
All four overrides across both games had **one paired round**.
Each game changed a land choice on turn 6. The longer-budget game
also changed two MAIN choices on turn 48. The controller selected
the proposed ability and reported successful play each time.
Resolution, strategic value and consistency across fresh samples
remain unknown. Keep the paired rounds separate from decisions to
hold and actual game wins.

**Review.** Recomputed every grant against the remaining turn
balance and checked each elapsed charge. The raw scored-attempt
counts independently reproduced 6 and 15 comparisons. The report
reproduced byte for byte. Both terminal counters reconciled and
no recorded copied worker wait timed out. The benchmark suite
passed 164 tests with two live service skips. Tests distinguish
a pruned competitor from an unopposed selection and reject mixed
treatments, inspection changes and mismatched inputs.

The larger allowance accompanied higher coverage and more absolute
fallbacks. The games already differed in search workload and active
windows. Treat the fixed launch order and one assignment as limitations.
ST5e.4 takes priority over any turn-budget increase. The 85% and
90% goals apply to repeatability across independent searches.
This pair supplies no such measurement.

### ST5e.4 · Later searches on the same turn

**Complete for the two saved replays.** Identify a later return
from the remaining allowance at entry. Reconcile priority skips
from each snapshot with the preceding turn. Keep paused calls
separate. A budget skip records a bypass before candidate collection,
so neither the availability of a challenger nor a missed override
can be inferred.

| Measure | 450 ms | 750 ms |
| --- | ---: | ---: |
| Scored comparisons on first calls | 4/9 | 10/14 |
| Scored comparisons on later calls | 2/5 | 5/14 |
| Later MAIN comparisons | 2/5 | 3/10 |
| Later responses and end steps | No entries | 2/4 |
| Extensions shortened by turn balance | 1 | 14 |
| Main / reactive priority budget skips | 1 / 0 | 4 / 3 |
| Turns over 2 s / turns with search | 1/9 | 6/14 |
| Maximum actual turn excess | 0.94 ms | 144.47 ms |

At 450 ms, turn 42 had one main budget skip. At 750 ms turns
38 and 42 each had a main and a reactive skip, turn 44 had one
reactive skip and turn 48 had two main skips. The other two 750 ms
excesses on turns 26 and 45 had no budget skip. The longest excess
ended after choosing a follow-up. The expired sample received no
score. The original controller still had to wait for the operation.
This timing is cooperative. The clips constrain authorized search
time without guaranteeing that engine operations finish by it.

**Gap review and revised order for F4-E4-T5.** Keep 450/2000 as
the existing profile. Keep 750/2000 opt-in. Neither game establishes
that extra work improved play. Before increasing the turn budget:

1. **ST5e.5a proposed first.** On reproducible development positions
   with real spell follow-ups, compare the two decision allowances
   with independent random streams. Reverse launch order. Separate
   first and later requests, one-round overrides and pruning reversals.
   Track both failed comparisons and agreement conditional on completed
   comparisons. Require matched candidate identity and unchanged
   information access. A turn number alone cannot recreate a position.
2. **ST5e.4a proposed next.** Use saved operation boundaries to
   quantify the excess inside choice and phase advancement separately
   from time lost before starting a later call. Decide whether a
   narrower admission rule warrants testing. Keep the 200 ms rule
   experimental. Only one call across both games entered below 200 ms.
3. **ST5e.4b planned separately.** If later decisions still lose
   useful comparisons, propose 2,000 versus 3,000 ms per controller
   at a fixed decision setting. The proposed ceiling accommodates
   two ordinary 1,500 ms comparisons. Predeclare limits, completion
   and throughput criteria before any trial. Preserve the same grants
   across decks. ST5e.5 retains cross-deck validation and T1-ST3
   retains reference calibration.

### ST5e.5a · Fixed spell repeatability

**Selected under F4-E4-T5.** The earlier replay lacks recoverable
boards and original candidate identities. Construct two four-player
second-main positions using the earlier Baloth and Company options
with six or ten hits in 32 cards. Give the player six Forests and
a Grizzly Bears follow-up. Compare only the same two supplied lines
in order. Keep the normal heuristic bonus, hidden shuffle, guarded
operations, six-round ceiling and a five-second enclosing deadline.
Disable hold, discovery and opponent lookahead for this isolated
comparison. Test 450 and 750 ms with 2,000 ms fresh or 1,000 ms
remaining. The latter emulates a prior charge. Compare pruning on
and off with identical seeds and caps. Keep the original game intact.

* ST5e.5a.1 verifies the fixture on a separate smoke stream and
  tests the reader before measuring. Require successful follow-up
  submissions in scored copied games, matching original options,
  library and board, and an unchanged live random stream after
  the single expected seed draw.
* ST5e.5a.2 uses two sequential JVMs in opposite condition orders,
  each with eight independent streams per position, adjacent streams
  paired within JVM. Rotate the starting condition across streams.
  Keep cold calls and misses. Maximum 128 calls per JVM, 300 s
  per launch, no replacements. Preserve incomplete evidence.
  Report scored comparison coverage, agreement when both compare,
  one-round overrides, and disagreement with a scored unpruned
  control separately. Budget-dependent sample counts can confound
  pruning effects. Report these separately from same-depth results.
  No inference about actual Doctor turns, strength or full pod
  repeatability. ST5e.4a then uses existing V11 evidence only.

**ST5e.5a.1 complete.** The initial smoke exposed an incorrect
fixture assertion about the random source. MyRandom wraps an input
generator. Verify the installed wrapper and its next draw. The
corrected smoke passed 16/16 searches on the separate stream,
including the fallback. Each scored attempt submitted a follow-up.
The supplied options are both playable and unchanged on return.
Three offline tests verify missing pairs, depth and reversal order.
The [probe and reader](../assessments/F4-E4-T5/decision-repeatability/repeatability.py)
check distinct effective seeds, position order, budget, candidate
and evidence bindings. ST5e.5a.2 retains all scheduled measurements.

**ST5e.5a.2 complete.** Both JVMs finished all 128 scheduled
searches. The [retained observations](../assessments/F4-E4-T5/decision-repeatability/README.md)
contain 128 searches with pruning and 128 unpruned controls.
Each of 2,325 scored simulations submitted one follow-up and
reached its post-play check. Two searches returned too slow.
The table counts pruning-enabled comparisons and agreement
between independent streams when both produced a comparison.

| Library hits | Remaining ms | Request ms | Compared | Agreed | Both overrode |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 6 | 2,000 | 450 | 15/16 | 5/7 | 5/7 |
| 6 | 2,000 | 750 | 16/16 | 4/8 | 2/8 |
| 6 | 1,000 | 450 | 16/16 | 3/8 | 2/8 |
| 6 | 1,000 | 750 | 16/16 | 4/8 | 3/8 |
| 10 | 2,000 | 450 | 16/16 | 7/8 | 7/8 |
| 10 | 2,000 | 750 | 16/16 | 7/8 | 7/8 |
| 10 | 1,000 | 450 | 16/16 | 7/8 | 7/8 |
| 10 | 1,000 | 750 | 16/16 | 7/8 | 7/8 |

The same streams recur across settings. Eight pairs per cell cannot
qualify a budget. In 126 matched comparisons against unpruned
controls, seven picks changed. Only two changes involved an
elimination. Both compared two rounds with five. Among 74 cases
with elimination and a scored control, 15 had equal scored depths
and all 15 agreed. The five other changes illustrate why time-limited
differences alone cannot establish a pruning error.

**Review.** Four analysis tests passed including rejection of a
reordered real candidate list and reused effective seed. An independent
read of the scored attempts matched the table. None of the 99 overrides
with pruning relied on a single round. This leaves the observed
Commander pattern unresolved. After ST5e.4a, prioritize ST5e.5b,
a controlled comparison of one versus six rounds on fresh streams,
before ST5e.4b. Keep both clock defaults and pruning unchanged.

### ST5e.4a · Attribute overrun and later-call pressure

**Selected for offline analysis.** Revalidate the two ST5e.3 V11
attempts against their recorded digests. Separate elapsed time
past a call deadline from time beyond the full turn balance.
Partition the excess by the operation crossing the boundary and
the remaining return path. At subsequent entries distinguish
previous charges inside their grants from prior excess. Verify
each partition against the original counters. Leave the cost and
potential outcome of skipped actions unknown. Review whether a
minimum admission rule would have avoided observed overruns or
lost comparisons.

**ST5e.4a complete.** The [reader](../assessments/F4-E4-T5/turn-excess/turn_excess.py)
joins saved crossings to the ST5e.3 calls. Run it without arguments
to review the retained records. Pass the original trial root to
regenerate crossings after checking the frozen trial, progress
digests and both terminal records. The sums below count time from
the deadline to the next operation check. Remaining elapsed time
through picker return is separate. Turn excess overlaps picker
excess. Never add those columns.

| Crossing | 450 picker ms | 450 turn ms | 750 picker ms | 750 turn ms |
| --- | ---: | ---: | ---: | ---: |
| Follow-up choice | 0 | 0 | 145.51 | 145.51 |
| Phase advancement | 0 | 0 | 106.66 | 106.66 |
| Scoring | 169.50 | 0 | 55.69 | 42.93 |
| Playing a follow-up | 0 | 0 | 37.22 | 37.22 |
| Resolving | 16.34 | 0 | 0 | 0 |
| Revalidation | 0.84 | 0.84 | 0 | 0 |
| After the check | 0.84 | 0.10 | 0.97 | 0.81 |
| Total before rounding | 187.51 | 0.94 | 346.04 | 333.13 |

Only one of 14 later searches at 750 ms inherited a previous
overrun. Turn 38 had already spent 1,500 ms inside the previous
grant and 12.91 ms beyond it. The two largest turn excesses
occurred on turns 26 and 45. Their calls entered with 998.20
and 260.64 ms. Neither turn recorded a later budget skip. A 200 ms
minimum would exclude neither call. At 450 ms it would exclude
the last turn 42 fallback with 13.43 ms left. That call charged
14.37 ms. Keep the minimum experimental.

**Review.** Both total excess counts, maxima and sums reconciled.
Tests exercise separate cutoffs, return costs, reset, missing
crossings and stale balances. The first test exposed empty
categories for operations with no excess. These are now omitted.
Skip markers precede candidate collection and cannot establish
the benefit of extra search. Keep ST5e.4b separate. Prioritize
ST5e.5b and then an offline feasibility screen for later calls.

### ST5e.5b · One-round override sensitivity

**Selected diagnostic.** On the same controlled two-option boards,
compare one and six scored rounds without pruning, using the existing
finite workload mode to remove local time censoring. Retain the
five-second outer AI deadline. Two fresh JVMs, eight new streams
per board per JVM, opposite condition order, at most 32 calls per
launch and 300 s each. No replacement measurements. Compare first
recommendations with the deeper result on the same stream, and
agreement across disjoint stream pairs at each depth. Preserve
failures. A deeper pick is a comparison point, not ground truth.
This tests sensitivity to sample count outside a wall budget.

**ST5e.5b complete.** Both launches finished all 32 searches.
The [fixed-round reader](../assessments/F4-E4-T5/decision-repeatability/README.md#fixed-round-counts)
matched each one-round result to the six-round result on its own
stream. All 448 attempts scored with follow-up submissions.

| Hits | One-round agreement | Six-round agreement | One-round overrides | Six-round overrides | Kept to override | Override to kept |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 6 | 2/8 | 5/8 | 8/16 | 13/16 | 6 | 1 |
| 10 | 4/8 | 8/8 | 8/16 | 16/16 | 8 | 0 |

On these inputs most changes came from retaining the supplied
baseline too early. Of 16 one-round overrides, 15 survived on
the same stream. That conditional count is different from agreement
across independent streams. The picker requires a larger average
margin for a one-round override and uses a paired majority check
with more samples. This comparison mixes those rules with sample
depth. It does not establish which play is better.

**Review.** All five analysis tests passed, including asymmetric
missing depth and opposite-direction changes. Independent extraction
of returned option indices reproduced the results. Rechecking the
timed study produced an identical report. ST5e.5c should separate
the override margin from the effect of sampling before changing the
rule. Keep it behind the turn feasibility review. ST5e.5 retains
real deck and seat validation.

### ST5e.4b.1 · Later-call feasibility

**Selected offline.** Compare a 2,000 and hypothetical 3,000 ms
turn balance at the same 750 ms decision setting. Check the saved
21 two-option MAIN calls against the four workload games. Hold
all earlier recorded picker charges fixed, retaining exhausted
balances, unsuccessful attempts and first calls. Require both
the observed second completion and admission projection to fit
the lesser of 1,500 ms and the remaining balance. Report gains
by assignment. As a sensitivity check, use a fresh 1,500 ms
deadline for every entry. For the live 750 ms replay, report
which calls actually exhausted a clipped grant. Never infer
a score from an interrupted attempt. These calculations cannot
predict how earlier searches change with a larger balance.
No live turn-budget change is selected.

**ST5e.4b.1 complete.** The [screen](../assessments/F4-E4-T5/turn-excess/feasibility.py)
reconciled both published sources, all earlier picker charges
and the first-round endpoints. Of 21 eligible calls, six opened
with a full balance and 15 followed another search on the turn.
Five first calls fit both limits. Among later calls, zero fit
2 s, two fit 3 s and twelve fit a fresh 1.5 s grant without any
earlier charges. The two possible gains were:

* 1/1 candidate, turn 20, call 8. The recorded earlier charges
  already exceeded 2 s. The next pair took 612 ms and its
  projection was also within the 842 ms remaining at 3 s.
  The original full search held.
* 3/3 candidate, turn 29, call 15. The earlier search took
  1,076 ms. The next pair took 1,013 ms and projected 1,257 ms.
  The original full search overrode the baseline and recorded
  a successful play.

Neither recommendation is a prediction for the clipped search.
The underlying diagnostic could spend much longer than 3 s.
In the separate live 750 ms game, calls 10, 14, 16, 22, 25
and 28 exhausted their clipped grants. All six fell back.
No alternate result can be recovered from the interrupted work.

**Review.** The four tests cover previous land charges, exact
projection limits, reset, missing scores and stale balances as
well as the earlier excess partitions. Two possible recoveries
justify a bounded development comparison after the margin review.
Keep the campaign defaults. ST5e.4b.2 owns the comparison design.

### ST5e.5c · Separate the one-round margin from sample depth

**Selected for score replay only.** Reproduce the fixed-round
streams once with the existing flatmc.trace diagnostic. Retain
only the fixture scores. Require the same options, stream,
depth, sample counts, outcomes and first score pair across
depths. Stop if the replay differs. Two sequential JVMs with
the same 32 calls and 300 s outer limit each. Compare the
one-round rule to a simple bonus-adjusted mean on that same
draw, then the mean across six rounds, then the native six-round
paired rule. Preserve switches in both directions. No change to
the picker or production records.

**ST5e.5c complete.** The [score review](../assessments/F4-E4-T5/decision-repeatability/README.md#checking-the-margin-on-the-same-samples)
reproduced all 64 picks. All 32 streams had identical first
score pairs across depths in the replay. The original records
support comparison of choices, sample counts and seeds only.

| Creatures in 32 | Native one-round overrides | One-round adjusted mean | Six-round adjusted mean | Native six-round overrides |
| --- | ---: | ---: | ---: | ---: |
| 6 | 8 | 15 | 13 | 13 |
| 10 | 8 | 15 | 16 | 16 |

The extra one-round margin kept Baloth on 14 streams where
Company beat the ordinary bonus. Thirteen of those switched to
Company at six rounds. One returned to Baloth on the deeper mean.
Changing depth with the same bonus also reversed one original
override and added one override that failed even the smaller
margin on the first sample. The final paired rule changed no
six-round choices here. This decomposition uses a specific order
of checks. It cannot establish which play helped win a game.

**Review.** The reader reproduces both native endpoints and
rejects a different first sample even if the winner agrees.
The lower margin would have picked Company 30/32 times,
including two reversals at six rounds. Agreement alone can
reward almost always choosing the same card. Keep the existing
rule. Assign ST5e.5d to measure override and retention separately
on a wider set of matched positions before recommending any
margin change. Prioritize the ST5e.4b.2 design first.

### ST5e.4b.2 · Turn allowance comparison design

**Design only, F4-E4-T5.** Test whether a larger balance permits
additional later comparisons at an acceptable cost. Keep the
750 ms decision setting, V11 operations recorder, usual mode
multipliers, outer AI deadline and existing fallback. Vary only
the allowance per controller per global turn. No pooling across
controllers, turns or archetypes. Keep the ordinary 450/2000
settings and the historical 450 versus 750 experiment intact.

**Frozen development order.** Verified both assignments against
the ST5e.3 schedule and [workload records](../assessments/F4-E4-T5/workload-seats.json),
including all four deck hashes and policy seats. Only the Doctor
uses Monte Carlo. Each row uses two independent homes and the
same start, decks, policies and seed within the row.

| Order | Slot | Seed | Doctor seat | First allowance | Second allowance |
| --- | --- | ---: | ---: | ---: | ---: |
| 1–2 | 1/1/candidate | 194681302247200 | 2 | 2,000 ms | 3,000 ms |
| 3–4 | 3/3/candidate | 94577237438502 | 4 | 3,000 ms | 2,000 ms |

These are the two positive cases from ST5e.4b.1. Selection
favors seeing an effect. Their earlier workload matches took
68.24 and 211.08 seconds without local limits. They cannot serve
as the timed control. Game paths may diverge even with the same
seed. Do not pair individual decisions by call or turn number.

**Proposed execution bounds.** Four serial children once, one
build, same inspected inputs, 1 GiB heap, 180 s gameplay, 240 s
process and 8 s cleanup each. Separate inspection homes. Use the
existing supervised development runner and fresh outputs. Verify
the frozen command, all four inspection and registration profiles,
and each observed allowance, request, grant, elapsed charge and
reset. Stop on an invalid assignment, unresolved process exit,
invalid evidence or failure. Preserve partial records and report
unstarted slots separately. No replacement seats or retries.

**Proposed feasibility screen.** Require four normal terminal
receipts with reconciled counters and no worker timeouts, lost
charges or grants above the available balance. A copied operation
may overrun. Report each excess and the summed excess beyond
turn allowances. Separate first calls, later calls with prior
charges and skips before entry by route. Count MAIN comparisons
with a scored pair including pruning, show two-or-more rounds
separately and retain calls without a comparison. Report later
paired MAIN counts and fractions, holds, overrides, disposition
and plays per game. Report the other modes for displacement.

Advance to broader testing only with at least one extra later
paired MAIN in total, no drop in that count in either assignment,
and no drop in all-mode paired comparisons per hour of process
time across the two games per arm. Use summed launch-to-reap
time including startup. Also report gameplay time, games per
hour and budget skips. Zero later calls in either arm of an
assignment leave its comparison inconclusive. Higher counts
alone cannot establish repeatability or quality. ST5e.5 and
T1-ST3 retain the broader agreement and hardware targets.

**Review and order.** ST5e.4b.2 complete for design. The existing
pair reader compares home arguments as literal strings. Relative
aliases or symlinks can conceal shared state. Prioritize ST5e.3a
to reject those inputs and revalidate the previous report.
ST5e.4b.3 would add a distinct opt-in benchmark setting bound to
the operations child, controller, inspection, registration and
report, rejecting other combinations. ST5e.4b.4 would execute
the four children only after that verification. The earlier
authorization fixed the live turn balance at 2 s. Obtain the
owner's decision on this 3 s experiment before enabling it.
ST5e.5d remains independent of the proposed allowance.

### ST5e.3a · Verify trial home isolation

**Complete.** Preparation and reporting reject empty, bare or
multiple home settings. The report resolves each relative path
against the child working directory and checks for shared paths
and existing directory aliases. The earlier 450/750 report
reproduced byte for byte. The six focused tests include a real
temporary symlink, parent traversal, relative and absolute paths,
and a separate home. The benchmark suite ran 168 tests, with two
live service skips. An archive cannot establish the history of
deleted or retargeted links. Maintain separate fresh directories
at launch. No change to the old results or launch policy.

### ST5e.5d · Check retention and overrides against later draws

**ST5e.5d.1 selected offline.** Reuse the reconciled ST5d.2d.4
scores, two four-Forest boards with five or six hits and 40
streams each. Compare the native first-round rule, first-round
adjusted mean and native six-round rule with rounds 7–50 on
each stream. Use the native majority and never-worse rules on
the 44 remaining samples. Exclude all six early rounds from that
reference, including when evaluating the first sample. Show
both directions of disagreement separately by position, the
number of later retentions and switches from each initial choice,
and the two constant-choice comparisons. No new launches or
policy change. These are conditional checks on a different
setup with no follow-up spell. They cannot identify optimal
play or estimate frequency across decks.

**ST5e.5d.1 complete.** The [later sample review](../assessments/F4-E4-T5/delayed-pruning/README.md#later-samples)
verified the 20- and 50-round records and counted each long
stream once. Columns show the early choice followed by the
choice on the final 44 samples. Keep means Baloth.

| Hits | Early rule | Keep → keep | Keep → override | Override → keep | Override → override | Same |
| ---: | --- | ---: | ---: | ---: | ---: | ---: |
| 5 | One round | 17 | 16 | 5 | 2 | 19/40 |
| 5 | One adjusted mean | 9 | 9 | 13 | 9 | 18/40 |
| 5 | Six rounds | 10 | 11 | 12 | 7 | 17/40 |
| 6 | One round | 2 | 21 | 2 | 15 | 17/40 |
| 6 | One adjusted mean | 1 | 9 | 3 | 27 | 28/40 |
| 6 | Six rounds | 1 | 13 | 3 | 23 | 24/40 |

Always keeping agreed 22/40 and 4/40 times respectively.
Always overriding agreed 18/40 and 36/40 times. The smaller
margin gained 11 matches at six hits but lost one at five.
Neither result supports changing the rule. A position-specific
constant can score well without using the samples at all.
The [existing draw model](../assessments/F4-E4-T5/delayed-pruning/draw_model.py)
at 44 rounds predicts just 54.37% and 73.34% agreement between
two fresh references on these boards. Even the longer sample
is uncertain. Keep these results separate from live coverage.

**Review.** All 13 tests passed. An independent calculation
reproduced every cell. The tests protect the sample boundary
and direction of switches. ST5e.5d.2 owns the evidence review
for actual Commander decisions. Check whether the retained
20-round searches can distinguish repeated agreement from
agreement with a later choice, by route and override direction,
before scheduling any additional diagnostic. Keep ST5e.4b.3
first when the turn trial is selected.

### ST5e.5d.2 · Commander evidence review

**Complete for the existing development game.** Rechecked the
[20-round Commander record](../assessments/F4-E4-T5/convergence-commander.json)
against its study patch digest. All 20 final picks match the
recorded candidate index. All options scored in all rounds.
The patch applied the picker to each cumulative prefix and
separately counted equal choices across two shuffled groups.
Only the equality count was saved for each split size.

| Route | Calls | One-round split matches | First pick equal to final pick | Final overrides |
| --- | ---: | ---: | ---: | ---: |
| LAND | 2 | 400/400 | 2/2 | 0 |
| MAIN | 13 | 2,580/2,600 | 11/13 | 6 |
| RESPOND | 5 | 1,000/1,000 | 5/5 | 0 |

Among the 13 MAIN searches, four overrides persisted, two
baseline choices became overrides, five ended as retained plays
and two as holds. Calls 4 and 6 each matched in all 200 single
sample splits. Both changed from index 0 to 1 on round two and
kept that choice. Call 17 had all 20 split disagreements yet its
first recommendation persisted. Reusing the same 20 rounds
across splits does not create 200 fresh searches per position.

**Review and priority.** The first sample contributes to the
final pick. Neither ranks nor aggregate equality counts recover
the choices made from a disjoint later sample. There are no
stored scores to recompute it. No amount of reanalysis of this
file can supply those choices. Retain the current bonus and
one-round margin. Prioritize the proposed turn experiment for
coverage. Before another long Commander diagnostic, ST5e.5d.3
should define a study-only comparison of native selectors on
disjoint samples and verify it on known positions. Keep the
diagnostic separate from campaign, gameplay and training data.
No new game or production recorder change selected.

### ST5e.5d.3 · Disjoint sample design

**Selected offline for F4-E4-T5.** Before considering a new
20-round Commander probe, verify a fixed split on the archived
two-option scores. Keep complete, unpruned rounds in order.
Use the same candidate list and sampled world across candidates
within each round. For each depth record two distinct contrasts.

| Depth | Initial | Equal-depth repeat | Later comparison |
| ---: | --- | --- | --- |
| 1 | 1 | 7 | 7–20 |
| 6 | 1–6 | 7–12 | 7–20 |

Each contrast uses disjoint samples. The two contrasts overlap
and must stay separate. Report the complete initial-to-later
choice counts, both constant choices and missing counts for
each board. Check sensitivity of the later choice to including
rounds 21–50. Commit the offline verification separately from
any future Java work. Do not add simulations or modify Forge.

**ST5e.5d.3 complete for offline design.** The [split reader](../assessments/F4-E4-T5/delayed-pruning/README.md#later-samples)
verified all 40 streams per board, with zero missing. Counts
below use that denominator. The constant comparisons against
rounds 7–20 were 25 keep and 15 override at five hits, 14 keep
and 26 override at six hits.

| Hits | Depth | Same at equal depth | Same as rounds 7–20 | Keep → override against 7–20 | Override → keep against 7–20 |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 5 | 1 | 25 | 24 | 12 | 4 |
| 5 | 6 | 19 | 18 | 9 | 13 |
| 6 | 1 | 27 | 21 | 14 | 5 |
| 6 | 6 | 26 | 28 | 6 | 6 |

Extending rounds 7–20 through 50 changed 15/40 and 16/40
later choices respectively. That sensitivity comparison shares
the first 14 samples. Treat the later choice as another estimate.
No ground truth or improvement claim follows.

**Review.** All 14 analysis tests passed, including a change
only at round seven that flipped the single sample repeat but
left both six-round choices intact. The earlier report reproduced
unchanged. Defer ST5e.5d.4 until a further Commander diagnostic
is justified after budget testing. It would need an isolated
native selector probe with matched candidate order, preserving
hold and override identities, counting alternate-to-alternate
switches and retaining incomplete comparisons by route. Verify
against full native choices and the two-option fixture. Discard
the temporary arrays after emitting local indices. No live
score export, additional random draws or change to the chosen
action. The proposed turn comparison remains first.

### ST5e.4b.3 · Four turn allowances

**Owner update, F4-E4-T5.** Expand the earlier two-level screen
to 2, 3, 4 and 5 seconds per controller per global turn. Change
only this allowance. Keep the 750 ms request, mode multipliers,
per-call extension, priority timeout, game, cleanup and process
limits fixed. A larger turn balance can avoid clipping or skipping
later calls. It cannot lengthen a fully funded first search.

1. ST5e.4b.3 selects an explicit operations-only benchmark option,
   inspection and registration checks, and tests of actual controller
   grants. Preserve the old 450/750 trial, defaults and campaign.
2. ST5e.4b.4 selects eight serial supervised games. Run the
   ST5e.4b.2 assignments 1/1 ascending and 3/3 descending. Verify
   the same schedule, settings, decks, seat policies and builds,
   with a fresh home per launch. Compare each setting with 2 s
   under the same coverage and throughput screen. Preserve all
   failures and partial results. A verified game timeout counts
   against the setting and does not prevent the other scheduled
   launches. Stop on invalid evidence or uncertain process exit.
   Count skips before entry, incomplete searches, unscored attempts,
   paired comparisons, recommendations and submitted plays separately.
3. ST5e.4b.5 selects a consistency check across all four settings
   on the ST5e.5a boards. Hold earlier charges and candidate order
   fixed. Compare independent pairs within a setting and matched
   streams across settings. Preserve missing comparisons. Same-seed
   games can diverge, so do not infer decision agreement from turn
   numbers, winners or aggregate override rates. ST5e.5d.4 retains
   independent sampling on live Commander positions.

**ST5e.4b.3 complete.** The [turn preparation command](../../../tools/commander-benchmark/README.md#compare-turn-allowances-at-a-fixed-decision-setting)
verified all four inspections against the baseline, eight distinct
homes, and identical schedules. All 93 focused Java tests passed.
A controller with 1 s spent clipped a guarded land search to 1 s
at the baseline and granted 1.5 s at every larger setting. The
benchmark suite ran 170 tests with two service skips. The original
450/750 report still reproduced byte for byte. The four-level
option requires operations mode and the 750 ms request. The old
comparison rejects explicit turn trials. No profile file changed.

### ST5e.4b.4 · Eight Commander launches

**Complete for two development assignments per setting.** Build
7479be6fb7e. All [eight games](../assessments/F4-E4-T5/turn-allowance-trial.json)
finished normally, with the same starting seats within each set,
verified final counters, no retries and no observed worker timeouts.
The two-CPU, 8 GiB environment used one 1 GiB JVM at a time.
Per-hour figures extrapolate from summed launch-to-reap seconds.
The first assignment started in seat 3 and the second in seat 4.

| Seconds | Searches | Scored comparisons | With ≥2 paired rounds | Immediate wins | Fallbacks | Budget skips | Pause skips | Unscored attempts |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 2 | 33 | 27 (81.8%) | 5 | 0 | 6 | 5 | 0 | 3/78 |
| 3 | 51 | 38 (74.5%) | 9 | 0 | 13 | 1 | 8 | 6/118 |
| 4 | 66 | 52 (78.8%) | 19 | 3 | 11 | 0 | 0 | 4/192 |
| 5 | 30 | 21 (70.0%) | 7 | 0 | 9 | 0 | 0 | 7/81 |

Skips precede entry. Attempts occur inside searches. Fallback
can occur after a scored attempt if its competitor never runs.
An immediate simulated win can end search without a comparison.
Across all settings the controller selected the same ability
142 times and passed 38 times. All 142 submissions succeeded,
including heuristic plays. No returned selection was recorded
as dropped. Resolution and action quality remain unmeasured.

| Seconds | Later MAIN paired 1/1 | Later MAIN paired 3/3 | Full-grant fallbacks | Games/h | Paired/h | Further screen |
| ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 2 | 4/6 | 7/8 | 2/6 | 56.9 | 769 | Baseline |
| 3 | 5/7 | 9/16 | 7/13 | 46.2 | 878 | Advance |
| 4 | 5/7 | 20/23 | 10/11 | 39.7 | 1,032 | Advance |
| 5 | 4/4 | 3/4 | 9/9 | 37.7 | 396 | No gain |

The screen requires a count gain and preserved throughput.
The 3 s later MAIN fraction declined in both games relative
to baseline. At 4 s the second game supplied 35 of 52 pairs
and all three immediate wins. Its 54 turns generated 45 calls.
At 5 s the same assignment lasted 44 turns with 14 calls.
A different path changes the number and kind of opportunities.
Do not infer a best setting or higher win probability. Keep
2 s as control and prioritize 4 s then 3 s in broader validation.

**Review.** [The report](../../../tools/commander-benchmark/turn_trial_report.py)
reproduced byte for byte. A separate count from raw attempts,
priority skips and decisions matched each game. The runner suite
ran 173 tests with two service skips. No grants exceeded available
time. Copied work crossed the local limit on 2, 5, 4 and 6 calls
respectively, exceeding the turn allowance on 2, 3, 1 and 0
controller turns. Review the full-grant time stops before testing
any additional decision time. Preserve the outer limits.

Promote ST4e for two distinct failures on 3/3. The 3 s game
failed revalidation on turn 33 before copying. At 5 s on turn 29
the first rollout ended after application without a score.
Other candidates scored and both live choices played successfully.
Separate copied-ability lookup from payment or play failure in a
targeted diagnostic. Neither case identifies a specific engine bug.
Complete the controlled agreement check first.

### ST5e.4b.5 · Controlled repeatability under turn pressure

**Selected design.** Use the two ST5e.5a boards. At each
allowance, subtract a fixed earlier debit of 1.5, 2.5 or 3.5 s.
These scenarios test successive seconds near exhaustion. Omit
the three nonpositive balances where the controller could not
enter. Do not count them as measured calls or agreements. For
each of nine funded settings per board, run the same 16 streams.
Use two serial JVMs in opposite rotated condition orders, 144
searches each, 300 s process ceiling each and 5 s outer AI limit.
Hold candidate order, pruning, follow-up and 750 ms nominal request
fixed. A remaining 500 ms clips both soft and hard limits. Other
cases allow the usual 1,500 ms extension. Verify every grant.

Use disjoint adjacent pairs within each setting, preserve failures
in their original positions and report eligible pairs, agreement,
override counts and comparisons. At the same earlier charge,
compare adjacent allowances on the same random streams. Distinguish
newly completed comparisons, losses and changes between scored
recommendations. Repeated streams across settings are dependent.
No additional games, live-state identity assumptions or policy changes.

**ST5e.4b.5 complete for the two constructed positions.** The
[reader and retained searches](../assessments/F4-E4-T5/decision-repeatability/README.md#turn-allowance-comparison)
verified 288 calls, including 285 with scored comparisons and
three too-slow fallbacks. No stream was reused across boards
or JVMs. Each cell below shows agreeing independent pairs over
pairs with two scored recommendations. Dashes have no budget.

| Creatures in 32 | Prior charge | 2 s | 3 s | 4 s | 5 s |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 6 | 1.5 s | 4/7 | 5/8 | 4/8 | 5/8 |
| 6 | 2.5 s | — | 4/8 | 5/8 | 4/8 |
| 6 | 3.5 s | — | — | 5/7 | 4/7 |
| 10 | 1.5 s | 7/8 | 7/8 | 7/8 | 7/8 |
| 10 | 2.5 s | — | 7/8 | 7/8 | 7/8 |
| 10 | 3.5 s | — | — | 7/8 | 7/8 |

On the six-hit position no setting reached 85%. On the ten-hit
position 15 of 16 picks favored Company in every condition.
Eight pairs per cell are too few to certify the target.

**Matched streams across adjacent settings.** Increasing the
available hard grant from 500 to 1,500 ms yielded 94 matched
comparisons, three changes, one newly completed comparison
and one missing at both settings. When both grants were already
1,500 ms, three of 96 matched choices changed. Across both
groups three changes favored each spell. These 190 comparisons
reuse streams and are distinct from independent agreement.

**Review.** All six changes involved different completed depths
and only stream zero of the six-hit board in each JVM. Five
came from a single stream. Startup order and stream-specific
sensitivity are confounded. Keep these observations. All 11
analysis tests passed and the previous guarded report reproduced
unchanged. No setting justifies a new default. Retain 750 ms
only for the benchmark. Leave ordinary Forge at 450/2000.

**Revised priorities.**

1. ST4e first. Separate copied revalidation, lookup and payment
   failures before any timing change. Reproduce the two paths
   in controlled cases and retain live-play outcomes separately.
2. ST5e.4c proposed. Investigate full-grant fallbacks by stop
   site using saved V11 evidence. If warranted, vary decision
   time separately at a fixed allowance. Keep gameplay and
   process limits fixed and require a new bounded plan.
3. ST5e.5e with ST74.4. Move warm-up onto separate streams and
   counterbalance board order. Repeat the same streams after
   warm-up before attributing reversals to a larger allowance.
   ST5e.5d.4 retains native live-position consistency before
   broader validation of the 4 s and 3 s candidates against 2 s.
   Defer 5 s unless a new workload shows persistent clipping.

### ST5e.4c.1 · Four-second fallback review

**Selected offline, F4-E4-T5.** The owner asked about a
1,500 ms comparison deadline before further test games.
Review both 4 s ST5e.4b.4 observations first. Reconcile each
fallback with the original progress and identify the exact
stop site or second-option projection. Screen base requests
of 750, 1,000, 1,125 and 1,500 ms against the recorded turn
balance. Keep the uncaptured outer time and hypothetical second
attempt cost unknown. Do not infer newly completed decisions,
card quality or a preferred production setting. Retain ST4e for
failed revalidation and copied application in the other arms.

**Complete for the archived 4 s games.** Rebuilt the eight-game
report byte for byte. Both original 4 s progress digests and
terminal counters match. Of 66 searches there were 52 scored
comparisons, three immediate simulated wins and 11 fallbacks.
The [stop records](../assessments/F4-E4-T5/turn-excess/four-second-stops.json)
separate seven time refusals after a scored first attempt from
four operations that reached a time check too late.

* Five MAIN, one LAND and one RESPOND search declined to start
  the challenger. Their projections ranged from 1,526.35 to
  2,081.72 ms. Each had at least 3 s of turn allowance left.
* One first attempt stopped after advancing the game. The next
  search on that turn had only 97.5 ms left and stopped after
  copying. A higher request cannot overcome that same balance.
* Two later attempts stopped after resolving or scoring.
  The picker discarded the late result. No choice can be
  recovered by changing a timestamp in the report.

For each of the seven refusals add the time at the admission
check to the first attempt duration. Count the projection if it
is at most the smaller of twice the proposed base request and
the remaining allowance. This screens only the timing condition,
ignoring possible earlier changes in work and AI time remaining.

| Base request | Ordinary extended limit | Recorded projections fitting |
| ---: | ---: | ---: |
| 750 ms | 1,500 ms | 0/7 |
| 1,000 ms | 2,000 ms | 6/7 |
| 1,125 ms | 2,250 ms | 7/7 |
| 1,500 ms | 3,000 ms | 7/7 |

**Review and proposed ST5e.4c.2.** The earlier 17/21 result
used a 1,500 ms extended cutoff on different two-option calls.
Changing the base request also changes admission of additional
candidates and rounds. End-step searches double the request
before the extension. All searches remain subject to the
controller balance and enclosing AI deadline. No timer changed.

Resolve which limit the owner intends before launching. A
three-level comparison would use 750, 1,125 and 1,500 ms at
4 s on the same two assignments in opposite orders, six new
serial children with the ST5e.4b.4 bounds. Compare fallback
causes, successful pairs and depth per search, later MAIN
coverage, budget skips and controller outcomes before throughput.
Keep the independent consistency check separate. Two games per
setting cannot determine whether the selected cards improve play.

### ST5e.4c.2 · Base request at four seconds

**Owner selection, F4-E4-T5.** Test 1,500 ms as the base
request against a fresh 750 ms control. Hold each controller's
turn balance at 4 s. Defer the optional midpoint. Preserve
existing end-step scaling and clipping to turn and AI time.
Keep the 5 s priority limit, 2 s copied AI cap, 180 s gameplay,
240 s process and 8 s cleanup windows. No ordinary profile change.

1. ST5e.4c.2 verifies the benchmark-only combination in the
   dedicated child, controller, guarded picker and frozen inputs.
   Reject 1,500 ms without the explicit 4 s operations setting.
   Require earlier reports to reproduce.
2. ST5e.4c.3 runs four fresh serial development games under the
   ST5e.4b.4 safeguards. Use 1/1 candidate in ascending order and
   3/3 candidate in descending order. One inspected build, 1 GiB
   heap and separate homes. No retries. Retain verified timeouts
   as failures. Stop on uncertain exit or invalid evidence.
   Compare fallbacks, paired fractions, two-or-more rounds,
   later MAIN comparisons, skips, submissions and time per game.
   Check each assignment and aggregate, keeping immediate wins
   separate. No promotion based on two games per setting.
3. ST5e.4c.4 checks repeatability separately on the two ST5e.5a
   spell boards. Use disjoint warm-up streams, reversed board
   and budget order, and the same measured seeds across settings.
   Separate unavailable pairs from choice changes. Gameplay
   paths can diverge and recommendations alone cannot show
   better play. ST4e retains copied-action failures.

**ST5e.4c.2 complete.** Both inspections matched the original
profile except for the two budget fields. Verified four distinct
homes and assignments. All 94 focused Java tests passed, including
real guarded land choices with 4, 2 and 1 s left. They received
3, 2 and 1 s extended grants. The benchmark suite ran 175 tests
with two service skips. The original decision-only and turn
reports reproduced byte for byte. Review found that the old
fallback classification assumed 750 ms. It now uses the verified
base setting and retains end-step scaling. The trial is available
through the [benchmark guide](../../../tools/commander-benchmark/README.md#compare-base-decision-requests-with-four-seconds-per-turn).

### ST5e.4c.3 · Live base request comparison

**Complete for two assignments.** All four [fresh games](../assessments/F4-E4-T5/base-at-four.json)
on fd8d794eb09 finished normally with verified counters and no recorded
worker timeouts. Game order was 750 then 1,500 ms for 1/1 and reversed
for 3/3. No retries. Both profiles used 4 s per controller per turn.
A separate count from the progress records reproduced each game's
skips, search count, decisions and paired comparisons.

| Slot | Base ms | Turns | Paired / searches | ≥2 rounds | Fallbacks | Later MAIN paired | Budget / pause skips | Successful plays | Match s |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1/1 | 750 | 32 | 12/17 | 2 | 5 | 6/7 | 0 / 0 | 11 | 67.20 |
| 1/1 | 1,500 | 36 | 7/7 | 3 | 0 | 2/2 | 0 / 0 | 7 | 91.03 |
| 3/3 | 750 | 35 | 24/32 | 7 | 8 | 15/17 | 0 / 0 | 25 | 96.56 |
| 3/3 | 1,500 | 60 | 27/35 | 7 | 6 | 11/17 | 2 / 15 | 35 | 136.52 |

The paired fraction rose from 36/49 (73.5%) to 34/42 (81.0%).
The larger budget had two single-candidate returns outside both
paired and fallback counts. No immediate wins, dropped returns or
failed plays were recorded. Fallbacks fell from 13/49 to 6/42,
including 12 and 2 respectively at the full extended limit. Four
of the six longer-budget fallbacks had clipped grants. Average
launch-to-reap time rose from 99.1 to 130.6 seconds per game.
The two later MAIN counts both fell. The longer 3/3 game had
more turns yet fewer later MAIN pairs. Different paths, opponent
actions and game durations prevent a causal comparison of plays.

**Review.** The larger 3/3 game had consecutive too-slow returns
on calls 26–29 across turns 49, 52 and 55. On call 28 the phase
advance check returned 572 ms past the 1,958 ms remaining. The
next snapshot recorded one MAIN and one reactive budget skip.
The fourth slow return triggered the existing three-turn pause.
Snapshots 56–58 recorded ten MAIN, four reactive and one land
pause skips. These are priority windows. The controller checks
for the pause before establishing that alternatives were available.
The game resumed searching on turn 59. No grant exceeded the
balance and the controller charged the overrun.

Prioritize ST5e.4c.4 for consistency. Add ST5e.4c.5 for review
of how clipped calls contribute to the slow streak before changing
either clock or the pause rule. The 1,125 ms midpoint remains an
option for a subsequent separately selected comparison. Keep
ordinary settings intact.

### ST5e.4c.4 · Matched requests after warm-up

**Complete on two fixed positions.** Revisit the 32 board and seed combinations from
ST5e.4b.5. Each of two serial JVMs starts with eight excluded
warm-ups on separate streams, then 64 measured searches. Reverse
board and condition order in the second JVM. Run each stream
with 4 s fresh and 2.5 s left under both base requests. Verify
grants and the same options, seeds and returned abilities. Use
the original 300 s per-process and 5 s AI limits. Retain failures,
compare adjacent independent pairs without re-pairing and check
the warmed 750 ms results against the prior 2.5 s balance.

All 144 [recorded calls](../assessments/F4-E4-T5/decision-repeatability/README.md#base-request-comparison-at-four-seconds)
verified. All 128 measured searches returned a paired comparison.
The two boards vary how many creatures Collected Company can find
in a 32-card library. Each row reuses the same 16 streams per board.

| Hits | Balance | Independent pairs agreeing, 750 → 1,500 ms | Reached six rounds, 750 → 1,500 ms | Same pick across requests |
| ---: | ---: | ---: | ---: | ---: |
| 6 | 4 s | 4/8 → 4/8 | 8/16 → 12/16 | 14/16 |
| 6 | 2.5 s | 4/8 → 4/8 | 8/16 → 12/16 | 16/16 |
| 10 | 4 s | 6/8 → 6/8 | 4/16 → 5/16 | 16/16 |
| 10 | 2.5 s | 7/8 → 6/8 | 2/16 → 5/16 | 15/16 |

**Review.** All three switches favored the original Rumbling
Baloth over Collected Company at six rounds. The shorter request
had completed three, five and five rounds. All switches occurred
in run 8. The warmed 750 ms setting itself changed two picks
from the prior study at the same 2.5 s balance on the ten-hit
board, one in each direction. Timing and order still matter.
The longer base increased depth but failed to improve independent
agreement in any cell. The 61/64 same-seed matches cannot establish
85% repeatability or action quality. Keep ST5e.5e with ST74.4
for broader counterbalanced validation and ST5e.5d.4 for live
positions. Fourteen analysis tests passed, including cross-study
seed drift and warm-up collisions. The earlier guarded, turn
allowance and four-game reports reproduced byte for byte.

### ST5e.4c.5 · Slow streaks with limited turn balances

**Offline review complete.** Reconcile the four new games
and the earlier eight separately. Check the first pause in each
against the controller, including slow returns with a reduced
limit, good outcomes, pause skips and the next search. Compare
counting only full grants up to the first point of divergence.
Do not extrapolate the subsequent path or alter the pause rule.

The [review script](../assessments/F4-E4-T5/turn-excess/slow_streaks.py)
reconciles the [saved calls](../assessments/F4-E4-T5/turn-excess/streak-calls.json)
against the two reports. Run `python3 -B slow_streaks.py` in
that directory. To regenerate the calls, pass the original
turn trial directory followed by the base trial directory.
Both source reports must reproduce and each game must have
verified final counters and a matching progress digest.

[The controller](../../../forge-ai/src/main/java/forge/ai/AiController.java)
counts both `too-slow` and `no-time` across turns. A successful
return resets the streak. Errors use a separate counter and
none appeared here. Four slow returns pause search until the
current global turn plus three on the first trip. Search resumes
with smaller limits. The control for this review counts only
slow returns with the full extended grant, leaving the count
unchanged on clipped slow returns. It stops at the observed trip.

| Study | Base / turn | Slot | Calls | Global turns | Extended grants in ms | Paused windows | Next search turn |
| --- | --- | --- | --- | --- | --- | ---: | ---: |
| Eight games varying turn allowance | 750 ms / 3 s | 3/3 | 19–22 | 36 × 4 | 1,500 · 1,500 · 254 · 31 | 8 | 39 |
| Four games varying base request | 1,500 ms / 4 s | 3/3 | 26–29 | 49 · 52 · 52 · 55 | 1,672 · 3,000 · 1,958 · 3,000 | 15 | 59 |

**Gap review.** These were the only first trips observed. Each
would have reached two under the alternative count. A clipped
call can still be expensive. Call 28 alone cost 2,530 ms, and
both full grants in that streak projected above 4 s. This
review cannot predict the workload following a different pause
decision or how many skipped windows had a useful alternative.
All seven turn analysis tests passed. Ordinary behavior is intact.

**Priorities after this comparison.**

1. Resume ST4e on copied-action failures. Keep the production
   defaults and the 750 ms benchmark reference unchanged.
2. Add ST5e.4c.6 for a bounded benchmark of pause eligibility
   before another budget increase. Compare the current rule
   with a rule that ignores clipped slow calls, keeping the
   same turn cap and overrun accounting. Check sustained
   device slowness, repeated overruns, timeouts, later decisions
   and recovery after a pause before recommending a change.
   This needs a separate live protocol. No new launch selected.
3. Retain ST5e.5d.4 and ST5e.5e with ST74.4 for consistency
   on live positions and independent validation. The midpoint
   remains deferred.

### ST5f · Research timing across games

**Owner selection under F4-E4-T5.** Prefer complete searches for
research. Keep gameplay and evaluation defaults unchanged. Use
the existing workload90 behavior without local decision, extension,
rollout or cumulative turn cutoffs. Keep finite rollouts, pruning,
legality and memory checks. Retain 90 s focal priority, normal
opponent priority, the 2 s copied AI ceiling and 900/960 s game
and process safeguards. Treat 1,500/3,000/4,000 ms as comparison
thresholds only. Preserve end-step scaling.

1. ST5f.1 selected. Extend the opt-in workload diagnostics with
   per-seat priority durations and per-attempt copied follow-up
   selection times and worker timeout counts. Verify new progress
   independently of V9 and preserve older reports.
2. ST5f.2 selected. Reconcile across development games. Retain
   assignment, timing distributions, observed threshold crossings,
   interrupted and incomplete records and safety ceilings separately.
   Verify on two serial ST68 Doctor assignments 1/1 and 3/3 with
   fresh homes, one build, 1 GiB heap and no retry. Stop on
   unverified exit or bad evidence. No settings change from two games.
3. ST4e remains next for copied-action failures. ST5e.4c.6 is
   deferred until a bounded comparison resumes. ST5e.5d.4 and
   ST5e.5e retain consistency work. ST5f.3 planned for matched
   comparisons across strategies after reliability review. Control
   opponent policy, seat, deck and seed. Separate heuristic candidate
   omissions from deadline effects, executed overrides and wins.
   A timing difference alone cannot explain deck strength.

**ST5f.1 complete for instrumentation.** [V13 diagnostics](../../../tools/commander-benchmark/README.md#research-timing-with-no-local-search-cutoffs)
time priority entries and explicit copied follow-up choices.
The reader checks seat ceilings, per-turn counts, and nested
elapsed time. All 96 targeted Java tests and six workload reader
tests passed. Review retained V9 separately. A worker timeout
count identifies a wait during a chooser, without inferring
which deadline expired. ST5f.2 owns live reconciliation.

**ST5f.1a selected during live review.** A copied worker timeout
in 3/3 was labeled UNKNOWN in the separate log diagnostic. Check
the innermost caller through the two known RolloutGuard paths.
Continue rejecting unrelated or incomplete traces. Keep this
independent of authoritative search and result records. ST5f.2
will count scored samples that contain a worker timeout separately.

**ST5f.1a complete.** The actual wait diagnostic now identifies
ROLLOUT through observeChoice and choose. Nine search reader
tests passed, including response simulation and unknown intervening
frames. No outcome or policy change. Continue ST5f.2.

**ST5f.2 complete for two development games.** The [research timing
report](../assessments/F4-E4-T5/research-timing.json) records the
two scheduled launches at a5eed27a39f. Raw per-turn counts, priority
entries, copied choice totals, picker elapsed time and disabled
local limits reconciled independently. No retries. No evidence
truncated. Both games ended normally. Neither was a Doctor win.

| Assignment | Turns | Game / process seconds | Comparisons | Rollouts | Above 1.5 / 3 s | Active turns above 4 s |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 1/1 | 31 | 71.22 / 87.56 | 14/14 | 138 | 10 / 5 | 4/8 |
| 3/3 | 42 | 184.49 / 197.90 | 17/17 | 153 | 15 / 10 | 6/9 |

All 31 searches returned comparisons. There were 13 heuristic
retentions, nine overrides, two target overrides and seven holds.
All 24 submitted plays succeeded. No budget or pause skips. Three
first pairs exceeded the extended reference and 15 complete searches
did. The median first pair took 0.88 s and the median search took
2.91 s. The slowest search took 41.82 s. Seven focal priority entries
exceeded 5 s. The observed game maximum exceeded the prior 180 s
game watchdog. Neither process exceeded 240 s. These are measured
threshold crossings, without replaying a cutoff.

**Gap review.** One of 466 copied choices had a worker timeout.
The first candidate in round zero of search 10 on turn 21 in 3/3
still scored. All 291 recorded attempts scored, including that one.
Assign ST4e the scored timeout alongside existing copied failures.
Check whether an interrupted follow-up altered the simulated line
before accepting its score for research. Do not discard the game
or infer whether a different play would win. The two seeds cannot
establish a reliable tail or a cause of non-aggro performance.
The 182-test benchmark run passed with two service skips. Four
research tests passed after adding host checks. Earlier eight-game
and four-game reports reproduced byte for byte.

**ST5f.2a selected for reproducible setup.** Provide an opt-in
preparation path for a fresh research plan from the reviewed Doctor
lineup, checking registration and preserving ordinary preparation.
Verify inspection and plan binding without launching more games.

**ST5f.2a complete.** [Opt-in preparation](../../../tools/commander-benchmark/README.md#prepare-the-reviewed-doctor-research-matchup)
verifies the pinned Doctor challenge decks, resources, properties
and development schedule. A fresh Maven build passed 30 selected
tests. Real inspection and configuration verification reproduced
the two study assignments with V13 and 900/960 s safeguards.
The Python suite passed 181 tests with two service checks skipped.
Review found no need to change the ordinary first-run workflow.
The setup check launched no additional games. The local commands
use one JVM home per prepared directory. Preserve the separate
home and host details of each series. Continue with ST4e, including
the scored worker timeout from ST5f.2.

### ST4e · Copied action reliability

**Selected under F4-E4-T5.** Keep continuous research timing and
all ST5f safety limits. No budget, ordinary gameplay or training
changes. Work in order, with a separate review per increment.

1. ST4e.1. A timed-out worker can return an empty list to the
   simulated chooser. The V13 turn 21 sample recorded two passes
   and a submission across three choices. The first choice had
   a worker timeout. Its intended play is unknowable. Stop a new
   research sample on this signal before interpreting a return
   as a pass or submitting an action. Keep the duration, exclude
   the score and verify both ordinary passes and interrupted
   choices. Preserve V13 historical evidence and check new data
   under a separate version.
2. ST4e.2. Distinguish heuristic revalidation and target rejection
   from copied lookup and payment or play failures. Exercise
   controlled failures at the actual application boundary. Keep
   causes local to each attempt and live execution separate.
3. ST4e.3. Verify both changes with the other two original ST68
   development assignments 0/0 and 2/2. Run serially in isolated
   homes on the same build with the 90/900/960 s research settings,
   1 GiB heap and no retries. Stop on invalid evidence or uncertain
   exit. Report worker waits and application failures even if a
   game finishes. Keep these measurements separate from V13.

**ST4e.1 complete for reported worker wait timeouts.** V14 rejects
the affected attempt before recording a pass, submitting a play or
using a score. The guard applies even without a writable trace.
A genuine empty response still passes. A thrown exception retains
precedence. The original invalid-candidate and fallback rules
apply. V13 remains readable and its two-game report reproduced
byte for byte. V14 rejects a score, further choices or a counted
pass after the timeout. All 97 focused Java and 11 focused
reader tests passed.

**Review.** The signal counts a TimeoutException at the waiting
controller. A cooperative evaluation expiry can return a partial
list before that wait expires. Track this separately under ST4e.4
and verify it independently of worker waits and outer priority
expiry. No claim about how the earlier game would have played.
Continue ST4e.2 before the fresh study.

**ST4e.2 complete.** Each unscored V14 research attempt retains a
reason. The copied application reports the original rejection point
without repeating the operation. A failed lookup includes incompatible
copied casting choices. A payment rejection is separate from an
invalid target count, a previous rejection, splice or mode failure.
The report indexes the failure by search, round and candidate and
shows the eventual live disposition separately. The existing boolean
entry points retain their behavior.

**Review.** A real unaffordable spell failed at payment. A deliberately
unmatched copy failed lookup and a revalidation veto prevented lookup.
A subsequent option could still score. The 98 focused Java tests and
12 reader tests passed. The V13 report reproduced byte for byte.
Exceptions remain errors, without guessing the rejected operation.
No backfill of historical causes. Continue ST4e.3 and keep ST4e.4
ahead of interpreting larger timing samples.

**ST4e.2a selected during the ST4e.3 review.** Reproduced a reader
gap by marking the baseline lookup unsuccessful while retaining a
rollout-backed heuristic recommendation. The reader accepted this
as an unscored selection. On V14 require agreement with the picker's
baseline failure branch. Preserve an immediate winning line, which
can return before that branch. Confirm fallback reporting separately
from live play. Leave the independent ST4d loyalty policy untouched.

**ST4e.2a complete.** The regression failed before the check. All
13 focused reader tests now pass, including a failed baseline with
a successful live fallback and a separate immediate win. The verified
0/0 report reproduced byte for byte. No new game or timing policy
was needed for this reader repair. Continue ST4e.3.

**ST4e.3 complete for the two additional development games.**
[Verified V14 report](../assessments/F4-E4-T5/research-copied-actions.json).
Both Doctor/Yasmin assignments finished normally with separate
homes and the same inspected build. No retries. Unchanged ST5f
research settings. The new pair and the earlier V13 pair cover
four different seats and seeds. They are not matched repeats.

| Assignment | Game / process seconds | Paired searches | Median first pair / search seconds | Attempts scored | Copied choices |
| --- | ---: | ---: | ---: | ---: | ---: |
| 0/0 | 154.52 / 167.50 | 17 of 18 | 0.74 / 3.82 | 185 of 187 | 365 |
| 2/2 | 359.48 / 380.72 | 32 of 32 | 1.18 / 5.10 | 367 of 367 | 918 |

Of 49 scored comparisons, 32 included a subsequently pruned
competitor. There were 21 heuristic retentions, 15 overrides,
two target overrides and 11 holds. The remaining search fell back.
All 39 live submissions succeeded. Neither game recorded a budget
skip, pause skip, reported copied worker wait timeout or truncated
search. The timeout guard was exercised by fixtures. These games
do not estimate how often it will fire.

**Timing review.** Of 49 first pairs, three crossed the extended
reference, compared with 30 of 50 entire searches. Use 1,500 ms
base and 3,000 ms extension with the end-step multiplier. Fourteen
of 19 active seat-turns exceeded four seconds of cumulative search.
Twenty-three focal priority entries exceeded five seconds. These
thresholds were inactive. In 2/2 on turn 27, search 13 took 2.41 s
through the first pair and 54.19 s for all 54 attempts across nine
candidates. The AI retained its original choice. On turn 33, six
searches used 104.24 s altogether, spanning multiple priority entries.
One game exceeded both earlier game and process limits. Neither a
faster first pair nor a longer search establishes a better play.

**Failure review.** Both failures were copied ability lookups in
0/0. On turn 25, search 16 lost candidate 2. The other lines still
supported an override. On turn 28, search 18 lost candidate 0, the
heuristic choice. That forced fallback after only 0.54 s. Both
resulting live submissions succeeded. A higher time allowance
cannot restore a missing copied ability. The records do not
identify the card or separate a missing description match from
an incompatible cast choice. No evidence for changing card rules.

**Verification.** Cross-checked both progress digests, raw search,
attempt, priority and copied-choice distributions, failures and
terminal counts. The original V13 report still reproduces byte
for byte. The benchmark suite ran 186 tests with two service
checks skipped and no failures. No production limits changed.

**Next under F4-E4-T5, before ST5f.3.**

1. ST4e.4. Check cooperative expiry on a returned evaluation and
   expiry caught inside a copied priority session. Preserve the
   distinction between partial worker results, worker wait timeouts,
   genuine passes and an outer priority interruption. Require a
   controlled reproduction and verify that late cancellation cannot
   contaminate a later choice. Preserve V13 and V14 evidence.
2. ST4e.5. Isolate the lookup failure demonstrated in ST4e.3.
   Distinguish no description match, flashback cost mismatch and
   incompatible copied modes without retrying the action or exposing
   hidden cards. Reproduce a failure and verify the corresponding
   legal play and copy before proposing any engine correction.
3. Continue collecting timing with these checks. Keep ST4d separate.
   Retain ST5f.3 for matched strategy comparisons and ST5e.4c.6
   for a future bounded comparison. Avoid selecting a budget from
   these four development assignments.

**ST4e.4 selected.** Reuse the evaluation lifecycle fixtures to
distinguish returned partial approvals, cancelled waits and priority
expiry. Count returned worker expiry only after successful Future.get.
In research reject the affected attempt before treating a return as
a pass or submission. Verify an unaffected later choice and retain
ordinary behavior. Version the research progress as V15 and compare
historical V13 and V14 reports byte for byte. Follow with ST4e.5
before a new live timing check. No change to any clock.

**ST4e.4 complete.** V15 separates returned evaluation expiry,
expired waits and copied priority expiry for explicit follow-up
choices. Future completion carries partial-list status. Only the
receiving controller counts it after successful retrieval. Research
excludes an affected attempt even when progress is off. The native
partial-list fallback is unchanged for ordinary callers. Exceptions
propagating out of a chooser still take precedence.

**Review.** Native evaluation tests retained a real first approval
before the next ability expired. Expiry after cancellation counted
only as a wait timeout. A caught priority expiry was independent.
The guard rejected partial plays and expired passes and accepted
the following choice. All 106 focused Java tests and 22 Python
tests passed. Both historical reports reproduced byte for byte.
The same wait boundary can return an empty list after execution
failure or caller interruption. Assign ST4e.6 after the demonstrated
lookup gap and before new games. Require controlled exceptions,
separate counts, no false passes and unchanged native cancellation.

**ST4e.5 selected.** Refine copied rejection reasons on V15 before
its first live series. Exercise actual copied spell application
with valid and unavailable casting choices. Retain original lookup
order, payment checks and visibility. Do not infer which case caused
a V14 failure.

**ST4e.5 complete for lookup diagnosis.** V15 separates no matching
ability, unavailable copied modes and flashback cost mismatch. When
several flashback abilities match, the result reflects the furthest
check reached before rejection. A compatible match still succeeds.
No card names or descriptions enter research progress.

**Review.** Removing the draw mode only in the copy rejected Abzan
Charm without moving it. An intact copy resolved the selected mode.
Expiring Snapcaster Mage's grant only in a copy left the printed
Think Twice flashback. It could not substitute for the original
two-mana cost. The intact copy accepted the cheaper cost. All 119
focused Java and 15 reader tests passed. Both historical reports
reproduced exactly. These are controlled reproductions of rejection
paths. A V14 record cannot identify a specific engine or card bug.
Retain ST4e.5a for a targeted reproduction if new evidence narrows
the cause. No relaxation of casting rules.

**ST4e.6 selected.** Test real Future execution failure and an
interrupted waiting controller. Keep cancellation, join behavior
and ordinary fallbacks unchanged. Exclude failed choices in V15
research, including without a trace. Verify the reason and counts
before a live V15 development check.

**ST4e.6 complete.** Research captures the counters before and after
each choice on its copied controller. Execution failures and interrupted
waits have separate counts and failure reasons. Throwing out of the
chooser still takes precedence. Earlier progress remains readable.
The native worker test forced an execution error, interrupted a real
wait, verified cancellation and then completed a clean choice. The
guard rejected both failures with and without a writable trace.
All 121 focused Java and 16 reader tests passed. V13 and V14 both
reproduced byte for byte.

**Review and ST4e.7 selection.** The counters cover only explicit
copied follow-ups. They cannot tell us whether every nested callback
completed. No other change to the native cancellation path. Check
one fresh research assignment, the next development block 4 at
rotation 0. Same ST5f research safeguards, fresh home, inspected
build, no retries. Validate the parent receipt, per-choice counts,
failure index and timing. Stop on invalid evidence or uncertain exit.
Retain ST4e.5a for any demonstrated copied lookup gap. Revisit
ST5f.3 design after this check.

**ST4e.7 complete.** The [V15 check](../assessments/F4-E4-T5/research-choice-signals.json)
finished normally on development assignment 4/0, seat 1 with
Doctor/Yasmin, without retries. All 54 turns and the terminal
counts reconciled. Game time was 74.05 s and process time 88.60 s.
The 14 searches all had scored comparisons, ten with a pruned
competitor. Eight kept the heuristic choice, four overrode it,
one changed targets and one held. All 13 submissions succeeded.
The median first pair took 0.46 s and median full search 1.85 s.
No first pairs and three full searches exceeded the extended
reference. Two of ten active seat-turns exceeded four seconds.
One focal priority exceeded five seconds. No budget or pause skips.

**Review.** Reconciled 2,365 priority timings, 132 scored attempts,
232 copied choices and all signal counts against the original rows.
No failures, expired waits, cooperative expiry, worker errors,
interruptions or truncated searches occurred. Thus controlled tests
remain the evidence for rejection behavior. Both earlier versions
still reproduce. The Python suite ran 189 tests with two service
checks skipped and no failures. Keep all three versions separate.
ST4e.5a awaits new evidence. No basis for a new production budget.

### ST5f.3 · Matched strategy comparisons

**ST5f.3a selected for offline design under F4-E4-T5.** Verify
whether the same known four-deck pod can rotate which deck uses
Monte Carlo while retaining the existing V1 scheduler. Construct
and check the join across focal decks using the archived development
schedule. Preserve every absolute seat, seed, arm order and three
heuristic opponents within each comparison. Count independent
blocks, unmatched cells and repeated controls separately. Define
what existing diagnostics can establish before selecting any live
comparison. No new campaigns or policy changes.

**ST5f.3a complete for the schedule.** The
[offline preview](../../../tools/commander-benchmark/README.md#preview-matched-strategy-assignments)
verified the [29-block development schedule](../assessments/F4-E4-T5/strategy-schedule-preview.json).
All 116 seed and absolute seating combinations matched for each of
Doctor/Yasmin, Atarka, Emmara and Y'shtola. No missing cells. Use
the row where the new focal deck occupies seat one as rotation zero,
including its arm order. The same pod has a different rotation number
in every non-Doctor plan. Joining on a local slot ID would compare
different seats. Preserve plan digest plus slot for evidence identity.

**Review.** The four full schedules describe 464 H/M pairs and 928
potential launches, including 348 repeated all-heuristic control
assignments. No games were launched by this preview. Retain separate
receipts for any controls actually run. The independent unit remains
the seed block. Tests checked every opponent order and both initial
arm orders, conflicting seeds even with the same Java effective seed,
changed arm order, changed runtime and refusals outside development.
The benchmark suite ran 191 tests with two service skips and no
failures. This verifies scheduling, not game outcomes.

**Reprioritized ST5f.3b for offline comparison design.** Review
the control time allowance and evidence available for each arm
before any rollout of these schedules. Define what is identifiable
with the present research setup. Assign any changes to the clock
or evidence contract separately before live work.

**ST5f.3b complete for offline design.** V1 schedules pair H/M by
deck, seed and absolute seating. For a given focal deck, all three
opponents stay heuristic in both arms. Repeat the comparison with a
different focal deck before contrasting within-deck effects. Comparing
the Doctor's raw win rate with Atarka's changes deck, seat and policy
assignment together. One deck per strategy cannot identify a general
archetype effect.

**Clock audit.** The parent passes only the Monte Carlo seat, zero
for an all-heuristic control. The child sets the override accordingly.
Research enables extended sessions for every controller but
`AiController.priorityTimeoutSeconds()` returns 90 only for an
explicitly enabled Monte Carlo seat. The control has five seconds at
every seat. Nested evaluations inherit the tighter armed or session
deadline. Recorded ceiling, elapsed duration and reported expiry
are different facts.

| Progress | Assignment | Doctor priorities past 5 s / observed | Longest opponent priority |
| --- | --- | ---: | ---: |
| V13 | 1/1 | 3 / 366 | 0.56 s |
| V13 | 3/3 | 4 / 425 | 0.36 s |
| V14 | 0/0 | 7 / 411 | 2.26 s |
| V14 | 2/2 | 16 / 461 | 2.13 s |
| V15 | 4/0 | 1 / 445 | 0.59 s |

All five observations are candidate games. Opponents cannot serve
as the control for the Doctor. No control response or lost action
can be inferred by cutting a recorded duration at five seconds.

**Comparison contract.**

* Register a single build, inspected printings, host limits, policies
  and ceilings before either arm. Use distinct homes. Keep the same
  opponents, launch order within each pair and game/process limits.
  Report actual starts and any mismatch. No outcome-based replacement.
* Keep assigned, missing, timed out, failed, abandoned and verified
  counts for each arm and for pairs. Preserve incomplete timing
  separately. Count wins by focal seat, retaining draws and missing
  outcomes. Compare within each seed block before aggregating.
* Use original priority timings for each seat in both arms. Only M
  has search comparisons, candidate counts, copied failures and
  override dispositions. A bypass or empty list does not enumerate
  legal actions. A submitted play does not establish resolution.
  After paths diverge, matching turn and call numbers cannot establish
  decision consistency. ST5e.5d.4 retains position-level replication.

**Review and next work.** The existing research reader accepts
candidate slots only. ST5f.3c owns a paired reader with identical
runtime checks, separate arm-specific ceilings and validation of
missing evidence. ST5f.3d owns a small matched development check
after the clock decision and reader verification. Preserve the
current research profile. An equal-time comparison needs a separate
opt-in contract identifying the focal seat independently of policy,
verified at registration and in progress. With the present clocks,
label the contrast as the combined effect of policy and time.
Changing the control allocation requires the owner's direction.
ST5f.3e owns attribution of candidate omissions on fixed positions
where legal alternatives are independently available. Retain
ST4e.5a if a lookup failure recurs. No broad campaign selected.

**ST5f.3c.1 selected independently of future clock settings.**
Extend offline review of the existing research profile to its
control receipts. Verify the same input family, host limits,
progress version and assignments across roots. Pair by requested
block and rotation within that family. Expose actual focal timing
in both arms, the existing ceiling difference, outcomes and start
agreement without pooling control and candidate searches. Retain
missing receipts and interrupted prefixes. Validate on the supervisor
fixture and the existing V15 candidate with missing control. No new
launch, configuration or control-clock choice.

**ST5f.3c.1 complete for existing research receipts.** The
[paired reader](../../../tools/commander-benchmark/README.md#review-paired-research-receipts)
checks each requested control and candidate independently. It
reports the actual focal seat's priority durations even when all
controllers use heuristics. Search evidence stays with the candidate.
Controls with missing receipts stay unknown. The comparison label
records the policy and clock difference.

**Review.** The supervisor fixture exercised a partial pair, then
a verified pair with the winner in seat two and a second missing
pair in that same block. V15 assignment 4/0 retained all 445 focal
and 1,920 opponent priorities, one missing control and zero verified
pairs. All three candidate reports reproduced byte for byte. The
suite ran 192 tests with two service checks skipped and no failures.
No additional game launched. ST5f.3c.2 awaits the clock decision.
For equal ceilings, require a separate registration and progress
contract before ST5f.3d. For the existing clock, keep the combined
policy and time interpretation and verify the pilot plan before
launch. ST5f.3e retains the separate candidate-coverage question.

**ST5f.3e.1 selected while ST5f.3c.2 is pending.** Audit candidate
omissions on fixed MAIN positions independently of the research
clock. Use native spell enumeration and separate copies to prove
which alternatives actually cast from the same state. Trace admission
through approved-play deduplication, discovery and the configured
width. Start with printed and granted Think Twice flashback on the
same card. Check both orders and an equivalent repeat. Preserve
production budgets, existing scoring and the ability of the engine
to reject an invalid action. Confirm any omission before treating
it as a bug. A picker fixture alone cannot establish the frequency
of a failure in a live pod.

**ST5f.3e.1 finding and reprioritization.** The native spell list
and alternative-cost expansion both retained two legal flashbacks
with identical descriptions. In separate game copies they spent
three and two mana respectively. The approved list collapsed to
one even before applying a width cap. The same text-only identity
also gates extras. Assign ST5f.3e.1a immediately to preserve distinct
flashback payments at both boundaries while merging repeated copies
of the same payment. Keep targeting and search widths unchanged.
ST5f.3e.2 will check genuine width omissions separately.

**ST5f.3e.1 and .1a complete on flashback.** Approved and discovery
keys now include the same flashback cost representation used by
GameSimulator. Both native regressions failed on the prior picker
with only one candidate. The corrected picker kept both payments
in either input order, merged the repeated payment and scored both
options using one discovery slot. The 127-test Java gate passed,
including existing scenario, payment, timing and controller tests.

**Review.** This corrects an omission after candidate collection.
It cannot prove that a particular historical controller offered both
costs. Keep ST4e.5a distinct for copied lookup failures. No change
to grants, mana rules or deadlines. Record PR-026 for upstream review.
ST5f.3e.2 is next because diversification applies a width limit
before the picker removes repeats. Verify equivalent activations,
different targets and distinct spells under two widths. Guard the
heuristic choice and check that widening still admits a new option.

**ST5f.3e.2 finding.** The native two-slot shortlist used both
places for identical Prodigal Sorcerer activations. The picker then
merges those plays. Lightning Bolt was omitted with a slot effectively
unused. All four inputs, including Shock, resolved for the expected
damage in separate copies. Correct the duplicate ordering before
additional coverage probes. Keep the original cap, target distinction,
first option and priority among play kinds.

**ST5f.3e.2 complete.** The width regression failed before the
change. On an overfull list, equivalent approved plays now merge
before the width limit. Two slots retained the first activation
and Lightning Bolt. Three slots also admitted Shock. A distinct
target kept the second activation. All 148 focused Java tests
passed. No change to the maximum number of candidates or scoring.

**Review and priority.** PR-027 records this omission. Diversification
only sees the supplied approvals. The worker can stop scanning
earlier and guards can reject plays later. ST5f.3e.4 owns a controlled
check of worker collection and guard ordering before extending the
approach. Do not increase the worker allowance or assume full coverage.
ST5f.3e.3 selected first for a V15 integration check of the changed
picker. Use the next ST68 development block, 5/1 candidate, with a
fresh JVM home and inspected inputs. Retain 1 GiB, the ST5f research
clocks and no retries. Verify the receipt, activation counts, timing
and any failures. Keep the changed build separate. No control launch.

**ST5f.3e.3 complete.** The [V15 report](../assessments/F4-E4-T5/research-shortlist.json)
covers one development assignment, 5/1 candidate on d2b1df04cda.
The runtime picker matched the tested classes. The receipt and
terminal counters agreed. Seat 2 started, seat 4 won. The match
took 162.96 s, launch through reap 174.95 s. All 247 attempts scored,
with 510 explicit copied choices and no reported worker failures.
All 28 calls had paired evidence, including 25 with pruning.
The picker kept 13 choices, changed eight actions and two targets,
and held five times. All 23 submitted plays succeeded.

**Review.** With local deadlines disabled, the first two scores
arrived within 2.69 s on every call. Full searches took 2.44 s
at the median and up to 16.61 s. Eleven calls crossed the 3 s
extension reference (6 s at END_STEP). Eight of 11 active seat-turns
exceeded 4 s. Seven of 499 focal priority windows ran past 5 s
under the 90 s ceiling. No budget skips, pauses or picker fallbacks.
These are elapsed times, not a replay of bounded choices. Three
MAIN_SINGLE bypasses leave the candidate supply question open.
V15 cannot identify the cards behind them or confirm that either
picker fix fired. Keep this build and assignment separate.

**ST5f.3e.4 selected.** Hold the board and width fixed. Move one
legal aim across the worker approval cutoff and verify the copied
effect. Check whether merging equivalent plays can now suppress
alternate targets at MAIN_SINGLE. Separately trace a guarded
legend through the width limit. Fix any regression in the new
shortlist before considering broader changes to worker or guard
policy. ST5f.3c.2 still owns the control clock.

**ST5f.3e.4 complete.** The controlled MAIN check used five
Prodigal Sorcerers, a width of two and four worker approvals.
The preference stub aimed four at the opponent and one at Llanowar
Elves. When the creature aim came fifth, the actual worker stopped
after four approvals without evaluating it. Moving it to third
retained both aims. The fifth activation killed the Elves in a
separate copy. This is a collection limit, not a heuristic refusal.
The picker can also recover the missing aim as a target variant.

In a separate supplied list, a second Isamaru, Hound of Konda and
Savannah Lions filled two places before Elite Vanguard. The guard
correctly removed the duplicate legend. The controller returned
Lions without a comparison. Vanguard resolved in a separate copy.
This isolates guard ordering, without claiming a real heuristic
would normally approve the duplicate legend.

**Review and reprioritization.** At the same width and one variant,
two equivalent approvals reached both the opponent and creature in
two rollouts. Three equivalent approvals merged to one and skipped
comparison. A single original approval also skipped both targets.
Select ST5f.3e.4a immediately to correct MAIN_SINGLE for a real
alternative while retaining the shortcut for an unambiguous play.
Keep worker limits, combo protections, revalidation and clocks.
ST5f.3e.5 owns the guard ordering review. ST5f.3e.6 owns measuring
raw worker limits separately, before any increase in evaluation work.

**ST5f.3e.4a complete.** The original controller on MAIN2 with
opposing Llanowar Elves compared two aims for two Prodigal Sorcerers
but skipped the search for either one or nine. Both regressions
failed before the correction. MAIN_SINGLE now checks the configured
target variant allowance and the picker's own legal alternatives.
All three counts produced two evaluated candidates. A Royal Assassin
with only one tapped opposing creature still chose that target
without a search. All 152 tests in the focused Java gate passed.

**Review.** PR-028 tracks the earlier shortcut independent of PR-027.
The new check can enumerate targets before the picker measures its
own work. The picker must check again after revalidation may have
changed the aim. Keep that cost in the enclosing priority timing.
ST5f.3e.4b owns measuring it if priority time grows on target-heavy
positions. No reuse of stale targets or changes to timer settings.
The 5/1 timing report predates this correction.

**ST5f.3e.5 selected.** Recheck Isamaru and the two alternatives
through the native worker with and without the existing legend.
Distinguish an actual lost comparison from supplying an approval
that the worker already refuses. Keep guard and scoring policy fixed.

**ST5f.3e.5 complete for the duplicate legend.** With one Plains,
the three white creatures in hand and Isamaru already in play,
all three passed engine cast checks. The native worker approved
Savannah Lions and Elite Vanguard only, with no discovery extras.
Both survived the two-slot limit and guard. Removing Isamaru from
the battlefield restored all three approvals and the first two
survived. PermanentAi.checkApiLogic screens the duplicate before
diversification.

**Review.** The earlier supplied approval demonstrated where guard
ordering could matter. It did not reproduce a lost slot on this
native path. Keep guard ordering unchanged. Reopen ST5f.3e.5 only
with a real worker approval lost at the guard and a playable
replacement beyond the width limit.

**ST5f.3e.6 selected.** With native preferences, compare the same
worker inputs at four and more approvals in an isolated fixture,
holding shortlist width at two. Check for a distinct effect beyond
the cutoff and resolve it separately. Include a position with the
alternative reached early. Keep current live limits, including the
two-to-one discovery ratio. Decide whether further investigation
of the supply limit is justified independently of target variants.

**ST5f.3e.6 complete for a two-slot fixture.** On MAIN2 with four
ready Prodigal Sorcerers, opposing Llanowar Elves and a tapped
Serra Angel, a fifth Royal Assassin was absent at four raw
approvals. The two-slot shortlist contained one distinct play.
Allowing the worker to reach a fifth approval in the fixture, or
putting the Assassin first at four, yielded two guarded plays.
The Assassin destroyed the Angel in the copy. A different aim
for a single one-damage activation cannot reproduce that effect.

**Review.** Sixteen worker calls covered four fifth sources in two
positions at two limits. Fireslinger and Prodigal Pyromancer also
entered as distinct approvals when reached. Fireslinger cost one
life. Thermo-Alchemist entered discovery instead. Do not classify
unseen plays as refusals or treat every distinct source as a gain.
No worker change. The ratio matches discovery but the width was
smaller than the default. Select ST5f.3e.6a to verify the boundary
at the actual profile width with the Assassin and a separate
discovery case. Contrast the first and last positions, one
additional approval in the fixture and copied results. Preserve the
live profile. Extending work on every priority needs separate
budget evidence and direction.

**ST5f.3e.6a complete at profile width.** Config.fromProfile gave
five shortlist places and three discovery places. Eight isolated
MAIN2 worker calls used ten ready Prodigal Sorcerers and one other
activation against Llanowar Elves and a tapped Serra Angel. All
inputs passed canPlay. Both orders and both limits used the native
worker, diversification, guard and copied resolution.

| Other source | Last, ten approvals | Last, eleven allowed in fixture | First, either limit | Copied effect when reached |
| --- | --- | --- | --- | --- |
| Royal Assassin | Unseen | Approved | Approved | Serra Angel went to the graveyard |
| Thermo-Alchemist | Unseen | Discovery extra | Discovery extra | Opponent went from 20 to 19 |

The ten equivalent approvals merged into one play. Neither the
target fix nor a longer rollout can recover an unexamined source.
The copies left both opposing creatures on the original battlefield.
This fixture tests the cutoff under repeated activations. It cannot
estimate its frequency in a pod or the value of those alternatives.

**Review and next priority.** Close the ST5f.3e fixed-position
review. Keep ST5f.3c.2 first for owner selection of the control
clock, then ST5f.3d for matched development checks on one build.
Do not pair the pre-correction 5/1 game with a new control.
ST5f.3e.6b proposed for the next measurement design. Count capped
MAIN workers with remaining inputs, distinct approvals below width
and discovery capacity separately. Use aggregate counts only.
Unexamined inputs do not prove a missed legal action. If frequent,
compare a bounded additional scan on identical positions and measure
priority cost before proposing a limit change. Existing V15 does
not supply these counts. No schema or budget change selected.

**ST5f.3c.2 selected.** The owner chose a 90 s priority ceiling for
the focal player in both research arms. Keep all three opponents at
5 s, copied AI at 2 s and the game/process watchdogs at 900/960 s.
This controls the maximum time available. Elapsed time can differ.
Preserve production settings, V13–V15 and existing asymmetric reports.

1. Add an opt-in matched development profile. Pass the schedule's
   focal seat independently of Monte Carlo enablement. Verify actual
   per-seat ceilings at registration before release, including a
   control with no Monte Carlo seat. Verify the focal seat and every
   observed priority ceiling again in versioned progress.
2. Check registration rejection, terminal and interrupted evidence,
   zero observations, wrong seat, mixed profiles and historical
   compatibility. Distinguish the comparison in paired reports.
3. ST5f.3d follows successful review. Run one matched Doctor pair
   on the same revised build with fresh homes, fixed seating, original
   arm order and no retries. Use the next development block 6/2.
   Retain failed receipts. Check actual starts, ceilings, timing,
   comparisons, copied failures and outcomes. No strength estimate.

**ST5f.3c.2 complete.** The [matched opt-in profile](../../../tools/commander-benchmark/README.md#matched-focal-priority-clocks)
registers the scheduled focal seat even with all search switches off.
The V4 child reports actual ceilings before release. V16 progress
validates focal identity and measured ceilings. Paired reports use V2
for matched comparisons and preserve V1 for earlier clocks. The Java
gate passed 153 cases. The benchmark suite ran 194 tests with two
service skips and no failures.

**Review.** The first draft could reuse a JVM home across arms in
one root. ST5f.3c.2a closed that gap before launch by deriving the
home from the fresh slot directory. The supervisor tests verify
distinct paths, refuse a five-second focal control before release,
check wrong seats and ceilings, and preserve a truncated prefix.
ST5f.3d selected after the inspection and schedule matched the
Doctor inputs. Seed 4460490879017 puts the Doctor in seat three
with the candidate first. A shared maximum cannot guarantee equal
elapsed time or matching positions after an action changes.

**ST5f.3d verified for one development pair.** The [V16 report](../assessments/F4-E4-T5/research-matched.json)
uses 67d276b8c82, slot 6/2, one inspected build, 1 GiB heap
and distinct JVM homes. Both games started in seat three. The
same seed and order placed Atarka, Y'shtola, Doctor/Yasmin and
Emmara in seats one through four. Each registered seat and all
observed ceilings matched the schedule. No slot was repeated.

| Arm in launch order | Winner | Game / process seconds | Focal priorities | Longest focal priority | Searches |
| --- | --- | --- | ---: | ---: | ---: |
| Monte Carlo | Y'shtola | 54.32 / 68.77 | 427 | 6.014 s | 12 |
| Heuristic | Atarka | 23.14 / 34.80 | 300 | 0.291 s | 0 |

All 12 searches scored comparisons, 11 with pruning. The picker
kept nine actions, changed one action and changed two targets.
All 12 submissions succeeded. There were 86 scored attempts,
157 copied choices, zero recorded copied failures and no budget
or pause skips. The median first pair took 527 ms and the slowest
2.64 s. Three full searches crossed the extension reference.
The focal player lost both games. The control used the ceiling
without enabling search. The archived 5/1 V15 report still
reproduced byte for byte.

**Review.** This establishes clock and assignment behavior on one
seed. The games followed different paths. Do not use matching call
indices as evidence of repeatability or estimate a win advantage.
ST5f.3e.6b now selected for measurement design only. Audit available
signals and define the population, counter boundaries, validation
and conditions for a future instrumented comparison. Do not change
the V16 wire format, cap, policy or timer.

### ST5f.3e.6b · Measure early stops in candidate collection

**Design complete.** F4-E4-T5 needs the fraction of original MAIN
collections that stop at the approval cap while more expanded entries
remain. The question precedes the choice of a wider scan. An observed
comparison and an early stop can occur in the same decision.

**What existing evidence can establish.** On 6/2 the candidate had
427 focal priority sessions, 12 search calls and two MAIN_SINGLE
bypasses. The [availability recorder](../../../forge-ai/src/main/java/forge/ai/BenchmarkSearchAvailability.java)
summarizes controller exits. V16 reports constructed search width and
results. Neither tells us how many expanded entries remained at the
worker break. The two bypasses supply neither a numerator nor a
denominator. Historical counts stay unknown.

**Population and ownership.** Count once at the original controller's
MAIN call to chooseSpellAbilitiesToPlayFromList when discovery is
enabled and extraCandidates is positive. Partition by game and seat.
Include empty and interrupted calls, including those never reaching
the picker. Exclude copied games, lands, combat, reactive windows,
revalidation and plain heuristic selection. A control with no
eligible calls has an undefined frequency. Record no cards, targets,
scores, seeds or ordered candidate lists in these counters.

**Counting method for a future opt-in implementation.**

1. The controller owns the entry count. Use the existing expansion
   once. ComputerUtilAbility.getOriginalAndAltCostAbilities already
   materializes a list and can ask about optional costs. Repeating
   it can change the decision. The worker records its size and the
   number of entries visited, including skipped counterspells.
2. At the existing break, distinguish reaching maxResults on the last
   entry from reaching it with unvisited entries. Return primitive
   facts with EvaluationResult through the existing Future. Only the
   original controller aggregates a successfully received result.
   A late worker must never publish to a closed interval.
3. Give each entry one terminal category. Use empty input, exhausted
   below cap, exact cap on final entry, cap with remaining entries,
   cooperative expiry, timed wait, interruption or error. Keep a
   missing terminal unknown in an incomplete prefix. Never classify
   partial approvals as an ordinary stop. Preserve abandonment.
4. For a cap with remaining entries, count distinct raw approvals
   using the picker's equivalence rules before fuel promotion.
   Count whether they fall below maxCandidates. Independently count
   whether raw extras are fewer than extraCandidates. Record the
   intersection so the two indicators cannot be added twice.
   These are entry counts before guards and target variants.
   A later experiment must verify actual playable additions.
5. Report stops with remaining entries over completed nonempty scans,
   alongside all entries, empty, censored and unknown counts. Also
   show each indicator and their intersection over early stops.
   Show counts per game and by seat before any pooled result. A
   truncated final interval cannot establish whole-game coverage.

**Review and handoff.** ST5f.3e.6c proposed for an opt-in producer
and strict consumer under a new diagnostic version. Verify that
categories sum to entries on complete intervals, the overlap is
bounded by both counts, and their union never exceeds early stops.
Test the real worker at the exact end and one entry beyond it,
a discovery extra, a full distinct list, expiry after approval and
late completion. Check no duplicate expansion, changes to decisions
or random consumption on fixed positions. Verify earlier readers,
missing data, overhead and normal versus partial intervals. Keep
V16 unchanged. A later scan experiment requires measured frequency,
a bounded cost proposal and a separate decision on the worker limit.
No new collection or policy change is implied by this design.

**ST5f.3e.6c selected for opt-in measurement.** Apply the design
above in three reviewable increments under F4-E4-T5. Keep V16,
the worker approval limit and all policies unchanged.

1. ST5f.3e.6c.1 adds original-controller counters. Test the real
   expansion, worker break, discovery, copied exclusion, expiry
   and late completion. No runtime activation in this increment.
2. ST5f.3e.6c.2 adds V17 on an explicit matched research option.
   Require all four seats, strict interval checks and per-seat
   reports. Reject missing or contradictory evidence and verify
   V16 compatibility using the existing pair.
3. ST5f.3e.6c.3 compares fixed inputs with observation off and on,
   including random state and collection cost. After fidelity review,
   run the next development pair 7/3 in schedule order under the
   same watchdogs and matched clocks. Record both receipts without
   retries. Review the observed frequency before deciding what
   additional evidence is needed. No strength or speedup claim.

**ST5f.3e.6c.1 review finding.** The first random-state regression
compared a cold board against a warm one. A control with two
unobserved calls followed by two observed calls consumed 10, 4,
4 and 4 draws before the next-value probe. Combat danger and trade
checks accounted for the six additional draws. Prioritize a matched
warm comparison of draw count, next value, targets and approvals.
Keep the independent fixed-position check in .3.

**ST5f.3e.6c.1 verified.** All 156 focused Java cases passed.
The native worker distinguished the last entry, an unvisited
Assassin, a full distinct shortlist and a Thermo-Alchemist extra.
Warm controls agreed on approvals, targets, draw count and next
draw. A late worker did not update the next interval. Error,
interruption, cooperative expiry, copied exclusion and timed waits
were distinct. The scan uses the existing expanded list once and
returns its remaining length on the same Future as approvals.

**Review.** Key generation is diagnostic work before fuel promotion.
If it fails, retain the early stop and mark its capacity unknown.
ST5f.3e.6c.2 must exclude such observations from both capacity
fractions and check the remaining available count. No client yet
enables measurement. The existing controller and its worker keep
the same limits.

**ST5f.3e.6c.2 verified.** V17 adds per-seat original MAIN scan
intervals only under `--scans`. Both arms retain equal focal ceilings.
The reader rejects missing seats, invalid totals, impossible capacity
overlap, unvisited counts without an early stop and activity under H.
Incomplete tails preserve only completed intervals. Empty denominators
remain null. The V15 and V16 reports reproduced byte for byte.
The focused Java suite passed 156 cases. The Python suite passed 195
with two skips. All ten focused reader tests passed again after adding
a truncated V17 interval to the paired test.

**Review.** A completed scan says nothing about the playability of
unvisited entries. Early stops also require a second pass over the
approved shortlist for distinct capacity. Prioritize fixed-position
timing and fidelity in .3 before interpreting any live frequency.

**ST5f.3e.6c.2a selected during .3 review.** On the registered
discovery profile, an empty object can conceal missing original MAIN
observations even when the same interval proves a spell comparison.
Before interpreting the pair, reconcile nonempty scan entries against
MAIN returns and MAIN_SINGLE bypasses by seat and interval. Use the
controller route because LAND also uses picker mode MAIN. A disabled
discovery profile cannot report eligible entries. Preserve the raw
progress and both original launches.

**ST5f.3e.6c.2a verified.** The receipt reader checks the registered
profile even when no picker call survived. Tests reject a missing or
empty-only scan for MAIN_SINGLE, accept LAND without a spell scan, and
reject disabled discovery with recorded scans. All three real reports
(V15 through V17) reproduced exactly. The Python suite passed 196 tests
with two systemd user-manager checks skipped.

**Review.** This is a lower bound. A scan can precede a bypass, and
multiple scans within the same interval have no individual IDs.
Keep the aggregate scope and avoid assigning an early stop to a
specific picker call.

**ST5f.3e.6c.3 fixed-position check.** The [timing rows](../assessments/F4-E4-T5/scan-fidelity.json)
cover three, four and five offered entries on the warmed MAIN2 board
from BenchmarkCandidateScansTest. Use the first three or four Sorcerers,
then append the Assassin. Hold width at two and extra slots at one.
Use the same search observer on both sides and toggle only its scan
counter. Reset targets and the random stream for each invocation.
Each size used 24 warm-up pairs followed by 24 measured pairs in
alternating order.

| Expanded entries | Median off (ms) | Median on (ms) | Median paired change (ms) |
| --- | ---: | ---: | ---: |
| 3, exhausted | 4.126 | 4.554 | +0.774 |
| 4, exact cap | 3.874 | 3.933 | +0.120 |
| 5, early stop | 3.212 | 3.475 | +0.450 |

Ordered approvals, targets, extras, draw counts and next draws matched
in all 72 timed pairs. The worker counts matched the expected terminal
and remaining capacity in every observed call. At four entries the
median change ranged from −2.196 to +1.085 ms by order. Accept this
for opt-in evidence collection only. One JVM with a synthetic width
cannot establish general overhead or qualify any timing change.

**ST5f.3e.6c.3 verified on 7/3.** The [matched report](../assessments/F4-E4-T5/research-scans.json)
covers one Doctor/Yasmin development seed on c54c8b119d0. Re-read it
with the .2a checks. Both fresh homes used the same inspected printings,
seat 4 start and 90 s focal, 5 s opponent, 2 s copied AI and 900/960 s
game/process ceilings. Both attempts finished normally without retries.

| Arm in launch order | Turns | Match / process (s) | Focal calls | Longest (s) | Winner |
| --- | ---: | ---: | ---: | ---: | --- |
| Monte Carlo | 52 | 184.29 / 197.47 | 683 | 16.244 | Y'shtola |
| Heuristic | 48 | 80.37 / 95.34 | 627 | 0.403 | Doctor/Yasmin |

Every one of the 68 original seat 4 MAIN scans exhausted its list
below the raw approval cap. No empty, censored, exact or early stops.
The early-stop rate was 0/68. Capacity fractions are undefined.
All other seats and all four control seats had zero eligible scans.
The candidate had 37 spell searches, five MAIN_SINGLE bypasses,
three land searches, nine responses and one end-step search. Bypasses
and guards prevent a one-to-one mapping between scans and searches.

All 450 rollout attempts scored. All 50 searches compared options,
35 against a pruned alternative and 15 with a surviving comparison.
Of 23 overrides, 18 heuristic retentions and nine holds, 41 returned
abilities were played successfully and nine passed. No copied errors,
expiry, timeouts, budget skips or pauses. Four focal priority sessions
exceeded five seconds. Total search time was 132.07 s. At the
1,500/3,000/4,000 ms references with end-step multipliers, 32 full
searches exceeded the base, 13 the extension, and 10 of 22 active
turns the cumulative allowance. The slowest first pair took 2.618 s.
These are elapsed observations without local search limits.

**Review and priorities.** Keep the approval threshold unchanged.
ST5f.3e.6d defers widening until repeated early stops appear in
other planned V17 observations and fixed cases show playable additions
at a bounded cost. No new games solely to populate that counter.
Prioritize ST5f.3f, an offline review of the existing V16 and V17
matched candidates. For each separately, count paired rounds by
comparison and recommendation, full calls past the 3 s extension
reference (6 s for end step), and first-pair timing. Assess whether
the observed samples support the ST5e.5d.4 repeat design. Preserve
the distinct registrations. No simulated cutoff, strength estimate,
policy change or new launches.

### ST5f.3f · Depth behind matched recommendations

**Verified offline.** Evaluate the [6/2](../assessments/F4-E4-T5/research-matched.json)
and [7/3](../assessments/F4-E4-T5/research-scans.json) candidate receipts
separately. Both reports reproduced exactly. The [call rows](../assessments/F4-E4-T5/research-depth.csv)
use one-based picker calls and zero-based candidate indices. Paired
depth compares the selected option with the heuristic, or the best
sampled comparison depth when the heuristic survived. Full rounds
require every initial candidate to have a score. One round can
contain several rollout attempts.

| Assignment | Paired rounds | Kept heuristic | Override | Target override | Hold | Total |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 6/2 | 2 | 9 | 0 | 2 | 0 | 11 |
| 6/2 | 6 | 0 | 1 | 0 | 0 | 1 |
| 7/3 | 2 | 16 | 14 | 0 | 2 | 32 |
| 7/3 | 3 | 0 | 1 | 0 | 0 | 1 |
| 7/3 | 5 | 1 | 1 | 0 | 0 | 2 |
| 7/3 | 6 | 1 | 7 | 0 | 7 | 15 |

All depth-two to depth-five rows relied on a pruned comparison.
Only 1/12 and 13/50 calls respectively scored six rounds across
the whole list. Neither receipt reaches round seven. Neither supports
the independent repeat in ST5e.5d.4 or a pruning accuracy estimate.
The two-round evidence includes genuine overrides and holds.

Three 6/2 calls exceeded the extension reference, two retentions and
one override. For 7/3 the 13 comprised four retentions, eight overrides
and one hold. The first two options scored within the reference in
every call. In one 6/2 and seven 7/3 calls the eventual choice was
later in the list. On 6/2 turn 29 the first two scored by 2.641 s but
the third took the first full round to 3.516 s. All first full rounds
in 7/3 finished by 2.707 s. These observations cannot predict the
choice under a cutoff.

**Review.** Prioritize ST5f.3f.1 to reproduce these three distinct
time points from a verified candidate receipt. Retain failed,
partial and truncated search evidence explicitly. Refuse missing
or partial games. Check late selections, land route, end-step
multipliers and a pruned field with a surviving pair. Keep historical
JSON reports unchanged. This is an offline tool only.

**ST5f.3f.1 verified.** The [offline CSV export](../../../tools/commander-benchmark/README.md#review-how-far-a-matched-search-got)
reproduced all 15 prior fields across 62 rows. Added observed
unscored counts and truncation flags, zero and false throughout.
The suite passed 200 Python cases with two systemd checks skipped.
Tests exercise a later land candidate, surviving pair after pruning,
failed alternative, truncated depth, missing receipt and completed
game with no calls. V15 and V16 JSON remain byte-identical.

**Review.** Scoring time alone cannot recover preferences before
pruning. Select ST5e.5d.4a for a source-only feasibility review
of the proposed independent repeat. Identify the smallest native
selector boundary, its randomness and what the current records
can establish. No simulations, new scoring, timing or policy changes.

### ST5e.5d.4a · Native selector feasibility

**Source review complete.** In [FlatMonteCarloPicker](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloPicker.java)
each decision takes a base draw. Round r uses baseSeed plus r times
SEED_STEP for each candidate. A rollout temporarily replaces MyRandom,
shuffles hidden information with a salted stream and restores the
previous generator in finally. Target setup and revalidation occur
outside that replacement. Replaying the search in a live decision
could change later draws, targets and the remaining clock.

1. The smallest deterministic numeric boundary starts after early
   exits and ends at the paired majority veto. Preserve evaluated
   order, valid and pruned flags, per-option sums, counts and paired
   scores, actual bonus and majority percentage. Slice scores and
   recompute sums and counts inside each disjoint block. Keep ties,
   the single-sample rule and the never-worse exception.
2. The full native answer also depends on immediate wins, fallbacks,
   pass at index zero, target variants, attackers and the discovered
   loyalty exception. ST4d already owns the invalid/pruned loyalty
   case. Keep it separate. A numeric replay alone cannot validate
   these routes. Compare local indices in the same ordered list with
   the hold flag and reason. Track switches between two alternatives
   separately from reversals against the heuristic.
3. Keep full-field and native pruning questions separate. Pruning,
   failed samples and immediate wins can leave incomplete rounds.
   Do not impute them or reuse a winner's later samples as evidence
   for its competitors. The observed widths sum to 39 on 6/2 and
   147 on 7/3. Twenty unpruned rounds at every observed position
   would require 780 and 2,940 attempts respectively if all completed.
   These are counts at fixed widths, with no runtime projection.
4. Before any live experiment, isolate a fixed two-option numeric
   check. Then require a native fixture covering all nonnumeric exits,
   equal candidate order, unchanged decision, targets, draw count and
   next draw, plus separate warm-up streams under ST5e.5e. A future
   live design must bound sampling cost and use isolated positions.
   Do not persist hidden scores or feed the result to gameplay.

**Review.** ST5e.5d.4b selected for offline verification of the
existing two-option reader against the exact current Java numeric
block. Reuse the archived scores, verify the original 20 and 50
round picks and all six disjoint-design slices per stream. Keep
the extraction temporary and record its boundaries and result.
No engine edits, new draws or game launches.

**ST5e.5d.4b verified for two numeric options.** At 10240bd44c2
copy the Java block beginning at the indented `int best = 0;` after
“Only lines still in the race can win” up to but excluding the
`if (best == 0 && approved.isEmpty()` line, retaining whitespace.
Its UTF-8 SHA-256 is
`72a5eda9f09c6c740ea70ab7b35762d384e8fa85b6da79a453366bb20f697d87`.
A temporary Java 21 harness evaluated the unchanged block with two
valid unpruned options, bonus 80 and majority 50. For each slice
reset both counts to its length and sum the original long values
separately, preserving option and sample order.

* Reconcile [scores.csv](../assessments/F4-E4-T5/delayed-pruning/scores.csv)
  to the archived trials first. All 160 original 20/50 round choices
  matched the recorded picker index.
* For each of the 80 longer rows, compare rounds 1, 7, 1–6, 7–12,
  7–20 and 7–50 with the corresponding answers from
  [contrasts](../assessments/F4-E4-T5/delayed-pruning/later_draws.py).
  All 480 matched. All 14 analysis tests passed. The 640 checks
  contain 296 retentions and 344 overrides across overlapping slices.
  These are verification counts on existing streams.

**Review and next priorities.**

1. Propose ST5e.5d.4c for native fixed-position parity before any
   independent Commander sample. Test hold at both index positions,
   a target-only change, two different nonzero winners, an early
   win, a failed line, a pruned challenger and the majority veto.
   Include the discovered loyalty exception as a distinct outcome.
   Compare the full native result and execution path, ordered indices
   and next draw. Keep ST4d separate from the parity check.
2. ST5e.5e and ST74.4 retain independent warm-up streams and repeated
   identical controls before any speed claim. No nested timer changes.
3. A live ST5e.5d.4 experiment still needs a separate sampling and
   resource decision. Keep the 85% initial and 90% preferred
   repeatability goals. No observed result here estimates those rates
   for Commander. Keep ST5e.4c.6 deferred until bounded testing resumes.

**F4-E4-T5 follow-up: rollout revalidation RNG leak and foretell
entry-turn copy fix.** Running `FLAT_MC_PRUNING=false` with six
rounds against the default `4 + 2` pruned arm on Doctor slots `6/2`
and `7/3` (WSL2 `forge-pruning-comparison.zip`, `COMMANDER_PROGRESS_V17`)
exposed two bugs before either game disagreed on a Monte Carlo pick:

1. **Rollout revalidation RNG leak.** Inside
   `FlatMonteCarloPicker.chooseImpl`, `revalidate.test(cand.sa)` ran
   outside `rollout`'s `MyRandom` isolation on every round. On `6/2`
   Turn 13 (`Skyshroud Claim`), each extra round consumed six live
   `MyRandom` calls (`+24` steps for eight extra rollouts), causing
   `ChangeZoneAi` to shuffle `fetchList` differently (`Sheltered
   Thicket` vs `Cinder Glade`) and diverge into foretelling `The
   Foretold Soldier` even though calls `#1–#4` chose identically.
   Fixed by wrapping the rollout-loop `revalidate` call in
   `revalidateIsolated` with a deterministic seed derived from
   `seed ^ REVALIDATE_SALT ^ (c * SEED_STEP)` and restoring
   `MyRandom` in `finally`. Covered by
   `RolloutGuardTest.revalidationDoesNotLeakLiveRandomnessAcrossRoundCounts`
   (including `AITimeoutTracker` expiry during revalidation).
2. **Foretold entry-turn loss (`ST4e.5`).** `GameCopier.addCard`
   relies on `Zone.add`, which stamped copied exile cards with the
   current turn, so `enteredThisTurn()` returned `true` and
   `GameActionUtil` omitted foretold alternative casts (logging
   `[sim] no match for: The Foretold Soldier - Creature 6 / 6 in []`).
   Fixed by restoring `newCard.setTurnInZone(c.getTurnInZone())` for
   non-immutable cards after `Zone.add`. Covered by
   `GameCopierIsolationTest.foretoldCastPreservesEntryTurnAndBlocksSameTurnCast`
   (same-turn cast blocked, prior-turn cast `APPLIED`, opponent card
   identity remains hidden).

**Post-fix verification.** Rebuilding passed with zero Checkstyle
violations and `52/52` targeted tests (`GameCopierIsolationTest`,
`RolloutGuardTest`, `GameSimulatorSpellChoiceTest`,
`GameSimulationFlashbackTest`, `SearchAvailabilityTest`) plus
`2/2` in `CommanderPodInspectionTest`. Replaying both matched Doctor
games (`--scans` vs `--scans --no-pruning --rollouts 6`, Linux
4-CPU VM) produced identical full-game trajectories and winners:

| Slot | Arm | Winner | Match / Search seconds | Calls / Attempts | Comparisons | Differing calls |
| --- | --- | ---: | ---: | ---: | --- | ---: |
| `6/2/candidate` | ON (`4+2`) | Seat 2 | 63.97 / 30.49 | 13 / 102 | 12 `PRUNED_PAIR`, 1 `PAIRED` | 0 |
| `6/2/candidate` | OFF (`6`) | Seat 2 | 103.47 / 70.51 | 13 / 258 | 13 `PAIRED` | 0 |
| `7/3/candidate` | ON (`4+2`) | Seat 1 | 106.51 / 62.64 | 21 / 174 | 19 `PRUNED_PAIR`, 2 `PAIRED` | 0 |
| `7/3/candidate` | OFF (`6`) | Seat 1 | 192.50 / 149.57 | 21 / 432 | 21 `PAIRED` | 0 |

All `34/34` decisions matched (`31/34` pruned at round 2 in ON), with
zero unscored attempts or fallbacks and `2.3×–2.4×` search speedup
from pruning. Combined with the earlier `20/20` convergence check,
keep `FLAT_MC_PRUNING=true` unchanged.

**Follow-up items completed (all verified locally, 0 Checkstyle violations).**

1. **`buildCandidates` revalidation RNG isolation (`F4-E4-T5`).**
   `FlatMonteCarloPicker.chooseImpl` now shares a lazy `LongSupplier`
   `seedSource` with `buildCandidates` and wraps target-variant
   `revalidate` calls in `revalidateIsolated` (`BUILD_REVALIDATE_SALT`).
   If `targetVariants > 0` and `revalidate` runs, it draws at most
   one `baseSeed` shared with the rollout loop. Covered by
   `RolloutGuardTest.buildCandidatesRevalidationDoesNotScaleLiveRandomnessWithTargetVariants`.
2. **Plotted exile copy without triggers (`ST4e.5a`).** Added
   `Card.setPlottedNoTrigger` (matching `turnFaceDownNoUpdate`) and
   called it in `GameCopier.addCard` for exiled plotted cards so
   copying never fires `TriggerType.BecomesPlotted`. Covered by
   `GameCopierIsolationTest.plottedCastPreservesEntryTurnWithoutFiringBecomesPlottedTrigger`
   using `Longhorn Sharpshooter` (same-turn cast blocked, prior-turn
   cast `APPLIED`, zero triggers fired, live card isolated).
3. **Discovered loyalty fallback checks (`ST4d`).** Skipped
   `invalid[c] || pruned[c] || count[c] == 0` and tracked `bestDiff`
   instead of overwriting with any `diff > 0` in
   `FlatMonteCarloPicker.chooseImpl`. Covered by
   `FlatMonteCarloPlaneswalkerTest.invalidLoyaltyExtraNeverOverridesPassAndValidOneStillQualifies`
   (real `Sorin, Imperious Bloodlord` `+1` ability; unmatched copy
   holds, valid gain overrides pass).

**Verification.** `75/75` targeted Java tests passed across
`GameCopierIsolationTest`, `RolloutGuardTest`,
`SearchAvailabilityTest` and `FlatMonteCarloPlaneswalkerTest` (`34/34`),
with `0` Checkstyle violations.

**Gap review & reprioritized next items.**

1. **`ST5e.5d.4c` (complete).** Added native fixed-position parity suite
   in `FlatMonteCarloSelectionParityTest` exercising the real
   `FlatMonteCarloPicker.choose`, `GameSimulator`, `GameStateEvaluator`,
   `PickerTiming`, and `SearchEvidence`:
   * Hold at index 0 (`Wrath of God` extra vs empty approved) and index 1
     (`Wrath of God` approved, `Lightning Bolt` in hand for
     `isHoldPossible`), checking `hold`, `reason="hold"`, `selected`, and
     ordered `(round, candidate)` attempts.
   * Target-only override (`Lightning Bolt` on `Llanowar Elves` vs
     `Mantis Rider` with `heuristicBonus=40`), checking
     `reason="target-override"`, `target`, `selected >= 1`, and restored
     original target on exit.
   * Two different nonzero winners (`Pelakka Wurm` at index 1 and 2)
     returning `override` with matching `selected`.
   * Early win (`Lightning Bolt` at lethal life 3) returning `wins`
     immediately after `rollouts=2`, `candidatesEvaluated=2`.
   * Failed challenger (`invalid[1]`, `scored=false`, `kept-heuristic`)
     and failed baseline (`invalid[0]`, `heuristic-unsimulatable`,
     `decidedByRollouts=false`, `selected=null`).
   * Pruned challenger (`pruning=true` vs `false`) confirming
     `pruned=1`, `evidence.pruned=[1]`, identical decision, and exact
     same next live `MyRandom.getRandom().nextLong()` draw.
   * Majority veto (`Transmogrify` over `[Emrakul, the Aeons Torn,
     Fugitive Wizard]` on a deterministic split 2-round seed) returning
     `kept-heuristic` at `overrideMajorityPercent=50` and `override` at
     `40` on identical draws.
2. **`ST4d.1` (complete).** Added two native tests in
   `FlatMonteCarloPlaneswalkerTest`:
   * `prunedLoyaltyExtraCannotOverridePass` (`Sorin, Imperious
     Bloodlord` `+1` with `heuristicBonus=160` -> `bonus0=40`): takes
     the non-negative `+1` when `pruning=false`, prunes it (`pruned=1`)
     and holds when `pruning=true`.
   * `bestDiffPicksStrongerOfTwoValidLoyaltyExtras` (`Teferi, Hero of
     Dominaria` `+1` before `Sorin` `+1`, `maxPlayoutPlays=0`,
     `heuristicBonus=1000`): retains `Teferi` instead of letting `Sorin`
     overwrite it.
3. **`F4-E4-T5` target snapshot gap (fixed on exit).**
   `FlatMonteCarloPicker.choose` now snapshots and restores
   `TargetChoices` on `approved` whenever
   `cfg.boundaryClock != null || cfg.targetVariants > 0` (previously
   only when `boundaryClock != null`, skipping normal unguarded games).
   Verified by
   `targetVariantsWithoutGuardStillPreserveApprovedTargetsOnExit`.

**Verification.** `119/119` targeted Java tests passed across
`FlatMonteCarloSelectionParityTest`, `FlatMonteCarloPlaneswalkerTest`,
`RolloutGuardTest`, `GameCopierIsolationTest`,
`SearchAvailabilityTest`, and `FlatMonteCarloEnhancementTest`, with `0`
Checkstyle violations across all six Maven modules.

**Remaining minor / deferred items.**

1. **Inter-round target reset for `revalidate == null` (minor,
   deferred).** Inside `chooseImpl`, when `revalidate == null` and
   `targetVariants > 0` across `>= 2` rounds, `applyTarget` mutates
   `cand.sa` before round `r >= 1` evaluates the baseline
   (`cand.target == null`). Production callers either pass `revalidate`
   (`AiController.java:2929`) or set `targetVariants = 0`
   (`AiController.java:2037`). Defer unless a direct caller requires it.
2. **Eager single `baseSeed` draw on `targetVariants > 0` (minor,
   deferred).** `seedSource` draws one `baseSeed` even if
   `cands.size() < 2` when `targetVariants > 0 && revalidate != null &&
   !approved.isEmpty()`. Bounded to one draw and constant across rounds.
3. **`ST4d` sum-vs-mean & `playOut` ordering note (open, deferred).**
   Leave raw sum `diff` vs mean `diff / pairs` open unless unequal pair
   counts appear. (During `ST4d.1` tracing with `playOut` enabled,
   activating `Teferi` then `Sorin` scored `363` vs `Sorin` then
   `Teferi` at `365`; leave `ST4d` policy unchanged.)
4. **`ST4e.5b` (deferred until evidenced).** `GameCopier.addCard` still
   does not copy `exiledSA` (`isWarped()`), `prepared`, or
   `turnInController`. Defer unless a benchmark deck uses them.
   (`CardCopyService.setPlotted` was audited and only copies LKI
   instances, so it does not fire `BecomesPlotted`.)
5. **F4 closeout / `F5-E1-T1`.** `ST5e.5d.4c`, `ST4d.1`, and the
   target snapshot exit gap are all green with no parity defects found.
   Ready to close out F4 Monte Carlo hardening and proceed to
   `F5-E1-T1` (pilot learning) or any explicitly authorized benchmark
   campaign.
