# F4-E1-T3-ST1: native RepeatDraw correction and review

**Complete (scoped)** under the [audit plan](Adjacent-Draw-Policy-Audit-Plan.md).
Baseline `90a89c8c828`; [validation](../assessments/F4-E1-T3/repeat-validation.json).
This is a native AI numeric-policy correction, with recording disabled in the
regressions. It selects no benchmark population or learned objective.

## Actual caller and defect

The only current AILogic RepeatDraw card is Trade Secrets. The target chooses
additional repetitions: each repeats a mandatory two-card draw for that target
and an optional up-to-four draw for the caster. ChooseNumberEffect's native
default request is 0..99; PlayerControllerAi and the effect do not clamp the
returned integer. These native bounds are not a claim about all rules-legal
repetition counts or a grant of the DRAW_COUNT_REQUEST_V1 learning capability.

The original policy computes `(maxHand - hand + jitter)` using int arithmetic,
then divides after applying the request minimum. It can return above max or
below min, overflow, use the inactive maximum when hand size is unlimited and
request mandatory draws beyond the remaining library. Eighteen direct native
cases produce thirteen failures before the fix, including actual ChooseNumber
and Repeat effect execution. Examples: range max 2 returns 3; minimum 3 returns
1; four library cards can produce four repetitions/eight mandatory draws.

## Chosen bounded heuristic

Keep the existing two-card/headroom/jitter preference for finite hands when
its old result was in range and library-safe. Use long arithmetic. With no hand
limit, ignore the inactive stored maximum/current hand size and prefer the
largest received request/library-safe repeat count. Cap optional repetitions at
floor(remaining library / 2), then apply the actual request min/max in repeat
units. An unavoidable positive minimum remains authoritative; the actual Trade
Secrets prompt has minimum zero. The caster's optional draw remains separate.

Consume exactly the original nextInt(3) even when no hand limit applies; do not
change the game RNG sequence to repair the quantity. No callbacks, effects,
identities, card script, record schema or engine event ordering were changed.
The integrated test chooses three repetitions and actually draws six cards from
seven, retaining one; it does not assert correctness from a copied formula.

This is a bounded native heuristic, not a proof of strategic value. It does not
model the value of feeding the caster, alternative wins, draw replacement or
future-repeat callers. Library safety here avoids immediate mandatory overdraw;
it does not promise survival on a later draw step. Corpus applicability must be
checked against its declared card/format rules; this audit chooses no deck.

## Supersession and validation

Pinned upstream master `7940c81b91f53c965dad5bc7a26bdf43a6ffa72e` retains the
same RepeatDraw formula (AiController blob `16e0d058c5f1c254f89645e3fc8815904cd7cbab`).
PR #12677 is open at `e0f4153b2335021201dd7dee589fb5dba47aefdf`; all six changed
file patches concern planeswalker/wheel/trigger handling, with no RepeatDraw
correction. Scoped RepeatDraw/Trade Secrets/hand-size/unlimited PR searches found
no superseding correction. This is pinned source/patch review, not exhaustive
branch absence or upstream runtime execution. PR-009 logs the local candidate;
no external issue or PR was created.

All eighteen new native cases pass after correction. They cover finite jitter,
range bounds, odd/empty/short libraries, signed extremes, unlimited invariance,
exact RNG consumption and actual card/effect results. The receipt records the
adjacent numeric/draw/input/life/X/accounting regression gate separately.
Existing producer artifacts keep their original source identity; this repair
creates a distinct native baseline, not a learning gain.

Review found no remaining demonstrated ST1 defect. ST2 DrawAi finite-hand/X/
target guards remains the selected next increment under the same parent task;
other baseline audits and the pending D1 population choice retain their scope.
