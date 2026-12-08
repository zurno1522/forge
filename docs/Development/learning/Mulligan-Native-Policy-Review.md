# F3-E4-T4-ST2: actual native policy stages

**ST2 Complete (scoped), including actual gate.** Source/module baseline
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

## Clean-source actual completion

The [actual receipt](../assessments/F3-E4-T4/native-policy-actual-validation.json)
and [examples](../assessments/F3-E4-T4/native-policy-actual-examples.json) pin clean
producer `264c01aa1fc`, commands/driver/source and raw/export hashes. Two NORMAL
seeded heuristic games naturally witness four SMART keep callbacks. Controlled
actual controller/catch/source/collector/writer probes supply STANDARD, SMART,
native-Expired SMART_FALLBACK for both families and smart Error with native ERROR.
Their smart collaborators are explicitly controlled, not natural rare witnesses.

All **16 streams** pass strict export and old-reader header refusal before
artifacts. Seven full/filtered pairs have identical dataset/choice/example/
validation bytes. The **1,267 original native engine events** match the T3 control
producer exactly after the declared transport/join normalization, preserving
pre-GAME_STARTED shuffles. Eleven module cases pass again on the clean producer.
No demonstrated current ST2 bug or unassigned current gap remains.

Native fallback legitimately reads the threshold in both smart argument evaluation
and standard scoreHand; the controlled driver verifies that existing two-read
behavior, rather than treating it as an added observation query. No native policy
is changed. TIMEOUT probes remain administrative, callback timing instrumented,
and all mulligan examples remain censored/trainingReady=false without real engine
close. Actual engine continuation/move facts are selected next under T4-ST3;
forced/final scalars follow as T4-ST4, then T5's initial manifest.
