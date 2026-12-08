# F4-E1-T5: native evaluation-worker lifecycle audit

**Complete (scoped), native audit**; [review](Evaluation-Worker-Lifecycle-Review.md).
Selected after F4-E1-T6. Contribution: qualify the native
comparator's timeout/worker boundary before an affected baseline is frozen.
This is a native behavior audit, not a recorder or cancellation-policy rewrite.

Pin local source and current upstream, inspect relevant merged/open/closed PR
patches, and map native callers of chooseSpellAbilitiesToPlayFromList. Distinguish
worker expiry returning accumulated approvals from Future get interruption,
execution failure or timeout returning an empty list. Cancellation success and
observation cutoff are not proof of native worker termination.

Run existing actual-worker outcome/interruption/late-close regressions. Add a
bounded native-helper test with recording disabled, an actual mutable ability
and a latch-controlled evaluator that ignores cancellation until released.
Prove whether the native helper can return while that worker is alive and whether
the same shared ability can be changed after return. Release/join in finally;
never leave an uncontrolled worker or use a synthetic Future/get implementation.
Use a cooperative control to distinguish cancellation requested from termination.
Assert actual returned list/reference/partial behavior where meaningful.

Record the tested JDK and compile target separately. Other JDK/Android behavior
is source/API analysis unless actually executed; do not claim a portability matrix
from one runtime. Inspect upstream #11161, #11861, #11718, #11895 and current
overlap before calling the issue new or choosing a backport. Closed is not merged,
and an older merged patch is not proof the latest source retains that behavior.

Acceptance: source-pinned caller/runtime matrix, actual native outcome and late
mutation evidence or explicit nondefect classification, current upstream
disposition, baseline applicability and gap review. A material lifecycle repair
(unbounded waits, game isolation, process supervision, budget/interrupt/status
changes) needs its own concrete design/selection. Do not silently change
deadlines, drop partial approvals, treat a closed recorder as an engine fence,
or claim a cancellation patch can terminate arbitrary noncooperative code.
Keep D1/corpus/campaign and learner selection open.
