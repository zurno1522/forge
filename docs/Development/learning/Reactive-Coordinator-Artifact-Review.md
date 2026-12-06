# F3-E3-T4-ST2: actual coordinator evidence and gap review

**Complete (scoped).** Producer `0444717738c`, clean source; this closes the
[coordinator plan](Reactive-Coordinator-Stage-Plan.md), not the whole reactive epic.
The [receipt](../assessments/F3-E3-T4/coordinator-actual-validation.json) records
commands/source hashes, source-specific counts, strict export comparisons and
losslessly archived artifacts under `/workspace/work/reactive-coordinator-artifacts`.
[Actual decision examples](../assessments/F3-E3-T4/coordinator-examples.json)
include wait, own-stack-no-response and a current MC search/target application.

## Actual games and comparisons

| Game | Seed | MC | Reactive parents | Native nonnull / successful linked actions |
| --- | --- | --- | --- | --- |
| Trace Green versus Trace Red, Constructed | 12121 | Off | 282 | 5 |
| Trace Green versus Trace Red, Constructed | 12123 | On | 272 | 2 |
| Doctor Who versus Ur-Dragon, regular two-player Commander | 12122 | Off | 288 | 1 |

All three completed normally. Their 842 reactive parents have complete audited
coordinator-stage projections, complete root receipts and no observation faults.
Eight linked actions succeed and retain stack add/resolve/remove links; target
choice origins remain explicitly unknown. Null causes comprise 31 actual wait,
63 own-stack-no-response and 740 UNKNOWN. A null heuristic/empty-pool result
cannot establish which worker outcome supplied it yet. The MC game observes
RESPOND/BLOCKED/END_STEP modes, two current search results and two actual target
applications; it does not naturally witness search hold or final recheck/veto.

Against the prior `30f329665de` clean producer, both repeated heuristic seeds have
identical reactive entry/status/native-return/returned-identity/selected-alias
fields and identical native event-type sequences. Pre-start shuffles still
precede GAME_STARTED. These finite comparisons support the recorder change;
they are not all-policy equivalence, CPU, strength or independent benchmark runs.

## Failure, budget and reader boundaries

Six controlled native fixtures retain wait, outer expiry, native error, budget,
unsupported request and optional entry-expiry cases. Outer expiry remains
AI_TIMEOUT; original native error remains ERROR/NOT_RETURNED. Neither is changed
by stage capture. An unsupported request produces no invented parent. Empty
stage histories on an error/expiry reached before the first policy point mean
only that no audited stage was reached after the stage scope began.

The unchanged six-unit budget injection now admits MUST_RESPOND and then stops
stages with PREFIX/BUDGET_EXHAUSTED. Returned metadata is UNAVAILABLE rather than
the older returned-list prefix, because both projections share the same budget.
The actual native nonnull spell still executes; no aliases are advertised for
uncaptured returned metadata. Do not add an allowance to preserve an old shape.

Eight complete full/filtered pairs export with byte-identical dataset, choices,
examples and validation artifacts, plus matching reactive/root audits. The
observer-failure pair is intentionally refused before export artifacts because
failed finalization left no execution finish. Its raw native parent remains
COMPLETED with WAIT_FOR_MAIN and its raw collector receipt survives. All eighteen
streams are refused by the pre-reactive reader at the header. All reactive rows
remain diagnostic/outcome-ineligible/trainingReady=false and absent from examples.
The two representations of a game are not independent observations.

## Review and remaining ownership

The [236-case Java / 530-case Python wiring gate](../assessments/F3-E3-T4/coordinator-wiring-validation.json)
includes actual helper recheck/restore/refused-target and controlled final-veto
cases. Bounded storage tests own the 32-row/Unicode/sampling/retirement proof;
the wiring tests own visible stage RuntimeException/optional expiry and permanent
failure-prefix behavior. No current coordinator implementation bug remains
unassigned after source and artifact review.

- Remaining F3-E3-T4 increments own candidate identities, actual scoped checks,
  detached worker assessment/procedure evidence and established worker-to-null
  relationships. UNKNOWN is correct until those observations exist.
- F3-E3-T5 owns the final source/branch/resource manifest, including natural
  shortcut/config/search-error/guard/recheck/hold witnesses absent from these
  seeds and disclosure of controlled-only recheck/veto coverage.
- F3-E3-T6 owns broader planning-child lineage; F2-E1-T5 owns reactive input
  authority; F4-E1-T5 owns native worker cancellation/continued mutation.

No learner, model authority, native policy correction, benchmark campaign or
additional optimization is selected by this completion. The next bounded work
is the remaining T4 candidate/worker design and implementation increments under
the existing V2 contract and shared allowance, each with its own review/commit.
