# F3-E3-T4-ST6: exact helper-to-final-null causality

**Complete (scoped), including final actual ST6 gate.** Baseline
`b7943fc87f9` includes the [completed intermediate scalar gate](Reactive-Worker-Scalar-Artifact-Review.md).
Source activation is delivered; final-null worker relationships still stay UNKNOWN.
This design populates existing passCause values, without another wire field,
legal-action mask, native policy, model input or work allowance.

## Actual source boundaries and evidence needed

| Explicit caller role | Native result relationship and scope |
| --- | --- |
| BEFORE_LAND | A null single-choice only continues the question. Never assign the root's final evaluation cause here. Record whether this preliminary pass completed normally for the later normal-exhaustion guard. |
| ETB | Same preliminary rule: null continues to ordinary/reactive selection. Its failed get is intermediate, not authority for a later unrelated pass. |
| FINAL_HEURISTIC | The actual single wrapper's existing chosen.isEmpty result directly produces chosenSa=null. Only this current call's outcome can explain that null, subject to final veto/outer status. |
| REACTIVE_FALLBACK | Missing/disabled reactive configuration chooses the existing heuristicCounter or calls a single helper. Counter success needs no pass cause. The current failed empty helper may explain EVALUATION_*; normal empty fallback is FALLBACK_NO_PLAY. |
| REACTIVE_POOL | The actual approved.addAll(helper(...)) return boolean reports whether that exact helper supplied an approval. Later shown/extras empty is the original native return guard. Require an empty helper contribution, no counter/extra contribution or later caught error/removal explanation before assigning this helper's cause. |

usesFlatMonteCarlo(mustRespond) requires own MAIN1/MAIN2 and empty stack, so its
MAIN refinement branch remains outside the supported reactive ingress. Keep its
existing null-context wrappers. Before-land and ETB attempts, ordinary final
selection, config fallback and reactive approval are the explicitly owned calls.
Do not infer a current result from lastFlatMcResult, a last-worker field or
matching card/cost/description strings.

## Coordinator-only per-call token and bounded factory

Introduce a final detached evaluation token with a fixed role, opaque empty root
scope tag, existing bank scope/ordinal when bound, fixed get/worker/native-result
flags and one-shot consumption. No Game, Player, ability, List, Invocation,
recorder, capture, State, Bank/Sink, Throwable, callback or supplier is retained.
It never enters the native task. Bank binding is checked against the original
recorder's actual worker pool; later observations must match that exact scope/
ordinal. Wrong-root, wrong-role, rebinding, duplicate finish/consumption and late
closed/preparing/claimed use refuse rather than borrowing another call.

Use one request bit per role and fixed per-role token slots on the recorder:
at most five tokens, one factory attempt per role, no retry after refusal. Each
factory reserves three existing units before optional token allocation, outside
the recorder lifetime lock, then rechecks lifetime before binding. A root's
opaque scope tag is fixed core lifetime metadata, not another numeric ID/ticket
or a model feature. No engine getter, reservation, factory/provider or wait runs
under the lifetime lock. A paused factory must not block close and cannot bind
late. Sampling/budget/authority refusal leaves no usable token and no inferred
normal exhaustion. Optional RuntimeException/Expired is coordinator observation
health, not native fallback/timeout; fatal secondary errors preserve an in-flight
native primary. Retirement drops the five token references without waiting.

The native helper and single wrapper keep their old signatures as null-token
wrappers. New explicit overloads pass the coordinator token beside Invocation;
only Sink still crosses into FutureTask. The single wrapper caches its existing
chosen.isEmpty boolean once, then returns the same null/first instance. The
reactive caller captures the boolean already returned by its existing addAll;
no extra native size/isEmpty/iterator/predicate/get/join/wait/check is introduced.
The existing all==null || all.isEmpty early guard may record known nonnull EMPTY
input without a worker bank. Null input remains unknown rather than exhausted.
No new callback/list snapshot is needed for any of these facts.

## Preliminary completeness guard, never an ambient earlier error

At the actual BEFORE_LAND/ETB null-return caller, consume its explicit token only
to maintain a negative guard: all reached preliminary passes must be witnessed
normal before later NO_APPROVED_CANDIDATES is allowed. Missing/refused, failed,
expired or interrupted preliminary evidence makes that guard incomplete. A later
normal empty final helper then stays UNKNOWN; it does not borrow that earlier
failure. A later current failed helper can explain its own directly derived null.
Successful returns still have no passCause. This guard records no last failure,
chooses no cause and never certifies an unobserved preliminary branch.

## Discovery facts and later native filtering

A failed get discards approvedPlays, but native extrasOut may already contain
discovered plays; a partial expiry can also return nonempty approvals. Do not
label a later pool null from the helper error merely because its approval list
was empty. Source checks cannot be reconstructed from an opinion row: a computed
WillPlay may fail cleanup before approval, and a declined opinion may be offered
to search or actually executed (as the source artifact witnesses show).

Add one private primitive extraOffered flag to Sink/its immutable Drain, set at
the two existing extrasOut.add branches after their original native call. It is
fixed native control metadata, not another scalar row or wire field; existing
32-unit bank control work covers its first flag/freeze/copy. Retain the same
primitive permission/thread/local-close guards and no native argument or getter.
Repeated reached branches require only a constant primitive guard; no graph read,
allocation, traversal or new reservation follows the flag. Generic scalar capture
and fixed terminal facts retain their separate cutoffs.

False extraOffered proves no helper discovery only with an actually observed
terminal worker (RETURNED/EXPIRED/THREW). UNKNOWN/alive worker after cancellation
cannot supply a negative discovery witness when extrasOut was enabled; its
continued native mutation remains F4-E1-T5. Single selection passes no extrasOut
and needs no such discovery witness. With discovery disabled the pool also has
no worker extrasOut. No cancel/stop/death assumption is added.

Inside chooseReactively retain two bounded local booleans from existing native
counter-extra branches: any accepted counter extra and any caught native
RuntimeException. They are fixed facts, not another predicate evaluation or
legal mask. A supplied offer later removed by filters, a nonempty raw helper
approval later filtered away, or a later caught native error leaves this early
empty-pool relationship UNKNOWN. Existing later explicit search hold/fallback
and final own-stack veto remain their own causes.

## Cause rules at the actual final null boundary

Only a valid current token plus the actual result witness can assign these tags:

| Current helper facts and exact null witness | Existing pass cause |
| --- | --- |
| get INTERRUPTED, empty single/current admissible empty pool | EVALUATION_INTERRUPTED |
| get TIMED_OUT, same null relationship | EVALUATION_TIMEOUT |
| get ERROR, same null relationship | EVALUATION_ERROR |
| get RETURNED / worker EXPIRED with no returned approval and same relationship | EVALUATION_TIMEOUT |
| get RETURNED / worker RETURNED, empty result, all preliminary passes normal, no later competing source | NO_APPROVED_CANDIDATES (final ordinary/admissible empty pool only) |
| actual nonnull empty input guard, same normal/null/preliminary conditions | Same scoped NO_APPROVED_CANDIDATES; it describes the native heuristic input, not all legal actions. |
| normal known-empty helper in actual config fallback | FALLBACK_NO_PLAY |
| absent/refused token/bank/end witness, null input, incomplete preliminary normality, nonempty partial approvals later removed, competing source/filter/error or unknown discovery | UNKNOWN unless a later independently observed hold/fallback/veto explains the null. |

A bank is required for evaluated get/worker claims; the explicit native empty-input
branch is the exception and has its own prepaid token witness. Fixed native facts
may remain known after caller interruption even when optional stage/procedure
projection is unavailable; do not clear native interruption to publish it.
Nonempty partial approvals never become EVALUATION_TIMEOUT just because their
worker expired. A failed get's discarded approvals never replace its native empty
return. Native cleanup/get errors, observation-health failures and outer statuses
stay distinct. Existing outer AI_TIMEOUT overrides all inner causes; ERROR and
nonnull returns have no pass cause. Final OWN_STACK_VETO overrides earlier causes.

## Independently reviewed increments and meaningful acceptance

1. **Selected next: inactive causal state/factory.** Add typed root-free token,
   scope/role/bank/end/result ownership, preliminary guard and bounded one-shot
   recorder factory APIs, but no native caller activation. Validate actual
   recorder/pool/sink lifetimes, cross-root/role/double/unknown refusal, empty input
   versus null, normal empty versus partial expiry/get discard, discovery unknown,
   prior incomplete refusal and paused-factory cutoff/no retry. Existing native/
   scalar/permission tests stay green; no new wire cause is activated by this alone.
2. **Native caller integration and fixed discovery fact.** Explicit role tokens
   through actual before-land/ETB/final/config-fallback/reactive helpers, once-only
   existing boolean witnesses, exact helper binding/drain and original extra-add
   branches. Actual native/FutureTask tests prove current failure versus earlier
   failure followed by normal empty, partial approvals/get discard, normal empty,
   missing factory/bank, fallback, competing discovery/filter/error, hold/veto/
   outer status and interruption. Assert original selected instance/error and
   reached callback/check/RNG/cleanup counts, no new root in the compiled lambda.
3. **Final clean-source ST6 gate and T4 review.** Strict actual full/filtered
   examples, native ordering/pre-start shuffles, old-reader refusal, source/
   budget/prefix/unknown accounting and regression review before scoped completion.
   T5 still owns the broader final branch/resource manifest; do not close it here.

After each increment repair current/prior defects before proceeding. The wire's
absent per-row helper ordinal stays inventoried under T5; a future required model
join is F2-E3 design. Internal causal tokens neither add that field nor grant
training readiness. T6 lineage and F4 unsafe continued worker mutation retain
separate owners. No objective, learner or campaign is selected.


## Inactive foundation completion/review

The [foundation receipt](../assessments/F3-E3-T4/evaluation-foundation-validation.json)
records 379 passing Java cases, including 24 meaningful causal module/lifetime
cases. Actual recorders/pools/tokens with controlled primitive end facts exercise
current result ownership, unknown/partial/discovery/preliminary guards and
immutable publication; these are module proofs, not invented native whole-game
failure occurrences. A real game-close/paused-factory case proves nonblocking
cutoff and no late binding/retry. Original Invocation optional expiry is health,
not native timeout. The actual retained token graph is root/provider/Throwable-
free and a result cannot acquire retroactive end evidence. No current foundation
defect remains unassigned.

Production native callers still do not use these APIs. Select the separate
native caller/fixed discovery-fact integration next, with actual FutureTask/
helper/precedence/interruption/missingness and legacy tests from the plan above.
The final strict actual ST6 gate remains required before scoped T4 completion.


## Native integration completion/review

The [native causal receipt](../assessments/F3-E3-T4/evaluation-native-validation.json)
records 404 passing Java cases, including 25 actual causal caller/FutureTask/fault
cases, and 530 Python cases. Current normal/expiry/error/interruption versus
preliminary failure, missing token/bank, discovery retained after get failure,
later filtering/caught error/hold/fallback and veto preserve actual native results
and distinct causes/statuses. Target-card counts and actual selected instance/card
are checked separately from independent native assessments. Compiled lambda
parameters confirm no causal/root/token/provider capture beyond the existing Sink.

Review found an introduced fault-containment hole: optional metadata Expired at
bind/observe/result/disposition escaped as native AI_TIMEOUT. Four regressions
fail before repair (21 pass/four fail) and pass with coordinator Runtime/Expired
health containment at every new causal dispatch. Native evaluation still runs
once; raw parent status stays COMPLETED/UNKNOWN on those observation faults.
No current causal integration defect remains unassigned.

Source activation populates existing passCause values only; private discovery
metadata is not a wire field. Candidate projections remain partial across omitted
native policy/legality/compound/discovery internals. Select the final clean-source
strict actual ST6 gate and T4 scoped review next; T5 still owns the final broader
manifest and the known absent per-row helper ordinal, with future model joins F2.


The [final source review](Reactive-Source-Completion-Review.md) completes ST6/T4
with three normal games, eight controlled fixtures/ten accepted pairs and honest
scoped causes, prefix/unknown/eligibility limits. T5's final manifest is selected
next; no remaining current causal runtime defect is unassigned.
