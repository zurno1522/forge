# F4-E1-T5: evaluation-worker lifecycle review

**Complete (scoped), native audit; containment defect remains open.**
[Selected plan](Evaluation-Worker-Lifecycle-Audit-Plan.md);
[source/runtime receipt](../assessments/F4-E1-T5/validation.json).
No production lifecycle, timeout, interruption or trace status changed.

## Native result and shared-state boundary

The three-argument chooseSpellAbilitiesToPlayFromList starts a daemon FutureTask
against the supplied abilities. A worker-caught Expired returns approvals already
accumulated. A timed get failure instead cancels, joins for up to two seconds,
tries stop if still alive and returns an empty list. These are distinct results.

The new tests invoke that original helper with recording disabled. A cooperative
canPlay collaborator exits on cancellation and native cleanup completes during
the existing join. A noncooperative collaborator remains alive after helper return
on tested JDK 21. After release, the real native finally clears last-state data
on the same game-owned ability. The collaborator does not perform that write.
Thus an empty fallback, cancelled Future or retired recorder is not a native
mutation fence. All controlled workers are released and joined in test cleanup.

Two further cases preserve the actual first approved ability when a later
evaluation returns false or throws native Expired. The approval preference is
controlled at canPlaySa; native cost checks, Future, loop, list accumulation,
expiry catch and exact returned reference remain real. Initial exploratory cases
expected the native card AI to approve a tap-draw action it preferred to hold;
those fixture failures are excluded from defect evidence. The final fixture
controls that unrelated preference explicitly.

Existing native tests cover get interruption versus join interruption, worker
execution/cleanup errors, completed versus expired outcomes and immutable late
recording cutoffs. These correctly describe limited observations; no observation
repair can contain the demonstrated native late cleanup.

## Caller and runtime matrix

| Path | Boundary / applicability |
| --- | --- |
| Before-land / ETB / ordinary heuristic priority | Single-choice wrappers reach the same worker helper where called. A returned empty list becomes null at the wrapper; no worker-death guarantee follows. |
| Main-phase Flat MC candidate approval | The multi-choice helper may return a partial list on worker expiry, or empty on get failure; later refinement runs after the helper returns. |
| Reactive pool / heuristic fallback | The same helper supplies approvals before search/fallback; this includes relevant end-step and response windows. |
| Early/direct policy paths and full simulation picker | Some bypass this helper. A global profile flag or outer selector result does not prove this worker was reached. |
| Standard CLI TimeLimitedCodeBlock | Waits for its submitted game task to terminate, including cleanup after timeout. It does not join this independent nested daemon evaluator. |
| Existing opt-in FlatMonteCarloBenchmark | Future cancellation and a cached executor do not establish nested evaluator termination. Its separate status/scoring gaps remain F4-E3-T1 / F4-E4-T1. |

JDK **21.0.12.1** is executed, with release-17 compilation. The installed Thread
bytecode throws UnsupportedOperationException from stop; the live-worker test and
existing native receipt test confirm the consequence. Other JDKs and Android were
not executed. Older stop-capable runtimes can asynchronously terminate mutation
at an arbitrary point; source comments/catch branches are not evidence of safe
state recovery or platform qualification. The new noncooperative reproduction
skips before JDK 20; the cooperative and partial-list cases remain applicable.

## Upstream supersession

Pinned upstream master `7940c81b91f53c965dad5bc7a26bdf43a6ffa72e`, AiController
blob `16e0d058c5f1c254f89645e3fc8815904cd7cbab`, retains the same bounded join,
cancel, stop fallback and empty return. No upstream runtime was executed.

| PR | Inspected disposition |
| --- | --- |
| #11161 | Merged `1f0a3e0815822d8f58f798e0304b33d4534248b1`. Cooperative interruption/visibility changes and a bounded join improve the older path, but its patch still retains stop. The description's statement that stop was removed is not the actual diff. |
| #11861 | Merged `26d8aff87509dde8a9d5017852339382d7ab3e83`. Uses interruption at evaluation boundaries and extends join to two seconds; still retains the problematic fallback. The title/body are not a termination guarantee. |
| #11718 | Closed, unmerged, head `fc4d22dfd66dee83b8bc1b152b2b71eb02574952`. Broader ownership assertions and a different bounded join; not an adopted native termination repair. |
| #11895 | Closed, unmerged, head `83f0c14cddcafe6bc16375415ab268a2e1eb303e`. Pool proposal; cancellation/pool reuse is not proof that arbitrary work stopped. Not selected as a backport. |
| #11314 | Open, head `ea791c6e0ccd1687fad919305706531c12fccc7d`. Its AiController patch does not replace this get/cancel/join/stop boundary. Performance work is separate. |
| #8302 | Historical merged stop fallback, `24937fb32d8acbf1ef8836f313acc6b1baef4889`. Explains original shared-state concern; not a modern containment solution. |

Searches are scoped, not an exhaustive open-branch review. Current source plus
actual native reproduction establish an unresolved local risk, not a new fix
ready to submit upstream.

## Gap review and reprioritization

**F4-E4-T2, priority before affected execution:** design a real worker-containment
boundary and its failure/status/resource contract. Options include cooperative
completion with honest unbounded latency, isolation of speculative state, and
an externally supervised per-game process. Merely extending a bounded join,
replacing the pool or fencing observation does not solve arbitrary noncooperation.
The design must distinguish protection of later games from protection of the
current game's state after an inner timeout; process isolation alone supplies
only the former unless the affected game is also abandoned.

This audit is complete, but the native containment defect is not fixed. No
affected comparator can be qualified as safely continuing after an abandoned
evaluation on this evidence. F4-E4-T1 must bind the eventual selected runtime
boundary; F4-E3-T1 must keep such failures distinct from natural game outcomes.
No campaign, baseline strength result, numeric budget or general readiness claim
is produced. F4-E1-T8 upstream mulligan review and F3-E4-T7 count migration retain
their independent ownership and cannot substitute for this repair.
