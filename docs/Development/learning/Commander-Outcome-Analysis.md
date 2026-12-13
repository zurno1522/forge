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
