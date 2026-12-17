# Scoring the focal Commander pilot

F4-E3-T1 working analysis specification for the [matched native comparison](Commander-Pod-Comparison.md).
The reporting unit is a scheduled game attempt. The sampling unit is an
independently seeded block of paired rotations for the same four lists. Pair on
assignment before reading outcomes. Both arms use the same seat, decks, seed,
starting procedure and observation condition within each pair. Subsequent draws
and choices can diverge.

## Outcomes and missing results

Identify the focal participant by stable registration. For a verified, naturally
finished game, a focal win contributes 1 and another player's win or a natural
draw contributes 0 to the focal *win* rate. Also report wins, losses and draws
as separate counts. Require agreement of the terminal engine result, participant
mapping and strict attempt disposition. A missing, contradictory or unsupported
outcome is unknown. The initial format admits a unique winner or natural draw.

Report all scheduled slots by arm, including unstarted slots, process failures,
timeouts, worker abandonment and invalid/missing required evidence. Count a
scheduled slot once even when several failure causes apply. Optional diagnostic
trace loss can coexist with a verified result when the outcome and assignment
come from independent required receipts. If those receipts rely on the lost
trace, mark the result unknown. Retain assigned games with zero MC activity.

For B equal-size blocks, average focal wins within each arm and block over its
scheduled rotations. Subtract H from M and average the block differences with
equal weights. For an unknown outcome use [0,1]. The lower difference uses M's
lower and H's upper bound, the upper uses M's upper and H's lower bound. Keep
both bounds even if a diagnostic replay later succeeds. Completed-game win rates
use separate per-arm valid denominators and are undefined when empty. Differences
of these conditional rates can reflect unequal completion.

Worked review: in four paired rotations M has two wins, a draw and a timeout;
H has one win, two losses and an unstarted game. Conditional rates are 2/3 and
1/3. The scheduled difference lies between (2−2)/4 and (3−1)/4, hence [0, 0.5].
Completion is 3/4 for each arm. A timeout in both arms of one pair still leaves
two unknown outcomes. Pairing alone cannot cancel that uncertainty.

## Precision and decision rule

For a fixed schedule of B independent equally weighted blocks, each block
difference is in [−1,1]. A conservative distribution-free interval extends the
lower and upper means above by sqrt(2 ln(2/alpha)/B) on either side, clipped to
[−1,1]. This is the pair of one-sided Hoeffding bounds with total error alpha.
It covers the expected assigned win-rate difference for this fixed deck/policy
population under independent block sampling. Correlation within a block is
allowed. Reused/dependent blocks cannot be counted toward B. Missing outcomes
may dominate uncertainty even as B increases.

During calibration propose the smallest worthwhile win-rate gain, confidence,
target interval half-width, minimum acceptable reliability and maximum runtime.
For a desired sampling radius r, B >= ceil(2 ln(2/alpha)/r²) is sufficient under
this conservative rule. Show the resulting games and wall cost before accepting
those values. Select once before held-out play. Report inconclusive when the
budget cannot support precision, reliability misses its criterion or the
interval overlaps the improvement threshold. A favorable intermediate result
cannot stop the run. Incomplete schedules always disclose missing slots and
cannot pass full execution qualification.

## Action diagnosis

An optional decision assessment names the actor, legal alternatives actually
compared, permitted evidence, timing horizon, evaluator version, subsequent
opponents and uncertainty. For eliminating a weak player, vary the cost of the
attack, whether they can act before the leader wins, their incentive and likely
ability to answer the shared threat. Evaluate both continuations. The same
colors can support opposite conclusions. A position score is diagnostic until
validated against independent win outcomes. Outcomes do not label every action.

**Review.** Marginal complete-case rates could credit a policy for stalling in
losing games. The assigned-slot bounds account for that possibility. F4-E4-T1
owns evidence requirements, F4-E2-T1 owns block construction, and F4-E3-T1-ST2
owns testing the actual report against these examples. Runtime calibration and
owner acceptance of the quantitative success criteria precede final evaluation.

## Running the analysis

Run `python3 tools/commander-benchmark/report.py plan.json dispositions.json --alpha ALPHA`.
You may also supply the run root in place of dispositions.json to collect immutable parent receipts. The parent-verified summary envelope has version COMMANDER_DISPOSITIONS_V1,
planDigest from the schedule, and an attempts array. Each row contains id,
status, outcome (WIN, DRAW or null), winnerSeat (1–4 or null) and startingSeat
(1–4 or null if unobserved). The parent retains the raw lifecycle causes and
receipts separately. Missing parent receipts remain unknown with a distinct
MISSING_RECEIPT count. Rejected/duplicate/foreign rows fail the report.
The script reports descriptive bounds and an interval conditional on the
independent-block sampling design. Claim approval still requires the frozen
confidence, precision, reliability and resource gates.

[Report command](../../../tools/commander-benchmark/report.py) ·
[Outcome tests](../../../tools/commander-benchmark/test_report.py)

## Planning an evaluation for a weekly pod

**F4-E3-T1-ST3, feasibility review.** Aim to answer a practical deck or pilot
question within 7 to 14 calendar days on a shared personal computer. The owner
accepts wide uncertainty for exploration and wants at least 13,000 verified
games in a full run of roughly 14,000 to 15,000 assignments. This is a desired
yield for that scale. Smaller development studies are useful. Always show the
actual budget, outcomes and uncertainty. Do not extend a fixed evaluation until
it has enough wins or completed games.

### Three levels

| Level | Purpose | Decision supported |
| --- | --- | --- |
| Development | Check assignment, completion, game plans and obvious regressions on exposed seeds. | Diagnose an issue or select an idea to explore. Report descriptive results even for short runs. |
| Qualification | Use fresh development blocks and a fixed candidate. Check costs, reliability by arm and paired uncertainty. | Decide whether a candidate merits independent confirmation. A promising estimate can still be inconclusive. |
| Confirmation | Freeze a single question, method, threshold, reliability, schedule and stopping rule before seeing held-out results. | Support a bounded improvement claim only if all gates pass. Report inconclusive otherwise. |

Qualification here describes evidence for a candidate. It is separate from
proving the host can safely supervise a game. The levels do not change the
existing development, calibration and evaluation partition contract. Repeated
tuning consumes development data. Never promote it to confirmation.

**Proposed starting interpretation, pending owner selection.** Use an absolute
gain of 5 percentage points as a worthwhile pilot improvement in this pod.
A change from 25% to 30% is one additional expected win per 20 games, or 20%
relative growth. The 25% is an example. Estimate the actual baseline. For a
card substitution, a smaller effect may matter and require more data.
An interval from +1 to +9 points supports a positive effect but leaves a
5-point minimum uncertain. Under the current rule a claim of more than five
points needs a lower bound above five. Keep practical size, evidence for
any gain and uncertainty about the minimum distinct.

### Time and precision

The examples assume one worker at 77 seconds per assigned game, with no
extra overhead. Round down to full eight-game blocks. Actual plans must use
measured end-to-end costs for each arm, including startup and failure costs.
The last column uses the existing conservative 95% sampling rule with no
missing outcomes. Confidence and working hours are examples only.

| Days | Active hours per day | Blocks | Games | Sampling radius in percentage points |
| ---: | ---: | ---: | ---: | ---: |
| 7 | 8 | 327 | 2,616 | 15.02 |
| 7 | 12 | 490 | 3,920 | 12.27 |
| 14 | 8 | 654 | 5,232 | 10.62 |
| 14 | 12 | 981 | 7,848 | 8.67 |
| 14 | 16 | 1,309 | 10,472 | 7.51 |
| 14 | 24 | 1,963 | 15,704 | 6.13 |

At 15,000 games, 1,875 independent blocks give a 95% radius of 6.27 points.
An observed +5 points with full completion gives about −1.27 to +11.27.
Even 90% gives a 5.65-point radius. These are sufficient conservative
bounds, not a determination of the smallest detectable effect. An effect
size, a confidence level and the probability of detecting that effect are
different planning inputs.

### Why yield alone cannot qualify the result

13,000 verified out of 14,000 is 92.86% completion. Out of 15,000 it is
86.67%. Under the assigned-game scoring rule, the width contributed by
unknowns equals the sum of both arms' missing fractions before clipping.
Even 95% completion in each arm leaves ten points of width before sampling
uncertainty. Report each arm's failures by cause and any imbalance.

For example, give each arm 7,500 assignments with 6,500 verified. Suppose
the control wins 1,625 and the candidate wins 1,950. The observed rates
among completed games are 25% and 30%. Assigning the unknowns in both
extreme directions gives (325 − 1,000) / 7,500 through (325 + 1,000) / 7,500,
or **−9.00 to +17.67 points** even before sampling error. The yield target
passes while the direction of the effect remains unresolved.

### Next method review

F4-E3-T1-ST4 should compare the existing bound with an interval using the
observed variability of paired block differences. For scale only, if complete
independent blocks had standard deviation 0.30, the large-sample approximation
1.96 × 0.30 / sqrt(1,875) would give a 1.36-point radius. This assumed
variability has not been measured. A bootstrap must resample whole blocks.
For missing results, preserve both endpoint estimates and account for joint
uncertainty. Dropping incomplete pairs can favor a policy that times out.

Use known-effect simulations and paired development evidence to check false
positives, coverage, power and interval width under correlated rotations,
rare wins, zero variability, and unequal or outcome-dependent failures.
Specify when a method cannot be trusted. Compare achievable precision
against a time cap and an explicit missing-outcome allowance per arm.
Keep the fixed-schedule rule during this review. Any sequential rule needs
separate validation before repeated looks can support a claim. No replacement
estimator, numerical gate or campaign size is approved by these examples.

## Paired block interval review

F4-E3-T1-ST4 adds a separate [development report](../../../tools/commander-benchmark/paired_report.py)
and leaves V1 scoring and its Hoeffding interval unchanged. The new report
uses the same validated dispositions. Each independent seed supplies one
observation X in [−1,1], the candidate minus control win fraction over
four rotations. The observed block endpoints L and U use the same
worst-case unknown assignments as V1. They always satisfy L ≤ X ≤ U.
The two sample standard deviations describe these endpoints. A single
seed has no sample deviation. Never count replays as additional seeds.

### Why the mixture works

For a proposed mean m in (−1,1) and a fixed fraction f between zero and
one, multiply the following factors over the blocks.

```
1 + f (L − m) / (1 + m)
```

Each factor is positive, increases with L and decreases with m. Replacing
L by the unseen X can only increase the product. If the independent X
values have common mean at most m, the expectation of the complete product
is at most one by independence. This remains true with different means
averaging at most m by the arithmetic–geometric mean inequality. The
pointwise comparison allows missingness to depend on outcomes. It assumes
a well-defined bounded game outcome for each assignment and independent
underlying blocks. No method here repairs biased seed selection, carryover
between games or a changed policy.

Average the eight products for the fixed fractions in the source. By
Markov's inequality the chance this average reaches 2/alpha at the true
mean is at most alpha/2. Invert by bisection to bound the mean from below.
Apply the same construction to −U to get the upper bound. A union bound
covers both tails. Products are evaluated in log space. Perfect agreement
still yields positive uncertainty. The method exploits pairing through the
full distribution of block differences. It needs no normal approximation.
Keep a fixed schedule. Never pick the tighter method after observing
results or use repeated interim comparisons to declare victory.

### Development evidence

[Fixed-seed synthetic results](../assessments/F4-E3-T1/intervals.json)
come from [study_intervals.py](../../../tools/commander-benchmark/study_intervals.py).
Each row has 1,000 trials at nominal 95% confidence. The default pair has
25% control wins, 25% plus the stated gain for the candidate, and 12.5%
joint wins. Rotations are independent in the default scenario and identical
within a seed under shared. Rare uses independent 0.5% wins. Identical
copies each control outcome. Missing masks each arm independently.
The targeted masks hide a fraction of candidate wins or nonwins only.
The output counts coverage, lower bounds above zero and lower bounds above
five points. Widths are full intervals in win-rate units.

| Blocks | Assigned games | True gain | Mixture above zero | Hoeffding above zero | Mixture above five points |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 327 | 2,616 | 5 points | 570 | 0 | 0 |
| 981 | 7,848 | 0 points | 1 | 0 | 0 |
| 981 | 7,848 | 5 points | 989 | 0 | 1 |
| 981 | 7,848 | 8 points | 1,000 | 234 | 475 |
| 1,875 | 15,000 | 3 points | 930 | 0 | 0 |
| 1,875 | 15,000 | 5 points | 1,000 | 25 | 1 |
| 1,875 | 15,000 | 8 points | 1,000 | 998 | 884 |

At 981 blocks and a five-point gain the mixture detected a positive
difference in 292 trials with perfectly correlated rotations and 868 with
1% missing in each arm. Hiding 10% of the candidate's wins reduced
detections to 135. Hiding 10% of its losses left 990 detections because
unknown candidate games already score zero at the lower endpoint.
These are separate samples. This sensitivity makes a universal game target
premature. Monte Carlo proportions based on 1,000 trials have sampling
standard errors up to 1.6 percentage points. The unit tests also enumerate
the exact binomial probabilities for 64 perfectly correlated blocks.

The two [historical development blocks](../assessments/F4-E4-T1/commander-development-rotations.json)
were checked separately against their parent receipts. H/H had assigned
bounds [−0.25, 0.25] and mixture bounds about [−0.994, 0.994]. H/M had
[0, 0] and about [−0.991, 0.991]. V1 returned [−1, 1] for both. Neither
supplies enough seeds to estimate practical power. F4-E4-T1-ST3 should
measure paired variability and completion per arm on representative
development blocks. F4-E3-T1 retains final method and threshold selection
after calibration. No held-out decision rule changed.
