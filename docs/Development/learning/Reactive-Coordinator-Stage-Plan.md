# F3-E3-T4-ST2: coordinator stages and final null causes

**Complete (scoped).** Source recheck at `bd901fd7d70`; the native AI code is
unchanged from the paired producer validated by T3-ST4. This item contributes
actual coordinator policy evidence to F3-E3, using the existing V2 wire and
[reactive lifecycle contract](Reactive-Lifecycle-Wire-Contract.md). It does not
supply candidate/check/worker receipts or model inputs.

## Source inventory and ownership

| Existing method / source point | Fact to copy after the native computation |
| --- | --- |
| chooseSpellAbilityToPlayImpl | Actual wait; before-land selection; successful land return. |
| getSpellAbilityToPlay | Own-stack combo return, computed mustRespond, own-stack-no-copy null, counter/ETB return, direct combo return, selected heuristic/reactive branch and final copy veto. |
| reactiveMonteCarloMode caller | Its already computed nonnull RESPOND/BLOCKED/END_STEP mode; no second mode calculation. A null mode alone does not prove why search was unavailable. |
| chooseReactively | Existing config/disabled fallback, native exhausted shown/extras return, actual search failure fallback and current refinement result. |
| refineWithFlatMonteCarlo | Existing empty/guarded pools, null config, the current actual Result, hold, discovered-target application/guard fallback and main-thread final recheck/restore/reaim outcomes. |
| applySearchTarget / revalidateSearchTarget / reaimedWithoutProblem | Only existing actual main-thread attempt outcomes reached by the observed refinement. No target/cost/guard call may be repeated for recording. |

Pass an optional owned Invocation explicitly along the coordinator call chain.
Preserve existing helper signatures as null-context wrappers where current callers
or module tests use them. Do not find a parent through an ambient latest-root
lookup: nested/unowned calls must not append to the enclosing question. Never
capture the Invocation in rollout predicates or evaluation workers. Existing
worker suppression still propagates only its boolean. Candidate identities/checks
and worker receipt/scalar banks remain subsequent T4 work.

## Bounded recording contract

Use typed stage methods/enums, not arbitrary maps/providers from native call
sites. The coordinator capture constructs/detaches the exact point/body shapes
only after checking owner/thread/lifetime, admission and existing shared/local
work. Charge optional allocation, scalar reads, row emission and native reason
handling; no unbounded native traversal. The existing limits remain 512 units per
question and 32 stage rows. Stage-cap exhaustion stops that projection, while
remaining question capacity may still capture the returned list. Question/game
exhaustion, sampling, interruption, unbound data and closure keep their existing
projection meanings. No new allowance/reset/RNG/deadline is introduced.

A current search result is copied at its native return point. Do not reuse a stale
lastFlatMcResult, infer that configured search ran, stringify engine objects or
serialize card/exception text. SEARCH_RESULT reason is at most 256 UTF-16 units;
stop the stage prefix if the actual reason cannot be represented rather than
truncate into a different native reason. The hold and decidedByRollouts booleans
are independent observed fields.

The final parent freezes stage data before selection capture closes, then follows
its existing separate publication claim/alias protocol. Worker/candidate
projections remain unavailable. During independently committed partial wiring,
stage projection must remain unavailable/prefix-UNSUPPORTED rather than claim all
planned coordinator points were observed. Mark full coordinator coverage only
when all audited coordinator hooks are wired and reviewed. Early native return
before that scope begins cannot become an invented empty policy history.

## Final-cause discipline

Outer AI_TIMEOUT overrides all null causes; ERROR and nonnull return have no
pass cause. Explicit own-stack veto outranks an earlier search hold. Immediate
wait and own-stack-no-response are known directly. Current actual hold can explain
its final null. Record FALLBACK_NO_PLAY only for an actual reached coordinator
fallback that itself supplies no play. Leave exhausted/fallback results UNKNOWN
where an unobserved inner worker failure could explain them; later worker probes
must establish the EVALUATION_* relationship before it can win precedence.
NO_APPROVED_CANDIDATES is not a label for any null heuristic result.

Fixed known native cause enums may be copied without optional graph traversal,
including sampled questions; they grant no input permission. Earlier search or
failure facts remain stage evidence when a later action is returned or copy-veto
wins. A stage observation RuntimeException goes to health, never to native
fallback/AI_TIMEOUT, and native throwable identity/publication timing remains the
existing protocol.

## Implementation and review increments

1. Add the bounded typed coordinator stage/cause storage and actual-module tests,
   keeping unwired projections explicitly unsupported. No new wire capability.
2. Wire the audited native coordinator points with explicit ownership, preserving
   short-circuiting, targets/cleanup, native callback count and original timer/
   worker operations. Review the whitespace-independent native diff.
3. Validate meaningful actual wait/veto/fallback/result/recheck paths, bounds,
   Unicode, sampling, nested ownership, exceptions/retirement and legacy behavior;
   then run clean-source actual artifact comparisons and assign remaining gaps.

Each independent increment gets its own commit/review. Source facts are not
legal masks, exhaustive candidate sets, executed plans or training-ready examples.
Broader reactive inputs remain F2-E1-T5; worker mutation/termination remains
F4-E1-T5; planning-child lineage remains F3-E3-T6. No policy correction, training
run, benchmark campaign or optimization is selected by this item.


The first increment is delivered with
[132 unique Java cases](../assessments/F3-E3-T4/coordinator-storage-validation.json).
Larger atomic reservations that cannot fit do not poison later smaller optional
reads; already charged work is not refunded. Unsupported empty snapshots seal
just like populated snapshots. Native point wiring remains the next increment.

The second increment wires the audited coordinator points with explicit optional
Invocation arguments. [Validation](../assessments/F3-E3-T4/coordinator-wiring-validation.json)
records actual branch/helper tests and the wider recorder/collector/legacy suite.
Review preserves native short-circuiting, helper signatures used by legacy
callers, worker predicates and publication timing. An observation setup failure
stops that projection permanently; later hooks cannot retry into a false
COMPLETE history. Stage coverage now describes the audited coordinator scope;
candidate/check/worker projections remain unsupported. Clean-source actual
artifacts are still the next independent increment before ST2 completion.

The clean-source [actual artifact review](Reactive-Coordinator-Artifact-Review.md)
closes the third increment: 842 reactive parents in three normal games, eight
accepted full/filtered pairs, six controlled native fixtures, one deliberately
refused incomplete pair and eighteen old-reader header refusals. Both repeated
heuristic seeds preserve returned metadata and native event-type ordering.
Remaining worker/candidate and final branch-witness ownership stays explicit.
