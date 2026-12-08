# F3-E4-T4-ST2: actual native policy stages

**In progress; source/module increment Complete (scoped).** Baseline
`62e6f7ddd64`; [plan](Mulligan-Native-Policy-Plan.md),
[receipt](../assessments/F3-E4-T4/native-policy-validation.json).

The original keep/bottom methods retain their actual query/try/catch/standard
logic, argument order, booleans/views/mutations and escaping native failures.
SMART is recorded after the true native query outside its try, SMART_FALLBACK
after its actual catch, and STANDARD on its false branch. No additional native
query, score, on-play/count computation or callback replay is introduced. Native
method bodies compare equal after removing the observation wrapper/hooks and
normalizing whitespace; actual branch behavior is tested separately.

Each prepared frame has one private empty native permit. Only the matching
original-thread method can claim it during the actual callback, once, with
finally cleanup before terminal projection. Plain/reentrant/publisher calls and
completed/foreign/wrong-family frames cannot borrow the invocation. No new public
ID, namespace, registry or Game/request/owner ThreadLocal is added. Native request
and Card bindings still release at callback close; retirement clears live roots.

Known actual path is a fixed scalar retained even if optional evidence is missing.
POLICY_STAGE uses eight prepaid units of the same original 512/share allowance,
without another admission/refund. Consecutive optional facts use the existing
16-fact prefix and leave the reserved engine-close slot. Projection Runtime/Expired
reports health and disables further optional stage projection; uncertain publication
retires the association rather than emitting ordinal gaps. Native selection still
runs once. Source return and successful writer receipt remain separate.

The final gate passes **838 Java cases**, including **35 native policy cases**
and **11 collector cases**. Actual native smart/standard/fallback, query failure,
smart Error/standard failure and native-versus-observer Expired paths preserve
original behavior. Tests exercise real source/controller/ledger/transport, exact
objects and queries, publisher/context/thread/family ownership, blocked returned/
throwing optional work across retirement/restoration, sampled/shared exhaustion,
and stage-write failure retaining only the successful start receipt. Review added
explicit native Expired cases to close a validation gap; no demonstrated current
source/module defect remains.

elapsedNanos measures the instrumented callback, including inline hook overhead;
it is not uninstrumented policy compute time or a new CPU qualification. No input
profile, policy fix or teacher/outcome label is supplied. T3's source/artifacts
remain pinned to their original UNKNOWN-path producer; they are not rewritten.

Clean-source actual branch fixtures/games, full/filtered exports and native event
order comparison are selected next before ST2 completion. Engine close/movement/
forced/final facts remain later T4 work; the all-rule/rare/resource manifest is T5.
Current stage facts do not prove engine operation completion and rows remain
censored without actual close. Broader learning/benchmark authority is unchanged.
