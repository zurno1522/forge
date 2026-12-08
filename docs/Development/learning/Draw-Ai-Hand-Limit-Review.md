# F4-E1-T3-ST2: native DrawAi hand-limit and X review

**Complete (scoped)** under the [audit plan](Adjacent-Draw-Policy-Audit-Plan.md).
Baseline `dbfcea2e028`; [validation](../assessments/F4-E1-T3/draw-validation.json).
This completes the adjacent native draw-policy audit; no benchmark, corpus or
learning authority is selected.

## Confirmed behavior and correction

The native amount/target helper applies finite hand-size assumptions even when
isUnlimitedHandSize is true. Fixed Divination, targeted Inspiration, Risk Factor's
curse branch and Blue Sun's Zenith can be rejected or assigned a different X
solely because the inactive stored maximum changes. With finite overfull hands,
int subtraction/Math.abs and later hand refinement can produce negative or
unaffordable X. Cached drawbacks also inherit that arithmetic.

An isolated before-change class directory reproduces **17 failures in 32 native
cases**. Corrected code reads the maximum only for a finite hand, skips only its
hand-cap preference for unlimited hands, widens arithmetic and clamps draw
allowances nonnegative before narrowing. Existing positive finite preferences,
spell allowance, target order, library margin, life/poison checks, mandatory
dispatch and cached-versus-recomputed X remain distinct native branches.

## Current-item review repair: library refinement cannot raise X

Review found another actual defect in the later library guard: assigning
librarySize - 1 can raise an already affordable X. Four Islands allow Blue Sun's
Zenith X=1, but a four-card library changes it to X=3. With an empty library, a
mandatory cached drawback can instead write -1. Eight additional native cases
fail against the hand-limit-only intermediate implementation (40 cases: 32 pass,
eight fail). Cap that refinement at both zero and the previously selected X.
Actual cost checks now pass for the final chosen values.

The existing recording regression changes its expected refinement sequence from
2→3 to 2→2 deliberately: the second actual refinement still occurs and is recorded,
but cannot increase X. Original entry-before-calculation/target-reset and emitted
native result assertions remain. Old source-pinned examples are not rewritten.

## Validation and source review

Forty new cases use real card abilities, native DrawAi, real mana/cost/target
helpers and actual source recording where enabled. They exercise fixed/curse/
targeted draws, all inactive maximum extremes, own/opponent turn preferences,
real mana-limited X, finite underflow/overflow/negative allowances, cached
drawbacks, mandatory empty-library zero, normal library refusal and actual
Damnable Pact life-safety refinement to 15. Recorded parent results are matched
by their own choice IDs, separately from actual target-choice children.

Before/after validation uses separate compiled-class directories; early shared-
directory exploratory runs were excluded from the receipts. The final Maven
gate includes all forty cases plus the prior RepeatDraw/OptionalDraw, numeric
recording, draw input/request, hand-limit, life/X and accounting regressions.
No additional gameplay, strength, deadline or resource claim is made.

Pinned master `7940c81b91f53c965dad5bc7a26bdf43a6ffa72e`, DrawAi blob
`d5813480f873f05d122ad8ca2835f798d953b9e2`, retains the affected finite-hand,
Math.abs and library-increase branches. PR #12677 concerns wheel/planeswalker
handling. Open #11486 changes Converge prediction and nearby X code, but not these
hand-limit or later library guards. Its patch is reviewed as overlap, not a
superseding correction. Scoped PR searches found no replacement; no exhaustive
branch or upstream-runtime claim follows. PR-010 records the local candidate.

## Gap disposition

No demonstrated current ST2 defect remains. Strategy quality, replacements,
alternative-win coverage and a general rewrite of DrawAi remain outside this
bounded correction; the existing card-specific and mandatory branches stay in
place. F4-E1-T4/T5/T6 retain mulligan/worker baseline audits. Existing upstream
Converge work stays separate. D1 population and other charter choices still
block dependent corpus/campaign work; native corrections create new baseline
identities, not improvements attributed to learning.
